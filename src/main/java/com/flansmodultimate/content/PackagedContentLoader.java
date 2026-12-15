package com.flansmodultimate.content;

import com.electronwill.nightconfig.core.file.CommentedFileConfig;
import com.flansmodultimate.FlansMod;
import com.flansmodultimate.platform.PlatformEnvironment;
import com.flansmodultimate.platform.PlatformPaths;
import com.flansmodultimate.util.FlansLog;
import com.google.gson.*;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.ModConfigSpec.*;
import net.neoforged.neoforgespi.language.IModFileInfo;
import org.apache.commons.lang3.BooleanUtils;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.stream.Stream;

/**
 * Internal loader behind {@link com.flansmodultimate.PackagedContentPackApi}.
 * Registration must happen during the packaging mod's constructor, before Flan's Mod Ultimate
 * scans the user {@code flan} folder.
 */
@ApiStatus.Internal
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class PackagedContentLoader
{
    private static final String DEFINITIONS = "definitions";
    private static final String ASSETS = "assets";
    private static final String MODELS = "models";
    private static final List<RegisteredModule> modules = new ArrayList<>();

    /**
     * Registers packaged content without enforcing any logical packs.
     *
     * @param context
     *            packaging mod loading context
     * @param modId
     *            packaging mod id
     * @param contentRoot
     *            root containing one directory per logical pack
     * @param modelsRoot
     *            root containing compiled legacy model classes
     */
    public static synchronized void register(ModContainer context, String modId, String contentRoot, String modelsRoot)
    {
        register(context, modId, contentRoot, modelsRoot, Set.of());
    }

    /**
     * Discovers logical packs below {@code contentRoot}, creates an early NeoForge configuration for
     * their activation, and registers enabled definitions with the main content loader.
     *
     * @param context
     *            packaging mod loading context
     * @param modId
     *            packaging mod id
     * @param contentRoot
     *            root containing one directory per logical pack
     * @param modelsRoot
     *            root containing compiled legacy model classes
     * @param enforcedPackIds
     *            packs which cannot be disabled
     */
    public static synchronized void register(ModContainer context, String modId, String contentRoot, String modelsRoot, Set<String> enforcedPackIds)
    {
        register(context, modId, contentRoot, modelsRoot, enforcedPackIds, Map.of());
    }

    /**
     * Registers packaged content with optional display-name overrides keyed by logical pack ID.
     */
    public static synchronized void register(ModContainer context, String modId, String contentRoot, String modelsRoot, Set<String> enforcedPackIds, Map<String, String> displayNameOverrides)
    {
        if (modules.stream().anyMatch(module -> module.modId().equals(modId)))
            throw new IllegalStateException("Packaged Flan content module already registered: " + modId);

        IModFileInfo modFileInfo = ModList.get().getModFileById(modId);
        if (modFileInfo == null)
            throw new IllegalStateException("Could not find NeoForge mod file for " + modId);

        boolean archiveBacked = PlatformEnvironment.isProduction();
        Path modulePath = modFileInfo.getFile().getFilePath();
        Path moduleContentRoot = developmentPath(modulePath, modFileInfo.getFile().findResource(splitPath(contentRoot)), archiveBacked);
        Path moduleModelsRoot = modFileInfo.getFile().findResource(splitPath(modelsRoot));
        Path moduleResourceRoot = developmentPath(modulePath, modFileInfo.getFile().findResource("pack.mcmeta"), archiveBacked).getParent();
        Path moduleAssetsRoot = developmentPath(modulePath, modFileInfo.getFile().findResource(ASSETS, FlansMod.FLANSMOD_ID), archiveBacked);
        String moduleDisplayName = ModList.get().getModContainerById(modId).map(container -> container.getModInfo().getDisplayName()).filter(displayName -> !displayName.isBlank()).orElse(modId);

        if (archiveBacked && (!Files.isRegularFile(modulePath) || !modulePath.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".jar")))
        {
            throw new IllegalStateException("Production packaged Flan content must be loaded from a JAR: " + modulePath);
        }

        FlansLog.log.info("Registering packaged Flan content module {} in {} mode from {}.", modId, archiveBacked ? "production JAR" : "development directory", modulePath);

        List<String> discoveredPackIds = discoverPackIds(moduleContentRoot);
        Set<String> discoveredPackIdSet = new LinkedHashSet<>(discoveredPackIds);
        Set<String> enforced = normalizePackIds(enforcedPackIds);
        Map<String, String> configuredDisplayNames = new LinkedHashMap<>(loadDisplayNames(moduleContentRoot.resolve("pack_names.json")));
        configuredDisplayNames.putAll(normalizeDisplayNames(displayNameOverrides));
        Map<String, String> displayNames = Map.copyOf(configuredDisplayNames);
        if (!discoveredPackIdSet.containsAll(enforced))
        {
            Set<String> missing = new LinkedHashSet<>(enforced);
            missing.removeAll(discoveredPackIdSet);
            throw new IllegalStateException("Enforced packaged content packs are missing from " + contentRoot + ": " + missing);
        }
        if (!discoveredPackIdSet.containsAll(displayNames.keySet()))
        {
            Set<String> unknown = new LinkedHashSet<>(displayNames.keySet());
            unknown.removeAll(discoveredPackIdSet);
            throw new IllegalStateException("Display names were configured for unknown packaged content packs in " + contentRoot + ": " + unknown);
        }

        Path selectionPath = PlatformPaths.configDir().resolve(modId + "-content-packs.toml");
        Set<String> enabled = loadEarlySelection(context, selectionPath, discoveredPackIds, enforced, displayNames);
        List<PackagedContentProvider> providers = new ArrayList<>();
        boolean indexSharedAssets = true;
        for (String packId : orderPackIds(discoveredPackIds, enforced))
        {
            if (!enabled.contains(packId))
            {
                FlansLog.log.info("Packaged content pack '{}' from {} is disabled.", packId, modId);
                continue;
            }

            Path packRoot = moduleContentRoot.resolve(packId);
            boolean definitionsSubdirectory = Files.isDirectory(packRoot.resolve(DEFINITIONS));
            Path definitionsRoot = definitionsSubdirectory ? packRoot.resolve(DEFINITIONS) : packRoot;
            String archivePackRoot = joinArchivePath(contentRoot, packId);
            String archiveDefinitionsRoot = definitionsSubdirectory ? joinArchivePath(archivePackRoot, DEFINITIONS) : archivePackRoot;
            LocalAssets localAssets = localAssets(modId, packId, packRoot, archivePackRoot);
            ModelRoots models = modelRoots(packRoot, archivePackRoot, moduleModelsRoot, modelsRoot);

            providers.add(new PackagedContentProvider(displayNames.getOrDefault(packId, displayName(packId)), moduleDisplayName, packId, modulePath, definitionsRoot, moduleAssetsRoot,
                models.root(), archiveDefinitionsRoot, joinArchivePath(ASSETS, FlansMod.FLANSMOD_ID), models.archiveRoot(), localAssets.root(), localAssets.archiveRoot(), archiveBacked,
                indexSharedAssets, "flansmodultimate_officialpacks".equals(modId)));
            indexSharedAssets = false;
        }

        RegisteredModule module = new RegisteredModule(modId, moduleResourceRoot, moduleContentRoot, List.copyOf(providers));
        modules.add(module);
        ContentManager.addPackagedContentPacks(providers);
        FlansLog.log.info("Registered {} enabled packaged content pack(s) from {}: {}", providers.size(), modId, providers.stream().map(PackagedContentProvider::getPackId).toList());
    }

    static synchronized List<RegisteredModule> getRegisteredModules()
    {
        return List.copyOf(modules);
    }

    /** Optional assets of one pack alone, layered under the module's shared assets; both roots are null without them. */
    private static LocalAssets localAssets(String modId, String packId, Path packRoot, String archivePackRoot)
    {
        Path root = packRoot.resolve(ASSETS).resolve(FlansMod.FLANSMOD_ID);
        if (!Files.isDirectory(root))
            return new LocalAssets(null, null);
        FlansLog.log.debug("Packaged content pack '{}' from {} ships assets of its own.", packId, modId);
        return new LocalAssets(root, joinArchivePath(archivePackRoot, ASSETS, FlansMod.FLANSMOD_ID));
    }

    /**
     * The compiled model classes of one pack: its own {@code models} folder when it has one, else the module's shared models root.
     * A pack with its own folder gets its own class loader, so packs of one module may ship classes of the same name.
     */
    static ModelRoots modelRoots(Path packRoot, String archivePackRoot, Path moduleModelsRoot, String archiveModelsRoot)
    {
        Path root = packRoot.resolve(MODELS);
        return Files.isDirectory(root) ? new ModelRoots(root, joinArchivePath(archivePackRoot, MODELS)) : new ModelRoots(moduleModelsRoot, archiveModelsRoot);
    }

    private static List<String> discoverPackIds(Path contentRoot)
    {
        if (!Files.isDirectory(contentRoot))
            throw new IllegalStateException("Packaged Flan content root does not exist: " + contentRoot);

        try (Stream<Path> stream = Files.list(contentRoot))
        {
            return stream.filter(Files::isDirectory).map(path -> path.getFileName().toString().toLowerCase(Locale.ROOT)).sorted().toList();
        }
        catch (Exception e)
        {
            throw new IllegalStateException("Could not discover packaged Flan content under " + contentRoot, e);
        }
    }

    static Set<String> loadEarlySelection(ModContainer context, Path configPath, List<String> packIds, Set<String> enforced, Map<String, String> displayNames)
    {
        Builder builder = new Builder();
        Map<String, BooleanValue> values = new LinkedHashMap<>();
        builder.comment("Pack selection is applied during item registration and therefore requires a game restart.").push("contentPacks");
        for (String packId : packIds)
        {
            if (!enforced.contains(packId))
                values.put(packId, builder.comment("Load the packaged content pack '" + displayNames.getOrDefault(packId, displayName(packId)) + "'.").define(packId, true));
        }
        builder.pop();
        ModConfigSpec spec = builder.build();
        context.registerConfig(ModConfig.Type.COMMON, spec, configPath.getFileName().toString());

        Set<String> enabled = new LinkedHashSet<>(enforced);
        try
        {
            Files.createDirectories(configPath.getParent());
            try (CommentedFileConfig config = CommentedFileConfig.builder(configPath).backingMapCreator(TreeMap::new).sync().build())
            {
                if (Files.isRegularFile(configPath))
                    config.load();
                spec.correct(config);
                config.save();
                // NeoForge binds specs through ILoadedConfig; read the corrected early file
                // directly without attaching it to the loader-owned spec.
                values.forEach((packId, value) ->
                {
                    if (BooleanUtils.isTrue(config.get(List.of("contentPacks", packId))))
                        enabled.add(packId);
                });
            }
        }
        catch (Exception e)
        {
            FlansLog.log.error("Could not read early packaged-content selection from {}. Enabling all packs.", configPath, e);
            enabled.addAll(packIds);
        }

        return Set.copyOf(enabled);
    }

    private static List<String> orderPackIds(List<String> discovered, Set<String> enforced)
    {
        return discovered.stream().sorted(Comparator.comparing((String id) -> !enforced.contains(id)).thenComparing(id -> id)).toList();
    }

    private static Set<String> normalizePackIds(Set<String> packIds)
    {
        Set<String> normalized = new LinkedHashSet<>();
        packIds.forEach(id -> normalized.add(id.toLowerCase(Locale.ROOT)));
        return Set.copyOf(normalized);
    }

    private static Map<String, String> normalizeDisplayNames(Map<String, String> displayNames)
    {
        Map<String, String> normalized = new LinkedHashMap<>();
        displayNames.forEach((packId, displayName) ->
        {
            String normalizedPackId = packId.toLowerCase(Locale.ROOT);
            if (normalizedPackId.isBlank())
                throw new IllegalArgumentException("Pack ID for a display-name override cannot be blank");
            if (displayName.isBlank())
                throw new IllegalArgumentException("Display name for packaged content pack '" + packId + "' cannot be blank");
            normalized.put(normalizedPackId, displayName);
        });
        return Map.copyOf(normalized);
    }

    static Map<String, String> loadDisplayNames(Path mappingFile)
    {
        if (!Files.isRegularFile(mappingFile))
            return Map.of();

        try (var reader = Files.newBufferedReader(mappingFile, StandardCharsets.UTF_8))
        {
            JsonElement root = JsonParser.parseReader(reader);
            if (!root.isJsonObject())
                throw new IllegalStateException("Pack display-name mapping must be a JSON object: " + mappingFile);

            Map<String, String> displayNames = getDisplayNames(mappingFile, root);
            return normalizeDisplayNames(displayNames);
        }
        catch (Exception e)
        {
            if (e instanceof IllegalStateException illegalStateException)
                throw illegalStateException;
            throw new IllegalStateException("Could not read packaged content display names from " + mappingFile, e);
        }
    }

    @NotNull
    private static Map<String, String> getDisplayNames(Path mappingFile, JsonElement root)
    {
        Map<String, String> displayNames = new LinkedHashMap<>();
        JsonObject object = root.getAsJsonObject();
        for (Map.Entry<String, JsonElement> entry : object.entrySet())
        {
            if (!entry.getValue().isJsonPrimitive() || !entry.getValue().getAsJsonPrimitive().isString())
                throw new IllegalStateException("Display name for packaged content pack '" + entry.getKey() + "' must be a JSON string in " + mappingFile);
            displayNames.put(entry.getKey(), entry.getValue().getAsString());
        }
        return displayNames;
    }

    private static String displayName(String packId)
    {
        if (packId.isBlank())
            return packId;
        return Character.toUpperCase(packId.charAt(0)) + packId.substring(1);
    }

    /**
     * A development module is the loader's union of its output folders, and walking that union costs
     * many times what walking a folder does. Whatever lies in the module's own resource folder is
     * therefore addressed there; anything else, such as its classes, stays a path of the union.
     */
    static Path developmentPath(Path modulePath, Path resource, boolean archiveBacked)
    {
        if (archiveBacked || resource.getFileSystem() == FileSystems.getDefault() || !Files.isDirectory(modulePath))
            return resource;
        Path direct = modulePath;
        for (String part : splitPath(resource.toAbsolutePath().toString()))
            direct = direct.resolve(part);
        return Files.exists(direct) ? direct : resource;
    }

    private static String[] splitPath(String path)
    {
        return Stream.of(path.split("[/\\\\]+")).filter(part -> !part.isBlank()).toArray(String[]::new);
    }

    private static String joinArchivePath(String... parts)
    {
        return Stream.of(parts).flatMap(part -> Stream.of(part.split("[/\\\\]+"))).filter(part -> !part.isBlank()).reduce((left, right) -> left + "/" + right).orElse("");
    }

    record RegisteredModule(String modId, Path resourceRoot, Path contentRoot, List<PackagedContentProvider> providers)
    {}

    private record LocalAssets(@Nullable Path root, @Nullable String archiveRoot)
    {}

    record ModelRoots(Path root, String archiveRoot)
    {}
}
