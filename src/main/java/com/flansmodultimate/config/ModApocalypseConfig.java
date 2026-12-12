package com.flansmodultimate.config;

import com.electronwill.nightconfig.core.file.FileConfig;
import com.electronwill.nightconfig.toml.TomlFormat;
import com.flansmodultimate.FlansMod;
import com.flansmodultimate.platform.PlatformPaths;
import com.flansmodultimate.util.FlansLog;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.ModConfigSpec.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ModApocalypseConfig
{
    public static final String CONFIG_FILE_NAME = FlansMod.MOD_ID + "-apocalypse.toml";

    private static final String APOCALYPSE_CONFIG_SECTION = "Apocalypse Settings";
    private static final String LEGACY_COMMON_CONFIG_FILE_NAME = FlansMod.MOD_ID + "-common.toml";

    public static final ModConfigSpec configSpec;
    private static final AtomicReference<ApocalypseConfigSnapshot> instance = new AtomicReference<>();
    private static final AtomicReference<ApocalypseConfigSnapshot> serverOverride = new AtomicReference<>();

    private static final Supplier<Boolean> APOCALYPSE_ENABLED;
    private static final Supplier<Boolean> APOCALYPSE_DIMENSION_ENABLED;
    private static final Supplier<Boolean> APOCALYPSE_PORTALS_ENABLED;
    private static final Supplier<Boolean> APOCALYPSE_OVERWORLD_PORTAL_GENERATION_ENABLED;
    private static final Supplier<Boolean> APOCALYPSE_WORLDGEN_ENABLED;
    private static final Supplier<Boolean> APOCALYPSE_ROADS_ENABLED;
    private static final Supplier<Boolean> APOCALYPSE_VILLAGES_ENABLED;
    private static final Supplier<Boolean> APOCALYPSE_MOBS_ENABLED;
    private static final Supplier<Boolean> APOCALYPSE_NUKE_DROPS_ENABLED;
    private static final Supplier<Integer> APOCALYPSE_COUNTDOWN_LENGTH;
    private static final Supplier<Integer> APOCALYPSE_SURVIVOR_RARITY;
    private static final Supplier<Integer> APOCALYPSE_WANDERING_SURVIVOR_RARITY;
    private static final Supplier<Integer> APOCALYPSE_FLY_BY_RARITY;
    private static final Supplier<Integer> APOCALYPSE_SKELETON_RARITY;
    private static final Supplier<Integer> APOCALYPSE_DEAD_TREE_RARITY;
    private static final Supplier<Integer> APOCALYPSE_VEHICLE_RARITY;
    private static final Supplier<Integer> APOCALYPSE_AIRPORT_RARITY;
    private static final Supplier<Integer> APOCALYPSE_DYE_FACTORY_RARITY;
    private static final Supplier<Integer> APOCALYPSE_LAB_RARITY;
    private static final Supplier<Integer> APOCALYPSE_ABANDONED_PORTAL_APOC_RARITY;
    private static final Supplier<Integer> APOCALYPSE_ABANDONED_PORTAL_OVERWORLD_RARITY;
    private static final Supplier<Integer> APOCALYPSE_RETURN_RADIUS;
    private static final Supplier<Integer> APOCALYPSE_SPAWN_RADIUS;
    private static final Supplier<Boolean> APOCALYPSE_RESPAWN_IN_APOCALYPSE;
    private static final Supplier<ApocalypseTeleportOption> APOCALYPSE_TELEPORT_OPTION;
    private static final Supplier<Double> APOCALYPSE_ACID_DAMAGE;
    private static final Supplier<Double> APOCALYPSE_NUKE_EXPLOSION_POWER;
    private static final Supplier<Integer> APOCALYPSE_NUKE_VISUAL_TICKS;

    static
    {
        Builder builder = new Builder();
        builder.push(APOCALYPSE_CONFIG_SECTION);
        APOCALYPSE_ENABLED = builder.comment("Master switch for integrated Flan's Mod Apocalypse content and server-side behavior.").define("apocalypseEnabled", true);
        APOCALYPSE_DIMENSION_ENABLED = builder.comment("Register and auto-enable the built-in Apocalypse dimension datapack during world loading.",
            "Requires a full game/server restart after changing because datapack repositories are built before worlds load.",
            "Only affects newly created worlds. Minecraft stores a world's dimension list in level.dat and merges it",
            "back in on load, so a world that already contains the Apocalypse dimension keeps it even when this is off;",
            "the gameplay features gated by this option are still disabled for that world.").define("apocalypseDimensionEnabled", true);
        APOCALYPSE_PORTALS_ENABLED = builder.comment("Enable power-cube portal activation and portal entity teleporting.").define("apocalypsePortalsEnabled", true);
        APOCALYPSE_OVERWORLD_PORTAL_GENERATION_ENABLED = builder.comment("Generate abandoned apocalypse portals outside the apocalypse dimension.").define("apocalypseOverworldPortalGenerationEnabled",
            true);
        APOCALYPSE_WORLDGEN_ENABLED = builder.comment("Enable apocalypse sulphur pools, dead trees, skeleton displays, portals, and simple structure generation.").define("apocalypseWorldgenEnabled",
            true);
        APOCALYPSE_ROADS_ENABLED = builder.comment("Generate the motorway network: two roads along the world axes and ring roads circling the origin every 600 blocks.",
            "Turn this off for a wasteland of open hills, as the Minecraft 1.8 version generated.",
            "Only affects chunks generated afterwards; roads already written into a world stay.").define("apocalypseRoadsEnabled", true);
        APOCALYPSE_VILLAGES_ENABLED = builder.comment("Generate abandoned villages in the wasteland.",
            "Only affects chunks generated afterwards; villages already written into a world stay.").define("apocalypseVillagesEnabled", true);
        APOCALYPSE_MOBS_ENABLED = builder.comment("Enable apocalypse survivor, drone, and boss spawning/behavior.").define("apocalypseMobsEnabled", true);
        APOCALYPSE_NUKE_DROPS_ENABLED = builder.comment("Enable nuke drop entities during apocalypse events.").define("apocalypseNukeDropsEnabled", true);
        APOCALYPSE_COUNTDOWN_LENGTH = builder.comment("Time in ticks between placing a mecha with an AI-chip engine and the apocalypse starting.").defineInRange("apocalypseCountdownLength", 469, 19,
            Integer.MAX_VALUE);
        APOCALYPSE_SURVIVOR_RARITY = builder.comment("Chunk generation rarity for survivors. 1 means every eligible attempt; larger values are rarer.").defineInRange("apocalypseSurvivorRarity", 250,
            1, Integer.MAX_VALUE);
        APOCALYPSE_WANDERING_SURVIVOR_RARITY = builder.comment("Per-player server tick rarity for wandering survivors in the apocalypse dimension.").defineInRange("apocalypseWanderingSurvivorRarity",
            500, 1, Integer.MAX_VALUE);
        APOCALYPSE_FLY_BY_RARITY = builder.comment("Per-player server tick rarity for aircraft flying over the apocalypse dimension.").defineInRange("apocalypseFlyByRarity", 5000, 1,
            Integer.MAX_VALUE);
        APOCALYPSE_SKELETON_RARITY = builder.comment("Chunk generation rarity for buried skeleton displays.").defineInRange("apocalypseSkeletonRarity", 50, 1, Integer.MAX_VALUE);
        APOCALYPSE_DEAD_TREE_RARITY = builder.comment("Chunk generation rarity for dead trees.").defineInRange("apocalypseDeadTreeRarity", 100, 1, Integer.MAX_VALUE);
        APOCALYPSE_VEHICLE_RARITY = builder.comment("Chunk generation rarity for damaged, empty-fuel vehicles supplied by installed content packs.").defineInRange("apocalypseVehicleRarity", 2000, 1,
            Integer.MAX_VALUE);
        APOCALYPSE_AIRPORT_RARITY = builder.comment("Rarity of four-chunk airfields, rolled once per four-chunk strip on the High Plateau.").defineInRange("apocalypseAirportRarity", 125, 1,
            Integer.MAX_VALUE);
        APOCALYPSE_DYE_FACTORY_RARITY = builder.comment("Chunk generation rarity for dye factories on flat Deep Canyon floor.").defineInRange("apocalypseDyeFactoryRarity", 400, 1, Integer.MAX_VALUE);
        APOCALYPSE_LAB_RARITY = builder.comment("Rarity of 3x3-chunk research labs, rolled once per 3x3-chunk region on the High Plateau.").defineInRange("apocalypseLabRarity", 100, 1,
            Integer.MAX_VALUE);
        APOCALYPSE_ABANDONED_PORTAL_APOC_RARITY = builder.comment("Chunk generation rarity for abandoned portals in the apocalypse dimension.").defineInRange("apocalypseAbandonedPortalRarity", 4000,
            1, Integer.MAX_VALUE);
        APOCALYPSE_ABANDONED_PORTAL_OVERWORLD_RARITY = builder.comment("Chunk generation rarity for abandoned portals outside the apocalypse dimension.")
            .defineInRange("apocalypseAbandonedPortalOverworldRarity", 4000, 1, Integer.MAX_VALUE);
        APOCALYPSE_RETURN_RADIUS = builder.comment("Distance from the recorded entry point where return portals are searched/generated.").defineInRange("apocalypseReturnRadius", 100, 1,
            Integer.MAX_VALUE);
        APOCALYPSE_SPAWN_RADIUS = builder.comment("Distance from a death point used by apocalypse respawn logic.").defineInRange("apocalypseSpawnRadius", 100, 1, Integer.MAX_VALUE);
        APOCALYPSE_RESPAWN_IN_APOCALYPSE = builder.comment("If true, players who die in the apocalypse dimension respawn near their death point instead of normal overworld spawn behavior.")
            .define("apocalypseRespawnInApocalypse", false);
        APOCALYPSE_TELEPORT_OPTION = builder.comment("Who an AI-chip apocalypse trigger sends to the apocalypse dimension when it fires.", "PLACER_ONLY: only the player who placed the mecha.",
            "DIM: everyone in the dimension it was placed in.", "NEARBY: everyone within 50 blocks of it.", "DIM_OPT_IN / NEARBY_OPT_IN: nobody is moved automatically; those players are told the",
            "apocalypse has begun and travel through a portal if they choose to.").defineEnum("apocalypseTeleportOption", ApocalypseTeleportOption.PLACER_ONLY);
        APOCALYPSE_ACID_DAMAGE = builder.comment("Damage per tick from sulphuric acid.").defineInRange("apocalypseAcidDamage", 5.0, 0.0, 1000.0);
        APOCALYPSE_NUKE_EXPLOSION_POWER = builder.comment("Explosion power when a nuke drop impacts. Set to 0 to keep nuke drops visual only.").defineInRange("apocalypseNukeExplosionPower", 0.0, 0.0,
            1000.0);
        APOCALYPSE_NUKE_VISUAL_TICKS = builder.comment("Lifetime after nuke impact, in ticks.").defineInRange("apocalypseNukeVisualTicks", 500, 1, Integer.MAX_VALUE);
        builder.pop();

        configSpec = builder.build();
    }

    public static boolean apocalypseEnabled()
    {
        EarlyApocalypseSettings settings = readEarlyApocalypseSettings();
        return settings.apocalypseEnabled();
    }

    public static boolean apocalypseDimensionDatapackEnabled()
    {
        EarlyApocalypseSettings settings = readEarlyApocalypseSettings();
        return settings.apocalypseEnabled() && settings.apocalypseDimensionEnabled();
    }

    private static EarlyApocalypseSettings readEarlyApocalypseSettings()
    {
        Path configPath = PlatformPaths.configDir().resolve(CONFIG_FILE_NAME);
        if (Files.isRegularFile(configPath))
            return readEarlyApocalypseSettings(configPath);

        Path legacyConfigPath = PlatformPaths.configDir().resolve(LEGACY_COMMON_CONFIG_FILE_NAME);
        if (Files.isRegularFile(legacyConfigPath))
            return readEarlyApocalypseSettings(legacyConfigPath);

        return new EarlyApocalypseSettings(true, true);
    }

    private static EarlyApocalypseSettings readEarlyApocalypseSettings(Path configPath)
    {
        try (FileConfig config = FileConfig.of(configPath, TomlFormat.instance()))
        {
            config.load();
            return new EarlyApocalypseSettings(readEarlyBoolean(config, configPath, "apocalypseEnabled", true), readEarlyBoolean(config, configPath, "apocalypseDimensionEnabled", true));
        }
        catch (Exception e)
        {
            FlansLog.log.warn("Unable to read early apocalypse datapack settings from {}. Using defaults: {}", configPath, e.toString());
            return new EarlyApocalypseSettings(true, true);
        }
    }

    private static boolean readEarlyBoolean(FileConfig config, Path configPath, String key, boolean defaultValue)
    {
        Object raw = config.get(List.of(APOCALYPSE_CONFIG_SECTION, key));
        if (raw == null)
            return defaultValue;
        if (raw instanceof Boolean value)
            return value;

        FlansLog.log.warn("Ignoring invalid {} in {}: {}. Expected boolean.", key, configPath, raw);
        return defaultValue;
    }

    private static ApocalypseConfigSnapshot readConfig()
    {
        return new ApocalypseConfigSnapshot(ApocalypseConfigSnapshot.CURRENT_VERSION,

            APOCALYPSE_ENABLED.get(), APOCALYPSE_DIMENSION_ENABLED.get(), APOCALYPSE_PORTALS_ENABLED.get(), APOCALYPSE_OVERWORLD_PORTAL_GENERATION_ENABLED.get(), APOCALYPSE_WORLDGEN_ENABLED.get(),
            APOCALYPSE_ROADS_ENABLED.get(), APOCALYPSE_VILLAGES_ENABLED.get(), APOCALYPSE_MOBS_ENABLED.get(), APOCALYPSE_NUKE_DROPS_ENABLED.get(), APOCALYPSE_COUNTDOWN_LENGTH.get(), APOCALYPSE_SURVIVOR_RARITY.get(), APOCALYPSE_WANDERING_SURVIVOR_RARITY.get(),
            APOCALYPSE_FLY_BY_RARITY.get(), APOCALYPSE_SKELETON_RARITY.get(), APOCALYPSE_DEAD_TREE_RARITY.get(), APOCALYPSE_VEHICLE_RARITY.get(), APOCALYPSE_AIRPORT_RARITY.get(),
            APOCALYPSE_DYE_FACTORY_RARITY.get(), APOCALYPSE_LAB_RARITY.get(), APOCALYPSE_ABANDONED_PORTAL_APOC_RARITY.get(), APOCALYPSE_ABANDONED_PORTAL_OVERWORLD_RARITY.get(),
            APOCALYPSE_RETURN_RADIUS.get(), APOCALYPSE_SPAWN_RADIUS.get(), APOCALYPSE_RESPAWN_IN_APOCALYPSE.get(), APOCALYPSE_TELEPORT_OPTION.get(), APOCALYPSE_ACID_DAMAGE.get().floatValue(),
            APOCALYPSE_NUKE_EXPLOSION_POWER.get().floatValue(), APOCALYPSE_NUKE_VISUAL_TICKS.get());
    }

    public static ApocalypseConfigSnapshot get()
    {
        ApocalypseConfigSnapshot override = serverOverride.get();
        return override != null ? override : instance.get();
    }

    public static void applyServerSnapshot(ApocalypseConfigSnapshot config)
    {
        serverOverride.set(config);
    }

    public static void clearServerOverride()
    {
        serverOverride.set(null);
    }

    public static void bake()
    {
        instance.set(readConfig());
    }

    public static boolean apocalypseDimensionEnabled()
    {
        ApocalypseConfigSnapshot config = get();
        return config == null ? APOCALYPSE_ENABLED.get() && APOCALYPSE_DIMENSION_ENABLED.get() : config.apocalypseEnabled() && config.apocalypseDimensionEnabled();
    }

    public static boolean apocalypsePortalsEnabled()
    {
        ApocalypseConfigSnapshot config = get();
        return config == null ? APOCALYPSE_ENABLED.get() && APOCALYPSE_PORTALS_ENABLED.get() : config.apocalypseEnabled() && config.apocalypsePortalsEnabled();
    }

    public static boolean apocalypseOverworldPortalGenerationEnabled()
    {
        ApocalypseConfigSnapshot config = get();
        return config == null ? APOCALYPSE_ENABLED.get() && APOCALYPSE_OVERWORLD_PORTAL_GENERATION_ENABLED.get() : config.apocalypseEnabled() && config.apocalypseOverworldPortalGenerationEnabled();
    }

    public static boolean apocalypseWorldgenEnabled()
    {
        ApocalypseConfigSnapshot config = get();
        return config == null ? APOCALYPSE_ENABLED.get() && APOCALYPSE_WORLDGEN_ENABLED.get() : config.apocalypseEnabled() && config.apocalypseWorldgenEnabled();
    }

    public static boolean apocalypseRoadsEnabled()
    {
        ApocalypseConfigSnapshot config = get();
        return config == null ? APOCALYPSE_ENABLED.get() && APOCALYPSE_ROADS_ENABLED.get() : config.apocalypseEnabled() && config.apocalypseRoadsEnabled();
    }

    public static boolean apocalypseVillagesEnabled()
    {
        ApocalypseConfigSnapshot config = get();
        return config == null ? APOCALYPSE_ENABLED.get() && APOCALYPSE_VILLAGES_ENABLED.get() : config.apocalypseEnabled() && config.apocalypseVillagesEnabled();
    }

    public static boolean apocalypseMobsEnabled()
    {
        ApocalypseConfigSnapshot config = get();
        return config == null ? APOCALYPSE_ENABLED.get() && APOCALYPSE_MOBS_ENABLED.get() : config.apocalypseEnabled() && config.apocalypseMobsEnabled();
    }

    public static boolean apocalypseNukeDropsEnabled()
    {
        ApocalypseConfigSnapshot config = get();
        return config == null ? APOCALYPSE_ENABLED.get() && APOCALYPSE_NUKE_DROPS_ENABLED.get() : config.apocalypseEnabled() && config.apocalypseNukeDropsEnabled();
    }

    public static int apocalypseCountdownLength()
    {
        ApocalypseConfigSnapshot config = get();
        return config == null ? APOCALYPSE_COUNTDOWN_LENGTH.get() : config.apocalypseCountdownLength();
    }

    public static int apocalypseSurvivorRarity()
    {
        ApocalypseConfigSnapshot config = get();
        return config == null ? APOCALYPSE_SURVIVOR_RARITY.get() : config.apocalypseSurvivorRarity();
    }

    public static int apocalypseWanderingSurvivorRarity()
    {
        ApocalypseConfigSnapshot config = get();
        return config == null ? APOCALYPSE_WANDERING_SURVIVOR_RARITY.get() : config.apocalypseWanderingSurvivorRarity();
    }

    public static int apocalypseFlyByRarity()
    {
        ApocalypseConfigSnapshot config = get();
        return config == null ? APOCALYPSE_FLY_BY_RARITY.get() : config.apocalypseFlyByRarity();
    }

    public static int apocalypseSkeletonRarity()
    {
        ApocalypseConfigSnapshot config = get();
        return config == null ? APOCALYPSE_SKELETON_RARITY.get() : config.apocalypseSkeletonRarity();
    }

    public static int apocalypseDeadTreeRarity()
    {
        ApocalypseConfigSnapshot config = get();
        return config == null ? APOCALYPSE_DEAD_TREE_RARITY.get() : config.apocalypseDeadTreeRarity();
    }

    public static int apocalypseVehicleRarity()
    {
        ApocalypseConfigSnapshot config = get();
        return config == null ? APOCALYPSE_VEHICLE_RARITY.get() : config.apocalypseVehicleRarity();
    }

    public static int apocalypseAirportRarity()
    {
        ApocalypseConfigSnapshot config = get();
        return config == null ? APOCALYPSE_AIRPORT_RARITY.get() : config.apocalypseAirportRarity();
    }

    public static int apocalypseDyeFactoryRarity()
    {
        ApocalypseConfigSnapshot config = get();
        return config == null ? APOCALYPSE_DYE_FACTORY_RARITY.get() : config.apocalypseDyeFactoryRarity();
    }

    public static int apocalypseLabRarity()
    {
        ApocalypseConfigSnapshot config = get();
        return config == null ? APOCALYPSE_LAB_RARITY.get() : config.apocalypseLabRarity();
    }

    public static int apocalypseAbandonedPortalRarity()
    {
        ApocalypseConfigSnapshot config = get();
        return config == null ? APOCALYPSE_ABANDONED_PORTAL_APOC_RARITY.get() : config.apocalypseAbandonedPortalRarity();
    }

    public static int apocalypseAbandonedPortalOverworldRarity()
    {
        ApocalypseConfigSnapshot config = get();
        return config == null ? APOCALYPSE_ABANDONED_PORTAL_OVERWORLD_RARITY.get() : config.apocalypseAbandonedPortalOverworldRarity();
    }

    public static int apocalypseReturnRadius()
    {
        ApocalypseConfigSnapshot config = get();
        return config == null ? APOCALYPSE_RETURN_RADIUS.get() : config.apocalypseReturnRadius();
    }

    public static int apocalypseSpawnRadius()
    {
        ApocalypseConfigSnapshot config = get();
        return config == null ? APOCALYPSE_SPAWN_RADIUS.get() : config.apocalypseSpawnRadius();
    }

    public static boolean apocalypseRespawnInApocalypse()
    {
        ApocalypseConfigSnapshot config = get();
        return config == null ? APOCALYPSE_ENABLED.get() && APOCALYPSE_RESPAWN_IN_APOCALYPSE.get() : config.apocalypseEnabled() && config.apocalypseRespawnInApocalypse();
    }

    public static ApocalypseTeleportOption apocalypseTeleportOption()
    {
        ApocalypseConfigSnapshot config = get();
        return config == null ? APOCALYPSE_TELEPORT_OPTION.get() : config.apocalypseTeleportOption();
    }

    public static float apocalypseAcidDamage()
    {
        ApocalypseConfigSnapshot config = get();
        return config == null ? APOCALYPSE_ACID_DAMAGE.get().floatValue() : config.apocalypseAcidDamage();
    }

    public static float apocalypseNukeExplosionPower()
    {
        ApocalypseConfigSnapshot config = get();
        return config == null ? APOCALYPSE_NUKE_EXPLOSION_POWER.get().floatValue() : config.apocalypseNukeExplosionPower();
    }

    public static int apocalypseNukeVisualTicks()
    {
        ApocalypseConfigSnapshot config = get();
        return config == null ? APOCALYPSE_NUKE_VISUAL_TICKS.get() : config.apocalypseNukeVisualTicks();
    }

    public enum ApocalypseTeleportOption
    {
        PLACER_ONLY, DIM, DIM_OPT_IN, NEARBY, NEARBY_OPT_IN
    }

    private record EarlyApocalypseSettings(boolean apocalypseEnabled, boolean apocalypseDimensionEnabled)
    {}
}
