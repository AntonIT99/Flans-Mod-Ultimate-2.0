package com.flansmodultimate.common.update;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/** The releases a repository publishes, read from the GitHub releases JSON without any network access of its own. */
public final class ReleaseCatalog
{
    private ReleaseCatalog()
    {}

    /**
     * Every published release of {@code json}, dropping drafts, pre-releases and tags of another shape, such as
     * the tag of a content pack release. An unreadable answer yields no releases rather than an error, because a
     * failed update check must never disturb the game.
     */
    public static List<ModuleRelease> parse(String json)
    {
        JsonElement root;
        try
        {
            root = JsonParser.parseString(json);
        }
        catch (RuntimeException e)
        {
            return List.of();
        }
        if (!root.isJsonArray())
            return List.of();

        List<ModuleRelease> releases = new ArrayList<>();
        for (JsonElement element : root.getAsJsonArray())
        {
            ModuleRelease release = release(element);
            if (release != null)
                releases.add(release);
        }
        return List.copyOf(releases);
    }

    /** The published release {@code element} describes, or null for a draft, a pre-release or a tag of another shape. */
    @Nullable
    private static ModuleRelease release(JsonElement element)
    {
        if (!element.isJsonObject())
            return null;

        JsonObject release = element.getAsJsonObject();
        if (flag(release, "draft") || flag(release, "prerelease"))
            return null;

        String tag = text(release, "tag_name");
        if (tag == null)
            return null;

        String pageUrl = text(release, "html_url");
        return ModuleRelease.fromTag(tag, pageUrl == null ? "" : pageUrl);
    }

    /** The newest release of {@code module} for {@code minecraftVersion}, or null while the repository has none. */
    @Nullable
    public static ModuleRelease newest(List<ModuleRelease> releases, String module, String minecraftVersion)
    {
        ModuleRelease newest = null;
        for (ModuleRelease release : releases)
        {
            if (!release.module().equals(module) || !release.minecraftVersion().equals(minecraftVersion))
                continue;
            if (newest == null || release.version().isNewerThan(newest.version()))
                newest = release;
        }
        return newest;
    }

    @Nullable
    private static String text(JsonObject object, String member)
    {
        JsonElement value = object.get(member);
        return value != null && value.isJsonPrimitive() ? value.getAsString() : null;
    }

    private static boolean flag(JsonObject object, String member)
    {
        JsonElement value = object.get(member);
        return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isBoolean() && value.getAsBoolean();
    }
}
