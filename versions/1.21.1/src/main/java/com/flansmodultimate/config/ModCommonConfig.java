package com.flansmodultimate.config;

import com.electronwill.nightconfig.core.EnumGetMethod;
import com.electronwill.nightconfig.core.file.FileConfig;
import com.electronwill.nightconfig.toml.TomlFormat;
import com.flansmodultimate.FlansMod;
import com.flansmodultimate.common.StarterKit;
import com.flansmodultimate.common.digitalammo.DigitalAmmoSupplyHandler;
import com.flansmodultimate.common.driveables.FluidFuel;
import com.flansmodultimate.common.driveables.physics.EnumVehicleCategory;
import com.flansmodultimate.common.explosions.ExplosionScaling;
import com.flansmodultimate.common.guns.penetration.PenetrableBlock;
import com.flansmodultimate.common.physics.DimensionPhysics;
import com.flansmodultimate.common.species.SkinTexture;
import com.flansmodultimate.common.types.EnumType;
import com.flansmodultimate.platform.PlatformEnvironment;
import com.flansmodultimate.platform.PlatformPaths;
import com.flansmodultimate.util.FlansLog;
import lombok.*;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.ModConfigSpec.*;
import net.neoforged.neoforge.common.ModConfigSpec.Builder;
import org.jetbrains.annotations.Nullable;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ModCommonConfig
{
    private static final String SECTION_TEAMS = "Teams Settings";
    public static final int DEFAULT_FLAGPOLE_HEIGHT = 5;
    public static final int MIN_FLAGPOLE_HEIGHT = 2;
    public static final int MAX_FLAGPOLE_HEIGHT = 64;
    private static final Supplier<Integer> DEFAULT_FLAGPOLE_HEIGHT_VALUE;
    public static final ModConfigSpec configSpec;
    public static final IntValue THROWN_GUN_DESPAWN_SECONDS;
    public static final IntValue MAX_STUCK_THROWN_GUNS;
    public static final BooleanValue TEAMS_SPAWN_VEHICLES_WITH_FUEL;
    public static final IntValue TEAMS_SPAWN_VEHICLE_AMMO;
    public static final BooleanValue FORCE_UNCENSORED_CONTENT;
    public static final BooleanValue UNCENSORED_CONTENT_BY_DEFAULT;
    public static final double DEFAULT_GRAVITY_FACTOR = 1D;
    public static final double DEFAULT_DRAG_FACTOR = 1D;
    /** Vanilla player health; the maximum health setting leaves players untouched at this value. */
    public static final double DEFAULT_MAX_PLAYER_HEALTH = 20D;

    /** Arcade lift scaling keeps fixed-wing takeoff runs practical in Minecraft worlds. */
    public static final double DEFAULT_REALISTIC_AIRCRAFT_REFERENCE_SPEED_SCALE = 0.25D;
    /** A throttle lever meters engine power, so the physical exponent is one. */
    public static final double DEFAULT_REALISTIC_AIRCRAFT_THROTTLE_RESPONSE = 3.0D;
    /** Per-class speed scales, at their neutral value unless an operator slows a class down. */
    public static final double DEFAULT_REALISTIC_PLANE_SPEED_SCALE = 1.0D;
    public static final double DEFAULT_REALISTIC_GROUND_VEHICLE_SPEED_SCALE = 1.0D;
    public static final double DEFAULT_VEHICLE_THROTTLE_DECAY_MULTIPLIER = 4D;
    /** Absolute speed ceilings, high enough by default to be inert until an operator lowers them. */
    public static final double DEFAULT_MAX_PLANE_SPEED_KMH = 10000.0D;
    public static final double DEFAULT_MAX_VEHICLE_SPEED_KMH = 10000.0D;
    public static final int DEFAULT_AUTOPILOT_SEARCH_RADIUS = 128;
    /** Knockback is tuned for a player, so a body of about a player's mass keeps all of it. */
    public static final double DEFAULT_VEHICLE_KNOCKBACK_REFERENCE_MASS_KG = 100.0D;
    /** Masses assumed for definitions that declare no usable RealMassKg or Mass. */
    public static final double DEFAULT_FALLBACK_GROUND_VEHICLE_MASS_TONS = 10.0D;
    public static final double DEFAULT_FALLBACK_AIRCRAFT_MASS_TONS = 5.0D;
    public static final double DEFAULT_FALLBACK_AA_GUN_MASS_TONS = 1.0D;
    public static final double KILOGRAMS_PER_TON = 1000.0D;
    public static final double DEFAULT_REALISTIC_VEHICLE_HEALTH_SCALE = 5.0D;
    public static final double DEFAULT_MAX_ARMOR_IMPACT_ANGLE_DEG = 80.0D;
    /**
     * Default scaling coefficient of the kinetic penetration formula.
     * Yields the legacy {@code DEFAULT_PENETRATING_POWER} of 0.7 for an 8 g projectile at 360 m/s
     * (about 520 J, a 9x19mm service pistol round).
     */
    public static final double DEFAULT_KINETIC_PENETRATION_REFERENCE = 0.087D;
    public static final double DEFAULT_ARMORED_BLAST_RESISTANCE_KPA_PER_MM = 150.0D;
    public static final double DEFAULT_MINIMUM_BLAST_DISTANCE_METERS = 0.5D;
    /**
     * Damage behind the plate from a 1 kg TNT shaped charge that fully defeats it, on a vehicle using realistic
     * health. Calibrated so a Panzerfaust 60 (0.95 kg) takes about nine tenths of a Panzer IV hull per penetration,
     * a near-certain disable that still leaves heavy tanks needing two or three hits.
     * See {@code WorldWarTwoAntiTankBalanceTest}.
     */
    public static final double DEFAULT_HEAT_DAMAGE_REFERENCE = 1100.0D;
    /** Damage dealt to each occupant of a part a HEAT jet has penetrated. Half a player's health. */
    public static final double DEFAULT_HEAT_CREW_SPALL_DAMAGE = 10.0D;
    public static final double DEFAULT_EXPLOSION_PARTICLE_RANGE = 256.0D;
    /** Defaults of what is sent to players who draw far terrain with Distant Horizons. */
    public static final boolean DEFAULT_DISTANT_CONTACTS_ENABLED = true;
    public static final double DEFAULT_DISTANT_CONTACT_RANGE = 3072.0D;
    public static final int DEFAULT_DISTANT_CONTACT_UPDATE_INTERVAL = 5;
    public static final int DEFAULT_DISTANT_CONTACT_MAX_COUNT = 48;
    public static final double DEFAULT_DISTANT_EXPLOSION_RANGE = 4096.0D;
    public static final double DEFAULT_DISTANT_EXPLOSION_MIN_RADIUS = 1.5D;
    /**
     * Hard ceiling on the CRATER radius, in blocks. ExplosionCrater's ray pass costs about the
     * same at any radius, and a crater too big for one tick is carved over the following ticks
     * by CraterCarver, so a larger value mainly means a larger hole that takes longer to carve.
     * The value here is a design choice about how big a crater gets to be, not a performance
     * knob. Conventional ordnance stays far below it (a 250 kg bomb craters about 28 blocks);
     * 256 lets a small (~1 kt) tactical nuke reach close to its natural ~238 block crater while
     * staying under Minecraft's 384 block total world height, so one detonation cannot already
     * span bedrock to build limit by itself. Only heavier nuclear/paper-design charges clamp.
     */
    public static final double DEFAULT_MAX_EXPLOSION_RADIUS = 256D;
    /**
     * Hard ceiling on the blast and fragmentation radii, in blocks. These only drive an entity
     * query rather than the block-breaking loop, so they are far cheaper than the crater radius
     * and can be allowed a much larger ceiling before anything needs clamping.
     */
    public static final double DEFAULT_MAX_BLAST_RADIUS = 512D;
    /** Cratering radius of a 1 kg TNT-equivalent charge, in blocks. See {@link ExplosionScaling}. */
    public static final double DEFAULT_CRATER_RADIUS_REFERENCE = 5.5D;
    /** Blast radius of a 1 kg TNT-equivalent charge, in blocks. See {@link ExplosionScaling}. */
    public static final double DEFAULT_BLAST_RADIUS_REFERENCE = 22.0D;

    private static final double MIN_REALISTIC_AIRCRAFT_REFERENCE_SPEED_SCALE = 0.05D;
    private static final double MAX_REALISTIC_AIRCRAFT_REFERENCE_SPEED_SCALE = 1.0D;
    private static final double MIN_REALISTIC_CLASS_SPEED_SCALE = 0.1D;
    private static final double MAX_REALISTIC_CLASS_SPEED_SCALE = 1.0D;
    private static final double MIN_HARD_SPEED_CAP_KMH = 1.0D;
    private static final double MAX_HARD_SPEED_CAP_KMH = 10000.0D;
    private static final double MIN_REALISTIC_AIRCRAFT_THROTTLE_RESPONSE = 1.0D;
    private static final double MAX_REALISTIC_AIRCRAFT_THROTTLE_RESPONSE = 5.0D;
    private static final double MIN_KNOCKBACK_REFERENCE_MASS_KG = 1.0D;
    private static final double MAX_KNOCKBACK_REFERENCE_MASS_KG = 1000000.0D;
    private static final double MIN_FALLBACK_MASS_TONS = 0.05D;
    private static final double MAX_FALLBACK_MASS_TONS = 100000.0D;

    private static final int DEFAULT_BULLET_TRACKING_RANGE = 128;
    private static final int DEFAULT_GRENADE_TRACKING_RANGE = 64;
    private static final int DEFAULT_DEPLOYED_GUN_TRACKING_RANGE = 64;
    private static final int DEFAULT_AA_GUN_TRACKING_RANGE = 128;

    private static final int MIN_ENTITY_TRACKING_RANGE = 1;
    private static final int MAX_ENTITY_TRACKING_RANGE = 4096;
    private static final String ENTITY_TRACKING_CONFIG_SECTION = "Entity Tracking Settings";

    public static final IntValue DRIVEABLE_TRACKING_RANGE;
    public static final IntValue FLAN_NPC_TRACKING_RANGE;
    public static final BooleanValue LOAD_CHUNKS_TO_SIMULATION_DISTANCE;

    private static final Supplier<Boolean> ADD_ALL_PAINTJOBS_TO_CREATIVE;
    private static final Supplier<Boolean> ADD_GUNPOWDER_RECIPE;
    private static final Supplier<Boolean> VALIDATE_CONTENT_REFERENCES_ON_WORLD_LOAD;
    private static final Supplier<String> DEFAULT_VEHICLE_ENGINE;
    private static final Supplier<String> DEFAULT_PLANE_ENGINE;
    private static final Supplier<String> DEFAULT_MECHA_ENGINE;
    private static final Supplier<Double> NAME_TAG_RENDER_RANGE;
    private static final Supplier<Double> NAME_TAG_SNEAK_RENDER_RANGE;
    private static final Supplier<Integer> NOTICE_SPAWN_KILL_TIME;

    private static final BooleanValue DISABLE_CROSSHAIR_FOR_GUNS;
    private static final BooleanValue DISABLE_CROSSHAIR_WHILE_SCOPED;
    private static final BooleanValue ALLOW_GUN_CROSSHAIR_OVERRIDE;
    private static final BooleanValue PARACHUTES_CAN_BE_HIT;
    private static final BooleanValue EXPLOSIONS_BREAK_BLOCKS;
    private static final Supplier<Boolean> FORCE_NEW_EXPLOSIONS_BREAK_BLOCKS;
    private static final BooleanValue FLAN_EXPLOSIONS_DROP_BLOCKS;
    private static final Supplier<Integer> BONUS_REGEN_AMOUNT;
    private static final Supplier<Integer> BONUS_REGEN_TICK_DELAY;
    private static final Supplier<Integer> BONUS_REGEN_FOOD_LIMIT;
    private static final Supplier<Double> MAX_PLAYER_HEALTH;
    private static final Supplier<Boolean> ENABLE_KILL_MESSAGES;
    private static final BooleanValue SHOW_BOT_KILLS_IN_KILL_FEED;
    private static final Supplier<Boolean> SHOW_DISTANCE_IN_KILL_MESSAGE;
    private static final Supplier<Integer> BULLET_SNAPSHOT_MIN;
    private static final Supplier<Integer> BULLET_SNAPSHOT_DIVISOR;
    private static final Supplier<Integer> BULLET_TRACKING_RANGE;
    private static final Supplier<Integer> GRENADE_TRACKING_RANGE;
    private static final Supplier<Integer> DEPLOYED_GUN_TRACKING_RANGE;
    private static final Supplier<Integer> AA_GUN_TRACKING_RANGE;

    private static final Supplier<Double> HEADSHOT_DAMAGE_MODIFIER;
    private static final Supplier<Double> CHESTSHOT_DAMAGE_MODIFIER;
    private static final Supplier<Double> ARMSHOT_DAMAGE_MODIFIER;
    private static final Supplier<Double> LEGSHOT_MODIFIER;
    private static final BooleanValue SPLIT_HEAD_AND_TORSO_HITBOXES;
    private static final Supplier<Double> FACESHOT_DAMAGE_MODIFIER;
    private static final Supplier<Double> NAPESHOT_DAMAGE_MODIFIER;
    private static final Supplier<Double> BACKSHOT_DAMAGE_MODIFIER;
    private static final Supplier<Double> VEHICLE_WHEEL_SEAT_EXPLOSION_MODIFIER;
    private static final BooleanValue DRIVEABLE_COLLISIONS_BREAK_BLOCKS;
    private static final Supplier<Boolean> AUTO_REFILL_VEHICLE_AMMO;
    private static final Supplier<Boolean> GUNS_IN_DESTROYED_PARTS_WORK;
    private static final Supplier<Integer> DRIVEABLE_WRECK_LIFETIME;
    private static final Supplier<Double> DRIVEABLE_MELEE_DAMAGE_THRESHOLD;

    private static final Supplier<EnumSpeciesChanges> SPECIES_CHANGES;
    private static final Supplier<EnumFreeSpeciesArmor> FREE_SPECIES_ARMOR;
    private static final ConfigValue<List<? extends String>> SKIN_HOSTS;

    private static final Supplier<EnumBreakableArmor> BREAKABLE_ARMOR;
    private static final Supplier<Integer> DEFAULT_ARMOR_DURABILITY;
    private static final Supplier<Integer> DEFAULT_ARMOR_ENCHANTABILITY;
    private static final Supplier<Boolean> FORCE_DEFENSE_AS_MODERN_ARMOR;
    private static final Supplier<Integer> AMBIENT_MOB_ARMOR_SPAWN_RATE;
    private static final Supplier<Integer> AMBIENT_MOB_ARMOR_DROP_RATE;
    private static final Supplier<Integer> AMBIENT_MOB_ARMOR_DROP_DURABILITY_MIN;
    private static final Supplier<Integer> AMBIENT_MOB_ARMOR_DROP_DURABILITY_MAX;
    private static final Supplier<Integer> PILLAGER_GUN_SPAWN_RATE;
    private static final Supplier<Boolean> ADD_CHEST_LOOT;

    private static final Supplier<Boolean> GUNS_ALWAYS_USABLE_BY_PLAYERS_IN_CREATIVE_MODE;
    private static final Supplier<Boolean> FORCE_ALLOW_ALL_ATTACHMENTS;
    private static final Supplier<Boolean> DISABLE_DUAL_WIELDING;
    private static final Supplier<Boolean> RELOAD_ON_EMPTY_FIRE;
    private static final Supplier<Boolean> GUN_DEV_MODE;
    private static final Supplier<Double> GUN_DAMAGE_MODIFIER;
    private static final Supplier<Double> GUN_RECOIL_MODIFIER;
    private static final Supplier<Double> GUN_HIT_KNOCKBACK_MODIFIER;
    private static final Supplier<Double> GUN_SHOOTER_KNOCKBACK_MODIFIER;
    private static final Supplier<Double> GUN_DISPERSION_MODIFIER;
    private static final Supplier<Double> GUN_ACCURACY_SPREAD_MODIFIER;
    private static final Supplier<Double> DEFAULT_ADS_SPREAD_MULTIPLIER;
    private static final Supplier<Double> DEFAULT_ADS_SPREAD_MULTIPLIER_SHOTGUN;
    private static final Supplier<Boolean> CANCEL_RELOAD_ON_WEAPON_SWITCH;
    private static final Supplier<Boolean> COMBINE_AMMO_ON_RELOAD;
    private static final Supplier<Boolean> AMMO_TO_UPPER_INVENTORY_ON_RELOAD;
    private static final Supplier<Boolean> PREFER_OFFHAND_AMMO_ON_RELOAD;
    private static final Supplier<Boolean> REALISTIC_RECOIL;
    private static final Supplier<Boolean> ENABLE_SIGHT_DOWNWARD_MOVEMENT;
    private static final Supplier<Boolean> DISABLE_SPRINT_HIP_FIRE_BY_DEFAULT;
    private static final Supplier<Boolean> MUZZLE_FLASH_PARTICLES_DEFAULT;
    private static final EnumValue<EnumPlayerAimPose> PLAYER_AIM_POSE;
    private static final EnumValue<EnumEntityAimPose> ENTITY_AIM_POSE;
    private static final BooleanValue ALLOW_PRONE;
    private static final BooleanValue STARTER_KIT;
    private static final ConfigValue<List<? extends String>> STARTER_KIT_ITEMS;

    private static final BooleanValue BULLET_FLYBY_SOUNDS;
    private static final DoubleValue BULLET_FLYBY_RANGE_MULTIPLIER;
    private static final BooleanValue VEHICLE_SCREEN_SHAKE;
    private static final BooleanValue GUN_SCREEN_SHAKE;
    private static final BooleanValue EXPLOSION_SCREEN_SHAKE;
    private static final DoubleValue EXPLOSION_SHAKE_INTENSITY;
    private static final DoubleValue EXPLOSION_SHAKE_DURATION;
    private static final DoubleValue SUPPRESSION_DURATION;
    private static final DoubleValue SUPPRESSION_CAMERA_ROLL;
    private static final DoubleValue SUPPRESSION_VIGNETTE;
    private static final BooleanValue NEAR_MISS_SUPPRESSION;
    private static final DoubleValue SUPPRESSION_RANGE_MULTIPLIER;
    private static final DoubleValue SUPPRESSION_INTENSITY;
    private static final BooleanValue SUPPRESSION_AFFECTS_RIDERS;
    private static final BooleanValue SHOOTABLES_CAN_BREAK_GLASS;
    private static final Supplier<Double> NEW_DAMAGE_SYSTEM_DAMAGE_REFERENCE;
    private static final Supplier<Double> NEW_DAMAGE_SYSTEM_EXPLOSIVE_DAMAGE_REFERENCE;
    private static final Supplier<Double> NEW_DAMAGE_SYSTEM_EXPLOSIVE_POWER_REFERENCE;
    private static final Supplier<Double> NEW_DAMAGE_SYSTEM_EXPLOSIVE_RADIUS_REFERENCE;
    private static final Supplier<Double> NEW_DAMAGE_SYSTEM_BLAST_RADIUS_REFERENCE;
    private static final Supplier<Double> NEW_DAMAGE_SYSTEM_BLAST_FALLOFF_SHARPNESS;
    private static final Supplier<Integer> SHOOTABLE_DEFAULT_RESPAWN_TIME;
    private static final Supplier<Boolean> SHOOTABLE_PROXIMITY_TRIGGER_FRIENDLY_FIRE;
    private static final Supplier<Double> LOCK_ON_RANGE;
    private static final Supplier<Integer> RICOCHET_SPARK_COUNT;
    private static final Supplier<Boolean> PROJECTILE_CHUNK_LOADING;
    private static final Supplier<Boolean> REALISTIC_PROJECTILE_DRAG;
    private static final Supplier<Double> PROJECTILE_DRAG_SCALE;
    private static final Supplier<Integer> PROJECTILE_CHUNK_TICKETS_PER_PLAYER;
    private static final Supplier<Integer> PROJECTILE_CHUNK_TICKETS_PER_SERVER;
    private static final Supplier<Integer> PROJECTILE_CHUNK_LOADING_DISTANCE;
    private static final Supplier<Integer> FLAK_PARTICLES_RANGE;
    private static final Supplier<Double> ENTITY_HIT_PARTICLE_RANGE;
    private static final Supplier<Double> BLOCK_HIT_PARTICLE_RANGE;
    private static final Supplier<Integer> SMOKE_PARTICLES_COUNT;
    private static final Supplier<Double> SMOKE_PARTICLES_RANGE;

    private static final DoubleValue RELOAD_SOUND_RANGE;
    private static final DoubleValue GUN_ACTION_SOUND_RANGE;
    private static final DoubleValue MELEE_SOUND_RANGE;
    private static final DoubleValue GRENADE_THROW_SOUND_RANGE;
    private static final DoubleValue GUN_LOCK_ON_SOUND_RANGE;
    private static final DoubleValue GUN_FIRE_SOUND_RANGE;
    private static final DoubleValue EXPLOSION_SOUND_RANGE;
    private static final DoubleValue VEHICLE_SOUND_RANGE;
    private static final DoubleValue PLANE_SOUND_RANGE;
    private static final DoubleValue VEHICLE_UTILITY_SOUND_RANGE;
    private static final DoubleValue VEHICLE_FLARE_SOUND_RANGE;
    private static final DoubleValue VEHICLE_LOCK_ON_SOUND_RANGE;
    private static final DoubleValue VEHICLE_LOCKED_ON_SOUND_RANGE;
    private static final DoubleValue BULLET_HIT_SOUND_RANGE;
    private static final DoubleValue GRENADE_STICK_SOUND_RANGE;
    private static final DoubleValue GRENADE_FLASH_SOUND_RANGE;
    private static final BooleanValue OVERRIDE_PACK_SOUND_RANGES;

    private static final Supplier<Boolean> USE_NEW_PENETRATION_SYSTEM;
    private static final Supplier<Boolean> ENABLE_BLOCK_PENETRATION;
    private static final Supplier<Double> BLOCK_PENETRATION_MODIFIER;
    private static final Supplier<Double> KINETIC_PENETRATION_REFERENCE;

    // Builder#defineList imposes this wildcard type.
    @SuppressWarnings("java:S4968")
    private static final Supplier<List<? extends String>> PENETRABLE_BLOCKS_RAW;
    // Builder#defineList imposes this wildcard type.
    @SuppressWarnings("java:S4968")
    private static final Supplier<List<? extends String>> FLUID_FUELS_RAW;
    /**
     * BuildCraft's refined fuels carry roughly twice the energy of the crude oil they come
     * from, the same ratio 1.7.10 used: one bucket of oil is worth a Fuel Can, one of fuel two.
     */
    private static final List<String> DEFAULT_FLUID_FUELS = List.of("buildcraftenergy:oil*; 1000", "buildcraftenergy:fuel*; 2000");

    private static final Supplier<Boolean> FOREIGN_WEAPONS_MEET_VEHICLE_ARMOR;
    private static final Supplier<Boolean> SUPERB_WARFARE_VEHICLE_DAMAGE_TYPES;
    private static final Supplier<Boolean> MOD_COMPATIBILITY_MAPPINGS;
    private static final Supplier<Boolean> MIRROR_TEAMS_TO_SCOREBOARD;
    private static final Supplier<Boolean> CLASS_ATTACHMENT_CHOICE;
    private static final Supplier<Boolean> CLASS_SPECIES_CHOICE;
    private static final Supplier<Integer> ABILITY_SLOTS;
    private static final Supplier<Double> ABILITY_ENERGY_COST_MULTIPLIER;
    private static final Supplier<Double> ABILITY_ENERGY_REFILL_MULTIPLIER;
    private static final Supplier<Double> ABILITY_COOLDOWN_MULTIPLIER;
    private static final Supplier<Boolean> LOSE_ABILITY_LEVELS_ON_DEATH;
    private static final Supplier<Boolean> ABILITY_STORMS;
    private static final Supplier<Double> ABILITY_POINTS_MULTIPLIER;
    private static final Supplier<Double> SUPERB_WARFARE_ARMOR_PIERCING_PENETRATION;
    private static final Supplier<Double> SUPERB_WARFARE_SHELL_PENETRATION;
    private static final Supplier<Double> FOREIGN_WEAPON_PENETRATION_PER_DAMAGE;
    private static final Supplier<Double> FOREIGN_WEAPON_VEHICLE_DAMAGE_MULTIPLIER;
    // Builder#defineList imposes this wildcard type.
    @SuppressWarnings("java:S4968")
    private static final Supplier<List<? extends String>> FOREIGN_HITSCAN_WEAPONS;
    /** Point Blank fires hitscan shots that arrive as an ordinary player attack. */
    private static final List<String> DEFAULT_FOREIGN_HITSCAN_WEAPONS = List.of("pointblank:*");

    private static final Supplier<Boolean> ENABLE_DIGITAL_AMMO_SYSTEM;
    private static final Supplier<Integer> DIGITAL_AMMO_DEFAULT_AMOUNT;
    private static final Supplier<Integer> DIGITAL_AMMO_MAX_AMOUNT;
    private static final Supplier<Integer> DIGITAL_AMMO_NUM_TYPES;
    // Builder#defineList imposes this wildcard type.
    @SuppressWarnings("java:S4968")
    private static final Supplier<List<? extends String>> DIGITAL_AMMO_SUPPLY_BLOCKS;
    private static final Supplier<Integer> DIGITAL_AMMO_SUPPLY_AMOUNT;

    private static final Supplier<Boolean> FORCE_LEGACY_PLANE_PHYSICS;
    // Builder#defineList imposes this wildcard type.
    @SuppressWarnings("java:S4968")
    private static final ConfigValue<List<? extends String>> DIMENSION_GRAVITY_FACTORS;
    // Builder#defineList imposes this wildcard type.
    @SuppressWarnings("java:S4968")
    private static final ConfigValue<List<? extends String>> DIMENSION_DRAG_FACTORS;
    private static final Supplier<Boolean> FORCE_LEGACY_VEHICLE_PHYSICS;
    private static final Supplier<Boolean> ENABLE_SURFACE_TRACTION;
    private static final Supplier<Boolean> ENABLE_AIRCRAFT_ROLL_SELF_LEVELING;
    private static final Supplier<Boolean> ENABLE_REALISTIC_AIRCRAFT_DAMAGE;
    private static final Supplier<Boolean> ENABLE_AMMO_DETONATION;
    private static final Supplier<Integer> AMMO_FIRE_WARNING_SECONDS;
    private static final Supplier<Integer> VEHICLE_FIRE_EXTINGUISHERS;
    private static final Supplier<Double> AIR_BRAKE_EFFECTIVENESS;
    private static final Supplier<Double> AIR_BRAKE_ASSIST_DECELERATION;
    private static final Supplier<Double> AIR_BRAKE_ASSIST_REFERENCE_SPEED_KMH;
    private static final Supplier<Double> LANDING_FLAP_DRAG_EFFECTIVENESS;
    private static final Supplier<Double> LANDING_FLAP_ASSIST_DECELERATION;
    private static final Supplier<Double> LANDING_FLAP_GEAR_DRAG_MULTIPLIER;
    private static final Supplier<Boolean> ENABLE_AFTERBURNERS;
    private static final Supplier<Double> AFTERBURNER_JET_DRY_THRUST_RATIO;
    private static final Supplier<Double> AFTERBURNER_PISTON_DRY_POWER_RATIO;
    private static final Supplier<Double> AFTERBURNER_THROTTLE_DETENT;
    private static final Supplier<Double> AFTERBURNER_SPOOL_SECONDS;
    private static final Supplier<Double> AFTERBURNER_FUEL_MULTIPLIER;
    private static final Supplier<Double> REALISTIC_AIRCRAFT_REFERENCE_SPEED_SCALE;
    private static final Supplier<Double> REALISTIC_AIRCRAFT_THROTTLE_RESPONSE;
    private static final Supplier<Double> REALISTIC_PLANE_SPEED_SCALE;
    private static final Supplier<Double> REALISTIC_GROUND_VEHICLE_SPEED_SCALE;
    private static final Supplier<Double> VEHICLE_THROTTLE_DECAY_MULTIPLIER;
    private static final Supplier<Double> MAX_PLANE_SPEED_KMH;
    private static final Supplier<Double> MAX_VEHICLE_SPEED_KMH;
    private static final Supplier<Boolean> AUTOPILOT;
    private static final Supplier<Integer> AUTOPILOT_SEARCH_RADIUS;
    private static final Supplier<Boolean> FORCE_LEGACY_VEHICLE_KNOCKBACK;
    private static final Supplier<Double> VEHICLE_KNOCKBACK_REFERENCE_MASS_KG;
    private static final Supplier<Double> FALLBACK_GROUND_VEHICLE_MASS_TONS;
    private static final Supplier<Double> FALLBACK_AIRCRAFT_MASS_TONS;
    private static final Supplier<Double> FALLBACK_AA_GUN_MASS_TONS;
    private static final Supplier<Double> REALISTIC_VEHICLE_HEALTH_SCALE;
    private static final Supplier<Double> MAX_ARMOR_IMPACT_ANGLE_DEG;
    private static final Supplier<Double> ARMORED_BLAST_RESISTANCE_KPA_PER_MM;
    private static final Supplier<Double> MINIMUM_BLAST_DISTANCE_METERS;
    private static final Supplier<Double> MAX_EXPLOSION_RADIUS;
    private static final Supplier<Double> MAX_BLAST_RADIUS;
    private static final Supplier<Double> HEAT_DAMAGE_REFERENCE;
    private static final Supplier<Double> HEAT_CREW_SPALL_DAMAGE;
    private static final Supplier<Double> EXPLOSION_PARTICLE_RANGE;

    private static final Supplier<Boolean> DISTANT_CONTACTS_ENABLED;
    private static final Supplier<Double> DISTANT_CONTACT_RANGE;
    private static final Supplier<Integer> DISTANT_CONTACT_UPDATE_INTERVAL;
    private static final Supplier<Integer> DISTANT_CONTACT_MAX_COUNT;
    private static final Supplier<Double> DISTANT_EXPLOSION_RANGE;
    private static final Supplier<Double> DISTANT_EXPLOSION_MIN_RADIUS;

    private static final Supplier<Boolean> ENCHANTMENT_MODULE_ENABLED;

    /** Config section holding every sound range; each of its entries is a range in blocks that also sets loudness. */
    private static final String SOUND_SETTINGS_SECTION = "Sound Settings";

    private static final Builder builder = new Builder();
    private static final AtomicReference<CommonConfigSnapshot> instance = new AtomicReference<>();
    private static final AtomicReference<DimensionFactors> localDimensionFactors = new AtomicReference<>(DimensionFactors.EMPTY);
    private static final AtomicReference<ServerConfigSnapshot> serverOverride = new AtomicReference<>();
    private static final AtomicReference<EntityTrackingRanges> earlyEntityTrackingRanges = new AtomicReference<>();

    private record DimensionFactors(Map<ResourceLocation, Double> gravity, Map<ResourceLocation, Double> drag)
    {
        private static final DimensionFactors EMPTY = new DimensionFactors(Map.of(), Map.of());
    }

    private record ServerConfigSnapshot(CommonConfigSnapshot config, DimensionFactors dimensionFactors)
    {}

    static
    {
        builder.push("General Settings");
        FORCE_UNCENSORED_CONTENT = builder.comment("Require uncensored names and textures for connected clients without changing their saved preference.").define("forceUncensoredContent", false);
        UNCENSORED_CONTENT_BY_DEFAULT = builder.comment("Turn uncensored names and textures on for connected clients while letting each player turn them off for the session.", "Ignored when forceUncensoredContent is enabled.").define("uncensoredContentByDefault", false);
        ADD_ALL_PAINTJOBS_TO_CREATIVE = builder.comment("Whether all paintjobs should appear in creative").define("addAllPaintjobsToCreative", true);
        ADD_GUNPOWDER_RECIPE = builder.comment("Add a shapeless recipe for gunpowder using three charcoal and one glowstone dust.", "Changes take effect after restarting or reloading server data.")
            .define("addGunpowderRecipe", true);
        VALIDATE_CONTENT_REFERENCES_ON_WORLD_LOAD = builder.comment("Force selected content references to resolve once when a server world loads.",
            "Disabled by default because normal gameplay resolves these lazily.", "Enable this while developing content packs or modpacks to log unresolved recipes and Box outputs at startup.")
            .define("validateContentReferencesOnWorldLoad", false);
        DEFAULT_VEHICLE_ENGINE = builder.comment("Optional default vehicle engine item shortname or item ID. Empty uses automatic selection.").define("defaultVehicleEngine", "");
        DEFAULT_PLANE_ENGINE = builder.comment("Optional default plane engine item shortname or item ID. Empty uses automatic selection.").define("defaultPlaneEngine", "");
        DEFAULT_MECHA_ENGINE = builder.comment("Optional default mecha engine item shortname or item ID. Empty uses automatic selection.").define("defaultMechaEngine", "");
        NAME_TAG_RENDER_RANGE = builder.comment("Maximum distance in blocks from which living-entity name tags can be seen.").defineInRange("nameTagRenderRange", 64D, 0D, 1000D);
        NAME_TAG_SNEAK_RENDER_RANGE = builder.comment("Maximum distance in blocks from which sneaking living-entity name tags can be seen.").defineInRange("nameTagSneakRenderRange", 32D, 0D, 1000D);
        NOTICE_SPAWN_KILL_TIME = builder.comment("Warn in the server log when a Flan bullet or grenade explosion kills a player younger than this many seconds.",
            "Set to 0 to disable the spawn-kill warning. Detailed explosion-kill audit records are still written.").defineInRange("noticeSpawnKillTime", 10, 0, 600);
        DISABLE_CROSSHAIR_FOR_GUNS = builder.comment("Disables crosshair for guns except melee weapons").define("disableCrosshairForGuns", false);
        DISABLE_CROSSHAIR_WHILE_SCOPED = builder.comment("""
            Hide the vanilla crosshair while aiming down a gun's sights or scope in multiplayer.
            When true, clients cannot enable the scoped crosshair. When false, each client's
            showCrosshairWhileScoped preference applies; other crosshair restrictions still apply.
            Private singleplayer worlds always use the client preference. Open-to-LAN worlds
            follow this server setting for both the host and joining players.
            """).define("disableCrosshairWhileScoped", true);
        ALLOW_GUN_CROSSHAIR_OVERRIDE = builder.comment("Let a gun definition with ShowCrosshair false hide the crosshair. When false, only the crosshair settings decide.").define("allowGunCrosshairOverride", false);
        PARACHUTES_CAN_BE_HIT = builder.comment("Whether direct hits can collapse open parachutes, for both players and NPCs. Explosions never collapse them.").define("parachutesCanBeHit", false);
        EXPLOSIONS_BREAK_BLOCKS = builder.comment("Whether explosions can break blocks").define("explosionBreakBlocks", true);
        FORCE_NEW_EXPLOSIONS_BREAK_BLOCKS = builder.comment("Force shootables using the new explosion system to break blocks, ignoring their ExplosionBreaksBlocks property.",
            "The teams rule and explosionBreakBlocks remain higher-priority global gates.").define("forceNewExplosionsBreakBlocks", true);
        FLAN_EXPLOSIONS_DROP_BLOCKS = builder.comment("Whether blocks broken by Flan's Mod explosions should drop items. Off by default: ordnance obliterates blocks rather than harvesting them.")
            .define("flanExplosionsDropBlocks", false);
        BONUS_REGEN_AMOUNT = builder.comment("Allows you to increase health regen, best used alongside increased max health").defineInRange("bonusRegenAmount", 0, 0, 1000);
        BONUS_REGEN_TICK_DELAY = builder.comment("Number of ticks between heals, vanilla is 80").defineInRange("bonusRegenTickDelay", 80, 0, 1000);
        BONUS_REGEN_FOOD_LIMIT = builder.comment("Amount of food required to activate this regen, vanilla is 18").defineInRange("bonusRegenFoodLimit", 18, 0, 20);
        MAX_PLAYER_HEALTH = builder
            .comment("Base maximum health of every player, applied when they log in or respawn (20 = 10 hearts, the vanilla value).", "Best used together with the bonus regeneration settings.")
            .defineInRange("maxPlayerHealth", DEFAULT_MAX_PLAYER_HEALTH, 0.5D, 100D);
        ENABLE_KILL_MESSAGES = builder.comment("Announce kills made with Flan's weapons and destroyed vehicles in the kill feed, and those kills in a Flan's Mod death message.",
            "When disabled, the kill feed stays empty and deaths use the plain vanilla-style death messages.").define("enableKillMessages", true);
        SHOW_BOT_KILLS_IN_KILL_FEED = builder.comment("Include kills where neither the killer nor the victim is a player in the battle kill feed.",
            "When false, only kills involving a player as killer or victim appear. Requires enableKillMessages.").define("showBotKillsInKillFeed", true);
        ADD_CHEST_LOOT = builder.comment("Add content-pack items to vanilla structure chest loot (mineshafts, weaponsmiths, desert pyramids, Nether fortresses, End cities, Lost Cities).",
            "Applies when loot tables load: on world start or /reload.").define("addChestLoot", true);
        SHOW_DISTANCE_IN_KILL_MESSAGE = builder.comment("Include the distance between the killer and the victim in Flan's Mod death messages.").define("showDistanceInKillMessage", true);
        builder.pop();

        builder.push(SECTION_TEAMS);
        TEAMS_SPAWN_VEHICLES_WITH_FUEL = builder.comment("Fill the fuel tank of driveables created by Teams vehicle spawners. Does not affect manually placed vehicles.")
            .define("teamsSpawnVehiclesWithFuel", true);
        TEAMS_SPAWN_VEHICLE_AMMO = builder
            .comment("Load default ammunition into Teams-spawned driveables' weapon slots and supply this many spare ammunition items per default type in free cargo slots.",
                "Magazines are supplied full. Reserves are limited by cargo space and item stack limits; existing cargo is preserved. Set to 0 to disable all starting ammunition provisioning.")
            .defineInRange("teamsSpawnVehicleAmmo", 32, 0, 64);
        DEFAULT_FLAGPOLE_HEIGHT_VALUE = builder
            .comment("Default pole height in blocks for Teams bases and capture points, including existing poles without a saved height.",
                "Each pole keeps its height once saved; edit individual heights with the ownership stick.")
            .defineInRange("defaultFlagpoleHeight", DEFAULT_FLAGPOLE_HEIGHT, MIN_FLAGPOLE_HEIGHT, MAX_FLAGPOLE_HEIGHT);
        BULLET_SNAPSHOT_MIN = builder.comment("Lag compensation: extra ticks every player's shot rewinds its targets by, before the shooter's ping is considered.",
            "A shot tests players and NPCs where they were bulletSnapshotMin + ping / bulletSnapshotDivisor + 3 ticks ago, the 3 being the client's movement smoothing.",
            "Can also be changed in game with /teams admin bltss.").defineInRange("bulletSnapshotMin", 0, 0, 100);
        BULLET_SNAPSHOT_DIVISOR = builder.comment("Lag compensation: milliseconds of shooter ping per additional snapshot of rewind. 0 ignores the shooter's ping.")
            .defineInRange("bulletSnapshotDivisor", 50, 0, 1000);
        builder.pop();

        builder.push(ENTITY_TRACKING_CONFIG_SECTION);
        DRIVEABLE_TRACKING_RANGE = builder
            .comment("Live server-side tracking range in blocks for driveables, their seats/wheels and their crews. Not capped by the server view distance, so clients can draw driveables beyond their loaded chunks; tracking scaling still applies. No restart required.")
            .defineInRange("driveableTrackingRange", 512, 16, 512);
        FLAN_NPC_TRACKING_RANGE = builder.comment(
            "Live server-side tracking range in blocks for Flan-model NPCs and explicitly opted-in soldiers. Requires the NPC module. Server view distance and tracking scaling still apply. No restart required.")
            .defineInRange("flanNpcTrackingRange", 256, 16, 512);
        LOAD_CHUNKS_TO_SIMULATION_DISTANCE = builder.comment(
            "Load and tick chunks out to the simulation distance when it exceeds the view distance, as the simulation distance setting suggests; vanilla only loads chunks within the view distance. Chunks beyond the view distance are not sent to clients, so their terrain costs no client rendering, but driveables and their crews in them stay tracked and drawn up to the driveable tracking range. In singleplayer the view distance is the client render distance. Costs server memory and tick time for the extra chunks. No restart required.")
            .define("loadChunksToSimulationDistance", true);
        BULLET_TRACKING_RANGE = builder.comment("Server-side tracking range in blocks for bullets. Requires restart because entity types are registered during startup.")
            .defineInRange("bulletTrackingRange", DEFAULT_BULLET_TRACKING_RANGE, MIN_ENTITY_TRACKING_RANGE, MAX_ENTITY_TRACKING_RANGE);
        GRENADE_TRACKING_RANGE = builder.comment("Server-side tracking range in blocks for grenades. Requires restart because entity types are registered during startup.")
            .defineInRange("grenadeTrackingRange", DEFAULT_GRENADE_TRACKING_RANGE, MIN_ENTITY_TRACKING_RANGE, MAX_ENTITY_TRACKING_RANGE);
        DEPLOYED_GUN_TRACKING_RANGE = builder.comment("Server-side tracking range in blocks for deployed guns. Requires restart because entity types are registered during startup.")
            .defineInRange("deployedGunTrackingRange", DEFAULT_DEPLOYED_GUN_TRACKING_RANGE, MIN_ENTITY_TRACKING_RANGE, MAX_ENTITY_TRACKING_RANGE);
        AA_GUN_TRACKING_RANGE = builder.comment("Server-side tracking range in blocks for AA guns. Requires restart because entity types are registered during startup.")
            .defineInRange("aaGunTrackingRange", DEFAULT_AA_GUN_TRACKING_RANGE, MIN_ENTITY_TRACKING_RANGE, MAX_ENTITY_TRACKING_RANGE);
        builder.pop();

        builder.push("Damage Settings");
        HEADSHOT_DAMAGE_MODIFIER = builder.comment("All headshot damage will be modified by this amount").defineInRange("headshotDamageModifier", 2.0, 0.0, 1000.0);
        CHESTSHOT_DAMAGE_MODIFIER = builder.comment("All chest shot damage will be modified by this amount").defineInRange("chestshotDamageModifier", 1.0, 0.0, 1000.0);
        ARMSHOT_DAMAGE_MODIFIER = builder.comment("All arm shot damage will be modified by this amount").defineInRange("armshotDamageModifier", 0.7, 0.0, 1000.0);
        LEGSHOT_MODIFIER = builder.comment("All leg shot damage will be modified by this amount").defineInRange("legshotModifier", 0.8, 0.0, 1000.0);
        SPLIT_HEAD_AND_TORSO_HITBOXES = builder
            .comment("Split the head and torso hitboxes of players and humanoid NPCs as in the Labjac Edition: the head into cranium, face and nape, the torso into front and back.",
                "Per-zone body armour then protects the box that was actually struck instead of guessing the zone from the round's direction.",
                "The cranium uses headshotDamageModifier and the front of the torso chestshotDamageModifier; the face, nape and back have modifiers of their own.",
                "Disabled by default.")
            .define("splitHeadAndTorsoHitboxes", false);
        FACESHOT_DAMAGE_MODIFIER = builder.comment("Face hit damage will be modified by this amount when splitHeadAndTorsoHitboxes is enabled")
            .defineInRange("faceshotDamageModifier", 1.5, 0.0, 1000.0);
        NAPESHOT_DAMAGE_MODIFIER = builder.comment("Nape (back of the neck) hit damage will be modified by this amount when splitHeadAndTorsoHitboxes is enabled")
            .defineInRange("napeshotDamageModifier", 3.5, 0.0, 1000.0);
        BACKSHOT_DAMAGE_MODIFIER = builder.comment("Back hit damage will be modified by this amount when splitHeadAndTorsoHitboxes is enabled")
            .defineInRange("backshotDamageModifier", 1.0, 0.0, 1000.0);
        VEHICLE_WHEEL_SEAT_EXPLOSION_MODIFIER = builder.comment("Proportion of damage from an explosion when it has hit a wheel or seat").defineInRange("vehicleWheelSeatExplosionModifier", 1.0, 0.0,
            1.0);
        DRIVEABLE_COLLISIONS_BREAK_BLOCKS = builder
            .comment("Whether driveables may destroy blocks when collision points strike them.", "Disabled by default so aircraft crashes damage the aircraft without altering terrain.")
            .define("driveableCollisionsBreakBlocks", false);
        AUTO_REFILL_VEHICLE_AMMO = builder.comment("Whether an emptied gun, shell, missile or bomb slot of a driveable is reloaded with one more item",
            "of the same ammunition, taken from the driveable's cargo first and then from the driver's inventory.").define("autoRefillVehicleAmmo", true);
        GUNS_IN_DESTROYED_PARTS_WORK = builder.comment("Whether an occupied passenger gun remains usable when the driveable part supporting its seat is destroyed.",
            "Disabled by default. Destroyed seats still cannot be newly occupied.").define("gunsInDestroyedPartsWork", false);
        DRIVEABLE_WRECK_LIFETIME = builder
            .comment("Seconds a destroyed driveable stays as a burning wreck before it is removed. Wrecks cannot be driven, keep their collision and burn out over time.",
                "The scorch mark under a wreck lasts as long as the wreck and fades when it is broken up or removed.", "0 removes destroyed driveables at once, as before.")
            .defineInRange("driveableWreckLifetime", 300, 0, 3600);
        DRIVEABLE_MELEE_DAMAGE_THRESHOLD = builder.comment("Minimum melee damage in health points for driveables and NPC driveable models. Weaker hits are ignored; qualifying hits apply in full.",
            "Compared after Flan weapon vehicle modifiers, before armor and resistances. 0 disables the threshold.",
            "Content packs may override this with MeleeDamageThreshold; NPCs may override their model's threshold.").defineInRange("driveableMeleeDamageThreshold", 10D, 0D, 100_000D);
        builder.pop();

        builder.push("Armor Settings");
        BREAKABLE_ARMOR = builder.comment("UNBREAKABLE = No armor breaks, ALL_BREAKABLE = All armor uses default durability, CONTENT_PACK = Use each armor definition.",
            "Legacy numeric values 0, 1 and 2 are also accepted. Can also be changed in game with /armorBreaking.").defineEnum("breakableArmor", EnumBreakableArmor.CONTENT_PACK, EnumGetMethod.ORDINAL_OR_NAME_IGNORECASE,
                // validate accepts null, which would leave a missing entry out of the file and get the file corrected on every start
                value -> value != null && EnumGetMethod.ORDINAL_OR_NAME_IGNORECASE.validate(value, EnumBreakableArmor.class));
        DEFAULT_ARMOR_DURABILITY = builder.comment("Default durability if breakableArmor = ALL_BREAKABLE").defineInRange("defaultArmorDurability", 500, 1, Integer.MAX_VALUE);
        DEFAULT_ARMOR_ENCHANTABILITY = builder.comment("The quality of enchantments received for the same level of XP 0=UnEnchantable 25=Gold armor").defineInRange("defaultArmorEnchantability", 0, 0,
            Integer.MAX_VALUE);
        FORCE_DEFENSE_AS_MODERN_ARMOR = builder.comment("Force Defence / Defense values to be interpreted as vanilla Minecraft armor points instead of legacy ratio-based armor reduction.",
            "DamageReduction and OtherDefence always remain legacy ratio-based values.").define("forceDefenseAsModernArmor", false);
        AMBIENT_MOB_ARMOR_SPAWN_RATE = builder.comment("Percentage chance for naturally spawning zombies and skeletons to receive armor from loaded Flan content packs or team outfits.")
            .defineInRange("ambientMobArmorSpawnRate", 20, 0, 100);
        AMBIENT_MOB_ARMOR_DROP_RATE = builder.comment("Percentage chance for each armor piece worn by ambient armored mobs to drop on death. 0 disables the drops.")
            .defineInRange("ambientMobArmorDropRate", 100, 0, 100);
        AMBIENT_MOB_ARMOR_DROP_DURABILITY_MIN = builder.comment("Minimum durability left, in percent, on armor dropped by ambient armored mobs. Only affects armor that can break.")
            .defineInRange("ambientMobArmorDropDurabilityMin", 100, 1, 100);
        AMBIENT_MOB_ARMOR_DROP_DURABILITY_MAX = builder.comment("Maximum durability left, in percent, on armor dropped by ambient armored mobs. Only affects armor that can break.",
            "Each dropped piece rolls a value between the minimum and the maximum.").defineInRange("ambientMobArmorDropDurabilityMax", 100, 1, 100);
        builder.pop();

        builder.push("Species Settings");
        SPECIES_CHANGES = builder.comment("When players may change their species with /species or on the selection screen. Never during a Teams round.",
            "ANYTIME = At any time, AFTER_DEATH = Once after every death, FIRST_JOIN = Once, asked when joining for the first time,",
            "DISABLED = Only blocks such as a cloning machine, operators, classes and worn armor change a species.",
            "Operators and those blocks are never limited.").defineEnum("speciesChanges", EnumSpeciesChanges.ANYTIME);
        FREE_SPECIES_ARMOR = builder.comment("Who gets the armor of a species that is a worn armor, such as a droid, when choosing it. Everyone else has to carry the armor.",
            "CREATIVE_AND_OPERATORS = Players in creative mode or with the give command, EVERYONE = Every player, NOBODY = Everyone needs the item.")
            .defineEnum("freeSpeciesArmor", EnumFreeSpeciesArmor.CREATIVE_AND_OPERATORS);
        builder.comment("Sites players may use a skin from by its web address, for themselves and for NPCs, such as i.imgur.com. A site stands for those below it as well.",
            "Every player who sees such a skin downloads it, and the site then sees their IP address. So only list sites that no player runs themselves.",
            "\"*\" = Every site. An empty list = No skins from web addresses.");
        SKIN_HOSTS = ConfigSpecValues.defineList(builder, "skinHosts", SpeciesConfigSnapshot.DEFAULT_SKIN_HOSTS, () -> "i.imgur.com", SkinTexture::isHostEntry);
        builder.pop();

        builder.push("Gun Settings");
        PILLAGER_GUN_SPAWN_RATE = builder.comment("Percentage chance for a new outpost, patrol or raid pillager to carry a loaded Flan gun. 0 disables gun spawns.")
            .defineInRange("pillagerGunSpawnRate", 0, 0, 100);
        THROWN_GUN_DESPAWN_SECONDS = builder
            .comment("Default time in seconds before a recoverable thrown gun despawns while stuck in the ground. 0 disables despawning.",
                "Override per world with /thrownGunDespawn <seconds>, or use /thrownGunDespawn reset to restore this default.")
            .defineInRange("thrownGunDespawnSeconds", 300, 0, Integer.MAX_VALUE / 20);
        MAX_STUCK_THROWN_GUNS = builder
            .comment("How many thrown guns may stick in the ground of one dimension. Beyond that, the oldest ones nobody can pick up disappear first,",
                "such as those of NPCs with infinite ammunition. Recoverable ones count but are never removed by this limit. 0 disables the limit.")
            .defineInRange("maxStuckThrownGuns", 64, 0, 100000);
        GUNS_ALWAYS_USABLE_BY_PLAYERS_IN_CREATIVE_MODE = builder.comment("Guns will be always usable by players in creative mode, regardless of the parameter 'UsableByPlayers' in gun configs")
            .define("gunsAlwaysUsableByPlayersInCreativeMode", true);
        FORCE_ALLOW_ALL_ATTACHMENTS = builder.comment("Always allow all attachments on all guns, regardless of the 'AllowAllAttachments' value in gun configs.").define("forceAllowAllAttachments",
            false);
        DISABLE_DUAL_WIELDING = builder.comment("Treat all guns as two-handed, overriding the 'OneHanded' value in gun configs.").define("disableDualWielding", false);
        RELOAD_ON_EMPTY_FIRE = builder.comment("Automatically reload an empty gun when the player attempts to fire it. Disable to require the reload key.").define("reloadOnEmptyFire", true);
        GUN_DEV_MODE = builder.comment("Gun development mode: every player, in any game mode, can reload guns without carrying their ammunition.", "Meant for testing content packs.")
            .define("gunDevMode", false);
        GUN_DAMAGE_MODIFIER = builder.comment("All gun damage will be modified by this amount").defineInRange("gunDamageModifier", 1.0, 0.0, 100.0);
        GUN_RECOIL_MODIFIER = builder.comment("All gun recoil will be modified by this amount").defineInRange("gunRecoilModifier", 1.0, 0.0, 100.0);
        GUN_HIT_KNOCKBACK_MODIFIER = builder
            .comment("Multiplies the knockback that bullet hits give their targets, on top of each round's KnockbackModifier.", "0 disables bullet hit knockback, 1 is the default.")
            .defineInRange("gunHitKnockbackModifier", 1.0, 0.0, 100.0);
        GUN_SHOOTER_KNOCKBACK_MODIFIER = builder
            .comment("Multiplies the push-back a gun's Knockback gives its shooter when firing. This is not recoil.", "0 disables the push-back, 1 is the default.",
                "Mobs and NPCs are never pushed by their own guns.")
            .defineInRange("gunShooterKnockbackModifier", 1.0, 0.0, 100.0);
        GUN_DISPERSION_MODIFIER = builder.comment("All gun dispersion will be modified by this amount (only applies to 'Dispersion')").defineInRange("gunDispersionModifier", 1.0, 0.0, 100.0);
        GUN_ACCURACY_SPREAD_MODIFIER = builder.comment("All gun accuracy / spread will be modified by this amount (applies to 'Accuracy' and 'Spread')").defineInRange("gunAccuracySpreadModifier", 1.0,
            0.0, 100.0);
        DEFAULT_ADS_SPREAD_MULTIPLIER = builder.comment("Modifier for spread when the player is aiming.").defineInRange("defaultADSSpreadMultiplier", 0.2, 0.0, 10.0);
        DEFAULT_ADS_SPREAD_MULTIPLIER_SHOTGUN = builder.comment("Modifier for spread when the player is aiming. (Multishot guns only).").defineInRange("defaultADSSpreadMultiplierShotgun", 0.8, 0.0,
            10.0);
        CANCEL_RELOAD_ON_WEAPON_SWITCH = builder.comment("Cancel reload when switching to a different item").define("cancelReloadOnWeaponSwitch", true);
        COMBINE_AMMO_ON_RELOAD = builder.comment("Combine unloaded ammo with damaged ammo in the inventory").define("combineAmmoOnReload", true);
        AMMO_TO_UPPER_INVENTORY_ON_RELOAD = builder.comment("Try to put unloaded ammo in the upper inventory first").define("ammoToUpperInventoryOnReload", false);
        PREFER_OFFHAND_AMMO_ON_RELOAD = builder.comment("Allow a compatible ammo stack held in the offhand to decide which ammo type a reload uses, ahead of the gun's own preferred ammo.",
            "Turn this off to forbid it for everyone; each player can still opt out on their own client.").define("preferOffhandAmmoOnReload", true);
        REALISTIC_RECOIL = builder.comment("Changes recoil to be more realistic").define("realisticRecoil", false);
        ENABLE_SIGHT_DOWNWARD_MOVEMENT = builder.comment("Enable downward movement of the sight after shot").define("enableSightDownwardMovement", true);
        DISABLE_SPRINT_HIP_FIRE_BY_DEFAULT = builder.comment("Disallow guns from hip-firing while sprinting by default. Gun configs can override this with HipFireWhileSprinting.")
            .define("disableSprintHipFireByDefault", false);
        MUZZLE_FLASH_PARTICLES_DEFAULT = builder.comment("Enable muzzle flash particles by default. Gun configs can override this with ShowMuzzleFlashParticle.").define("muzzleFlashParticlesDefault",
            false);
        PLAYER_AIM_POSE = builder.comment("""
            How players hold guns, as everyone sees them and as their hitboxes follow.
            FREE_CHOICE: each player picks with their own aimPose client setting or the Toggle Aim Pose key.
            ENFORCED: a held gun always keeps the arms raised in the aiming pose.
            DYNAMIC: a gun is raised only while it is fired or aimed. Shields always stay raised.
            """).defineEnum("playerAimPose", EnumPlayerAimPose.FREE_CHOICE);
        ENTITY_AIM_POSE = builder.comment("""
            How humanoid mobs hold guns.
            ENFORCED: a held gun always keeps the arms raised in the aiming pose.
            DYNAMIC: a gun is raised only while the mob is firing it. Shields always stay raised.
            """).defineEnum("entityAimPose", EnumEntityAimPose.DYNAMIC);
        ALLOW_PRONE = builder.comment("Whether players can lie prone with the Go Prone key. Lying still on the ground narrows a gun's spread by its ProneSpreadModifier.").define("allowProne", true);
        STARTER_KIT = builder.comment("Give the items of starterKitItems to every player who joins the world for the first time, unless a Teams round is being played.").define("starterKit", false);
        builder.comment("What the starter kit holds. One entry each: an item ID, optionally followed by how many, such as \"minecraft:bread 16\".",
            "\"gun\" stands for a random one-handed gun of the loaded content packs. Every gun comes loaded and with spare magazines.");
        STARTER_KIT_ITEMS = ConfigSpecValues.defineList(builder, "starterKitItems", StarterKit.DEFAULT_ITEMS, () -> "minecraft:bread 16", StarterKit::isValidEntry);
        builder.pop();

        builder.push("Combat Visual Settings");
        VEHICLE_SCREEN_SHAKE = builder.comment("Shake the camera when a nearby driveable that opts into FancyScreenShake fires its main or coaxial gun").define("vehicleScreenShake", true);
        GUN_SCREEN_SHAKE = builder.comment("Punch the field of view in and kick the camera when you fire a gun that opts into HasScreenShake").define("gunScreenShake", true);
        EXPLOSION_SCREEN_SHAKE = builder.comment("Allow camera shake from ammunition or grenades configured with powerShake and rangeShake.").define("explosionScreenShake", true);
        EXPLOSION_SHAKE_INTENSITY = builder.comment("Scale explosion camera movement. Zero disables movement.").defineInRange("explosionShakeIntensity", 1D, 0.0, 5.0);
        EXPLOSION_SHAKE_DURATION = builder.comment("Duration in seconds of an explosion camera impulse.").defineInRange("explosionShakeDuration", 0.5D, 0.05, 5.0);
        SUPPRESSION_DURATION = builder.comment("Seconds for a full suppression impulse to recover.").defineInRange("suppressionDuration", 2D, 0.1, 10.0);
        SUPPRESSION_CAMERA_ROLL = builder.comment("Maximum visual camera roll in degrees from suppression. Zero disables camera movement; aim is unchanged.").defineInRange("suppressionCameraRoll",
            3.5D, 0.0, 10.0);
        SUPPRESSION_VIGNETTE = builder.comment("Maximum opacity of the suppression vignette. Zero disables darkening.").defineInRange("suppressionVignette", 0.82D, 0.0, 1.0);
        builder.pop();

        builder.push("Shootable Settings");
        BULLET_FLYBY_SOUNDS = builder.comment("Send near-miss sounds for flying bullets and hitscan shots. Clients can mute these independently.").define("bulletFlybySounds", true);
        BULLET_FLYBY_RANGE_MULTIPLIER = builder.comment("Scale ammunition FlyBySoundRange. Effective reach is capped at 32 blocks; zero disables near-miss sounds.")
            .defineInRange("bulletFlybyRangeMultiplier", 1D, 0D, 10D);
        NEAR_MISS_SUPPRESSION = builder.comment("Enable visual near-miss suppression for bullets and hitscan shots. Does not change damage, accuracy or player aim.").define("nearMissSuppression",
            true);
        SUPPRESSION_RANGE_MULTIPLIER = builder.comment("Scale each ammunition's SuppressionRange. Effective reach is capped at 32 blocks; zero disables suppression.")
            .defineInRange("suppressionRangeMultiplier", 1D, 0D, 10D);
        SUPPRESSION_INTENSITY = builder.comment("Scale server-authored suppression impulses, combined with the ammunition's Suppression value. Zero disables impulses.")
            .defineInRange("suppressionIntensity", 1D, 0D, 10D);
        SUPPRESSION_AFFECTS_RIDERS = builder.comment("Allow near-miss suppression for players riding entities. Labjac excludes riders by default.").define("suppressionAffectsRiders", false);
        SHOOTABLES_CAN_BREAK_GLASS = builder.comment("Whether guns and grenades can break glass").define("shootablesCanBreakGlass", true);
        NEW_DAMAGE_SYSTEM_DAMAGE_REFERENCE = builder.comment("Damage reference for the kinetic damage system (when 'Mass' is set).",
            "A 9 g projectile retains the established baseline; heavier projectiles scale with mass^(2/3) so shell damage remains proportional to normalized vehicle health.",
            "The default gives approximately 5 damage to a 9 g bullet at 333 m/s.").defineInRange("newDamageSystemDamageReference", 5.0, 0.0, 1000.0);
        NEW_DAMAGE_SYSTEM_EXPLOSIVE_DAMAGE_REFERENCE = builder
            .comment(
                "Explosion damage reference for the new damage system using explosive mass as TNT equivalent (when 'ExplosiveMassTNTg'/'ExplosiveMassTNTKg' is set). Is equal to the damage of 1kg TNT")
            .defineInRange("newDamageSystemExplosiveDamageReference", 80.0, 0.0, 1000.0);
        NEW_DAMAGE_SYSTEM_EXPLOSIVE_POWER_REFERENCE = builder
            .comment(
                "Explosion power reference for the new damage system using explosive mass as TNT equivalent (when 'ExplosiveMassTNTg'/'ExplosiveMassTNTKg' is set). Is equal to the power of 1kg TNT")
            .defineInRange("newDamageSystemExplosivePowerReference", 4.0, 0.0, 1000.0);
        NEW_DAMAGE_SYSTEM_EXPLOSIVE_RADIUS_REFERENCE = builder.comment(
            "Explosion radius reference for the new damage system using explosive mass as TNT equivalent (when 'ExplosiveMassTNTg'/'ExplosiveMassTNTKg' is set). Is equal to the radius of 1kg TNT.",
            "This is the CRATERING radius: block breaking and explosion particles. It grows as mass^0.37 up to a 5 kg charge and far more slowly above that;",
            "see ExplosionScaling for why, and for the measured rounds the exponent is fitted to.",
            "The default of 5.5 puts a 1 kg charge - roughly an 88 mm HE shell - at a 5.5 block crater, matching its quoted 4-6 m destruction radius.")
            .defineInRange("newDamageSystemExplosiveRadiusReference", DEFAULT_CRATER_RADIUS_REFERENCE, 0.0, 1000.0);
        NEW_DAMAGE_SYSTEM_BLAST_RADIUS_REFERENCE = builder.comment(
            "Blast radius reference for the new damage system using explosive mass as TNT equivalent (when 'ExplosiveMassTNTg'/'ExplosiveMassTNTKg' is set). Is equal to the blast radius of 1kg TNT.",
            "This is the DAMAGE radius: how far the blast hurts entities and vehicles. It is derived from the charge directly, not from the cratering radius,",
            "so the two can be tuned independently. It grows as mass^0.40 up to a 5 kg charge and far more slowly above that.",
            "The default of 22.0 puts a 1 kg charge - roughly an 88 mm HE shell - at a 22 block blast radius, matching its quoted 15-25 m casualty radius.")
            .defineInRange("newDamageSystemBlastRadiusReference", DEFAULT_BLAST_RADIUS_REFERENCE, 0.0, 1000.0);
        NEW_DAMAGE_SYSTEM_BLAST_FALLOFF_SHARPNESS = builder
            .comment("Shape of the blast damage falloff inside the blast radius. Higher values concentrate damage near the centre; lower values spread it out.",
                "This only shapes the curve, it does not change any radius.")
            .defineInRange("newDamageSystemBlastFalloffSharpness", 2.5, 0.1, 10.0);
        SHOOTABLE_PROXIMITY_TRIGGER_FRIENDLY_FIRE = builder
            .comment("Whether proximity triggers can get triggered by allies and cause friendly fire.",
                "Allies are those the owner's fire spares, and driveables carrying them: teammates in Teams rounds, or friends by an addon's rules such as NPC factions.")
            .define("shootableProximityTriggerFriendlyFire", false);
        SHOOTABLE_DEFAULT_RESPAWN_TIME = builder.comment("Max despawn time in ticks (0.05s). 0 means no despawn time.").defineInRange("shootableDefaultRespawnTime", 0, 0, Integer.MAX_VALUE);
        LOCK_ON_RANGE = builder.comment("Range in blocks used by lock-on missiles when searching for targets.").defineInRange("lockOnRange", 128.0, 1.0, 4096.0);
        RICOCHET_SPARK_COUNT = builder.comment("Base number of star particles spawned by a ricochet, scaled by projectile size.").defineInRange("ricochetSparkCount", 4, 0, 64);
        REALISTIC_PROJECTILE_DRAG = builder
            .comment("Give rounds with a projectile mass air drag that grows with their speed and falls with their mass, instead of losing the same share of their speed every tick.",
                "Their kinetic damage and armour penetration then follow the speed they keep at the target's range. Off keeps the constant drag for every round.")
            .define("realisticProjectileDrag", true);
        PROJECTILE_DRAG_SCALE = builder.comment("Multiplies the speed-dependent drag of every round. At 1, a 4 g rifle bullet keeps 70% of its speed over 300 m.")
            .defineInRange("projectileDragScale", 1.0, 0.0, 10.0);
        PROJECTILE_CHUNK_LOADING = builder
            .comment("Let ammunition with ProjectileChunkLoading true keep the chunks ahead of it loaded while it flies, so long-range missiles and shells are not lost",
                "when they leave the area around players. Other ammunition is unaffected.")
            .define("projectileChunkLoading", true);
        PROJECTILE_CHUNK_TICKETS_PER_PLAYER = builder.comment("Chunk-loading projectiles one player may have in flight at once. Further rounds fly without loading chunks.")
            .defineInRange("projectileChunkTicketsPerPlayer", 4, 0, 64);
        PROJECTILE_CHUNK_TICKETS_PER_SERVER = builder.comment("Chunk-loading projectiles the whole server may have in flight at once. Further rounds fly without loading chunks.")
            .defineInRange("projectileChunkTicketsPerServer", 64, 0, 1024);
        PROJECTILE_CHUNK_LOADING_DISTANCE = builder.comment("Distance in blocks from its launch point beyond which a projectile stops loading chunks.")
            .defineInRange("projectileChunkLoadingDistance", 4096, 16, 30000);
        FLAK_PARTICLES_RANGE = builder.comment("Range in blocks for sending flak particle packets to clients.").defineInRange("flakParticlesRange", 256, 1, 4096);
        ENTITY_HIT_PARTICLE_RANGE = builder.comment("Range in blocks for sending entity-hit particle packets to clients.").defineInRange("entityHitParticleRange", 64.0, 1.0, 4096.0);
        BLOCK_HIT_PARTICLE_RANGE = builder.comment("Range in blocks for sending block-hit particle packets to clients.").defineInRange("blockHitParticleRange", 64.0, 1.0, 4096.0);
        SMOKE_PARTICLES_COUNT = builder
            .comment("Requested smoke particles per projectile per tick; SmokeParticlesCount in a definition overrides this value.",
                "Clients limit each sustained smoke source to 2 new particles per tick and 64 live particles, independently of the global particle budget.")
            .defineInRange("smokeParticlesCount", 50, 0, 10000);
        SMOKE_PARTICLES_RANGE = builder.comment("Range in blocks for sending smoke particle packets to clients.").defineInRange("smokeParticlesRange", 32.0, 1.0, 4096.0);
        builder.pop();

        builder.push(SOUND_SETTINGS_SECTION);
        RELOAD_SOUND_RANGE = builder.comment("Range in blocks for reload sounds of guns, AA guns, NPC weapons and vehicle weapons, shell inserts included.",
            "From 16 blocks up it also sets loudness. ReloadSoundRange in a content pack can replace it, see overridePackSoundRanges.").defineInRange("reloadSoundRange", 64.0, 1.0, 4096.0);
        GUN_ACTION_SOUND_RANGE = builder.comment("Range in blocks for gun handling sounds: bolt and pump actions, idle sounds and minigun warm-up, loop and cool-down.",
            "IdleSoundRange in a content pack can replace it for idle sounds.").defineInRange("gunActionSoundRange", 48.0, 1.0, 4096.0);
        MELEE_SOUND_RANGE = builder.comment("Range in blocks for melee swing, hit and shield block sounds. MeleeSoundRange in a content pack can replace it.").defineInRange("meleeSoundRange", 48.0,
            1.0, 4096.0);
        GRENADE_THROW_SOUND_RANGE = builder.comment("Range in blocks for grenade throw sounds.").defineInRange("grenadeThrowSoundRange", 48.0, 1.0, 4096.0);
        GUN_LOCK_ON_SOUND_RANGE = builder.comment("Range in blocks for the lock-on sound of a hand-held launcher locking onto a target.").defineInRange("gunLockOnSoundRange", 10.0, 1.0, 4096.0);
        GUN_FIRE_SOUND_RANGE = builder.comment("Range in blocks for gun fire sound packets (also determines volume).").defineInRange("gunFireSoundRange", 128.0, 1.0, 4096.0);
        EXPLOSION_SOUND_RANGE = builder.comment("Maximum range in blocks at which explosions are heard. Each explosion is heard at 6 blocks per block of blast radius (at least 48), up to this cap.")
            .defineInRange("explosionSoundRange", 1024.0, 1.0, 4096.0);
        VEHICLE_SOUND_RANGE = builder.comment("Range in blocks for the engine start, running and reverse sounds of ground vehicles, ships and mechas, and for walker and mecha footsteps.",
            "StartSoundRange, EngineSoundRange and BackSoundRange in a content pack can replace it, see overridePackSoundRanges.").defineInRange("vehicleSoundRange", 256.0, 1.0, 4096.0);
        PLANE_SOUND_RANGE = builder.comment("Range in blocks for the engine start, running and reverse sounds of planes and helicopters.",
            "StartSoundRange, EngineSoundRange and BackSoundRange in a content pack can replace it, see overridePackSoundRanges.").defineInRange("planeSoundRange", 512.0, 1.0, 4096.0);
        VEHICLE_UTILITY_SOUND_RANGE = builder.comment("Range in blocks for mecha tools, rocket packs and turret traverse sounds.").defineInRange("vehicleUtilitySoundRange", 64.0, 1.0, 4096.0);
        VEHICLE_FLARE_SOUND_RANGE = builder.comment("Range in blocks for vehicle flare sounds.").defineInRange("vehicleFlareSoundRange", 96.0, 1.0, 4096.0);
        VEHICLE_LOCK_ON_SOUND_RANGE = builder.comment("Range in blocks for the lock-on sound heard by the vehicle operator.").defineInRange("vehicleLockOnSoundRange", 10.0, 1.0, 4096.0);
        VEHICLE_LOCKED_ON_SOUND_RANGE = builder.comment("Default range in blocks for a vehicle's incoming lock warning. LockedOnSoundRange in a content pack overrides this default.")
            .defineInRange("vehicleLockedOnSoundRange", 5.0, 1.0, 4096.0);
        BULLET_HIT_SOUND_RANGE = builder.comment("Range in blocks for bullet hit sounds. HitSoundRange in a content pack can replace it, see overridePackSoundRanges.")
            .defineInRange("bulletHitSoundRange", 64.0, 1.0, 4096.0);
        GRENADE_STICK_SOUND_RANGE = builder.comment("Range in blocks for the sound of a grenade sticking to a surface. StickSoundRange in a content pack can replace it.")
            .defineInRange("grenadeStickSoundRange", 10.0, 1.0, 4096.0);
        GRENADE_FLASH_SOUND_RANGE = builder.comment("Range in blocks for the sound of a flash grenade going off. FlashSoundRange in a content pack can replace it.")
            .defineInRange("grenadeFlashSoundRange", 64.0, 1.0, 4096.0);
        OVERRIDE_PACK_SOUND_RANGES = builder.comment("Whether the sound ranges above replace the *SoundRange values of content packs, so every pack sounds alike.",
            "When false, a pack's GunSoundRange, ReloadSoundRange, EngineSoundRange and similar lines take precedence.").define("overridePackSoundRanges", true);
        builder.pop();

        builder.push("Penetration System Settings");
        USE_NEW_PENETRATION_SYSTEM = builder.comment("Whether to use new penetration system").define("useNewPenetrationSystem", false);
        ENABLE_BLOCK_PENETRATION = builder.comment("Enable the block penetration system").define("enableBlockPenetration", false);
        BLOCK_PENETRATION_MODIFIER = builder.comment("Default block penetration modifier power. Individual bullets will override").defineInRange("blockPenetrationModifier", 0.0, 0.0, 100.0);
        KINETIC_PENETRATION_REFERENCE = builder
            .comment("Scaling coefficient of the kinetic penetration formula, used when a bullet uses the kinetic damage system (when 'Mass' is set).",
                "Penetrating power = this * cbrt(muzzle kinetic energy in joules), which supersedes 'Penetration' / 'PenetratingPower'.",
                "The default yields the legacy penetrating power of 0.7 for an 8 g projectile at 360 m/s (about 520 J, a 9x19mm service pistol round),",
                "about 1.1 for 7.62x39mm, 1.3 for 7.62x51mm NATO, 2.2 for .50 BMG and 12.6 for an 88mm armour-piercing shell.",
                "Raise it to make every kinetic round punch through more targets and blocks, lower it to make armour dominate.")
            .defineInRange("kineticPenetrationReference", DEFAULT_KINETIC_PENETRATION_REFERENCE, 0.0, 100.0);
        builder.comment("Per-block penetration data.", "Format per line: <namespace:block>; <hardness>; <breaksOnPenetration>", "Example: minecraft:stone; 3.0; false");
        PENETRABLE_BLOCKS_RAW = ConfigSpecValues.defineList(builder, "blocks", Collections.emptyList(), () -> "", String.class::isInstance);
        builder.pop();

        builder.push("Digital Ammo System Settings");
        ENABLE_DIGITAL_AMMO_SYSTEM = builder
            .comment("Enable the digital ammo system. When enabled, players have a virtual ammo pool", "instead of needing physical magazines. Ammo is stored per-player and synced to client.")
            .define("enableDigitalAmmoSystem", false);
        DIGITAL_AMMO_DEFAULT_AMOUNT = builder.comment("Default amount of ammo for each type when a player first joins").defineInRange("digitalAmmoDefaultAmount", 100, 0, Integer.MAX_VALUE);
        DIGITAL_AMMO_MAX_AMOUNT = builder.comment("Maximum amount of ammo allowed for each type", "Players cannot have more than this amount per ammo type").defineInRange("digitalAmmoMaxAmount", 1000,
            1, Integer.MAX_VALUE);
        DIGITAL_AMMO_NUM_TYPES = builder.comment("Number of different ammo types supported by the digital ammo system").defineInRange("digitalAmmoNumTypes", 7, 1, 20);
        builder.comment("List of block IDs that act as supply blocks for digital ammo.", "When a player right-clicks these blocks, their digital ammo is replenished.",
            "Format: namespace:block (e.g., minecraft:iron_block)");
        DIGITAL_AMMO_SUPPLY_BLOCKS = ConfigSpecValues.defineList(builder, "digitalAmmoSupplyBlocks", Collections.emptyList(), () -> "", String.class::isInstance);
        DIGITAL_AMMO_SUPPLY_AMOUNT = builder.comment("Amount of ammo to restore for each type when using supply blocks").defineInRange("digitalAmmoSupplyAmount", 100, 1, Integer.MAX_VALUE);
        builder.pop();

        builder.push("World Physics Settings");
        builder.comment("Gravity overrides for Flan's physics, formatted as namespace:dimension=factor (0 to 10).", "Unlisted dimensions, including all vanilla dimensions, use 1.");
        DIMENSION_GRAVITY_FACTORS = ConfigSpecValues.defineList(builder, "dimensionGravityFactors", Collections.emptyList(), () -> "minecraft:overworld=1", ModCommonConfig::validDimensionFactorLine);
        builder.comment("Drag overrides for Flan's physics, formatted as namespace:dimension=factor (0 to 10).", "Unlisted dimensions, including all vanilla dimensions, use 1.");
        DIMENSION_DRAG_FACTORS = ConfigSpecValues.defineList(builder, "dimensionDragFactors", Collections.emptyList(), () -> "minecraft:overworld=1", ModCommonConfig::validDimensionFactorLine);
        builder.pop();

        builder.push("Vehicle Physics Settings");
        VEHICLE_THROTTLE_DECAY_MULTIPLIER = builder
            .comment("Multiplier for each ground or water vehicle's content-pack ThrottleDecay rate.", "4 keeps the faster default decay; 1 restores the original rate; 0 disables automatic decay.",
                "Applies in all physics modes without changing the decay delay, conditions or persistent throttle.")
            .defineInRange("vehicleThrottleDecayMultiplier", DEFAULT_VEHICLE_THROTTLE_DECAY_MULTIPLIER, 0D, 100D);
        FORCE_LEGACY_PLANE_PHYSICS = builder.comment("Force all planes to use their legacy movement physics, even when Real* aircraft parameters are present.",
            "This bypasses derived fixed-wing propulsion, lift, controls, manoeuvre drag, draft, movement scaling and speed caps.",
            "Helicopter, VTOL and six-DOF movement is already legacy, but the switch also bypasses global movement caps for them.").define("forceLegacyPlanePhysics", false);
        FORCE_LEGACY_VEHICLE_PHYSICS = builder.comment("Force all ground and water vehicles to use their legacy movement physics, even when Real* vehicle parameters are present.",
            "This bypasses derived propulsion, turning loss, slope and reverse overrides, draft, movement scaling and speed caps.").define("forceLegacyVehiclePhysics", false);
        ENABLE_SURFACE_TRACTION = builder.comment("Let the ground under the wheels affect ground vehicles: ice cuts grip, braking and steering, while sand, snow, mud and similar soft ground",
            "slow vehicles down, tracked ones the least. Applies to player-driven vehicles and NPC vehicle models alike; off restores uniform terrain.").define("enableSurfaceTraction", true);
        ENABLE_AIRCRAFT_ROLL_SELF_LEVELING = builder.comment("Enable the weak airborne roll force that slowly returns planes, helicopters and VTOL hover mode toward horizontal.",
            "Keyboard or mouse roll input overrides it immediately. Fixed-wing airflow, rotor authority, damage and available",
            "real-world lifting-surface characteristics still determine its strength when enabled.").define("enableAircraftRollSelfLeveling", true);
        ENABLE_REALISTIC_AIRCRAFT_DAMAGE = builder.comment("Enable progressive aircraft damage and realistic crashes, for driveables and NPC aircraft alike.",
            "Worn wings lose lift and pull to one side, a shot-up tail answers slowly, hit engines lose power, holed wing tanks leak fuel,",
            "helicopters can autorotate after an engine failure, gear-up landings slide on the belly, and crippled or dead aircraft",
            "dive, spiral or spin down as an airframe instead of tumbling. Off restores the previous all-or-nothing behaviour.").define("enableRealisticAircraftDamage", true);
        ENABLE_AMMO_DETONATION = builder.comment("Let the ammunition aboard ground vehicles and ships matter when they are hit. Rounds that get through the hull or turret can set it off,",
            "the more likely the more is aboard, and the vehicle then burns down. The blast of a destroyed vehicle grows with its ammunition, and an empty rack does not burn.",
            "Content packs can override this for a vehicle with 'AmmoDetonation'.").define("enableAmmoDetonation", true);
        AMMO_FIRE_WARNING_SECONDS = builder.comment("Seconds a fire a hit starts in the ammunition of a vehicle smoulders before it burns out of control and kills the driver.",
            "The crew is warned and can use them to put it out with the repair key or to get out. 0 lets it burn at once.").defineInRange("ammoFireWarningSeconds", 5, 0, 30);
        VEHICLE_FIRE_EXTINGUISHERS = builder.comment("Fires in its ammunition the crew of a vehicle can put out before the vehicle has to be repaired to refill its extinguishers.")
            .defineInRange("vehicleFireExtinguishers", 1, 0, 10);
        AIR_BRAKE_EFFECTIVENESS = builder.comment("Multiplier on physical air-brake drag in both flight models; 0 disables the physical contribution.").defineInRange("airBrakeEffectiveness", 1D, 0D,
            100D);
        AIR_BRAKE_ASSIST_DECELERATION = builder.comment("Minimum additional air-brake deceleration in m/s squared at or above the assist reference speed.",
            "Uses the stronger of physical braking and assistance. 0 disables assistance. Engine thrust remains active.").defineInRange("airBrakeAssistDeceleration", 4D, 0D, 100D);
        AIR_BRAKE_ASSIST_REFERENCE_SPEED_KMH = builder
            .comment("Speed in km/h at which air-brake assistance reaches full strength.", "Below this speed assistance fades with speed squared, independently of the aircraft lift reference speed.")
            .defineInRange("airBrakeAssistReferenceSpeedKmh", 150D, 1D, 10000D);
        LANDING_FLAP_DRAG_EFFECTIVENESS = builder.comment("Multiplier on the drag of lowered landing flaps in both flight models; 0 disables it.").defineInRange("landingFlapDragEffectiveness", 1D, 0D, 10D);
        LANDING_FLAP_ASSIST_DECELERATION = builder.comment("Minimum deceleration in m/s squared from lowered landing flaps at 150 km/h and above, fading with speed squared below it.",
            "Uses the stronger of this and the drag derived from the wing area, so aircraft without real-world wing data still slow down.").defineInRange("landingFlapAssistDeceleration", 1.5D, 0D, 100D);
        LANDING_FLAP_GEAR_DRAG_MULTIPLIER = builder.comment("Multiplier on landing flap drag while the landing gear is also down.").defineInRange("landingFlapGearDragMultiplier", 1.5D, 1D, 10D);
        ENABLE_AFTERBURNERS = builder.comment("Enable the afterburner and war emergency power switch. Off gives aircraft that have one their full rating at all times.").define("enableAfterburners", true);
        AFTERBURNER_JET_DRY_THRUST_RATIO = builder.comment("Share of a jet's thrust available without its afterburner, when neither RealDryThrustKn nor a cruise speed is defined.")
            .defineInRange("afterburnerJetDryThrustRatio", 0.62D, 0.05D, 1D);
        AFTERBURNER_PISTON_DRY_POWER_RATIO = builder.comment("Share of a propeller engine's power available without war emergency power, when neither RealDryPowerHp nor a cruise speed is defined.")
            .defineInRange("afterburnerPistonDryPowerRatio", 0.87D, 0.05D, 1D);
        AFTERBURNER_THROTTLE_DETENT = builder.comment("Throttle from which an armed afterburner lights, from 0 to 1.").defineInRange("afterburnerThrottleDetent", 0.5D, 0D, 1D);
        AFTERBURNER_SPOOL_SECONDS = builder.comment("Seconds an afterburner takes to reach and to lose its full extra thrust.").defineInRange("afterburnerSpoolSeconds", 2D, 0D, 30D);
        AFTERBURNER_FUEL_MULTIPLIER = builder.comment("Multiplier on each aircraft's AfterBurnFuelPenalty.").defineInRange("afterburnerFuelMultiplier", 1D, 0D, 10D);
        REALISTIC_AIRCRAFT_REFERENCE_SPEED_SCALE = builder.comment("Scale applied to the wing-loading-derived reference airspeed of real-world fixed-wing aircraft.",
            "This changes the speed at which lift equals weight, so it affects takeoff, low-speed lift and stall-like behaviour together.",
            "0.5 halves the physically derived reference speed for shorter Minecraft runways; 1.0 keeps the physical result.", "Legacy aircraft, helicopters, VTOL and six-DOF craft are unaffected.")
            .defineInRange("realisticAircraftReferenceSpeedScale", DEFAULT_REALISTIC_AIRCRAFT_REFERENCE_SPEED_SCALE, MIN_REALISTIC_AIRCRAFT_REFERENCE_SPEED_SCALE,
                MAX_REALISTIC_AIRCRAFT_REFERENCE_SPEED_SCALE);
        REALISTIC_AIRCRAFT_THROTTLE_RESPONSE = builder.comment("Exponent applied to the throttle lever before it scales real-world fixed-wing thrust.",
            "Thrust is multiplied by throttle^n, so this changes how the lever maps onto power and speed.", "1.0 is the physically realistic value: the lever meters engine power directly,",
            "so half throttle really is half power. Because level-flight drag power rises with the cube of", "speed, half power still gives about 79% of top speed, which is how real aircraft behave.",
            "3.0 is the default and makes the lever linear in SPEED (half throttle = half top speed), which reads more",
            "naturally on a HUD but is not physical: half throttle then produces only an eighth of rated power.",
            "2.0 sits between the two. Values below 1.0 make the aircraft reach high speed even sooner.", "Legacy aircraft, helicopters, VTOL and six-DOF craft are unaffected.")
            .defineInRange("realisticAircraftThrottleResponse", DEFAULT_REALISTIC_AIRCRAFT_THROTTLE_RESPONSE, MIN_REALISTIC_AIRCRAFT_THROTTLE_RESPONSE, MAX_REALISTIC_AIRCRAFT_THROTTLE_RESPONSE);
        REALISTIC_PLANE_SPEED_SCALE = builder
            .comment("Scale applied to the real-world speeds of aircraft, declared with RealMaxSpeedKmh and RealMaxReverseSpeedKmh.",
                "The mod treats 1 block as 1 metre and 20 ticks as 1 second, so km/h becomes blocks per tick as kmh / 72.",
                "1.0 runs aircraft at their full real-world speed and is the default; 0.5 runs them at half speed.",
                "Only speeds are scaled. Mass, engine power, thrust, wing area, slope and draft are never scaled.",
                "Top speed, reverse speed, climb rate and the derived stall reference speed all follow it together,",
                "so a slowed aircraft still takes off and stalls at sensible fractions of its own top speed.", "Aircraft that declare no real-world parameters are unaffected.")
            .defineInRange("realisticPlaneSpeedScale", DEFAULT_REALISTIC_PLANE_SPEED_SCALE, MIN_REALISTIC_CLASS_SPEED_SCALE, MAX_REALISTIC_CLASS_SPEED_SCALE);
        REALISTIC_GROUND_VEHICLE_SPEED_SCALE = builder
            .comment("Scale applied to the real-world speeds of ground and water vehicles.", "As realisticPlaneSpeedScale, but for vehicles, and independent of it, so the two classes",
                "can be tuned against each other. 1.0 is no scaling and the default.", "Vehicles that declare no real-world parameters are unaffected.")
            .defineInRange("realisticGroundVehicleSpeedScale", DEFAULT_REALISTIC_GROUND_VEHICLE_SPEED_SCALE, MIN_REALISTIC_CLASS_SPEED_SCALE, MAX_REALISTIC_CLASS_SPEED_SCALE);
        MAX_PLANE_SPEED_KMH = builder
            .comment("Absolute speed ceiling for aircraft, in km/h. No plane may exceed it, whatever its pack",
                "or physics profile says. This is an enforced cap on the resulting velocity, not a target speed:", "an aircraft slower than the cap is completely unaffected by it.",
                "The default is high enough to be inert; lower it to rein in a pack that authors absurd speeds.", "Applies to every plane, including legacy ones, helicopters, VTOL and six-DOF craft.")
            .defineInRange("maxPlaneSpeedKmh", DEFAULT_MAX_PLANE_SPEED_KMH, MIN_HARD_SPEED_CAP_KMH, MAX_HARD_SPEED_CAP_KMH);
        MAX_VEHICLE_SPEED_KMH = builder.comment("Absolute speed ceiling for ground and water vehicles, in km/h. As maxPlaneSpeedKmh,", "but for vehicles, and independent of it.")
            .defineInRange("maxVehicleSpeedKmh", DEFAULT_MAX_VEHICLE_SPEED_KMH, MIN_HARD_SPEED_CAP_KMH, MAX_HARD_SPEED_CAP_KMH);
        AUTOPILOT = builder.comment("Whether aircraft that have an autopilot may use it. Without it they have to be flown by hand.").define("autopilot", true);
        AUTOPILOT_SEARCH_RADIUS = builder.comment("How far from its goal the autopilot looks for room to land, in blocks. If there is none, the aircraft does not come down.")
            .defineInRange("autopilotSearchRadius", DEFAULT_AUTOPILOT_SEARCH_RADIUS, 16, 256);
        FORCE_LEGACY_VEHICLE_KNOCKBACK = builder.comment("Restore the historical push behaviour of vehicles, planes, mechas and AA guns.",
            "When false, every outside push (explosions of any origin, melee knockback, flowing water, other mods)",
            "is weighed against the driveable's mass, driveables exchange momentum on contact instead of shoving", "each other aside, and a grounded vehicle that is parked or idling resists sliding.")
            .define("forceLegacyVehicleKnockback", false);
        VEHICLE_KNOCKBACK_REFERENCE_MASS_KG = builder
            .comment("Mass in kg that keeps an outside push in full. Heavier driveables keep reference / mass of it,",
                "as momentum conservation would. Vanilla knockback is tuned for a player, hence about 100 kg:", "a 2.4 t HMMWV keeps about 4% of a push and a 64 t tank about 0.16%.")
            .defineInRange("vehicleKnockbackReferenceMassKg", DEFAULT_VEHICLE_KNOCKBACK_REFERENCE_MASS_KG, MIN_KNOCKBACK_REFERENCE_MASS_KG, MAX_KNOCKBACK_REFERENCE_MASS_KG);
        FALLBACK_GROUND_VEHICLE_MASS_TONS = builder
            .comment("Mass in tonnes assumed for a vehicle or mecha whose definition has no RealMassKg and no plausible Mass.",
                "The legacy Mass key is read as tonnes for vehicles and kilograms for planes, and ignored below 100 kg.")
            .defineInRange("fallbackGroundVehicleMassTons", DEFAULT_FALLBACK_GROUND_VEHICLE_MASS_TONS, MIN_FALLBACK_MASS_TONS, MAX_FALLBACK_MASS_TONS);
        FALLBACK_AIRCRAFT_MASS_TONS = builder.comment("As fallbackGroundVehicleMassTons, but for planes, helicopters and other aircraft.").defineInRange("fallbackAircraftMassTons",
            DEFAULT_FALLBACK_AIRCRAFT_MASS_TONS, MIN_FALLBACK_MASS_TONS, MAX_FALLBACK_MASS_TONS);
        FALLBACK_AA_GUN_MASS_TONS = builder.comment("As fallbackGroundVehicleMassTons, but for AA guns without a RealMassKg.").defineInRange("fallbackAAGunMassTons", DEFAULT_FALLBACK_AA_GUN_MASS_TONS,
            MIN_FALLBACK_MASS_TONS, MAX_FALLBACK_MASS_TONS);
        builder.pop();

        builder.push("Vehicle Fuel Settings");
        builder.comment("Liquid fuels a driveable will burn out of its fuel or cargo slots.", "Any container exposing Forge's fluid handler capability works, buckets included; no mod is required.",
            "Format per line: <namespace:fluid>; <fuel per bucket>", "A trailing * on the fluid path matches every fluid starting with it, which covers grade and heat variants.",
            "For scale, the Parts pack Fuel Can holds 1000 fuel and vehicle tanks are usually 1000 to 6000.", "The first matching line wins, so put a specific fluid above a wildcard to override it.",
            "The defaults cover BuildCraft's oil and fuel families at their 1.7.10 values.");
        FLUID_FUELS_RAW = ConfigSpecValues.defineList(builder, "fluidFuels", DEFAULT_FLUID_FUELS, () -> "", String.class::isInstance);
        builder.pop();

        builder.push("Vehicle Damage Settings");
        REALISTIC_VEHICLE_HEALTH_SCALE = builder
            .comment("Total HP scale for vehicles and AA guns opting into UseRealisticVehicleHealth.", "Total HP = scale * RealMassKg^(2/3). Legacy definitions are unaffected.")
            .defineInRange("realisticVehicleHealthScale", DEFAULT_REALISTIC_VEHICLE_HEALTH_SCALE, 0.01D, 1000D);
        MAX_ARMOR_IMPACT_ANGLE_DEG = builder.comment("Maximum impact angle used for effective armour thickness before grazing-angle capping.").defineInRange("maxArmorImpactAngleDeg",
            DEFAULT_MAX_ARMOR_IMPACT_ANGLE_DEG, 0D, 89.9D);
        ARMORED_BLAST_RESISTANCE_KPA_PER_MM = builder.comment("Gameplay calibration: required blast pressure in kPa per millimetre of nominal armour.").defineInRange("armoredBlastResistanceKPaPerMm",
            DEFAULT_ARMORED_BLAST_RESISTANCE_KPA_PER_MM, 0.1D, 100000D);
        MINIMUM_BLAST_DISTANCE_METERS = builder.comment("Minimum physical distance used by armoured blast pressure calculations to avoid a singularity.").defineInRange("minimumBlastDistanceMeters",
            DEFAULT_MINIMUM_BLAST_DISTANCE_METERS, 0.01D, 100D);
        MAX_EXPLOSION_RADIUS = builder.comment("Hard ceiling in blocks on the CRATER radius of any single detonation (block breaking and its particles).",
            "Most ordnance is far below this: a 250 kg bomb craters about 28 blocks, the largest conventional bomb shipped (an ~11 t MOAB-class charge) about 74.",
            "The block-breaking loop's cost is roughly flat with radius (its ray-march step scales to match), so this is a design choice about how big a",
            "crater gets to be rather than a performance knob - lower it only if you want smaller craters, or raise it to let heavier nuclear/paper-design",
            "charges carve closer to their full, otherwise-clamped size.").defineInRange("maxExplosionRadius", DEFAULT_MAX_EXPLOSION_RADIUS, 1D, 4096D);
        MAX_BLAST_RADIUS = builder.comment("Hard ceiling in blocks on the blast and fragmentation radii of any single detonation.",
            "These drive an entity query rather than the block-breaking loop, so they are much cheaper than the crater radius and get a far higher ceiling.",
            "Most ordnance is far below this: a 250 kg bomb reaches about 85 blocks, the largest conventional bomb shipped about 167.",
            "At the default only nuclear-scale charges clamp; every conventional charge keeps its full damage reach.").defineInRange("maxBlastRadius", DEFAULT_MAX_BLAST_RADIUS, 1D, 8192D);
        HEAT_DAMAGE_REFERENCE = builder.comment("Damage a HEAT (shaped-charge) round deals behind armour it penetrates, for a 1 kg TNT charge, on vehicles and aircraft.",
            "Damage grows with the square root of the charge and does not depend on the round's speed. A jet that barely penetrates delivers 60% of it; unarmoured targets take the full amount.",
            "The default makes a Panzerfaust 60 take about nine tenths of a Panzer IV hull per penetrating hit. Kinetic or authored damage still applies when it is higher, including on legacy-health vehicles.")
            .defineInRange("heatDamageReference", DEFAULT_HEAT_DAMAGE_REFERENCE, 0D, 100000D);
        HEAT_CREW_SPALL_DAMAGE = builder.comment("Damage dealt to each occupant of a vehicle part that a HEAT jet penetrates, on vehicles using UseRealisticVehicleHealth.",
            "Scaled down like the vehicle damage when the jet barely penetrates. Set to 0 to disable crew spall.").defineInRange("heatCrewSpallDamage", DEFAULT_HEAT_CREW_SPALL_DAMAGE, 0D, 1000D);
        EXPLOSION_PARTICLE_RANGE = builder
            .comment("Longest distance in blocks at which the fireball and smoke of heavy explosions such as bombs are drawn and sent to players.",
                "Smaller explosions keep a shorter range that grows with their size. Clients scale it further with particleDistanceScale.")
            .defineInRange("explosionParticleRange", DEFAULT_EXPLOSION_PARTICLE_RANGE, 128D, 1024D);
        builder.pop();

        builder.push("Distant Horizons Settings");
        DISTANT_CONTACTS_ENABLED = builder.comment("Send players the driveables beyond their entity tracking range, so they can see them as simplified shapes: on the far terrain",
            "of Distant Horizons, or without it as aircraft against the sky. Only players whose client asks for them receive them. The positions sent could be read",
            "by a modified client as a radar, so disable this on servers where that matters.").define("distantContactsEnabled", DEFAULT_DISTANT_CONTACTS_ENABLED);
        DISTANT_CONTACT_RANGE = builder
            .comment("Maximum distance in blocks at which those players are sent driveables. Driveables only exist in loaded chunks, so this", "mostly shows the vehicles of other players.")
            .defineInRange("distantContactRange", DEFAULT_DISTANT_CONTACT_RANGE, 0D, 16384D);
        DISTANT_CONTACT_UPDATE_INTERVAL = builder.comment("Ticks between two updates of those distant driveables. Clients extrapolate their movement in between.")
            .defineInRange("distantContactUpdateInterval", DEFAULT_DISTANT_CONTACT_UPDATE_INTERVAL, 1, 40);
        DISTANT_CONTACT_MAX_COUNT = builder.comment("Maximum number of distant driveables sent to one player at a time; the nearest ones are kept.").defineInRange("distantContactMaxCount",
            DEFAULT_DISTANT_CONTACT_MAX_COUNT, 0, 256);
        DISTANT_EXPLOSION_RANGE = builder.comment("Maximum distance in blocks at which those players see large explosions beyond the range of explosion particles,",
            "drawn as a flash, a fireball and a smoke column on the far terrain. Set to 0 to disable.").defineInRange("distantExplosionRange", DEFAULT_DISTANT_EXPLOSION_RANGE, 0D, 16384D);
        DISTANT_EXPLOSION_MIN_RADIUS = builder.comment("Smallest explosion radius in blocks that is shown at a distance.").defineInRange("distantExplosionMinRadius",
            DEFAULT_DISTANT_EXPLOSION_MIN_RADIUS, 0D, 64D);
        builder.pop();

        builder.push("Enchantment Module");
        ENCHANTMENT_MODULE_ENABLED = builder.comment("Enable the Flan's Mod enchantment module (Steady, Nimble, Lumberjack, Duelist, Sharpshooter, Juggernaut)").define("enchantmentModuleEnabled",
            true);
        builder.pop();

        builder.push("Mod Compatibility Settings");
        MOD_COMPATIBILITY_MAPPINGS = builder.comment("Whether the vehicles and weapons of other mods listed in mod_compat.json are given the armour, mass and ballistics of a category,",
            "so that hits between them and Flan's content are resolved by Flan's own damage model. Unlisted ones, and all of them when disabled, use the settings below.")
            .define("modCompatibilityMappings", true);
        FOREIGN_WEAPONS_MEET_VEHICLE_ARMOR = builder.comment("Whether bullets and projectiles of other mods are traced onto the part of a driveable they strike and have to defeat its armour.",
            "When disabled they damage the core directly and ignore armour, as before.").define("foreignWeaponsMeetVehicleArmor", true);
        FOREIGN_WEAPON_PENETRATION_PER_DAMAGE = builder.comment("Armour penetration in millimetres credited to another mod's bullet or projectile per point of its damage.",
            "Armour-bypassing damage is credited twice as much. A shot that cannot defeat the plate it meets deals no damage.")
            .defineInRange("foreignWeaponPenetrationPerDamage", 1D, 0D, 1000D);
        FOREIGN_WEAPON_VEHICLE_DAMAGE_MULTIPLIER = builder.comment("Multiplier on the damage that bullets and projectiles of other mods deal to driveables once they get through the armour.")
            .defineInRange("foreignWeaponVehicleDamageMultiplier", 1D, 0D, 1000D);
        FOREIGN_HITSCAN_WEAPONS = ConfigSpecValues.defineList(builder.comment("Items of other mods whose shots arrive as an ordinary attack by their holder instead of a projectile or a bullet damage type.",
            "Such an attack is treated as a shot along the holder's line of sight. Entries are item ids; a trailing * matches every id starting with the text before it."),
            "foreignHitscanWeapons", DEFAULT_FOREIGN_HITSCAN_WEAPONS, () -> "", String.class::isInstance);
        SUPERB_WARFARE_VEHICLE_DAMAGE_TYPES = builder.comment("Whether rounds with a penetration rating hurt Superb Warfare vehicles with that mod's own damage types, so that its per-vehicle damage rules",
            "tell small arms, armour-piercing rounds and shells apart. Rounds without a rating, and all rounds when disabled, keep Flan's damage type.")
            .define("superbWarfareVehicleDamageTypes", true);
        SUPERB_WARFARE_ARMOR_PIERCING_PENETRATION = builder.comment("Penetration in millimetres on impact from which a round counts as armour-piercing against Superb Warfare vehicles.",
            "Weaker rounds count as ordinary gunfire, which its tanks ignore.").defineInRange("superbWarfareArmorPiercingPenetration", 20D, 0D, 10000D);
        SUPERB_WARFARE_SHELL_PENETRATION = builder.comment("Penetration in millimetres on impact from which a round counts as a cannon shell against Superb Warfare vehicles.",
            "HEAT and HESH rounds count as shells from the armour-piercing threshold already.").defineInRange("superbWarfareShellPenetration", 100D, 0D, 10000D);
        MIRROR_TEAMS_TO_SCOREBOARD = builder.comment("Whether the sides of a running Teams round are mirrored onto vanilla scoreboard teams, which other mods read to tell friend from foe.",
            "Allied teams share one scoreboard team named flans_<team>. Players return to the scoreboard team they were in when the round ends.").define("mirrorTeamsToScoreboard", true);
        CLASS_ATTACHMENT_CHOICE = builder.comment("Whether players may change the attachments of their armour in the class menu, such as badges and decals.",
            "When disabled, everyone wears the attachments of their class. Choices made before are kept and count again once this is enabled.").define("classAttachmentChoice", true);
        CLASS_SPECIES_CHOICE = builder.comment("Whether players may pick one of the species of their class in the class menu.",
            "When disabled, the species is drawn at random for every spawn. Choices made before are kept and count again once this is enabled.").define("classSpeciesChoice", true);
        builder.pop();
        builder.push("Ability Settings");
        ABILITY_SLOTS = builder.comment("How many abilities a player can have ready at once, each with a key of its own.",
            "Lowering the number only hides the slots above it.")
            .defineInRange("abilitySlots", 8, 1, 8);
        ABILITY_ENERGY_COST_MULTIPLIER = builder.comment("Multiplier on the energy abilities cost.")
            .defineInRange("abilityEnergyCostMultiplier", 1D, 0D, 100D);
        ABILITY_ENERGY_REFILL_MULTIPLIER = builder.comment("Multiplier on the speed at which the energy for abilities comes back.")
            .defineInRange("abilityEnergyRefillMultiplier", 1D, 0D, 100D);
        ABILITY_COOLDOWN_MULTIPLIER = builder.comment("Multiplier on the time before the same ability can be used again.")
            .defineInRange("abilityCooldownMultiplier", 1D, 0D, 100D);
        LOSE_ABILITY_LEVELS_ON_DEATH = builder.comment("Whether a death outside a Teams round puts all abilities back to level 1 and takes the points not spent yet.",
            "Learned abilities are always kept.")
            .define("loseAbilityLevelsOnDeath", false);
        ABILITY_STORMS = builder.comment("Whether abilities such as Force Lightning can end in a storm that strikes everyone around at their highest level.",
            "They break no blocks, but disable vehicles for a few seconds. Without storms the level is like the one below it.")
            .define("abilityStorms", true);
        ABILITY_POINTS_MULTIPLIER = builder.comment("Multiplier on the points players earn by using abilities, which pay for higher levels.")
            .defineInRange("abilityPointsMultiplier", 1D, 0D, 1000D);
        builder.pop();

        configSpec = builder.build();
    }

    private static CommonConfigSnapshot readConfig()
    {
        return new CommonConfigSnapshot(CommonConfigSnapshot.CURRENT_VERSION,

            ADD_ALL_PAINTJOBS_TO_CREATIVE.get(), VALIDATE_CONTENT_REFERENCES_ON_WORLD_LOAD.get(), DEFAULT_VEHICLE_ENGINE.get(), DEFAULT_PLANE_ENGINE.get(), DEFAULT_MECHA_ENGINE.get(),
            NAME_TAG_RENDER_RANGE.get().floatValue(), NAME_TAG_SNEAK_RENDER_RANGE.get().floatValue(), NOTICE_SPAWN_KILL_TIME.get(),

            DISABLE_CROSSHAIR_FOR_GUNS.get(), DISABLE_CROSSHAIR_WHILE_SCOPED.get(), ALLOW_GUN_CROSSHAIR_OVERRIDE.get(), EXPLOSIONS_BREAK_BLOCKS.get(), PARACHUTES_CAN_BE_HIT.get(), FORCE_NEW_EXPLOSIONS_BREAK_BLOCKS.get(),
            FLAN_EXPLOSIONS_DROP_BLOCKS.get(), BONUS_REGEN_AMOUNT.get(), BONUS_REGEN_TICK_DELAY.get(), BONUS_REGEN_FOOD_LIMIT.get(), MAX_PLAYER_HEALTH.get(), ENABLE_KILL_MESSAGES.get(),
            SHOW_DISTANCE_IN_KILL_MESSAGE.get(), DEFAULT_FLAGPOLE_HEIGHT_VALUE.get(), BULLET_SNAPSHOT_MIN.get(), BULLET_SNAPSHOT_DIVISOR.get(), BULLET_TRACKING_RANGE.get(),
            GRENADE_TRACKING_RANGE.get(), DEPLOYED_GUN_TRACKING_RANGE.get(), AA_GUN_TRACKING_RANGE.get(), DRIVEABLE_TRACKING_RANGE.get(), FLAN_NPC_TRACKING_RANGE.get(), LOAD_CHUNKS_TO_SIMULATION_DISTANCE.get(),

            HEADSHOT_DAMAGE_MODIFIER.get().floatValue(), CHESTSHOT_DAMAGE_MODIFIER.get().floatValue(), ARMSHOT_DAMAGE_MODIFIER.get().floatValue(), LEGSHOT_MODIFIER.get().floatValue(), SPLIT_HEAD_AND_TORSO_HITBOXES.get(),
            FACESHOT_DAMAGE_MODIFIER.get().floatValue(), NAPESHOT_DAMAGE_MODIFIER.get().floatValue(), BACKSHOT_DAMAGE_MODIFIER.get().floatValue(),
            VEHICLE_WHEEL_SEAT_EXPLOSION_MODIFIER.get().floatValue(), DRIVEABLE_COLLISIONS_BREAK_BLOCKS.get(), AUTO_REFILL_VEHICLE_AMMO.get(), GUNS_IN_DESTROYED_PARTS_WORK.get(),

            BREAKABLE_ARMOR.get(), DEFAULT_ARMOR_DURABILITY.get(), DEFAULT_ARMOR_ENCHANTABILITY.get(), FORCE_DEFENSE_AS_MODERN_ARMOR.get(), AMBIENT_MOB_ARMOR_SPAWN_RATE.get(),
            AMBIENT_MOB_ARMOR_DROP_RATE.get(), AMBIENT_MOB_ARMOR_DROP_DURABILITY_MIN.get(), AMBIENT_MOB_ARMOR_DROP_DURABILITY_MAX.get(), ADD_CHEST_LOOT.get(),

            new SpeciesConfigSnapshot(SPECIES_CHANGES.get(), FREE_SPECIES_ARMOR.get(), CLASS_SPECIES_CHOICE.get(),
                SKIN_HOSTS.get().stream().map(host -> host.trim().toLowerCase(Locale.ROOT)).toList()),

            GUNS_ALWAYS_USABLE_BY_PLAYERS_IN_CREATIVE_MODE.get(), FORCE_ALLOW_ALL_ATTACHMENTS.get(), DISABLE_DUAL_WIELDING.get(), RELOAD_ON_EMPTY_FIRE.get(), GUN_DEV_MODE.get(),
            GUN_DAMAGE_MODIFIER.get().floatValue(), GUN_RECOIL_MODIFIER.get().floatValue(), GUN_HIT_KNOCKBACK_MODIFIER.get().floatValue(),
            GUN_SHOOTER_KNOCKBACK_MODIFIER.get().floatValue(), GUN_DISPERSION_MODIFIER.get().floatValue(), GUN_ACCURACY_SPREAD_MODIFIER.get().floatValue(),
            DEFAULT_ADS_SPREAD_MULTIPLIER.get().floatValue(), DEFAULT_ADS_SPREAD_MULTIPLIER_SHOTGUN.get().floatValue(), CANCEL_RELOAD_ON_WEAPON_SWITCH.get(), COMBINE_AMMO_ON_RELOAD.get(),
            AMMO_TO_UPPER_INVENTORY_ON_RELOAD.get(), PREFER_OFFHAND_AMMO_ON_RELOAD.get(), REALISTIC_RECOIL.get(), ENABLE_SIGHT_DOWNWARD_MOVEMENT.get(), DISABLE_SPRINT_HIP_FIRE_BY_DEFAULT.get(),
            MUZZLE_FLASH_PARTICLES_DEFAULT.get(), PLAYER_AIM_POSE.get(), ENTITY_AIM_POSE.get(), ALLOW_PRONE.get(),

            SHOOTABLES_CAN_BREAK_GLASS.get(), NEW_DAMAGE_SYSTEM_DAMAGE_REFERENCE.get().floatValue(), NEW_DAMAGE_SYSTEM_EXPLOSIVE_DAMAGE_REFERENCE.get().floatValue(),
            NEW_DAMAGE_SYSTEM_EXPLOSIVE_POWER_REFERENCE.get().floatValue(), NEW_DAMAGE_SYSTEM_EXPLOSIVE_RADIUS_REFERENCE.get().floatValue(),
            NEW_DAMAGE_SYSTEM_BLAST_RADIUS_REFERENCE.get().floatValue(), NEW_DAMAGE_SYSTEM_BLAST_FALLOFF_SHARPNESS.get().floatValue(), SHOOTABLE_DEFAULT_RESPAWN_TIME.get(),
            SHOOTABLE_PROXIMITY_TRIGGER_FRIENDLY_FIRE.get(), LOCK_ON_RANGE.get(), FLAK_PARTICLES_RANGE.get(), ENTITY_HIT_PARTICLE_RANGE.get(), BLOCK_HIT_PARTICLE_RANGE.get(),
            SMOKE_PARTICLES_COUNT.get(), SMOKE_PARTICLES_RANGE.get(),

            RELOAD_SOUND_RANGE.get().floatValue(), GUN_ACTION_SOUND_RANGE.get().floatValue(), MELEE_SOUND_RANGE.get().floatValue(), GRENADE_THROW_SOUND_RANGE.get().floatValue(),
            GUN_LOCK_ON_SOUND_RANGE.get().floatValue(), GUN_FIRE_SOUND_RANGE.get().floatValue(), EXPLOSION_SOUND_RANGE.get().floatValue(), VEHICLE_SOUND_RANGE.get().floatValue(),
            PLANE_SOUND_RANGE.get().floatValue(), VEHICLE_UTILITY_SOUND_RANGE.get().floatValue(), VEHICLE_FLARE_SOUND_RANGE.get().floatValue(), VEHICLE_LOCK_ON_SOUND_RANGE.get().floatValue(),
            VEHICLE_LOCKED_ON_SOUND_RANGE.get().floatValue(), BULLET_HIT_SOUND_RANGE.get().floatValue(), GRENADE_STICK_SOUND_RANGE.get().floatValue(), GRENADE_FLASH_SOUND_RANGE.get().floatValue(),
            OVERRIDE_PACK_SOUND_RANGES.get(),

            USE_NEW_PENETRATION_SYSTEM.get(), ENABLE_BLOCK_PENETRATION.get(), BLOCK_PENETRATION_MODIFIER.get(), KINETIC_PENETRATION_REFERENCE.get(),

            List.copyOf(PENETRABLE_BLOCKS_RAW.get()),

            ENABLE_DIGITAL_AMMO_SYSTEM.get(), DIGITAL_AMMO_DEFAULT_AMOUNT.get(), DIGITAL_AMMO_MAX_AMOUNT.get(), DIGITAL_AMMO_NUM_TYPES.get(), List.copyOf(DIGITAL_AMMO_SUPPLY_BLOCKS.get()),
            DIGITAL_AMMO_SUPPLY_AMOUNT.get(),

            List.copyOf(DIMENSION_GRAVITY_FACTORS.get()), List.copyOf(DIMENSION_DRAG_FACTORS.get()), FORCE_LEGACY_PLANE_PHYSICS.get(), FORCE_LEGACY_VEHICLE_PHYSICS.get(),
            ENABLE_AIRCRAFT_ROLL_SELF_LEVELING.get(), REALISTIC_AIRCRAFT_REFERENCE_SPEED_SCALE.get(), REALISTIC_AIRCRAFT_THROTTLE_RESPONSE.get(), REALISTIC_PLANE_SPEED_SCALE.get(),
            REALISTIC_GROUND_VEHICLE_SPEED_SCALE.get(), new FlightConfigSnapshot(MAX_PLANE_SPEED_KMH.get(), AUTOPILOT.get(), AUTOPILOT_SEARCH_RADIUS.get()), MAX_VEHICLE_SPEED_KMH.get(),
            FORCE_LEGACY_VEHICLE_KNOCKBACK.get(), VEHICLE_KNOCKBACK_REFERENCE_MASS_KG.get(),
            FALLBACK_GROUND_VEHICLE_MASS_TONS.get(), FALLBACK_AIRCRAFT_MASS_TONS.get(), FALLBACK_AA_GUN_MASS_TONS.get(), REALISTIC_VEHICLE_HEALTH_SCALE.get(), MAX_ARMOR_IMPACT_ANGLE_DEG.get(),
            ARMORED_BLAST_RESISTANCE_KPA_PER_MM.get(), MINIMUM_BLAST_DISTANCE_METERS.get(), MAX_EXPLOSION_RADIUS.get(), MAX_BLAST_RADIUS.get(), HEAT_DAMAGE_REFERENCE.get(),
            HEAT_CREW_SPALL_DAMAGE.get(),

            DISTANT_CONTACTS_ENABLED.get(), DISTANT_CONTACT_RANGE.get(), DISTANT_CONTACT_UPDATE_INTERVAL.get(), DISTANT_CONTACT_MAX_COUNT.get(), DISTANT_EXPLOSION_RANGE.get(),
            DISTANT_EXPLOSION_MIN_RADIUS.get(),

            ENCHANTMENT_MODULE_ENABLED.get(),

            List.copyOf(FLUID_FUELS_RAW.get()), VEHICLE_THROTTLE_DECAY_MULTIPLIER.get(), NEAR_MISS_SUPPRESSION.get(), SUPPRESSION_RANGE_MULTIPLIER.get(), SUPPRESSION_INTENSITY.get(),
            SUPPRESSION_AFFECTS_RIDERS.get(), BULLET_FLYBY_SOUNDS.get(), BULLET_FLYBY_RANGE_MULTIPLIER.get(), DRIVEABLE_WRECK_LIFETIME.get(), DRIVEABLE_MELEE_DAMAGE_THRESHOLD.get(),
            FORCE_UNCENSORED_CONTENT.get(), UNCENSORED_CONTENT_BY_DEFAULT.get(), SHOW_BOT_KILLS_IN_KILL_FEED.get(), EXPLOSION_PARTICLE_RANGE.get(), AIR_BRAKE_EFFECTIVENESS.get(), AIR_BRAKE_ASSIST_DECELERATION.get(),
            AIR_BRAKE_ASSIST_REFERENCE_SPEED_KMH.get(), ENABLE_REALISTIC_AIRCRAFT_DAMAGE.get(), new AmmoDetonationConfigSnapshot(ENABLE_AMMO_DETONATION.get(), AMMO_FIRE_WARNING_SECONDS.get(), VEHICLE_FIRE_EXTINGUISHERS.get()), VEHICLE_SCREEN_SHAKE.get(), GUN_SCREEN_SHAKE.get(), EXPLOSION_SCREEN_SHAKE.get(),
            EXPLOSION_SHAKE_INTENSITY.get(), EXPLOSION_SHAKE_DURATION.get(), SUPPRESSION_DURATION.get(), SUPPRESSION_CAMERA_ROLL.get(), SUPPRESSION_VIGNETTE.get(), LANDING_FLAP_DRAG_EFFECTIVENESS.get(), LANDING_FLAP_ASSIST_DECELERATION.get(), LANDING_FLAP_GEAR_DRAG_MULTIPLIER.get(), ENABLE_AFTERBURNERS.get(), AFTERBURNER_JET_DRY_THRUST_RATIO.get(), AFTERBURNER_PISTON_DRY_POWER_RATIO.get(), AFTERBURNER_THROTTLE_DETENT.get(),
            AFTERBURNER_SPOOL_SECONDS.get(), AFTERBURNER_FUEL_MULTIPLIER.get(), ENABLE_SURFACE_TRACTION.get(),
            FOREIGN_WEAPONS_MEET_VEHICLE_ARMOR.get(), FOREIGN_WEAPON_PENETRATION_PER_DAMAGE.get(), FOREIGN_WEAPON_VEHICLE_DAMAGE_MULTIPLIER.get(), List.copyOf(FOREIGN_HITSCAN_WEAPONS.get()),
            SUPERB_WARFARE_VEHICLE_DAMAGE_TYPES.get(), SUPERB_WARFARE_ARMOR_PIERCING_PENETRATION.get(), SUPERB_WARFARE_SHELL_PENETRATION.get(), MOD_COMPATIBILITY_MAPPINGS.get(), MIRROR_TEAMS_TO_SCOREBOARD.get(), CLASS_ATTACHMENT_CHOICE.get(),

            new AbilityConfigSnapshot(ABILITY_SLOTS.get(), ABILITY_ENERGY_COST_MULTIPLIER.get(), ABILITY_ENERGY_REFILL_MULTIPLIER.get(), ABILITY_COOLDOWN_MULTIPLIER.get(), LOSE_ABILITY_LEVELS_ON_DEATH.get(),
                ABILITY_STORMS.get(), ABILITY_POINTS_MULTIPLIER.get()));
    }

    public static CommonConfigSnapshot get()
    {
        var server = PlatformEnvironment.currentServer();
        if (server != null && server.isSameThread())
            return instance.get();
        ServerConfigSnapshot override = serverOverride.get();
        return override != null ? override.config() : instance.get();
    }

    public static double gravityFactor(Level level)
    {
        Double factor = currentFactors(true).get(level.dimension().location());
        return factor != null ? factor : DimensionPhysics.of(level).gravityFactor();
    }

    public static double dragFactor(Level level)
    {
        Double factor = currentFactors(false).get(level.dimension().location());
        return factor != null ? factor : DimensionPhysics.of(level).dragFactor();
    }

    private static Map<ResourceLocation, Double> currentFactors(boolean gravity)
    {
        DimensionFactors local = localDimensionFactors.get();
        var server = PlatformEnvironment.currentServer();
        if (server != null && server.isSameThread())
            return gravity ? local.gravity() : local.drag();
        ServerConfigSnapshot override = serverOverride.get();
        if (override != null)
        {
            DimensionFactors factors = override.dimensionFactors();
            return gravity ? factors.gravity() : factors.drag();
        }
        return gravity ? local.gravity() : local.drag();
    }

    /** Persist a dimension override and synchronize it to connected clients. Server thread only. */
    public static boolean setDimensionFactor(ResourceLocation dimension, boolean gravity, double factor)
    {
        if (dimension == null || !Double.isFinite(factor) || factor < 0D || factor > 10D)
            return false;
        var setting = gravity ? DIMENSION_GRAVITY_FACTORS : DIMENSION_DRAG_FACTORS;
        List<String> lines = new ArrayList<>(setting.get());
        lines.removeIf(line -> hasDimension(line, dimension));
        lines.add(dimension + "=" + factor);
        return setRuntimeValue(setting.getPath(), lines);
    }

    /** Remove a dimension override so the authored factor of one applies again. */
    public static boolean clearDimensionFactor(ResourceLocation dimension, boolean gravity)
    {
        if (dimension == null)
            return false;
        var setting = gravity ? DIMENSION_GRAVITY_FACTORS : DIMENSION_DRAG_FACTORS;
        List<String> lines = new ArrayList<>(setting.get());
        if (!lines.removeIf(line -> hasDimension(line, dimension)))
            return false;
        return setRuntimeValue(setting.getPath(), lines);
    }

    private static boolean hasDimension(String line, ResourceLocation dimension)
    {
        var entry = parseDimensionFactor(line);
        return entry != null && entry.getKey().equals(dimension);
    }

    static boolean validDimensionFactorLine(Object value)
    {
        return value instanceof String line && parseDimensionFactor(line) != null;
    }

    private static Map.Entry<ResourceLocation, Double> parseDimensionFactor(String line)
    {
        int separator = line.indexOf('=');
        if (separator <= 0 || separator == line.length() - 1 || line.indexOf(':') >= separator)
            return null;
        String dimensionId = line.substring(0, separator);
        if (!dimensionId.contains(":"))
            return null;
        ResourceLocation id = ResourceLocation.tryParse(dimensionId);
        if (id == null)
            return null;
        try
        {
            double factor = Double.parseDouble(line.substring(separator + 1));
            return Double.isFinite(factor) && factor >= 0D && factor <= 10D ? Map.entry(id, factor) : null;
        }
        catch (NumberFormatException ignored)
        {
            return null;
        }
    }

    static Map<ResourceLocation, Double> parseDimensionFactors(List<String> lines)
    {
        Map<ResourceLocation, Double> factors = new HashMap<>();
        for (String line : lines)
        {
            var entry = parseDimensionFactor(line);
            if (entry != null)
                factors.put(entry.getKey(), entry.getValue());
        }
        return Map.copyOf(factors);
    }

    public static boolean addGunpowderRecipe()
    {
        return ADD_GUNPOWDER_RECIPE.get();
    }

    public static float nameTagRenderRange(boolean sneaking)
    {
        CommonConfigSnapshot config = get();
        if (config == null)
            return sneaking ? 32F : 64F;
        return sneaking ? config.nameTagSneakRenderRange() : config.nameTagRenderRange();
    }

    /** Whether all aircraft movement must ignore the real-world profile and global movement tuning. */
    public static boolean forceLegacyPlanePhysics()
    {
        CommonConfigSnapshot config = get();
        return config != null && config.forceLegacyPlanePhysics();
    }

    /** Whether all ground and water vehicle movement must ignore the real-world profile and global movement tuning. */
    public static boolean forceLegacyVehiclePhysics()
    {
        CommonConfigSnapshot config = get();
        return config != null && config.forceLegacyVehiclePhysics();
    }

    /** Whether other mods' bullets are traced onto driveable parts and have to defeat their armour. */
    public static boolean foreignWeaponsMeetVehicleArmor()
    {
        CommonConfigSnapshot config = get();
        return config == null || config.foreignWeaponsMeetVehicleArmor();
    }

    /** Whether other mods' vehicles and weapons listed in mod_compat.json are resolved by Flan's damage model. */
    public static boolean modCompatibilityMappings()
    {
        CommonConfigSnapshot config = get();
        return config == null || config.modCompatibilityMappings();
    }

    /** Whether the sides of a running Teams round are mirrored onto vanilla scoreboard teams for other mods. */
    public static boolean mirrorTeamsToScoreboard()
    {
        CommonConfigSnapshot config = get();
        return config == null || config.mirrorTeamsToScoreboard();
    }

    /** Whether players may change the attachments of their armour in the class menu. */
    public static boolean classAttachmentChoice()
    {
        CommonConfigSnapshot config = get();
        return config == null || config.classAttachmentChoice();
    }

    /** Whether players may pick one of the species of their class in the class menu. */
    public static boolean classSpeciesChoice()
    {
        return species().classChoice();
    }

    private static SpeciesConfigSnapshot species()
    {
        CommonConfigSnapshot config = get();
        return config == null || config.species() == null ? SpeciesConfigSnapshot.DEFAULT : config.species();
    }

    /** The settings for abilities, or their defaults before the configuration is loaded. */
    public static AbilityConfigSnapshot abilities()
    {
        CommonConfigSnapshot config = get();
        return config == null || config.abilities() == null ? AbilityConfigSnapshot.DEFAULT : config.abilities();
    }

    /** Whether rated rounds hurt Superb Warfare vehicles with that mod's own damage types. */
    public static boolean superbWarfareVehicleDamageTypes()
    {
        CommonConfigSnapshot config = get();
        return config == null || config.superbWarfareVehicleDamageTypes();
    }

    public static double superbWarfareArmorPiercingPenetration()
    {
        CommonConfigSnapshot config = get();
        return config == null ? 20D : config.superbWarfareArmorPiercingPenetration();
    }

    public static double superbWarfareShellPenetration()
    {
        CommonConfigSnapshot config = get();
        return config == null ? 100D : config.superbWarfareShellPenetration();
    }

    /** Millimetres of armour penetration credited to another mod's shot per point of damage. */
    public static double foreignWeaponPenetrationPerDamage()
    {
        CommonConfigSnapshot config = get();
        return config == null ? 1D : config.foreignWeaponPenetrationPerDamage();
    }

    public static double foreignWeaponVehicleDamageMultiplier()
    {
        CommonConfigSnapshot config = get();
        return config == null ? 1D : config.foreignWeaponVehicleDamageMultiplier();
    }

    /** Item id patterns of other mods' weapons whose shots arrive as an ordinary attack by their holder. */
    public static List<String> foreignHitscanWeapons()
    {
        CommonConfigSnapshot config = get();
        return config == null ? DEFAULT_FOREIGN_HITSCAN_WEAPONS : config.foreignHitscanWeapons();
    }

    /** Whether the ground under the wheels affects grip and speed of ground vehicles, player-driven and NPC alike. */
    public static boolean surfaceTractionEnabled()
    {
        CommonConfigSnapshot config = get();
        return config == null || config.enableSurfaceTraction();
    }

    /** Whether aircraft damage is progressive and crippled or dead aircraft come down as airframes. */
    public static boolean realisticAircraftDamageEnabled()
    {
        CommonConfigSnapshot config = get();
        return config == null || config.enableRealisticAircraftDamage();
    }

    /** Whether hits can set off the ammunition aboard a vehicle and the load decides how hard it goes up. */
    public static boolean ammoDetonationEnabled()
    {
        CommonConfigSnapshot config = get();
        return config == null || config.ammoDetonation().enabled();
    }

    /** @return seconds a fire in a vehicle's ammunition smoulders before it burns */
    public static int ammoFireWarningSeconds()
    {
        CommonConfigSnapshot config = get();
        return config == null ? 5 : config.ammoDetonation().fireWarningSeconds();
    }

    /** @return the ammunition fires a vehicle's crew can put out between two repairs */
    public static int vehicleFireExtinguishers()
    {
        CommonConfigSnapshot config = get();
        return config == null ? 1 : config.ammoDetonation().fireExtinguishers();
    }

    /** Whether aircraft receive the weak server-authoritative roll restoring moment. */
    public static boolean aircraftRollSelfLevelingEnabled()
    {
        CommonConfigSnapshot config = get();
        return config == null || config.enableAircraftRollSelfLeveling();
    }

    /** Category-aware legacy movement override used by shared driveable collision and flotation code. */
    public static boolean forceLegacyMovement(@Nullable EnumVehicleCategory category)
    {
        return category == EnumVehicleCategory.AIRCRAFT ? forceLegacyPlanePhysics() : category == EnumVehicleCategory.GROUND && forceLegacyVehiclePhysics();
    }

    public static double airBrakeEffectiveness()
    {
        var config = get();
        return config == null ? 1D : config.airBrakeEffectiveness();
    }

    public static double airBrakeAssistDeceleration()
    {
        var config = get();
        return config == null ? 4D : config.airBrakeAssistDeceleration();
    }

    public static double airBrakeAssistReferenceSpeedKmh()
    {
        var config = get();
        return config == null ? 150D : config.airBrakeAssistReferenceSpeedKmh();
    }

    public static double afterburnerJetDryThrustRatio()
    {
        var config = get();
        return config == null ? 0.62D : config.afterburnerJetDryThrustRatio();
    }

    public static double afterburnerPistonDryPowerRatio()
    {
        var config = get();
        return config == null ? 0.87D : config.afterburnerPistonDryPowerRatio();
    }

    public static double afterburnerThrottleDetent()
    {
        var config = get();
        return config == null ? 0.5D : config.afterburnerThrottleDetent();
    }

    public static double afterburnerSpoolSeconds()
    {
        var config = get();
        return config == null ? 2D : config.afterburnerSpoolSeconds();
    }

    public static double afterburnerFuelMultiplier()
    {
        var config = get();
        return config == null ? 1D : config.afterburnerFuelMultiplier();
    }

    public static boolean enableAfterburners()
    {
        var config = get();
        return config == null || config.enableAfterburners();
    }

    public static double landingFlapDragEffectiveness()
    {
        var config = get();
        return config == null ? 1D : config.landingFlapDragEffectiveness();
    }

    public static double landingFlapAssistDeceleration()
    {
        var config = get();
        return config == null ? 1.5D : config.landingFlapAssistDeceleration();
    }

    public static double landingFlapGearDragMultiplier()
    {
        var config = get();
        return config == null ? 1.5D : config.landingFlapGearDragMultiplier();
    }

    /** Server-authoritative arcade scale for derived fixed-wing lift and takeoff speed. */
    public static double realisticAircraftReferenceSpeedScale()
    {
        CommonConfigSnapshot config = get();
        return config == null ? DEFAULT_REALISTIC_AIRCRAFT_REFERENCE_SPEED_SCALE : config.realisticAircraftReferenceSpeedScale();
    }

    public static double realisticAircraftThrottleResponse()
    {
        CommonConfigSnapshot config = get();
        return config == null ? DEFAULT_REALISTIC_AIRCRAFT_THROTTLE_RESPONSE : config.realisticAircraftThrottleResponse();
    }

    /** Speed scale for real-world aircraft. */
    public static double realisticPlaneSpeedScale()
    {
        CommonConfigSnapshot config = get();
        return config == null ? DEFAULT_REALISTIC_PLANE_SPEED_SCALE : config.realisticPlaneSpeedScale();
    }

    /** Speed scale for real-world ground and water vehicles. */
    public static double realisticGroundVehicleSpeedScale()
    {
        CommonConfigSnapshot config = get();
        return config == null ? DEFAULT_REALISTIC_GROUND_VEHICLE_SPEED_SCALE : config.realisticGroundVehicleSpeedScale();
    }

    /** Automatic throttle return rate, using the server's value in multiplayer. */
    public static double vehicleThrottleDecayMultiplier()
    {
        CommonConfigSnapshot config = get();
        return config == null ? DEFAULT_VEHICLE_THROTTLE_DECAY_MULTIPLIER : config.vehicleThrottleDecayMultiplier();
    }

    /**
     * The single place a real-world speed scale is read, selected by driveable
     * class. Physics, item tooltips and the debug command all go through here,
     * so top speed, reverse speed, climb rate, the derived stall reference speed
     * and the wheel look-ahead can never disagree about how fast a driveable is
     * meant to be, and a config that has not loaded yet falls back to the
     * documented default rather than to zero.
     *
     * <p>
     * Mechas, which have no real-world profile of their own, are unscaled.
     */
    public static double realisticSpeedScale(@Nullable EnumVehicleCategory category)
    {
        if (category == EnumVehicleCategory.AIRCRAFT)
            return realisticPlaneSpeedScale();
        if (category == EnumVehicleCategory.GROUND)
            return realisticGroundVehicleSpeedScale();
        return 1D;
    }

    /** Enforced ceiling on aircraft speed in km/h, independent of any pack or physics profile. */
    public static double maxPlaneSpeedKmh()
    {
        CommonConfigSnapshot config = get();
        return config == null ? DEFAULT_MAX_PLANE_SPEED_KMH : config.flight().maxPlaneSpeedKmh();
    }

    /** Enforced ceiling on ground and water vehicle speed in km/h. */
    public static double maxVehicleSpeedKmh()
    {
        CommonConfigSnapshot config = get();
        return config == null ? DEFAULT_MAX_VEHICLE_SPEED_KMH : config.maxVehicleSpeedKmh();
    }

    /** Whether aircraft that have an autopilot may use it. */
    public static boolean autopilot()
    {
        CommonConfigSnapshot config = get();
        return config == null || config.flight().autopilot();
    }

    /** How far from its goal the autopilot looks for room to land, in blocks. */
    public static int autopilotSearchRadius()
    {
        CommonConfigSnapshot config = get();
        return config == null ? DEFAULT_AUTOPILOT_SEARCH_RADIUS : config.flight().autopilotSearchRadius();
    }

    /** Whether driveables and AA guns keep the historical, mass-blind push and collision behaviour. */
    public static boolean forceLegacyVehicleKnockback()
    {
        CommonConfigSnapshot config = get();
        return config != null && config.forceLegacyVehicleKnockback();
    }

    /** Mass in kg that keeps an outside push in full. */
    public static double vehicleKnockbackReferenceMassKg()
    {
        CommonConfigSnapshot config = get();
        return config == null ? DEFAULT_VEHICLE_KNOCKBACK_REFERENCE_MASS_KG : config.vehicleKnockbackReferenceMassKg();
    }

    /** Global share of bullet hit knockback that targets keep, on top of each round's KnockbackModifier. */
    public static float gunHitKnockbackModifier()
    {
        CommonConfigSnapshot config = get();
        return config == null ? 1F : config.gunHitKnockbackModifier();
    }

    /** Global multiplier of the push-back a gun's Knockback gives its shooter. */
    public static float gunShooterKnockbackModifier()
    {
        CommonConfigSnapshot config = get();
        return config == null ? 1F : config.gunShooterKnockbackModifier();
    }

    /** Impulse mass in kg assumed for a driveable of this class that declares no usable mass. */
    public static double fallbackImpulseMassKg(@Nullable EnumVehicleCategory category)
    {
        CommonConfigSnapshot config = get();
        double tons;
        if (category == EnumVehicleCategory.AIRCRAFT)
            tons = config == null ? DEFAULT_FALLBACK_AIRCRAFT_MASS_TONS : config.fallbackAircraftMassTons();
        else
            tons = config == null ? DEFAULT_FALLBACK_GROUND_VEHICLE_MASS_TONS : config.fallbackGroundVehicleMassTons();
        return tons * KILOGRAMS_PER_TON;
    }

    /** Impulse mass in kg assumed for an AA gun that declares no RealMassKg. */
    public static double fallbackAAGunMassKg()
    {
        CommonConfigSnapshot config = get();
        return (config == null ? DEFAULT_FALLBACK_AA_GUN_MASS_TONS : config.fallbackAAGunMassTons()) * KILOGRAMS_PER_TON;
    }

    public static double realisticVehicleHealthScale()
    {
        CommonConfigSnapshot config = get();
        return config == null ? DEFAULT_REALISTIC_VEHICLE_HEALTH_SCALE : config.realisticVehicleHealthScale();
    }

    public static boolean driveableCollisionsBreakBlocks()
    {
        CommonConfigSnapshot config = get();
        return config != null && config.driveableCollisionsBreakBlocks();
    }

    public static boolean parachutesCanBeHit()
    {
        CommonConfigSnapshot config = get();
        return config != null && config.parachutesCanBeHit();
    }

    public static void setParachutesCanBeHit(boolean enabled)
    {
        setRuntimeValue(PARACHUTES_CAN_BE_HIT.getPath(), enabled);
    }

    /** @return the armor durability policy; content pack definitions decide before the configuration is loaded */
    public static EnumBreakableArmor breakableArmor()
    {
        CommonConfigSnapshot config = get();
        return config == null ? EnumBreakableArmor.CONTENT_PACK : config.breakableArmor();
    }

    public static void setBreakableArmor(EnumBreakableArmor mode)
    {
        setRuntimeValue(List.of("Armor Settings", "breakableArmor"), mode.name());
    }

    /** @return when players may change their species themselves */
    public static EnumSpeciesChanges speciesChanges()
    {
        return species().changes();
    }

    /** @return who gets the armor that is the body of a species without carrying it */
    public static EnumFreeSpeciesArmor freeSpeciesArmor()
    {
        return species().freeArmor();
    }

    /** @return the sites players may use a skin from by its web address */
    public static List<String> skinHosts()
    {
        return species().skinHosts();
    }

    public static boolean autoRefillVehicleAmmo()
    {
        CommonConfigSnapshot config = get();
        return config == null || config.autoRefillVehicleAmmo();
    }

    public static boolean splitHeadAndTorsoHitboxes()
    {
        CommonConfigSnapshot config = get();
        return config != null && config.splitHeadAndTorsoHitboxes();
    }

    public static boolean gunsInDestroyedPartsWork()
    {
        CommonConfigSnapshot config = get();
        return config != null && config.gunsInDestroyedPartsWork();
    }

    /** @return ticks a destroyed driveable stays as a wreck, or 0 when it is removed at once */
    public static int driveableWreckLifetimeTicks()
    {
        CommonConfigSnapshot config = get();
        return config == null ? 0 : 20 * Math.max(0, config.driveableWreckLifetime());
    }

    /** Default minimum melee damage in health points; content definitions and NPCs can override it. */
    public static float driveableMeleeDamageThreshold()
    {
        CommonConfigSnapshot config = get();
        return config == null ? 10F : (float) config.driveableMeleeDamageThreshold();
    }

    public static double maxArmorImpactAngleDeg()
    {
        CommonConfigSnapshot config = get();
        return config == null ? DEFAULT_MAX_ARMOR_IMPACT_ANGLE_DEG : config.maxArmorImpactAngleDeg();
    }

    public static double armoredBlastResistanceKPaPerMm()
    {
        CommonConfigSnapshot config = get();
        return config == null ? DEFAULT_ARMORED_BLAST_RESISTANCE_KPA_PER_MM : config.armoredBlastResistanceKPaPerMm();
    }

    public static double minimumBlastDistanceMeters()
    {
        CommonConfigSnapshot config = get();
        return config == null ? DEFAULT_MINIMUM_BLAST_DISTANCE_METERS : config.minimumBlastDistanceMeters();
    }

    /** Hard ceiling in blocks on any explosion, blast or fragmentation radius. */
    public static double maxExplosionRadius()
    {
        CommonConfigSnapshot config = get();
        return config == null ? DEFAULT_MAX_EXPLOSION_RADIUS : config.maxExplosionRadius();
    }

    /** Hard ceiling in blocks on the blast and fragmentation radii. */
    public static double maxBlastRadius()
    {
        CommonConfigSnapshot config = get();
        return config == null ? DEFAULT_MAX_BLAST_RADIUS : config.maxBlastRadius();
    }

    public static double heatDamageReference()
    {
        CommonConfigSnapshot config = get();
        return config == null ? DEFAULT_HEAT_DAMAGE_REFERENCE : config.heatDamageReference();
    }

    public static double heatCrewSpallDamage()
    {
        CommonConfigSnapshot config = get();
        return config == null ? DEFAULT_HEAT_CREW_SPALL_DAMAGE : config.heatCrewSpallDamage();
    }

    public static boolean distantContactsEnabled()
    {
        CommonConfigSnapshot config = get();
        return config == null ? DEFAULT_DISTANT_CONTACTS_ENABLED : config.distantContactsEnabled();
    }

    public static double distantContactRange()
    {
        CommonConfigSnapshot config = get();
        return config == null ? DEFAULT_DISTANT_CONTACT_RANGE : config.distantContactRange();
    }

    public static int distantContactUpdateInterval()
    {
        CommonConfigSnapshot config = get();
        return config == null ? DEFAULT_DISTANT_CONTACT_UPDATE_INTERVAL : config.distantContactUpdateInterval();
    }

    public static int distantContactMaxCount()
    {
        CommonConfigSnapshot config = get();
        return config == null ? DEFAULT_DISTANT_CONTACT_MAX_COUNT : config.distantContactMaxCount();
    }

    public static double distantExplosionRange()
    {
        CommonConfigSnapshot config = get();
        return config == null ? DEFAULT_DISTANT_EXPLOSION_RANGE : config.distantExplosionRange();
    }

    public static double distantExplosionMinRadius()
    {
        CommonConfigSnapshot config = get();
        return config == null ? DEFAULT_DISTANT_EXPLOSION_MIN_RADIUS : config.distantExplosionMinRadius();
    }

    public static double kineticPenetrationReference()
    {
        CommonConfigSnapshot config = get();
        return config == null ? DEFAULT_KINETIC_PENETRATION_REFERENCE : config.kineticPenetrationReference();
    }

    public static boolean forceDefenseAsModernArmor()
    {
        CommonConfigSnapshot config = get();
        return config != null && config.forceDefenseAsModernArmor();
    }

    public static String defaultEngine(EnumType type)
    {
        CommonConfigSnapshot config = get();
        if (config == null || type == null)
            return "";
        return switch (type)
        {
            case VEHICLE -> config.defaultVehicleEngine();
            case PLANE -> config.defaultPlaneEngine();
            case MECHA -> config.defaultMechaEngine();
            default -> "";
        };
    }

    public static boolean forceAllowAllAttachments()
    {
        CommonConfigSnapshot config = get();
        return config != null && config.forceAllowAllAttachments();
    }

    public static boolean disableDualWielding()
    {
        CommonConfigSnapshot config = get();
        return config != null && config.disableDualWielding();
    }

    /** Whether new players get a starter kit. Server only. */
    public static boolean isStarterKitEnabled()
    {
        return STARTER_KIT.get();
    }

    /** The lines of the starter kit as the config has them. Server only. */
    public static List<String> getStarterKitItems()
    {
        return List.copyOf(STARTER_KIT_ITEMS.get());
    }

    public static boolean reloadOnEmptyFire()
    {
        CommonConfigSnapshot config = get();
        return config == null || config.reloadOnEmptyFire();
    }

    /**
     * Whether a compatible ammo stack in the offhand may decide which ammo type a reload uses.
     * The server can forbid it for everyone; each player still chooses on their own client.
     */
    public static boolean preferOffhandAmmoOnReload()
    {
        CommonConfigSnapshot config = get();
        return config == null || config.preferOffhandAmmoOnReload();
    }

    /** Whether every player may reload guns without carrying their ammunition. */
    public static boolean gunDevMode()
    {
        CommonConfigSnapshot config = get();
        return config != null && config.gunDevMode();
    }

    public static double maxPlayerHealth()
    {
        CommonConfigSnapshot config = get();
        return config == null ? DEFAULT_MAX_PLAYER_HEALTH : config.maxPlayerHealth();
    }

    public static boolean enableKillMessages()
    {
        CommonConfigSnapshot config = get();
        return config == null || config.enableKillMessages();
    }

    public static double explosionParticleRange()
    {
        CommonConfigSnapshot config = get();
        return config == null ? DEFAULT_EXPLOSION_PARTICLE_RANGE : config.explosionParticleRange();
    }

    public static boolean showBotKillsInKillFeed()
    {
        CommonConfigSnapshot config = get();
        return config == null || config.showBotKillsInKillFeed();
    }

    public static boolean showDistanceInKillMessage()
    {
        CommonConfigSnapshot config = get();
        return config == null || config.showDistanceInKillMessage();
    }

    /** Starting height for new poles and older saves without an individual height. */
    public static int defaultFlagpoleHeight()
    {
        CommonConfigSnapshot config = get();
        return config == null ? DEFAULT_FLAGPOLE_HEIGHT : Math.max(MIN_FLAGPOLE_HEIGHT, Math.min(MAX_FLAGPOLE_HEIGHT, config.defaultFlagpoleHeight()));
    }

    /** Lag compensation: snapshots every bullet rewinds by before the shooter's ping is considered. */
    public static int bulletSnapshotMin()
    {
        CommonConfigSnapshot config = get();
        return config == null ? 0 : config.bulletSnapshotMin();
    }

    /** Lag compensation: milliseconds of shooter ping per additional snapshot; 0 ignores ping. */
    public static int bulletSnapshotDivisor()
    {
        CommonConfigSnapshot config = get();
        return config == null ? 50 : config.bulletSnapshotDivisor();
    }

    /** Persists both lag compensation values, as {@code /teams admin bltss} does. Server thread only. */
    public static boolean setBulletSnapshot(int min, int divisor)
    {
        boolean changed = setRuntimeValue(List.of(SECTION_TEAMS, "bulletSnapshotMin"), min);
        return setRuntimeValue(List.of(SECTION_TEAMS, "bulletSnapshotDivisor"), divisor) || changed;
    }

    public static EnumPlayerAimPose playerAimPose()
    {
        CommonConfigSnapshot config = get();
        return config == null ? EnumPlayerAimPose.FREE_CHOICE : config.playerAimPose();
    }

    public static EnumEntityAimPose entityAimPose()
    {
        CommonConfigSnapshot config = get();
        return config == null ? EnumEntityAimPose.DYNAMIC : config.entityAimPose();
    }

    public static boolean isProneDisabled()
    {
        CommonConfigSnapshot config = get();
        return config != null && !config.allowProne();
    }

    public static int driveableTrackingRange()
    {
        CommonConfigSnapshot config = get();
        return config == null ? 512 : config.driveableTrackingRange();
    }

    public static int flanNpcTrackingRange()
    {
        CommonConfigSnapshot config = get();
        return config == null ? 256 : config.flanNpcTrackingRange();
    }

    public static boolean loadChunksToSimulationDistance()
    {
        CommonConfigSnapshot config = get();
        return config == null || config.loadChunksToSimulationDistance();
    }

    public static int aaGunTrackingRange()
    {
        CommonConfigSnapshot config = get();
        return config == null ? aaGunRegistrationTrackingRange() : config.aaGunTrackingRange();
    }

    public static int bulletRegistrationTrackingRange()
    {
        return earlyEntityTrackingRanges().bullet();
    }

    public static int grenadeRegistrationTrackingRange()
    {
        return earlyEntityTrackingRanges().grenade();
    }

    public static int deployedGunRegistrationTrackingRange()
    {
        return earlyEntityTrackingRanges().deployedGun();
    }

    public static int aaGunRegistrationTrackingRange()
    {
        return earlyEntityTrackingRanges().aaGun();
    }

    private static EntityTrackingRanges earlyEntityTrackingRanges()
    {
        EntityTrackingRanges cached = earlyEntityTrackingRanges.get();
        if (cached != null)
            return cached;

        EntityTrackingRanges loaded = readEarlyEntityTrackingRanges();
        if (earlyEntityTrackingRanges.compareAndSet(null, loaded))
            return loaded;

        return earlyEntityTrackingRanges.get();
    }

    private static EntityTrackingRanges readEarlyEntityTrackingRanges()
    {
        EntityTrackingRanges defaults = new EntityTrackingRanges(DEFAULT_BULLET_TRACKING_RANGE, DEFAULT_GRENADE_TRACKING_RANGE, DEFAULT_DEPLOYED_GUN_TRACKING_RANGE, DEFAULT_AA_GUN_TRACKING_RANGE);
        Path configPath = PlatformPaths.configDir().resolve(FlansMod.MOD_ID + "-common.toml");
        if (!Files.isRegularFile(configPath))
            return defaults;

        try (FileConfig config = FileConfig.of(configPath, TomlFormat.instance()))
        {
            config.load();
            return new EntityTrackingRanges(readEarlyEntityTrackingRange(config, configPath, "bulletTrackingRange", DEFAULT_BULLET_TRACKING_RANGE),
                readEarlyEntityTrackingRange(config, configPath, "grenadeTrackingRange", DEFAULT_GRENADE_TRACKING_RANGE),
                readEarlyEntityTrackingRange(config, configPath, "deployedGunTrackingRange", DEFAULT_DEPLOYED_GUN_TRACKING_RANGE),
                readEarlyEntityTrackingRange(config, configPath, "aaGunTrackingRange", DEFAULT_AA_GUN_TRACKING_RANGE));
        }
        catch (Exception e)
        {
            FlansLog.log.warn("Unable to read early entity tracking settings from {}. Using defaults: {}", configPath, e.toString());
            return defaults;
        }
    }

    private static int readEarlyEntityTrackingRange(FileConfig config, Path configPath, String key, int defaultValue)
    {
        Object raw = config.get(List.of(ENTITY_TRACKING_CONFIG_SECTION, key));
        if (raw == null)
            return defaultValue;

        if (raw instanceof Number number)
        {
            long value = number.longValue();
            if (value >= MIN_ENTITY_TRACKING_RANGE && value <= MAX_ENTITY_TRACKING_RANGE)
                return (int) value;
        }

        FlansLog.log.warn("Ignoring invalid {} in {}: {}. Expected integer in range [{}, {}].", key, configPath, raw, MIN_ENTITY_TRACKING_RANGE, MAX_ENTITY_TRACKING_RANGE);
        return defaultValue;
    }

    /** Server-side spawn setting. */
    public static int pillagerGunSpawnRate()
    {
        return PILLAGER_GUN_SPAWN_RATE.get();
    }

    public static double lockOnRange()
    {
        CommonConfigSnapshot config = get();
        return config == null ? LOCK_ON_RANGE.get() : config.lockOnRange();
    }

    public static int ricochetSparkCount()
    {
        return RICOCHET_SPARK_COUNT.get();
    }

    public static boolean realisticProjectileDrag()
    {
        return REALISTIC_PROJECTILE_DRAG.get();
    }

    public static double projectileDragScale()
    {
        return PROJECTILE_DRAG_SCALE.get();
    }

    public static boolean projectileChunkLoading()
    {
        return PROJECTILE_CHUNK_LOADING.get();
    }

    public static int projectileChunkTicketsPerPlayer()
    {
        return PROJECTILE_CHUNK_TICKETS_PER_PLAYER.get();
    }

    public static int projectileChunkTicketsPerServer()
    {
        return PROJECTILE_CHUNK_TICKETS_PER_SERVER.get();
    }

    public static int projectileChunkLoadingDistance()
    {
        return PROJECTILE_CHUNK_LOADING_DISTANCE.get();
    }

    public static int flakParticlesRange()
    {
        CommonConfigSnapshot config = get();
        return config == null ? FLAK_PARTICLES_RANGE.get() : config.flakParticlesRange();
    }

    public static double entityHitParticleRange()
    {
        CommonConfigSnapshot config = get();
        return config == null ? ENTITY_HIT_PARTICLE_RANGE.get() : config.entityHitParticleRange();
    }

    public static double blockHitParticleRange()
    {
        CommonConfigSnapshot config = get();
        return config == null ? BLOCK_HIT_PARTICLE_RANGE.get() : config.blockHitParticleRange();
    }

    public static int smokeParticlesCount()
    {
        CommonConfigSnapshot config = get();
        return config == null ? SMOKE_PARTICLES_COUNT.get() : config.smokeParticlesCount();
    }

    public static double smokeParticlesRange()
    {
        CommonConfigSnapshot config = get();
        return config == null ? SMOKE_PARTICLES_RANGE.get() : config.smokeParticlesRange();
    }

    public static void applyServerSnapshot(CommonConfigSnapshot config)
    {
        DimensionFactors factors = new DimensionFactors(parseDimensionFactors(config.dimensionGravityFactors()), parseDimensionFactors(config.dimensionDragFactors()));
        serverOverride.set(new ServerConfigSnapshot(config, factors));
        rebuildPenetrableBlocks(config.penetrableBlocksLines());
        FluidFuel.rebuild(config.fluidFuelLines());
    }

    public static void clearServerOverride()
    {
        serverOverride.set(null);
        CommonConfigSnapshot config = instance.get();
        if (config != null)
        {
            rebuildPenetrableBlocks(config.penetrableBlocksLines());
            FluidFuel.rebuild(config.fluidFuelLines());
        }
    }

    /**
     * The few server settings the quick options screen offers directly, so that an operator does not have
     * to walk the full common settings list for the ones that come up during a game.
     */
    @Getter
    @AllArgsConstructor
    public enum RuntimeOption
    {
        // spotless:off
        FORCE_UNCENSORED_CONTENT(() -> ModCommonConfig.FORCE_UNCENSORED_CONTENT, QuickSection.SERVER),
        UNCENSORED_CONTENT_BY_DEFAULT(() -> ModCommonConfig.UNCENSORED_CONTENT_BY_DEFAULT, QuickSection.SERVER),
        DISABLE_CROSSHAIR_FOR_GUNS(() -> ModCommonConfig.DISABLE_CROSSHAIR_FOR_GUNS, QuickSection.SERVER),
        DISABLE_CROSSHAIR_WHILE_SCOPED(() -> ModCommonConfig.DISABLE_CROSSHAIR_WHILE_SCOPED, QuickSection.SERVER),
        ALLOW_GUN_CROSSHAIR_OVERRIDE(() -> ModCommonConfig.ALLOW_GUN_CROSSHAIR_OVERRIDE, QuickSection.SERVER),
        EXPLOSIONS_BREAK_BLOCKS(() -> ModCommonConfig.EXPLOSIONS_BREAK_BLOCKS, QuickSection.SERVER),
        FLAN_EXPLOSIONS_DROP_BLOCKS(() -> ModCommonConfig.FLAN_EXPLOSIONS_DROP_BLOCKS, QuickSection.SERVER),
        DRIVEABLE_COLLISIONS_BREAK_BLOCKS(() -> ModCommonConfig.DRIVEABLE_COLLISIONS_BREAK_BLOCKS, QuickSection.SERVER),
        BULLET_FLYBY_SOUNDS(() -> ModCommonConfig.BULLET_FLYBY_SOUNDS, QuickSection.SERVER),
        BULLET_FLYBY_RANGE_MULTIPLIER(() -> ModCommonConfig.BULLET_FLYBY_RANGE_MULTIPLIER, QuickSection.SERVER),
        VEHICLE_SCREEN_SHAKE(() -> ModCommonConfig.VEHICLE_SCREEN_SHAKE, QuickSection.SERVER),
        GUN_SCREEN_SHAKE(() -> ModCommonConfig.GUN_SCREEN_SHAKE, QuickSection.SERVER),
        EXPLOSION_SCREEN_SHAKE(() -> ModCommonConfig.EXPLOSION_SCREEN_SHAKE, QuickSection.SERVER),
        EXPLOSION_SHAKE_INTENSITY(() -> ModCommonConfig.EXPLOSION_SHAKE_INTENSITY, QuickSection.SERVER),
        EXPLOSION_SHAKE_DURATION(() -> ModCommonConfig.EXPLOSION_SHAKE_DURATION, QuickSection.SERVER),
        SUPPRESSION_DURATION(() -> ModCommonConfig.SUPPRESSION_DURATION, QuickSection.SERVER),
        SUPPRESSION_CAMERA_ROLL(() -> ModCommonConfig.SUPPRESSION_CAMERA_ROLL, QuickSection.SERVER),
        SUPPRESSION_VIGNETTE(() -> ModCommonConfig.SUPPRESSION_VIGNETTE, QuickSection.SERVER),
        NEAR_MISS_SUPPRESSION(() -> ModCommonConfig.NEAR_MISS_SUPPRESSION, QuickSection.SERVER),
        SUPPRESSION_RANGE_MULTIPLIER(() -> ModCommonConfig.SUPPRESSION_RANGE_MULTIPLIER, QuickSection.SERVER),
        SUPPRESSION_INTENSITY(() -> ModCommonConfig.SUPPRESSION_INTENSITY, QuickSection.SERVER),
        SUPPRESSION_AFFECTS_RIDERS(() -> ModCommonConfig.SUPPRESSION_AFFECTS_RIDERS, QuickSection.SERVER),
        SHOOTABLES_CAN_BREAK_GLASS(() -> ModCommonConfig.SHOOTABLES_CAN_BREAK_GLASS, QuickSection.SERVER),
        PLAYER_AIM_POSE(() -> ModCommonConfig.PLAYER_AIM_POSE, QuickSection.SERVER),
        ENTITY_AIM_POSE(() -> ModCommonConfig.ENTITY_AIM_POSE, QuickSection.SERVER),
        ALLOW_PRONE(() -> ModCommonConfig.ALLOW_PRONE, QuickSection.SERVER),
        STARTER_KIT(() -> ModCommonConfig.STARTER_KIT, QuickSection.SERVER),
        DRIVEABLE_TRACKING_RANGE(() -> ModCommonConfig.DRIVEABLE_TRACKING_RANGE, QuickSection.SERVER),
        FLAN_NPC_TRACKING_RANGE(() -> ModCommonConfig.FLAN_NPC_TRACKING_RANGE, QuickSection.SERVER),
        LOAD_CHUNKS_TO_SIMULATION_DISTANCE(() -> ModCommonConfig.LOAD_CHUNKS_TO_SIMULATION_DISTANCE, QuickSection.SERVER),
        RELOAD_SOUND_RANGE(() -> ModCommonConfig.RELOAD_SOUND_RANGE, QuickSection.SOUNDS),
        GUN_ACTION_SOUND_RANGE(() -> ModCommonConfig.GUN_ACTION_SOUND_RANGE, QuickSection.SOUNDS),
        MELEE_SOUND_RANGE(() -> ModCommonConfig.MELEE_SOUND_RANGE, QuickSection.SOUNDS),
        GRENADE_THROW_SOUND_RANGE(() -> ModCommonConfig.GRENADE_THROW_SOUND_RANGE, QuickSection.SOUNDS),
        GUN_LOCK_ON_SOUND_RANGE(() -> ModCommonConfig.GUN_LOCK_ON_SOUND_RANGE, QuickSection.SOUNDS),
        GUN_FIRE_SOUND_RANGE(() -> ModCommonConfig.GUN_FIRE_SOUND_RANGE, QuickSection.SOUNDS),
        EXPLOSION_SOUND_RANGE(() -> ModCommonConfig.EXPLOSION_SOUND_RANGE, QuickSection.SOUNDS),
        VEHICLE_SOUND_RANGE(() -> ModCommonConfig.VEHICLE_SOUND_RANGE, QuickSection.SOUNDS),
        PLANE_SOUND_RANGE(() -> ModCommonConfig.PLANE_SOUND_RANGE, QuickSection.SOUNDS),
        VEHICLE_UTILITY_SOUND_RANGE(() -> ModCommonConfig.VEHICLE_UTILITY_SOUND_RANGE, QuickSection.SOUNDS),
        VEHICLE_FLARE_SOUND_RANGE(() -> ModCommonConfig.VEHICLE_FLARE_SOUND_RANGE, QuickSection.SOUNDS),
        VEHICLE_LOCK_ON_SOUND_RANGE(() -> ModCommonConfig.VEHICLE_LOCK_ON_SOUND_RANGE, QuickSection.SOUNDS),
        VEHICLE_LOCKED_ON_SOUND_RANGE(() -> ModCommonConfig.VEHICLE_LOCKED_ON_SOUND_RANGE, QuickSection.SOUNDS),
        BULLET_HIT_SOUND_RANGE(() -> ModCommonConfig.BULLET_HIT_SOUND_RANGE, QuickSection.SOUNDS),
        GRENADE_STICK_SOUND_RANGE(() -> ModCommonConfig.GRENADE_STICK_SOUND_RANGE, QuickSection.SOUNDS),
        GRENADE_FLASH_SOUND_RANGE(() -> ModCommonConfig.GRENADE_FLASH_SOUND_RANGE, QuickSection.SOUNDS),
        OVERRIDE_PACK_SOUND_RANGES(() -> ModCommonConfig.OVERRIDE_PACK_SOUND_RANGES, QuickSection.SOUNDS),
        SHOW_BOT_KILLS_IN_KILL_FEED(() -> ModCommonConfig.SHOW_BOT_KILLS_IN_KILL_FEED, QuickSection.SERVER);
        // spotless:on

        /** Deferred so that the enum can be loaded before the outer config spec is built. */
        private final Supplier<? extends ConfigValue<?>> configValue;
        /** The quick screen heading this setting is listed under. */
        private final QuickSection section;
    }

    /**
     * The range of a sound a content pack may set with a {@code *SoundRange} line: the pack's value when it
     * has one and {@code overridePackSoundRanges} is off, otherwise the server setting.
     *
     * @param packRange
     *            the pack's value, zero or negative when the pack sets none
     */
    public static float packSoundRange(float packRange, float configRange)
    {
        return packRange > 0F && !get().overridePackSoundRanges() ? packRange : configRange;
    }

    /** Whether this entry is one of the sound ranges, which the options screens tune by the block. */
    public static boolean isSoundRange(ConfigValue<?> value)
    {
        List<String> path = value.getPath();
        return path.size() == 2 && SOUND_SETTINGS_SECTION.equals(path.get(0));
    }

    /** Headings of the server settings on the quick options screen, in display order. */
    public enum QuickSection
    {
        SERVER, SOUNDS
    }

    /**
     * Change one common config entry while the game runs, persist it and tell every connected client. The
     * spec validates the value first. Server side only: the caller is responsible for checking that the
     * player is allowed to make the change.
     *
     * @return whether the setting actually changed
     */
    public static boolean setRuntimeValue(List<String> path, Object value)
    {
        if (!ConfigSpecValues.apply(configSpec, path, value))
            return false;

        configSpec.save();
        bake();
        ModCommonConfigSync.resyncAllClientsIfServer();
        ModCommonConfigSync.resyncCommonConfigValuesIfServer();
        return true;
    }

    public static void bake()
    {
        CommonConfigSnapshot config = readConfig();
        instance.set(config);
        com.flansmodultimate.common.entity.EntityDistancePolicy.requestTrackingRefresh();
        localDimensionFactors.set(new DimensionFactors(parseDimensionFactors(config.dimensionGravityFactors()), parseDimensionFactors(config.dimensionDragFactors())));
        rebuildPenetrableBlocks(config.penetrableBlocksLines());
        FluidFuel.rebuild(config.fluidFuelLines());
        DigitalAmmoSupplyHandler.reloadSupplyBlocks();
    }

    private static void rebuildPenetrableBlocks(List<String> lines)
    {
        PenetrableBlock.clear();

        for (String line : lines)
        {
            String trimmed = line.trim();
            if (trimmed.isEmpty() || trimmed.startsWith("#"))
                continue;

            String[] parts = trimmed.split(";");
            if (parts.length != 3)
            {
                FlansLog.log.warn("Invalid config line: {}", line);
                continue;
            }

            String idStr = parts[0].trim();
            String hardnessStr = parts[1].trim();
            String breaksStr = parts[2].trim();

            try
            {
                ResourceLocation id = ResourceLocation.parse(idStr);
                double hardness = Double.parseDouble(hardnessStr);
                boolean breaks = Boolean.parseBoolean(breaksStr);
                PenetrableBlock.put(id, new PenetrableBlock(hardness, breaks));
            }
            catch (Exception e)
            {
                FlansLog.log.error("Failed to parse line '{}': {}", line, e.getMessage());
            }
        }
    }

    private record EntityTrackingRanges(int bullet, int grenade, int deployedGun, int aaGun)
    {}

}
