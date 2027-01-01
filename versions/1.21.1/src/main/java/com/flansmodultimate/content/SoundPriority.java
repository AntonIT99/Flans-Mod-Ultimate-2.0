package com.flansmodultimate.content;

import com.flansmodultimate.FlansMod;
import com.flansmodultimate.config.ContentLoadingConfig;
import com.flansmodultimate.util.FlansLog;
import com.flansmodultimate.util.SoundLengthIndex;
import com.google.gson.Gson;
import net.neoforged.fml.ModList;
import org.apache.commons.io.FilenameUtils;
import org.jetbrains.annotations.NotNull;

import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.FilePackResources;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackSelectionConfig;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackCompatibility;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.repository.RepositorySource;
import net.minecraft.world.flag.FeatureFlagSet;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;

/** Sound priority is independent of definition loading, texture aliases, and recipe pack order. */
public final class SoundPriority
{
    // Required TOP packs are inserted in reverse discovery order; registration orders sources.
    static final String PACK_ID = "!flansmodultimate_sound_priority";
    private static final AtomicReference<State> state = new AtomicReference<>();

    /**
     * One tree of sound assets. {@code archiveAssets} locates its {@code assets/flansmod} inside
     * {@code archive}; a bundled pack's own assets sit below its {@code flans_content} folder.
     */
    record Source(String id, Path root, Path archive, String archiveAssets)
    {
        static final String ARCHIVE_ASSETS = "/assets/" + FlansMod.FLANSMOD_ID;

        Source(String id, Path root, Path archive)
        {
            this(id, root, archive, ARCHIVE_ASSETS);
        }

        PackResources open()
        {
            PackLocationInfo location = new PackLocationInfo(id, Component.literal(id), PackSource.BUILT_IN, Optional.empty());
            // A folder inside the archive is read through the loader's own filesystem of the mod file.
            boolean wholeArchive = archive != null && ARCHIVE_ASSETS.equals(archiveAssets);
            Pack.ResourcesSupplier resources = wholeArchive ? new FilePackResources.FileResourcesSupplier(archive) : new PathPackResources.PathResourcesSupplier(root);
            return resources.openPrimary(location);
        }
    }

    private record State(List<Source> sources, SoundPriorityPlan plan, byte[] json)
    {
        @Override
        public boolean equals(Object obj)
        {
            if (this == obj)
                return true;
            if (!(obj instanceof State other))
                return false;
            return Objects.equals(sources, other.sources) && Objects.equals(plan, other.plan) && Arrays.equals(json, other.json);
        }

        @Override
        public int hashCode()
        {
            return 31 * Objects.hash(sources, plan) + Arrays.hashCode(json);
        }

        @Override
        @NotNull
        public String toString()
        {
            return "State[sources=" + sources + ", plan=" + plan + ", json=" + Arrays.toString(json) + "]";
        }
    }

    private SoundPriority()
    {}

    /** Measured duration independent of whether type-defined sound timers are overridden. */
    public static OptionalInt measuredLength(String path)
    {
        State current = state.get();
        Integer length = current == null ? null : current.plan().lengths().get(path);
        return length != null && length > 0 ? OptionalInt.of(length) : OptionalInt.empty();
    }

    static void initialize(List<IContentProvider> providers)
    {
        initialize(providers, ContentLoadingWorkers.sequential());
    }

    /** Indexes the sound sources on the workers; the plan is built from them in priority order. */
    static void initialize(List<IContentProvider> providers, ContentLoadingWorkers workers)
    {
        Map<String, Source> discovered = new LinkedHashMap<>();
        Map<String, List<Source>> packSources = new HashMap<>();
        for (var module : PackagedContentLoader.getRegisteredModules().stream().sorted(Comparator.comparing(PackagedContentLoader.RegisteredModule::modId)).toList())
        {
            Path file = ModList.get().getModFileById(module.modId()).getFile().getFilePath();
            Path archive = Files.isRegularFile(file) ? file : null;
            String id = "mod:" + module.modId();
            discovered.put(id, new Source(id, module.resourceRoot(), archive));
            packSources.put(id, packSources(id, module, archive));
        }
        var builtin = ModList.get().getModFileById(FlansMod.MOD_ID).getFile();
        Path builtinRoot = builtin.findResource("assets", FlansMod.FLANSMOD_ID).getParent().getParent();
        discovered.put("mod:" + FlansMod.MOD_ID, new Source("mod:" + FlansMod.MOD_ID, builtinRoot, Files.isRegularFile(builtin.getFilePath()) ? builtin.getFilePath() : null));
        for (IContentProvider provider : providers)
            if (!provider.isPreprocessed())
            {
                String id = standaloneId(provider);
                discovered.put(id, new Source(id, provider.getPath(), provider.isArchive() ? provider.getPath() : null));
            }
        List<String> configured = ContentLoadingConfig.synchronizeSoundPackPriority(List.copyOf(discovered.keySet()));
        List<Source> sources = withPackSources(orderedSources(discovered, configured), packSources);
        List<IndexedSource> indexed = workers.map(sources, SoundPriority::index);
        List<SoundPriorityPlan.Assets> assets = new ArrayList<>();
        for (IndexedSource source : indexed)
        {
            if (source.assets() != null)
                assets.add(source.assets());
            else
            {
                FlansLog.log.error("Could not index sound source '{}': {}", source.id(), source.error());
                assets.add(new SoundPriorityPlan.Assets(new com.google.gson.JsonObject(), Map.of()));
            }
        }
        SoundPriorityPlan plan = SoundPriorityPlan.create(assets);
        state.set(new State(sources, plan, new Gson().toJson(plan.events()).getBytes(StandardCharsets.UTF_8)));
        SoundLengthIndex.replace(plan.lengths());
        FlansLog.log.info("Sound source priority (highest first): {}", sources.stream().map(Source::id).toList());
    }

    private record IndexedSource(String id, SoundPriorityPlan.Assets assets, String error)
    {}

    private static IndexedSource index(Source source)
    {
        try
        {
            return new IndexedSource(source.id(), SoundAssetIndex.read(source), null);
        }
        catch (IOException | RuntimeException exception)
        {
            return new IndexedSource(source.id(), null, exception.toString());
        }
    }

    /** The enabled packs of a module that ship sounds of their own share the module's priority entry. */
    private static List<Source> packSources(String moduleId, PackagedContentLoader.RegisteredModule module, Path archive)
    {
        List<Source> sources = new ArrayList<>();
        for (PackagedContentProvider provider : module.providers())
        {
            if (provider.hasLocalAssets())
                sources.add(new Source(moduleId + "/" + provider.getPackId(), module.contentRoot().resolve(provider.getPackId()), archive, provider.getArchiveLocalAssetsRoot()));
        }
        return sources;
    }

    /** Places each module's pack sources right after the module's shared assets, which therefore win. */
    static List<Source> withPackSources(List<Source> ordered, Map<String, List<Source>> packSources)
    {
        List<Source> sources = new ArrayList<>();
        for (Source source : ordered)
        {
            sources.add(source);
            sources.addAll(packSources.getOrDefault(source.id(), List.of()));
        }
        return List.copyOf(sources);
    }

    static String standaloneId(IContentProvider provider)
    {
        String name = provider.getPath().getFileName().toString();
        return "pack:" + (provider.isArchive() ? FilenameUtils.getBaseName(name) : name).toLowerCase(Locale.ROOT);
    }

    static List<Source> orderedSources(Map<String, Source> discovered, List<String> configured)
    {
        Map<String, Source> remaining = new LinkedHashMap<>(discovered);
        List<Source> sources = new ArrayList<>();
        for (String id : configured)
        {
            Source source = remaining.remove(id);
            if (source != null)
                sources.add(source);
        }
        sources.addAll(remaining.values());
        return List.copyOf(sources);
    }

    public static RepositorySource repositorySource()
    {
        return acceptor ->
        {
            State current = state.get();
            if (current == null)
                return;
            acceptor.accept(createPack(current.sources(), current.plan(), current.json()));
        };
    }

    static Pack createPack(List<Source> sources, SoundPriorityPlan plan, byte[] json)
    {
        Component title = Component.literal("Flan sound priority");
        PackLocationInfo location = new PackLocationInfo(PACK_ID, title, PackSource.BUILT_IN, Optional.empty());
        Pack.ResourcesSupplier resources = new Pack.ResourcesSupplier()
        {
            @Override
            public PackResources openPrimary(PackLocationInfo info)
            {
                return new SoundPriorityPackResources(info, sources, SelectableSoundPacks.selected(), plan, json);
            }

            @Override
            public PackResources openFull(PackLocationInfo info, Pack.Metadata metadata)
            {
                return new SoundPriorityPackResources(info, sources, SelectableSoundPacks.selected(), plan, json);
            }
        };
        Pack.Metadata metadata = new Pack.Metadata(title, PackCompatibility.COMPATIBLE, FeatureFlagSet.of(), List.of(), false);
        return new Pack(location, resources, metadata, new PackSelectionConfig(true, Pack.Position.TOP, true));
    }
}
