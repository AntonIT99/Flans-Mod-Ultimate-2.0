package com.flansmodultimate.content;

import com.flansmodultimate.util.FlansLog;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** Remembers successful generation after the final archive swap, independently for client and data. */
final class ContentProcessingCache
{
    // 3: generated recipes also need hidden recipe-book unlock advancements.
    // 4: definitions digest keeps only category values that generators read.
    // 5: textures in subfolders are generated too.
    private static final int VERSION = 5;
    private static final int VERSION_WITHOUT_SUBFOLDERS = 4;
    private record Entry(String source, int version, String files, String definitions, boolean assets, boolean data)
    {}
    private final IContentProvider provider;
    private final String definitions;
    private final String current;
    private final Entry previous;

    ContentProcessingCache(IContentProvider provider, String definitions)
    {
        this.provider = provider;
        this.definitions = definitions;
        current = fingerprint(false);
        previous = upgraded(ContentFileCache.read(ContentFileCache.Kind.GENERATION, key(), Entry.class));
    }

    /** What was generated before subfolders counted is still complete for a pack without textures in one. */
    private Entry upgraded(Entry stored)
    {
        if (stored == null || stored.version() != VERSION_WITHOUT_SUBFOLDERS || GeneratedTextureFiles.hasNestedSources(provider))
            return stored;
        Entry upgraded = new Entry(stored.source(), VERSION, stored.files(), stored.definitions(), stored.assets(), stored.data());
        ContentFileCache.write(ContentFileCache.Kind.GENERATION, key(), upgraded);
        return upgraded;
    }

    boolean assetsCurrent()
    {
        return matches() && previous.assets();
    }

    boolean dataCurrent()
    {
        return matches() && previous.data();
    }

    /** Explains a stale generation cache using the same snapshot that made the decision. */
    String regenerationReason(boolean includeAssets)
    {
        List<String> reasons = new ArrayList<>();
        if (current == null)
            reasons.add("pack fingerprint unavailable");
        if (previous == null)
            reasons.add("generation cache missing or unreadable");
        else
        {
            if (previous.version() != VERSION)
                reasons.add("generation cache version changed");
            if (!definitions.equals(previous.definitions()))
                reasons.add("pack definitions changed");
            if (current != null && !current.equals(previous.files()))
                reasons.add("pack file fingerprint changed");
            if (includeAssets && !previous.assets())
                reasons.add("previous asset generation incomplete");
            if (!previous.data())
                reasons.add("previous data generation incomplete");
        }
        return String.join("; ", reasons);
    }

    private boolean matches()
    {
        return current != null && previous != null && previous.version() == VERSION && definitions.equals(previous.definitions()) && current.equals(previous.files());
    }

    void remember(boolean assetsGenerated, boolean dataGenerated, boolean assetsAttempted, boolean dataAttempted)
    {
        // A warm load does not even rewrite the cache file.
        if (!assetsAttempted && !dataAttempted && matches())
            return;
        // Generation has just written to the pack: what it holds now is walked again.
        String finished = fingerprint(true);
        if (finished != null)
            ContentFileCache.write(ContentFileCache.Kind.GENERATION, key(), new Entry(ContentFileCache.source(provider.getPath()), VERSION, finished, definitions,
                assetsAttempted ? assetsGenerated : assetsCurrent(), dataAttempted ? dataGenerated : dataCurrent()));
    }

    private String fingerprint(boolean afterWriting)
    {
        try
        {
            if (afterWriting && !provider.isArchive())
                return ContentFileCache.fingerprint(ContentFileCache.freshSnapshot(provider.getPath()));
            return ContentFileCache.fingerprint(ContentFileCache.snapshot(provider, provider.getPath()));
        }
        catch (IOException e)
        {
            FlansLog.log.warn("Could not validate content generation cache for '{}': {}", provider.getName(), e.toString());
            return null;
        }
    }

    private String key()
    {
        // JAR -> ZIP conversion keeps the same logical cache identity.
        java.nio.file.Path path = provider.getPath();
        if (provider.isArchive())
            path = path.resolveSibling(org.apache.commons.io.FilenameUtils.getBaseName(path.getFileName().toString()));
        return "generation:" + path.toAbsolutePath().normalize();
    }
}
