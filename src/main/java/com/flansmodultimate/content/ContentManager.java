package com.flansmodultimate.content;

import com.flansmodultimate.FlansMod;
import com.flansmodultimate.common.block.BlockFactory;
import com.flansmodultimate.common.driveables.weapons.ModelMuzzleMeasurement;
import com.flansmodultimate.common.guns.parts.WeaponPreset;
import com.flansmodultimate.common.item.ItemFactory;
import com.flansmodultimate.common.item.ReplacedArmorItem;
import com.flansmodultimate.common.item.ReplacedGunItem;
import com.flansmodultimate.common.paintjob.Paintjob;
import com.flansmodultimate.common.sync.ContentFingerprint;
import com.flansmodultimate.common.types.*;
import com.flansmodultimate.config.CategoryManager;
import com.flansmodultimate.config.ContentLoadingConfig;
import com.flansmodultimate.platform.PlatformEnvironment;
import com.flansmodultimate.platform.PlatformLoadingProgress;
import com.flansmodultimate.platform.PlatformPaths;
import com.flansmodultimate.util.*;
import lombok.*;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.*;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManager;

import java.io.IOException;
import java.lang.reflect.Constructor;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.function.Consumer;
import java.util.function.Function;

import static com.flansmodultimate.content.ContentPackPaths.*;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public class ContentManager
{
    @Getter
    private static Path flanFolder;
    private static final Path defaultFlanPath = PlatformPaths.gameDir().resolve(ContentLoadingConfig.getContentPacksRelativePath());
    private static final Path fallbackFlanPath = PlatformPaths.gameDir().resolve("Flan");

    private static final LegacyTextureAliases legacyTextures = new LegacyTextureAliases();

    public static Map<IContentProvider, Map<String, DynamicReference>> getArmorTextureReferences()
    {
        return legacyTextures.getArmorTextureReferences();
    }

    public static Map<IContentProvider, Map<String, DynamicReference>> getGuiTextureReferences()
    {
        return legacyTextures.getGuiTextureReferences();
    }

    public static Map<IContentProvider, Map<String, DynamicReference>> getSkinsTextureReferences()
    {
        return legacyTextures.getSkinsTextureReferences();
    }

    private static ContentPackAssets.TextureReferences textureReferences(IContentProvider provider)
    {
        return new ContentPackAssets.TextureReferences(getArmorTextureReferences().get(provider), getGuiTextureReferences().get(provider), getSkinsTextureReferences().get(provider));
    }

    // Mappings which allow to use aliases for duplicate short names and texture names (also contain unmodified references)
    // The idea behind dynamic references is to allow references to shortnames and textures to change
    // even after configs are registered (as long as item classes have not been instantiated yet)
    @Getter
    private static final Map<IContentProvider, Map<String, DynamicReference>> shortnameReferences = new HashMap<>();

    private static final List<IContentProvider> contentPacks = new ArrayList<>();
    private static final Map<IContentProvider, ArrayList<InfoType>> configs = new HashMap<>();
    /**
     * For read-only packs, the item ID each item's built model is named after, mapped to the ID it was
     * registered under where the two differ: a category's canonical ID, or an alias for an ID already taken.
     */
    private static final Map<IContentProvider, Map<String, String>> renamedBuiltItems = new HashMap<>();
    private static final Map<IContentProvider, String> generationInputs = new HashMap<>();
    /** Digest of each pack's full definitions, category stats included, for caches of measured values. */
    private static final Map<IContentProvider, String> definitionInputs = new HashMap<>();
    private static Set<Path> excludedFlanArchives = Set.of();

    // Keep track of registered items and loaded textures
    /** &lt; shortname, config file string representation &gt; */
    private static final Map<String, String> registeredItems = new HashMap<>();
    /** Per pack, the item IDs of definitions merged into others, with what stands for them now. */
    private static final Map<IContentProvider, Map<String, PaintedType>> replacedItems = new HashMap<>();
    private static final ConcurrentMap<EnumType, Constructor<? extends InfoType>> typeConstructors = new ConcurrentHashMap<>();
    private static final Map<ResourceLocation, Set<TextureOrigin>> modelTextureOrigins = new HashMap<>();
    private static final Object JAVA_MODEL_COMPILE_LOCK = new Object();
    private static final Object FULL_REPACK_LOCK = new Object();

    private record PackProcessing(IContentProvider provider, ContentProcessingCache cache, boolean assets, boolean data, boolean unpackArchive, String reasons)
    {
        boolean reprocessing()
        {
            return unpackArchive || assets || data;
        }
    }

    private record GeneratedOutputs(boolean assetsComplete, boolean dataComplete)
    {
    }

    private record ProcessingResult(PackProcessing processing, boolean archiveExtracted, boolean assetsComplete, boolean dataComplete, boolean repackSucceeded)
    {}

    private record TextureOrigin(String contentPackName, String typeFolderName, String fileName)
    {
        @Override
        @NotNull
        public String toString()
        {
            return typeFolderName + "/" + fileName + " [" + contentPackName + "]";
        }
    }
    private record MissingModelTexture(ResourceLocation textureId, TextureOrigin origin)
    {}

    /** Reconciles misplaced standalone content archives and packaged-content mod JARs. */
    public static void reconcileContentPackLocations()
    {
        loadFlanFolder();
        if (flanFolder == null)
            return;

        Path gameDir = PlatformPaths.gameDir().toAbsolutePath().normalize();
        Path normalizedFlanFolder = flanFolder.toAbsolutePath().normalize();
        FileUtils.runWithFileLock(ModCachePaths.contentStartupLock(gameDir), "Flan cache migration", () -> ModCachePaths.migrate(gameDir));
        boolean isGameDirectory = normalizedFlanFolder.equals(gameDir);
        try
        {
            isGameDirectory = isGameDirectory || Files.isSameFile(normalizedFlanFolder, gameDir);
        }
        catch (IOException ignored)
        {
            // Ignored
        }
        if (isGameDirectory)
        {
            FlansLog.log.warn("Content pack relocation is disabled because the configured flan folder is the game directory: '{}'.", gameDir);
            return;
        }

        ContentPackRelocator.RelocationResult result = ContentPackRelocator.reconcile(PlatformPaths.modsDir(), normalizedFlanFolder,
            ModCachePaths.packsManager(gameDir).resolve(ContentPackRelocator.CACHE_FILE_NAME));
        excludedFlanArchives = result.excludedFromContentLoading();
        result.warnings().forEach(FlansLog.log::warn);
        if (result.movedContentPacks() > 0)
            FlansLog.log.info("Moved {} misplaced standalone Flan content pack(s) from mods to '{}'.", result.movedContentPacks(), normalizedFlanFolder);
        if (result.restartRequired())
            FlansLog.log.warn("Moved {} Flan pack mod bundle(s) to '{}'. Restart the game to activate them.", result.movedBundles(), PlatformPaths.modsDir().toAbsolutePath());
        FlansLog.log.debug("Verified Flan archive locations in {} ms; inspected {} new or changed archive(s).", result.elapsedMillis(), result.inspectedArchives());
    }

    public static void findContentInFlanFolder()
    {
        loadFlanFolder();
        if (flanFolder == null)
            return;

        try
        {
            contentPacks.addAll(loadFoldersAndJarZipFiles(flanFolder).entrySet().stream().sorted(Map.Entry.comparingByKey()).map(entry -> new ContentPack(entry.getKey(), entry.getValue())).toList());
        }
        catch (IOException e)
        {
            FlansLog.log.error("Failed to load content packs from flan folder.", e);
        }
    }

    /**
     * Adds immutable packaged providers ahead of user folder packs. First registration keeps the
     * original item/texture name, so this ordering makes later user conflicts receive aliases.
     */
    public static void addPackagedContentPacks(List<? extends IContentProvider> providers)
    {
        for (IContentProvider provider : providers)
        {
            if (!provider.isPreprocessed())
                throw new IllegalArgumentException("Packaged provider must be preprocessed: " + provider);
            if (!contentPacks.contains(provider))
                contentPacks.add(provider);
        }
    }

    /** Packaged providers first, then the user folder packs in alphabetical order. */
    public static List<IContentProvider> getContentPacks()
    {
        return Collections.unmodifiableList(contentPacks);
    }

    public static void readContentPacks()
    {
        if (flanFolder == null)
            return;

        Path gameDir = flanFolder.getParent();
        if (gameDir == null)
        {
            FlansLog.log.error("Cannot load content packs because flan folder '{}' has no parent directory.", flanFolder);
            return;
        }

        FileUtils.runWithFileLock(ModCachePaths.contentStartupLock(PlatformPaths.gameDir()), "Flan content startup", ContentManager::readContentPacksLocked);
    }

    public static Path resolveFlanFolderPath()
    {
        if (!Files.exists(defaultFlanPath) && Files.exists(fallbackFlanPath))
            return fallbackFlanPath;

        return defaultFlanPath;
    }

    private static void readContentPacksLocked()
    {
        long loadStart = System.nanoTime();
        Path tempRoot = flanFolder.getParent().resolve(".flansmod-temp");
        FileUtils.cleanupFlanTempOnStartup(tempRoot);
        ContentFileCache.configure(ModCachePaths.contentPacks(PlatformPaths.gameDir()), ContentLoadingConfig.isForceRegenContentPacksAssetsAndIds());
        PartType.clearDefaultEngines();
        ContentFileCache.beginRun();
        // A client's first resource discovery reuses the snapshots, then releases them.
        boolean keepSnapshots = false;

        try (ContentLoadingWorkers workers = ContentLoadingWorkers.create(ContentLoadingConfig.getContentLoadingThreads()))
        {
            // The first definitions are read while the texture names are reserved.
            ContentPackReader reader = new ContentPackReader(contentPacks, workers);
            reader.start();
            if (PlatformEnvironment.isClient())
                legacyTextures.prepare(contentPacks, workers);

            List<PackProcessing> pendingProcessing = new ArrayList<>();
            try (PlatformLoadingProgress.Bar bar = PlatformLoadingProgress.bar("Flan's Mod: content packs", contentPacks.size()))
            {
                for (IContentProvider provider : contentPacks)
                {
                    bar.label("Loading " + provider.getName());
                    PackProcessing processing = loadContentPack(provider, reader, bar, workers);
                    if (processing != null)
                        pendingProcessing.add(processing);
                    bar.increment();
                }
            }
            int reprocessed = pendingProcessing.size();
            reprocessContentPacks(pendingProcessing, workers);

            long postLoadStart = System.nanoTime();
            PlatformLoadingProgress.message("Flan's Mod: measuring sound lengths");
            applyMeasuredSoundLengths(workers);
            PlatformLoadingProgress.message("Flan's Mod: resolving content references");
            resolveDeferredContentReferences();
            Team.resolveClassContributions();
            PlatformLoadingProgress.message("Flan's Mod: measuring muzzle points");
            applyMeasuredMuzzles(workers);
            long end = System.nanoTime();

            int types = configs.values().stream().mapToInt(List::size).sum();
            PlatformLoadingProgress
                .message(String.format(Locale.ROOT, "Flan's Mod: %d pack(s), %d reprocessed, %d types in %.1f s", contentPacks.size(), reprocessed, types, (end - loadStart) / 1_000_000_000.0));

            if (FlansLog.log.isInfoEnabled())
            {
                FlansLog.log.info("Loaded {} content pack(s) in {} ms using {} thread(s) (packs: {} ms, sounds, references and muzzles: {} ms).", contentPacks.size(),
                    formatMilliseconds(end - loadStart), workers.threads(), formatMilliseconds(postLoadStart - loadStart), formatMilliseconds(end - postLoadStart));
            }
            keepSnapshots = PlatformEnvironment.isClient();
        }
        finally
        {
            ContentFileCache.endRun(keepSnapshots);
        }

        ContentFileCache.pruneIfDue();
        FileUtils.deleteDirectoryIfEmpty(tempRoot);
    }

    /** Registers the pack's types and returns the regeneration it still needs, if any. */
    @Nullable
    private static PackProcessing loadContentPack(IContentProvider provider, ContentPackReader reader, PlatformLoadingProgress.Bar bar, ContentLoadingWorkers workers)
    {
        long startTime = System.currentTimeMillis();

        configs.putIfAbsent(provider, new ArrayList<>());

        shortnameReferences.putIfAbsent(provider, new HashMap<>());
        legacyTextures.initialize(provider);

        if (!provider.isArchive())
            compileJavaModelsIfNeeded(provider, bar::label);

        boolean preprocessed = provider.isPreprocessed();
        boolean preLoadAssets = false;
        boolean preLoadData = false;
        boolean unpackArchive = false;
        ContentProcessingCache processingCache = null;
        boolean idAliasNeedsUpdate = false;
        long postTypeStart;
        long textureIndexNanos = 0L;
        long idAliasNanos = 0L;
        long assetCheckNanos = 0L;
        long dataCheckNanos = 0L;
        long unpackCheckNanos = 0L;

        try (FileUtils.ArchiveFileSystemCache ignored = FileUtils.cacheArchiveFileSystems())
        {
            loadTypes(provider, reader);
            postTypeStart = System.nanoTime();

            if (PlatformEnvironment.isClient() && provider.shouldIndexAssetsForConflicts())
            {
                long phaseStart = System.nanoTime();
                legacyTextures.findDuplicates(provider);
                textureIndexNanos = System.nanoTime() - phaseStart;
            }

            if (!preprocessed)
            {
                processingCache = new ContentProcessingCache(provider, generationInputs.get(provider));
                long phaseStart = System.nanoTime();
                idAliasNeedsUpdate = AliasFileManager.shouldUpdateAliasMappingFile(ID_ALIAS_FILE, provider, DynamicReference.getAliasMapping(shortnameReferences.get(provider)));
                idAliasNanos = System.nanoTime() - phaseStart;

                phaseStart = System.nanoTime();
                preLoadAssets = PlatformEnvironment.isClient() && (ContentLoadingConfig.isForceRegenContentPacksAssetsAndIds() || idAliasNeedsUpdate || !processingCache.assetsCurrent()
                    || ContentPackAssets.aliasesChanged(provider, textureReferences(provider)));
                assetCheckNanos = System.nanoTime() - phaseStart;

                phaseStart = System.nanoTime();
                preLoadData = ContentLoadingConfig.isForceRegenContentPacksAssetsAndIds() || idAliasNeedsUpdate || !processingCache.dataCurrent();
                dataCheckNanos = System.nanoTime() - phaseStart;

                phaseStart = System.nanoTime();
                unpackArchive = shouldUnpackArchive(provider, preLoadAssets, preLoadData, idAliasNeedsUpdate);
                unpackCheckNanos = System.nanoTime() - phaseStart;
            }
        }

        long postTypeNanos = System.nanoTime() - postTypeStart;
        long archiveCloseNanos = postTypeNanos - textureIndexNanos - idAliasNanos - assetCheckNanos - dataCheckNanos - unpackCheckNanos;

        if (FlansLog.log.isDebugEnabled())
        {
            FlansLog.log.debug("{}: Post-type checks completed in {} ms (textures: {} ms, id aliases: {} ms, assets: {} ms, data: {} ms, unpack: {} ms, archive close: {} ms)", provider.getName(),
                formatMilliseconds(postTypeNanos), formatMilliseconds(textureIndexNanos), formatMilliseconds(idAliasNanos), formatMilliseconds(assetCheckNanos), formatMilliseconds(dataCheckNanos),
                formatMilliseconds(unpackCheckNanos), formatMilliseconds(Math.max(0L, archiveCloseNanos)));
        }

        if (preprocessed)
        {
            long endTime = System.currentTimeMillis();
            FlansLog.log.info("Loaded preprocessed content pack {} in {} ms.", provider.getName(), endTime - startTime);
            return null;
        }

        boolean reprocessing = unpackArchive || preLoadAssets || preLoadData;
        String reasons = reprocessing ? reprocessingReasons(processingCache, idAliasNeedsUpdate, preLoadAssets) : "";
        PackProcessing processing = new PackProcessing(provider, processingCache, preLoadAssets, preLoadData, unpackArchive, reasons);

        if (!reprocessing)
        {
            finishProcessing(runProcessing(processing, workers, ignored -> {}));
            FlansLog.log.info("Loaded content pack {} in {} ms.", provider.getName(), System.currentTimeMillis() - startTime);
            return null;
        }

        if (unpackArchive)
        {
            FlansLog.log.info("Reprocessing {}...", provider.getName());
            FlansLog.log.info("{}: Reprocessing reasons: {}", provider.getName(), reasons);
        }
        FlansLog.log.info("Loaded content pack {} in {} ms; reprocessing follows once every pack is registered.", provider.getName(), System.currentTimeMillis() - startTime);
        return processing;
    }

    /**
     * Regenerates the packs that need it, now that every type is registered. Nothing registers while
     * this runs, so jobs only read the shared type and alias tables and write to their own pack.
     */
    private static void reprocessContentPacks(List<PackProcessing> packs, ContentLoadingWorkers workers)
    {
        if (packs.isEmpty())
            return;

        int concurrency = ContentPackJobs.concurrency(workers.threads());
        boolean sequential = concurrency <= 1 || packs.size() < 2;
        try (PlatformLoadingProgress.Bar bar = PlatformLoadingProgress.bar("Flan's Mod: reprocessing content packs", packs.size()))
        {
            if (!sequential)
                bar.label(String.format(Locale.ROOT, "Reprocessing %d packs, up to %d at a time", packs.size(), concurrency));

            // The loading screen belongs to this thread: only a job running on it may report its stage.
            Function<PackProcessing, ProcessingResult> job = sequential ? processing ->
            {
                bar.label("Reprocessing " + processing.provider().getName());
                // The bar label has little room after a long archive name; the message line spans the window.
                PlatformLoadingProgress.message("Reprocessing: " + processing.reasons());
                return runProcessing(processing, workers, bar::label);
            } : processing -> runProcessing(processing, workers, ignored -> {});

            // Cache files and texture indexes are written here, in pack order, after the jobs have ended.
            ContentPackJobs.runAll(packs, job, concurrency, finished -> bar.increment()).forEach(ContentManager::finishProcessing);
        }
    }

    private static ProcessingResult runProcessing(PackProcessing processing, ContentLoadingWorkers workers, Consumer<String> status)
    {
        IContentProvider provider = processing.provider();
        boolean preLoadAssets = processing.assets();
        boolean preLoadData = processing.data();
        boolean archiveExtracted = false;
        boolean assetsComplete = false;
        boolean dataComplete = false;
        long start = System.nanoTime();

        IncrementalContentArchive incrementalArchive = null;
        if (processing.unpackArchive())
        {
            FileUtils.prepareFreshExtractionDir(provider.getExtractedPath());
            incrementalArchive = IncrementalContentArchive.open(provider.getPath());
            archiveExtracted = incrementalArchive != null
                ? incrementalArchive.extract(provider.getExtractedPath(), ContentPackAssets.generationInputs(preLoadAssets, preLoadData, preLoadData && !PlatformEnvironment.isClient()), workers)
                : FileUtils.extractArchive(provider.getPath(), provider.getExtractedPath());
        }
        long extracted = System.nanoTime();

        if (archiveExtracted || !provider.isArchive())
        {
            GeneratedOutputs outputs = generateOutputs(processing, archiveExtracted, workers, status);
            assetsComplete = outputs.assetsComplete();
            dataComplete = outputs.dataComplete();
        }
        long generated = System.nanoTime();

        boolean repackSucceeded = !archiveExtracted || repackArchive(provider, incrementalArchive, workers);

        if (processing.reprocessing() && FlansLog.log.isDebugEnabled())
        {
            FlansLog.log.debug("{}: Reprocessed in {} ms (extract: {} ms, generate: {} ms, repack: {} ms)", provider.getName(), formatMilliseconds(System.nanoTime() - start),
                formatMilliseconds(extracted - start), formatMilliseconds(generated - extracted), formatMilliseconds(System.nanoTime() - generated));
        }
        return new ProcessingResult(processing, archiveExtracted, assetsComplete, dataComplete, repackSucceeded);
    }

    private static GeneratedOutputs generateOutputs(PackProcessing processing, boolean archiveExtracted, ContentLoadingWorkers workers, Consumer<String> status)
    {
        IContentProvider provider = processing.provider();
        boolean preLoadAssets = processing.assets();
        boolean preLoadData = processing.data();

        if (archiveExtracted)
        {
            synchronized (JAVA_MODEL_COMPILE_LOCK)
            {
                compileJavaModelsIfNeeded(provider, status);
            }
        }

        ContentPackAssets.createMcMeta(provider);

        if (preLoadData)
            ContentPackAssets.createRecipeJsonFiles(provider, listItems(provider));

        if (preLoadAssets)
            ContentPackAssets.generate(provider, configs.get(provider), listItems(provider), listBlocks(provider), textureReferences(provider), workers);
        else if (preLoadData && !PlatformEnvironment.isClient())
            ContentPackSounds.generate(provider);

        boolean assetsComplete = preLoadAssets && ContentPackAssets.outputsPresent(provider, listItems(provider), listBlocks(provider), textureReferences(provider));
        boolean dataComplete = preLoadData && ContentPackAssets.dataOutputsPresent(provider, listItems(provider));

        AliasFileManager.writeToAliasMappingFile(ID_ALIAS_FILE, provider, DynamicReference.getAliasMapping(shortnameReferences.get(provider)));
        return new GeneratedOutputs(assetsComplete, dataComplete);
    }

    private static void finishProcessing(ProcessingResult result)
    {
        PackProcessing processing = result.processing();
        IContentProvider provider = processing.provider();

        // Generation wrote to the folder: snapshots taken before it no longer describe the pack.
        if ((processing.assets() || processing.data()) && !provider.isArchive())
            ContentFileCache.forget(provider.getPath());

        if (result.repackSucceeded() && (!provider.isArchive() || !processing.unpackArchive() || result.archiveExtracted()))
        {
            processing.cache().remember(result.assetsComplete(), result.dataComplete(), processing.assets(), processing.data());
            if (PlatformEnvironment.isClient() && (processing.assets() || processing.data()))
                legacyTextures.rememberAfterProcessing(provider);
        }
    }

    private static boolean repackArchive(IContentProvider provider, @Nullable IncrementalContentArchive incrementalArchive, ContentLoadingWorkers workers)
    {
        if (incrementalArchive == null)
        {
            // This route holds the whole compressed archive in memory until it is written.
            synchronized (FULL_REPACK_LOCK)
            {
                return FileUtils.repackArchive(provider);
            }
        }
        return FileUtils.repackArchive(provider, target -> incrementalArchive.write(target, provider.getExtractedPath(), workers));
    }

    private static void loadTypes(IContentProvider provider, ContentPackReader reader)
    {
        long readStart = System.nanoTime();
        long readEnd;
        long registerEnd;
        int typeFiles;
        try (FileUtils.ArchiveFileSystemCache ignored = FileUtils.cacheArchiveFileSystems())
        {
            ContentPackReader.Result read = reader.take(provider);
            readAliasMappingFiles(provider, read.aliasFiles());
            readEnd = System.nanoTime();
            typeFiles = read.typeFiles().size();
            registerConfigs(provider, read.typeFiles());
            registerEnd = System.nanoTime();
        }

        if (FlansLog.log.isDebugEnabled())
        {
            // Read time is the wait for files the workers may already have read ahead.
            FlansLog.log.debug("{}: {} types loaded in {} ms (read: {} ms, register: {} ms)", provider.getName(), typeFiles, formatMilliseconds(registerEnd - readStart),
                formatMilliseconds(readEnd - readStart), formatMilliseconds(registerEnd - readEnd));
        }
    }

    private static String formatMilliseconds(long nanoseconds)
    {
        return String.format(Locale.ROOT, "%.3f", nanoseconds / 1_000_000.0);
    }

    /**
     * Replaces the sound timers configured in the content packs with the real length of the sound
     * files they play. This runs once every pack has been read, because a type may well play a sound
     * that another pack provides.
     */
    private static void applyMeasuredSoundLengths(ContentLoadingWorkers workers)
    {
        long startTime = System.currentTimeMillis();
        boolean overrideConfiguredLengths = ContentLoadingConfig.isOverrideConfiguredSoundLengths();

        // Priority resolves event aliases against the actual selected .ogg, on servers and clients alike.
        SoundLengthIndex.clear();
        SoundPriority.initialize(contentPacks, workers);
        if (!overrideConfiguredLengths)
            SoundLengthIndex.clear();

        int resolved = 0;
        for (ArrayList<InfoType> providerConfigs : configs.values())
        {
            for (InfoType config : providerConfigs)
                resolved += config.resolveSoundLengths();
        }

        if (!overrideConfiguredLengths)
        {
            FlansLog.log.info("Keeping the sound lengths configured in the content packs because overrideConfiguredSoundLengths is disabled.");
            return;
        }

        FlansLog.log.info("Replaced {} configured sound length(s) with the measured length of the sound file in {} ms. "
            + "Enable debug logging to see them, or set overrideConfiguredSoundLengths to false to keep the configured values.", resolved, System.currentTimeMillis() - startTime);
    }

    /**
     * Measures the muzzles of deployable-gun, driveable and AA-gun models, on a dedicated server as on a client.
     * This runs once every pack has been read, because a model may come from another pack and a seat gun from yet another.
     */
    private static void applyMeasuredMuzzles(ContentLoadingWorkers workers)
    {
        List<InfoType> types = new ArrayList<>();
        for (IContentProvider provider : contentPacks)
            types.addAll(configs.getOrDefault(provider, new ArrayList<>()));

        boolean overrideConfiguredShootPoints = ContentLoadingConfig.isOverrideConfiguredShootPoints();
        ModelMuzzleMeasurement.measure(types, contentPacks, Collections.unmodifiableMap(definitionInputs), overrideConfiguredShootPoints, workers::map);
        if (!overrideConfiguredShootPoints)
            FlansLog.log.info("Keeping the shoot points and AA gun barrels configured in the flan folder packs because overrideConfiguredShootPoints is disabled.");
    }

    private static void resolveDeferredContentReferences()
    {
        for (ArrayList<InfoType> providerConfigs : configs.values())
        {
            for (InfoType config : providerConfigs)
            {
                if (config instanceof GunBoxType gunBoxType)
                    gunBoxType.resolveDeferredReferences();
                else if (config instanceof ArmorBoxType armorBoxType)
                    armorBoxType.resolveDeferredReferences();
            }
        }
    }

    public static void validateContentReferences()
    {
        int gunBoxes = 0;
        int armorBoxes = 0;
        int driveables = 0;
        int parts = 0;
        int tools = 0;

        FlansLog.log.info("Validating content references...");
        PlatformLoadingProgress.message("Flan's Mod: validating content references");
        for (ArrayList<InfoType> providerConfigs : configs.values())
        {
            for (InfoType config : providerConfigs)
            {
                if (config instanceof IAmmoGroupUser ammoGroupUser)
                    ShootableType.validateAmmoGroups(config, ammoGroupUser.getAmmoGroups());

                if (config instanceof GunBoxType gunBoxType)
                {
                    gunBoxType.validateRecipeIngredients();
                    gunBoxes++;
                }
                else if (config instanceof ArmorBoxType armorBoxType)
                {
                    armorBoxType.validateRecipeIngredients();
                    armorBoxes++;
                }
                else if (config instanceof PartType partType)
                {
                    partType.validateRecipeIngredients();
                    parts++;
                }
                else if (config instanceof DriveableType driveableType)
                {
                    driveableType.validateRecipeIngredients();
                    driveables++;
                }
                else if (config instanceof ToolType toolType)
                {
                    toolType.validateRecipeIngredients();
                    tools++;
                }
            }
        }
        FlansLog.log.info("Validated content references for {} GunBoxes, {} ArmorBoxes, {} driveables, {} parts, and {} tools.", gunBoxes, armorBoxes, driveables, parts, tools);
    }

    private static void loadFlanFolder()
    {
        Path resolvedFlanPath = resolveFlanFolderPath();
        if (!FileUtils.tryCreateDirectories(resolvedFlanPath))
            return;

        flanFolder = resolvedFlanPath;
    }

    private static Map<String, Path> loadFoldersAndJarZipFiles(Path rootPath) throws IOException
    {
        return ContentPackDiscovery.select(rootPath, excludedFlanArchives);
    }

    /** Alias files found at the root of the pack while its definitions were read. */
    private static void readAliasMappingFiles(IContentProvider provider, Set<String> aliasFiles)
    {
        if (aliasFiles.contains(ID_ALIAS_FILE))
            readAliasMappingFile(ID_ALIAS_FILE, provider, shortnameReferences);
        if (PlatformEnvironment.isClient())
        {
            if (aliasFiles.contains(ARMOR_TEXTURES_ALIAS_FILE))
                readAliasMappingFile(ARMOR_TEXTURES_ALIAS_FILE, provider, legacyTextures.getArmorTextureReferences());
            if (aliasFiles.contains(GUI_TEXTURES_ALIAS_FILE))
                readAliasMappingFile(GUI_TEXTURES_ALIAS_FILE, provider, legacyTextures.getGuiTextureReferences());
            if (aliasFiles.contains(SKINS_TEXTURES_ALIAS_FILE))
                readAliasMappingFile(SKINS_TEXTURES_ALIAS_FILE, provider, legacyTextures.getSkinsTextureReferences());
        }
    }

    private static void readAliasMappingFile(String fileName, IContentProvider provider, Map<IContentProvider, Map<String, DynamicReference>> references)
    {
        try (AliasFileManager fileManager = new AliasFileManager(fileName, provider))
        {
            fileManager.readFile().ifPresent(map -> map.forEach((originalShortname, aliasShortname) -> DynamicReference.storeOrUpdate(originalShortname, aliasShortname, references.get(provider))));
        }
    }

    private static void registerConfigs(IContentProvider contentPack, List<TypeFile> readTypeFiles)
    {
        List<TypeFile> typeFiles = readTypeFiles.stream().sorted(Comparator.comparingInt((TypeFile typeFile) -> typeFile.getType().getLoadOrder()).thenComparing(TypeFile::getName)).toList();
        // Fed file by file rather than concatenated first: the hash is the same, without holding
        // a copy of the whole pack's text.
        MessageDigest generationInput = ContentFileCache.newDigest();
        MessageDigest definitionInput = ContentFileCache.newDigest();
        Map<PaintableType, TypeFile> typesWithReplacements = new LinkedHashMap<>();

        for (TypeFile typeFile : typeFiles)
        {
            try
            {
                // Before the categories are applied: what is fingerprinted is the pack's own text,
                // and the categories are the mod's, identical on both sides.
                ContentFingerprint.record(typeFile);
                CategoryManager.applyCategoriesToFile(typeFile);
                generationInput.update((typeFile.getGenerationInput() + '\n').getBytes(StandardCharsets.UTF_8));
                definitionInput.update((typeFile.getDefinitionInput() + '\n').getBytes(StandardCharsets.UTF_8));
                EnumType type = typeFile.getType();
                Constructor<? extends InfoType> constructor = typeConstructors.get(type);
                if (constructor == null)
                {
                    Constructor<? extends InfoType> discovered = type.getTypeClass().getConstructor();
                    Constructor<? extends InfoType> previous = typeConstructors.putIfAbsent(type, discovered);
                    constructor = previous != null ? previous : discovered;
                }
                InfoType config = constructor.newInstance();
                config.load(typeFile);
                String originalId = config.getOriginalShortName();

                if (!originalId.isBlank())
                {
                    if (type.isHasItem())
                    {
                        String shortName = findNewValidShortName(config, contentPack, typeFile);
                        if (!shortName.isBlank())
                        {
                            registerItem(shortName, config, typeFile);
                            // The build named a read-only pack's models after the ShortName the pack wrote.
                            if (contentPack.isPreprocessed() && !originalId.equals(shortName))
                                renamedBuiltItems.computeIfAbsent(contentPack, ignored -> new LinkedHashMap<>()).put(originalId, shortName);
                            if (type.isHasBlock())
                                registerBlock(shortName, config);
                            config.onItemRegistration(shortName);
                            addConfig(contentPack, config);
                            if (config instanceof PaintableType paintable && !getReplacedNames(paintable).isEmpty())
                                typesWithReplacements.put(paintable, typeFile);
                        }
                    }
                    else
                    {
                        addConfig(contentPack, config);
                    }
                }
                else
                {
                    FlansLog.log.error("ShortName not set: {}", typeFile);
                }
            }
            catch (Exception e)
            {
                FlansLog.log.error("Failed to add {}", typeFile);
                LogUtils.logErrorWithoutStacktrace(e);
            }
        }
        typesWithReplacements.forEach((type, typeFile) -> registerReplacedItems(contentPack, type, typeFile));
        byte[] aliasMapping = new java.util.TreeMap<>(DynamicReference.getAliasMapping(shortnameReferences.get(contentPack))).toString().getBytes(StandardCharsets.UTF_8);
        generationInput.update(aliasMapping);
        definitionInput.update(aliasMapping);
        generationInputs.put(contentPack, HexFormat.of().formatHex(generationInput.digest()));
        definitionInputs.put(contentPack, HexFormat.of().formatHex(definitionInput.digest()));
    }

    private static void addConfig(IContentProvider contentPack, InfoType config)
    {
        configs.get(contentPack).add(config);
        if (PlatformEnvironment.isClient())
            registerModelTextureOrigins(config);
    }

    private static void registerModelTextureOrigins(InfoType config)
    {
        TextureOrigin origin = new TextureOrigin(config.getContentPack().getName(), config.getType().getConfigFolderName(), config.getFileName());

        if (config instanceof BlockType blockConfig)
        {
            registerModelTextureOrigin(FOLDER_TEXTURES_BLOCK, blockConfig.getTopTextureName(), origin);
            registerModelTextureOrigin(FOLDER_TEXTURES_BLOCK, blockConfig.getBottomTextureName(), origin);
            registerModelTextureOrigin(FOLDER_TEXTURES_BLOCK, blockConfig.getSideTextureName(), origin);
            if (config instanceof PackBlockType packBlock)
            {
                for (String texture : Arrays.asList(packBlock.getFrontTextureName(), packBlock.getConnectedTextureName(), packBlock.getTopGlowTextureName(), packBlock.getBottomGlowTextureName(),
                    packBlock.getSideGlowTextureName(), packBlock.getFrontGlowTextureName()))
                    registerModelTextureOrigin(FOLDER_TEXTURES_BLOCK, texture, origin);
            }
        }

        if (config.getType().isHasItem() && (!(config instanceof BlockType) || config instanceof PackBlockType packBlock && packBlock.isIconShown()))
            registerModelTextureOrigin(FOLDER_TEXTURES_ITEM, config.getIcon(), origin);

        // Optional paintjob icons may legitimately be absent in legacy packs;
        // their generated item models fall back to the base item icon.
    }

    private static void registerModelTextureOrigin(String textureFolder, @Nullable String textureName, TextureOrigin origin)
    {
        String sanitized = ResourceUtils.sanitize(textureName);
        if (StringUtils.isBlank(sanitized))
            return;

        String texturePath = String.format("%s/%s", textureFolder, sanitized);
        try
        {
            ResourceLocation textureId = ResourceLocation.fromNamespaceAndPath(FlansMod.FLANSMOD_ID, texturePath);
            modelTextureOrigins.computeIfAbsent(textureId, key -> new HashSet<>()).add(origin);
        }
        catch (Exception e)
        {
            FlansLog.log.warn("Could not register expected model texture '{}': {}", texturePath, origin);
        }
    }

    /**
     * The model textures the types expect but no resource pack provides, as log lines in a stable order.
     * Reads nothing the render thread owns, so a reload can run it on a worker.
     */
    public static List<String> findMissingModelTextures(ResourceManager resourceManager)
    {
        // One listing per pack and folder: asking for each texture by itself makes every pack look for every texture.
        Set<ResourceLocation> present = new HashSet<>();
        List<PackResources> packs = resourceManager.listPacks().toList();
        for (String folder : List.of(FOLDER_TEXTURES + "/" + FOLDER_TEXTURES_ITEM, FOLDER_TEXTURES + "/" + FOLDER_TEXTURES_BLOCK))
        {
            for (PackResources pack : packs)
                pack.listResources(PackType.CLIENT_RESOURCES, FlansMod.FLANSMOD_ID, folder, (location, resource) -> present.add(location));
        }

        List<MissingModelTexture> missingTextures = new ArrayList<>();
        for (Map.Entry<ResourceLocation, Set<TextureOrigin>> entry : modelTextureOrigins.entrySet())
        {
            if (!present.contains(toTextureResource(entry.getKey())))
            {
                for (TextureOrigin origin : entry.getValue())
                    missingTextures.add(new MissingModelTexture(entry.getKey(), origin));
            }
        }

        return missingTextures.stream()
            .sorted(Comparator.comparing((MissingModelTexture missing) -> missing.origin().contentPackName()).thenComparing(missing -> missing.origin().typeFolderName())
                .thenComparing(missing -> missing.origin().fileName()).thenComparing(missing -> missing.textureId().toString()))
            .map(missing -> "Missing texture " + missing.textureId() + ": " + missing.origin()).toList();
    }

    private static ResourceLocation toTextureResource(ResourceLocation textureId)
    {
        return ResourceLocation.fromNamespaceAndPath(textureId.getNamespace(), FOLDER_TEXTURES + "/" + textureId.getPath() + FileUtils.PNG_EXTENSION);
    }

    private static String findNewValidShortName(InfoType config, IContentProvider provider, TypeFile file)
    {
        String originalShortname = config.getOriginalShortName();
        String shortname = originalShortname;
        // Item shortname already registered and this content pack already has an alias shortname for this item
        if (registeredItems.containsKey(originalShortname) && shortnameReferences.get(provider).containsKey(originalShortname))
        {
            shortname = shortnameReferences.get(provider).get(originalShortname).get();
        }

        String newShortname = shortname;
        for (int i = 2; registeredItems.containsKey(newShortname); i++)
            newShortname = originalShortname + "_" + i;

        if (!shortname.equals(newShortname))
        {
            // This file
            String contentPackName = provider.getName();
            String fileName = file.getName();
            // otherFileOriginal -> the file that registered the original shortname
            // otherFileAlias -> in case another file of the same pack already registered the existing alias
            String otherFileOriginal = registeredItems.get(originalShortname);
            Optional<String> otherFileAlias = Optional.ofNullable(shortnameReferences.get(provider).get(originalShortname)).map(DynamicReference::get).map(registeredItems::get);

            Optional<String> conflictingFileInSamePack = Optional.of(otherFileOriginal).filter(conflictingFile -> contentPackName.equals(TypeFile.getContentPackName(conflictingFile)))
                .or(() -> otherFileAlias.filter(conflictingFile -> contentPackName.equals(TypeFile.getContentPackName(conflictingFile))));
            if (conflictingFileInSamePack.isPresent())
            {
                FlansLog.log.warn("Detected conflict for item id '{}' in same content pack: {} and {}. Ignoring {}", originalShortname, file, conflictingFileInSamePack.get(), fileName);
                return StringUtils.EMPTY;
            }

            FlansLog.log.warn("Detected conflict for item id '{}': {} and {}. Creating id alias '{}' in [{}]", originalShortname, file, otherFileOriginal, newShortname, contentPackName);
            shortname = newShortname;
        }

        DynamicReference.storeOrUpdate(originalShortname, shortname, shortnameReferences.get(provider));
        return shortname;
    }

    private static void registerItem(String shortName, InfoType config, TypeFile typeFile)
    {
        registeredItems.put(shortName, typeFile.toString());
        FlansMod.registerItem(shortName, config.getType(), () -> ItemFactory.createItem(config));
    }

    /** The definitions an armour piece or a weapon took the place of, each with the look it has now. */
    private static Map<String, String> getReplacedNames(PaintableType type)
    {
        if (type instanceof ArmorType armor)
            return armor.getReplacedNames();
        return type instanceof GunType gun ? gun.getReplacedNames() : Map.of();
    }

    /** Keeps the IDs of the definitions merged into an armour piece or a weapon, unless another definition has them already. */
    private static void registerReplacedItems(IContentProvider provider, PaintableType type, TypeFile typeFile)
    {
        getReplacedNames(type).forEach((oldName, look) ->
        {
            if (registeredItems.containsKey(oldName))
            {
                FlansLog.log.warn("{} replaces '{}', which {} still defines. Ignoring the replacement", typeFile, oldName, registeredItems.get(oldName));
                return;
            }
            PaintedType replacement = findReplacement(type, oldName, look, typeFile);
            registeredItems.put(oldName, typeFile.toString());
            replacedItems.computeIfAbsent(provider, ignored -> new LinkedHashMap<>()).put(oldName, replacement);
            InfoType.registerReplacement(oldName, replacement);
            FlansMod.registerHiddenItem(oldName, () -> type instanceof ArmorType armor ? new ReplacedArmorItem(armor, replacement.paintjob(), oldName) : new ReplacedGunItem(replacement));
        });
    }

    /** What an old definition is now: the type with the preset or in the paintjob that its line names. */
    private static PaintedType findReplacement(PaintableType type, String oldName, String look, TypeFile typeFile)
    {
        WeaponPreset preset = type instanceof GunType gun ? gun.getWeaponParts().findPreset(look) : null;
        if (preset != null)
            return PaintedType.of((GunType) type, preset);
        Paintjob paintjob = StringUtils.isBlank(look) ? type.getDefaultPaintjob() : type.findPaintjob(look);
        if (paintjob == null)
        {
            FlansLog.log.error("{} replaces '{}' with the unknown paintjob or preset '{}'; using the default one", typeFile, oldName, look);
            paintjob = type.getDefaultPaintjob();
        }
        return new PaintedType(type, paintjob, type instanceof ArmorType armor && armor.hasReplacedAttachments(oldName) ? oldName : null);
    }

    private static void registerBlock(String shortName, InfoType config)
    {
        FlansMod.registerBlock(shortName, config.getType(), () -> BlockFactory.createBlock(config));
    }

    private static String reprocessingReasons(ContentProcessingCache cache, boolean idAliasNeedsUpdate, boolean preLoadAssets)
    {
        List<String> reasons = new ArrayList<>();
        boolean forceRegen = ContentLoadingConfig.isForceRegenContentPacksAssetsAndIds();
        if (forceRegen)
            reasons.add("forced regeneration enabled");
        if (idAliasNeedsUpdate)
            reasons.add("ID aliases changed");
        boolean assetsCurrent = cache.assetsCurrent();
        if (preLoadAssets && !forceRegen && !idAliasNeedsUpdate && assetsCurrent)
            reasons.add("texture aliases changed");
        if ((PlatformEnvironment.isClient() && !assetsCurrent) || !cache.dataCurrent())
            reasons.add(cache.regenerationReason(PlatformEnvironment.isClient()));
        return String.join("; ", reasons);
    }

    private static boolean shouldUnpackArchive(IContentProvider provider, boolean preLoadAssets, boolean preLoadData, boolean idAliasNeedsUpdate)
    {
        return provider.isArchive() && (preLoadAssets || preLoadData || idAliasNeedsUpdate);
    }

    private static void compileJavaModelsIfNeeded(IContentProvider provider, Consumer<String> status)
    {
        if (!PlatformEnvironment.isClient())
            return;

        try
        {
            boolean hasOutdatedJavaModels = JavaModelCompiler.hasOutdatedJavaModels(provider);
            if (!hasOutdatedJavaModels)
                return;

            if (!JavaModelCompiler.isCompilerAvailable())
            {
                FlansLog.log.warn("Found Java model sources in content pack '{}', but no Java compiler is available. Run Minecraft with a JDK to compile pack model sources automatically.",
                    provider.getName());
                return;
            }

            status.accept("Compiling Java models for " + provider.getName());
            JavaModelCompiler.compileJavaModels(provider);
            // Compiled classes are written into the pack.
            ContentFileCache.forget(provider.isArchive() ? provider.getExtractedPath() : provider.getPath());
        }
        catch (LinkageError e)
        {
            FlansLog.log.warn("Java model source compilation is unavailable for content pack '{}': {}", provider.getName(), e.toString());
        }
    }

    /** For a read-only pack, the ID each renamed item's built model and blockstate carry, mapped to its registered ID. */
    static Map<String, String> renamedBuiltItems(IContentProvider provider)
    {
        return Collections.unmodifiableMap(renamedBuiltItems.getOrDefault(provider, Map.of()));
    }

    @Unmodifiable
    static List<InfoType> listItems(IContentProvider provider)
    {
        return configs.get(provider).stream().filter(config -> config.getType().isHasItem()).toList();
    }

    /** The item IDs of the pack's merged definitions, with what stands for them now. */
    static Map<String, PaintedType> listReplacedItems(IContentProvider provider)
    {
        return Collections.unmodifiableMap(replacedItems.getOrDefault(provider, Map.of()));
    }

    @Unmodifiable
    static List<InfoType> listBlocks(IContentProvider provider)
    {
        return configs.get(provider).stream().filter(config -> config.getType().isHasBlock()).toList();
    }

    /**
     * Sanitized names of the item icons that item holders and pack blocks draw in the world, on their faces or as particles. Read from resource
     * reload workers, so it copies the lists and settles for none if a content reload changes them meanwhile.
     */
    public static Set<String> itemHolderIcons()
    {
        Set<String> icons = new HashSet<>();
        try
        {
            for (List<InfoType> providerConfigs : List.copyOf(configs.values()))
            {
                for (InfoType config : List.copyOf(providerConfigs))
                {
                    if (config instanceof ItemHolderType || config instanceof PackBlockType block && block.isIconShown())
                        icons.add(ResourceUtils.sanitize(config.getIcon()));
                }
            }
        }
        catch (ConcurrentModificationException e)
        {
            return Set.of();
        }
        return icons;
    }

    public static String getShortnameAliasInContentPack(String shortname, @Nullable IContentProvider provider)
    {
        if (provider != null)
        {
            DynamicReference ref = shortnameReferences.get(provider).get(shortname);
            if (ref != null)
            {
                return ref.get();
            }
        }
        return shortname;
    }
}
