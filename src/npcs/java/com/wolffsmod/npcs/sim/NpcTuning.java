package com.wolffsmod.npcs.sim;

import com.wolffsmod.npcs.combat.NpcSkill;
import com.wolffsmod.npcs.combat.NpcWeaponSettings;
import com.wolffsmod.npcs.tactics.AirTargets;
import com.wolffsmod.npcs.tactics.NpcTacticalProfile;
import noppes.npcs.entity.EntityNPCInterface;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

import java.util.*;

/**
 * Per-NPC numbers and choices behind the simulation switches: aim speeds, turn rates, terrain limits, line-of-sight
 * limits, search and path intervals. Every value is a whole number within fixed bounds; a value the save does not
 * mention keeps its default, so NPCs saved before a value existed behave as its default describes.
 */
public final class NpcTuning
{
    public static final String NBT_KEY = "WolffsModTuning";

    private final int[] values = new int[Value.values().length];

    /** One tunable number. A value of 0 for a speed or rate means the model decides. */
    public enum Value
    {
        /** Traverse speed in degrees per second; 0 takes the speed the model's seat states. */
        AIM_SPEED_YAW(0, 0, 3600),
        /** Elevation speed in degrees per second; 0 takes the speed the model's seat states. */
        AIM_SPEED_PITCH(0, 0, 3600),
        /** How far, in degrees, the gun may be off its solution and still fire. */
        ALIGN_TOLERANCE(4, 1, 45),
        /** Hull turn rate in degrees per second; 0 takes a rate fitting the model kind. */
        HULL_TURN_RATE(0, 0, 3600),
        /** Share of its speed, in percent, a vehicle keeps while its hull points away from where it wants to go. */
        THROTTLE_FLOOR(15, 0, 100),
        /** Index into {@link Terrain}. */
        TERRAIN(0, 0, Terrain.values().length - 1),
        /** Deepest water, in blocks, a ground profile wades through. */
        MAX_WADE_DEPTH(1, 0, 64),
        /** Shallowest water, in blocks, a watercraft floats in. */
        MIN_WATER_DEPTH(1, 1, 64),
        /** Speed on land in tenths of a block per second; 0 takes the top speed of a vehicle model, or keeps the NPC's walking speed. */
        LAND_SPEED(0, 0, 600),
        /** Speed in water in tenths of a block per second; 0 keeps the default swimming speed. */
        WATER_SPEED(0, 0, 600),
        /** Index into {@link Sight}. */
        SIGHT(0, 0, Sight.values().length - 1),
        /** Transparent blocks the NPC sees through. */
        VISION_LIMIT(8, 0, 64),
        /** Transparent blocks the NPC fires through. */
        FIRE_LIMIT(4, 0, 64),
        /** Blocks beyond its aggro range at which the NPC keeps a target it already has; a tactical manoeuvre adds its own radius. */
        TARGET_MARGIN(0, 0, 256),
        /** Ticks between searches of the surroundings up to 32 blocks; 0 takes the interval set for the whole server. */
        SEARCH_NEAR_INTERVAL(0, 0, 200),
        /** Ticks between searches of the farthest band; the bands in between scale from the near interval to this. */
        SEARCH_FAR_INTERVAL(0, 0, 600),
        /** Ticks between path searches while pursuing a moving target. */
        PATH_RETRY_INTERVAL(10, 1, 100),
        /** Blocks of detour a path search may take beyond the distance to its goal. */
        PATH_MARGIN(24, 8, 128),
        /** Distance to the nearest player, in blocks, within which an NPC told to stay active keeps simulating. */
        ACTIVE_RANGE(128, 32, 512),
        /**
         * Rounds of one kind put into an inventory slot when an NPC is stocked with ammunition, for ordnance such as a tank
         * shell whose item stacks only one high; ammunition that stacks higher is stocked a full stack at a time.
         */
        AMMO_STOCK(16, 1, 64),
        /** Index into {@link DrivePreset}; choosing one fills in the driving values, which stay editable. */
        DRIVE_PRESET(0, 0, DrivePreset.values().length - 1),
        /** Index into {@link DriveType}. */
        DRIVE_TYPE(0, 0, DriveType.values().length - 1),
        /** Share of full throttle gained per second, in percent; 0 takes the vehicle model's engine response, or uses 100. */
        DRIVE_ACCELERATION(0, 0, 2000),
        /** Share of full throttle shed per second while braking, in percent; 0 takes the vehicle model's brakes, or uses 250. */
        DRIVE_BRAKING(0, 0, 2000),
        /** Share of full throttle shed per second while coasting, in percent; 0 takes the vehicle model's rolling resistance, or uses 60. */
        DRIVE_COASTING(0, 0, 2000),
        /** Top speed in reverse as a share of forward speed, in percent; 0 inherits the model or uses 40. */
        DRIVE_REVERSE_SPEED(0, 0, 100),
        /** Smallest turning circle radius in tenths of a block; 0 takes the radius of the vehicle type. */
        TURN_RADIUS(0, 0, 640),
        /** Blocks of path ahead the vehicle steers for and looks for corners in. */
        DRIVE_LOOKAHEAD(4, 1, 32),
        /** Share of its speed, in percent, a vehicle keeps through a right-angle corner. */
        CORNER_SPEED(45, 5, 100),
        /** Blocks from the end of its path at which a vehicle stops; 0 drives all the way. */
        STOP_DISTANCE(0, 0, 32),
        /** Degrees off the hull beyond which a nearby goal is reached in reverse. */
        REVERSE_ANGLE(110, 45, 179),
        /** Blocks within which a goal behind the vehicle is reached in reverse rather than by turning round. */
        REVERSE_DISTANCE(10, 1, 64),
        /** Blocks kept to a vehicle ahead; 0 ignores other vehicles. */
        FOLLOW_DISTANCE(5, 0, 32),
        /** Index into {@link Flight}. */
        FLIGHT_TYPE(0, 0, Flight.values().length - 1),
        /** Blocks above the terrain an aircraft climbs to before it attacks. */
        ATTACK_ALTITUDE(20, 0, 256),
        /** Speed of a plane in tenths of a block per second; 0 keeps it between a stall and a top speed. */
        FLIGHT_SPEED(0, 0, 600),
        /** Blocks below the surface a watercraft runs at; 0 floats. */
        SUBMARINE_DEPTH(0, 0, 64),
        /** Index into {@link WeaponSwitch}. */
        WEAPON_SWITCH(0, 0, WeaponSwitch.values().length - 1),
        /** Index into {@link Tactic}. */
        TACTIC(0, 0, Tactic.values().length - 1),
        /** Blocks from its target a tactic keeps the NPC at; 0 takes a share of its firing range that suits its weapon. */
        TACTIC_DISTANCE(0, 0, 256),
        /** Blocks around it in which an NPC fighting from cover looks for some. */
        COVER_RADIUS(8, 2, 16),
        /** Blocks a vehicle, aircraft or ship keeps beyond the reach of its own explosive rounds before it fires them. */
        BLAST_MARGIN(4, 0, 64),
        /** Blocks around it in which an NPC that drives Flan's driveables looks for one to board. */
        BOARD_RANGE(16, 2, 64),
        /** Index into {@link Claim}. */
        TAKE_DRIVEABLES(0, 0, Claim.values().length - 1),
        /** Blocks a vehicle an NPC drives keeps to a driveable ahead; 0 ignores them. */
        KEEP_DISTANCE(5, 0, 32),
        /** Blocks above the terrain a plane an NPC flies cruises and circles at. */
        CRUISE_HEIGHT(32, 16, 128),
        /** Blocks above the terrain a plane an NPC flies makes for its target at, before it dives on it. */
        ATTACK_HEIGHT(24, 12, 128),
        /** Blocks round where it has nowhere further to go that a plane an NPC flies circles at. */
        CIRCLE_RADIUS(48, 16, 160),
        /** Seconds a plane an NPC flies circles with nothing to do before it lands; 0 keeps it in the air. */
        PLANE_LANDING_DELAY(30, 0, 600),
        /** Blocks above the terrain a helicopter an NPC flies flies and hovers at. */
        HOVER_HEIGHT(16, 10, 64),
        /** Seconds a helicopter an NPC flies hovers with nothing to do before it lands; 0 keeps it in the air. */
        HELICOPTER_LANDING_DELAY(10, 0, 600),
        /** Percent of its tank under which an aircraft an NPC flies heads home to land; 0 flies on to the last drop. */
        LOW_FUEL(15, 0, 50),
        /** Optional search intervals by distance band; 0 retains the interpolated near/far interval for that band. */
        SEARCH_BAND_0_INTERVAL(0, 0, 1200), SEARCH_BAND_1_INTERVAL(0, 0, 1200), SEARCH_BAND_2_INTERVAL(0, 0, 1200), SEARCH_BAND_3_INTERVAL(0, 0, 1200), SEARCH_BAND_4_INTERVAL(0, 0,
            1200), SEARCH_BAND_5_INTERVAL(0, 0, 1200),
        /** Index into {@link AimPose}; by default the server's mob aim rule applies. */
        AIM_POSE(0, 0, AimPose.values().length - 1),
        /** Ticks to build from zero to the maximum yaw rate; 0 keeps immediate steering. */
        STEERING_RESPONSE(0, 0, 100),
        /** Index into {@link StationaryTurn}; permission never grants stationary turns to wheeled vehicles. */
        STATIONARY_TURN(1, 0, StationaryTurn.values().length - 1),
        /** Traffic braking threshold in tenths of a block; 0 keeps half the following distance. */
        TRAFFIC_STOP_GAP(0, 0, 320),
        /** Index into {@link Throwing}: how the NPC uses the Flan grenades it carries. */
        GRENADE_USE(Throwing.MODERATE.ordinal(), 0, Throwing.values().length - 1),
        /** Index into {@link Throwing}: how the NPC uses the throwable Flan guns it carries. */
        THROWN_WEAPON_USE(Throwing.MAIN_WEAPON.ordinal(), 0, Throwing.values().length - 1),
        /** Index into {@link Throwing}: how the NPC uses the native throwables it carries. */
        NATIVE_THROWABLE_USE(Throwing.MAIN_WEAPON.ordinal(), 0, Throwing.values().length - 1),
        /** Blocks from every player beyond which the NPC looks for no targets and lets its target go; 0 never. */
        DORMANT_RANGE(0, 0, 512),
        /** Highest step, in tenths of a block, a vehicle or mecha model climbs without jumping; 0 takes its model's step height. */
        STEP_HEIGHT(0, 0, 80),
        /** Most degrees per second a plane or helicopter turns; 0 takes what its speed allows at its steepest bank, or its default. */
        FLIGHT_TURN_RATE(0, 0, 3600),
        /** Fastest climb of a plane or helicopter in tenths of a block per second; 0 takes its model's climb rate, or its default. */
        CLIMB_RATE(0, 0, 600),
        /** Fastest a submarine dives and surfaces, in tenths of a block per second; 0 keeps the default. */
        DIVE_RATE(0, 0, 600),
        /** Speed of a plane with nothing to fight in tenths of a block per second; 0 takes just above the least its model flies at. */
        CRUISE_SPEED(0, 0, 600),
        /** Mass in kilograms, weighed against engine power for the inherited acceleration; 0 takes the model's own, where it states one. */
        MASS(0, 0, 1_000_000),
        /** Reference engine power in kilowatts, weighed against mass for the inherited acceleration; 0 takes the model's own, where it states one. */
        ENGINE_POWER(0, 0, 100_000),
        /**
         * Seconds an NPC that fights back keeps an enemy that hit or shot at it as its target, however far beyond its aggro
         * range, after the last shot; 0 lets it go there as Custom NPCs does.
         */
        THREAT_MEMORY(15, 0, 120),
        /** Blocks within which allied NPCs learn who is shooting at the NPC and fight back too; 0 tells nobody. */
        ALERT_RADIUS(24, 0, 128),
        /** Index into {@link NpcSkill.Level}; choosing one fills in the human limits, which stay editable. */
        SKILL_LEVEL(NpcSkill.Level.ACE.ordinal(), 0, NpcSkill.Level.values().length - 1),
        /** Ticks between first seeing a target and the first shot at it. */
        REACTION_TIME(0, 0, 200),
        /** Ticks, from the first shot on, over which the extra aim error dies away. */
        AIM_SETTLE_TIME(0, 0, 400),
        /** Greatest extra aim error of the first shot, in tenths of a degree. */
        AIM_ERROR(0, 0, 450),
        /** Share, in percent, of a moving target's run the NPC allows for while it leads its target. */
        LEAD_SHARE(100, 0, 100),
        /** Share, in percent, of its damage the NPC deals to players. */
        PLAYER_DAMAGE(100, 0, 400),
        /** Index into {@link Duty}. */
        DUTY(0, 0, Duty.values().length - 1),
        /** Percent of its health below which a soldier falls back to a medic or its home; 0 never falls back. */
        RETREAT_HEALTH(30, 0, 90),
        /** Index into MovementFreedom; local manoeuvres keep combat movement within MANOEUVRE_RADIUS of its anchor. */
        COMBAT_MOVEMENT(1, 0, MovementFreedom.values().length - 1),
        /** Blocks a local combat manoeuvre may carry the NPC from its guard, follower or engagement anchor. */
        MANOEUVRE_RADIUS(24, 4, 128),
        /** Blocks an outmatched soldier tries to gain before reassessing. */
        WITHDRAW_DISTANCE(16, 4, 64),
        /** Blocks between allies at combat positions; 0 disables extra spacing. */
        ALLY_GAP(3, 0, 12),
        /** Behaviour-only preset; INHERIT leaves individual settings as edited. */
        TACTICAL_PROFILE(0, 0, NpcTacticalProfile.values().length - 1),
        /** Maximum blocks of one infantry advance before stopping to fire again. */
        ADVANCE_DISTANCE(6, 2, 12),
        /** Ticks spent returning fire between infantry advances. */
        ADVANCE_FIRE_TICKS(40, 10, 120),
        /** Index into AircraftRole; applies to flying aircraft in and outside battles. */
        AIRCRAFT_ROLE(0, 0, AircraftRole.values().length - 1),
        /** Blocks within which an aircraft evaluates missions across all target-search bands. */
        AIR_SEARCH_RANGE(192, 32, 512),
        /** Greatest extra spread of a vehicle's guns, in tenths of a degree, while its hull runs at speed and turns hard; 0 keeps them steady. */
        MOVING_SPREAD(25, 0, 200),
        /** Seconds the body of an NPC that keeps its corpse stays after the death animation; 0 keeps it until it is removed. */
        CORPSE_TIME(60, 0, 86400),
        /**
         * Seconds a vehicle fights a target further off than it would close to before it puts the crew it carries down; 0
         * puts them down as soon as it has one to fight. Crew it has closed with its target get out whatever this says.
         */
        DISEMBARK_DELAY(5, 0, 120),
        /** Index into {@link WreckLifetime}: whether a retained wreck lasts as long as Flan's driveable wrecks or this NPC's Wreck time. */
        WRECK_LIFETIME(0, 0, WreckLifetime.values().length - 1),
        /** Seconds a retained wreck of the NPC stays with a custom wreck lifetime; 0 keeps it until it is removed. */
        WRECK_TIME(300, 0, 86400),
        /** Index into {@link Despawn}: whether the NPC is removed, as mobs are, once it is far from every player. */
        DESPAWN(0, 0, Despawn.values().length - 1),
        /** Index into {@link Collision}: what pushes the NPC aside when it walks into it. */
        COLLISION(0, 0, Collision.values().length - 1),
        /** Index into {@link Retarget}: whom an NPC already fighting turns on when someone else hurts it. */
        RETARGET(0, 0, Retarget.values().length - 1),
        /** Percent chance that an NPC with the chance policy turns on an attacker nearer than its target. */
        RETARGET_CHANCE(25, 0, 100),
        /** Blocks from its start position beyond which the NPC takes on no enemy and lets the one it has go; 0 sets no limit. */
        CHASE_LIMIT(0, 0, 512),
        /** Blocks around a spotter within which allied NPCs learn of the enemies it sees. */
        SPOTTER_RANGE(64, 8, 256),
        /** Index into {@link AirTargets.Choice}: when the NPC, as a soldier on foot, fires at aircraft in the air. */
        AIR_TARGETS(0, 0, AirTargets.Choice.values().length - 1);

        private final int fallback;
        private final int minimum;
        private final int maximum;

        Value(int fallback, int minimum, int maximum)
        {
            this.fallback = fallback;
            this.minimum = minimum;
            this.maximum = maximum;
        }

        public int fallback()
        {
            return fallback;
        }

        public int minimum()
        {
            return minimum;
        }

        public int maximum()
        {
            return maximum;
        }

        public int clamp(int value)
        {
            return Math.max(minimum, Math.min(maximum, value));
        }
    }

    /** Per-NPC preference for raising held guns. */
    public enum AimPose
    {
        SERVER, DYNAMIC, ENFORCED
    }

    /** Which free driveables an NPC that drives them takes; never one locked with a key. */
    public enum Claim
    {
        /** One no player owns, or one whose owner is about and no enemy of the NPC. */
        ALLIED,
        /** Any no enemy of the NPC rides. */
        ANY,
        /** Only one no player owns. */
        UNOWNED
    }

    /** Where an NPC may travel. */
    public enum Terrain
    {
        /** Custom NPCs decides, as for any NPC. */
        DEFAULT,
        /** Land, wading through water no deeper than the wade depth. */
        GROUND,
        /** Water at least the minimum depth, never land. */
        WATERCRAFT,
        /** Land and water alike. */
        AMPHIBIOUS
    }

    /** How a ground vehicle steers. */
    public enum DriveType
    {
        /** Tracked when the model is a tank, wheeled otherwise. */
        AUTO,
        /** Has to move to turn, on a circle no tighter than its turn radius. */
        WHEELED,
        /** Turns on the spot. */
        TRACKED,
        /** Turns on the spot only while slow, and more slowly than a lighter vehicle. */
        HEAVY_TRACKED
    }

    /** Ready-made driving values. A preset only fills the values in; it does not lock them. */
    public enum DrivePreset
    {
        CUSTOM(DriveType.AUTO, 100, 250, 60, 0, 4, 45, 0), CAR(DriveType.WHEELED, 150, 320, 60, 40, 5, 45, 0), TRUCK(DriveType.WHEELED, 70, 200, 40, 70, 6, 35, 0), BUS(DriveType.WHEELED, 60, 180, 40,
            90, 7, 30,
            0), LIGHT_TANK(DriveType.TRACKED, 90, 260, 80, 0, 4, 55, 1200), HEAVY_TANK(DriveType.HEAVY_TRACKED, 45, 200, 90, 0, 5, 45, 700), APC(DriveType.WHEELED, 90, 260, 60, 55, 5, 40, 0);

        private final DriveType type;
        private final int acceleration;
        private final int braking;
        private final int coasting;
        private final int radius;
        private final int lookahead;
        private final int cornerSpeed;
        private final int turnRate;

        // One row per preset reads better than a builder here.
        @SuppressWarnings("java:S107")
        DrivePreset(DriveType type, int acceleration, int braking, int coasting, int radius, int lookahead, int cornerSpeed, int turnRate)
        {
            this.type = type;
            this.acceleration = acceleration;
            this.braking = braking;
            this.coasting = coasting;
            this.radius = radius;
            this.lookahead = lookahead;
            this.cornerSpeed = cornerSpeed;
            this.turnRate = turnRate;
        }
    }

    /**
     * Mission priorities; AUTO uses a bomb-only armament as a bomber, a gun-armed rotorcraft as an attacker, and anything
     * else as a fighter. ATTACKER is the gun-armed counterpart of BOMBER: it supports the ground with whatever it carries
     * and leaves the air to the fighters, turning on an aircraft only where one threatens its own side.
     */
    public enum AircraftRole
    {
        AUTO, FIGHTER, BOMBER, ATTACKER
    }

    /** How a flying NPC flies. */
    public enum Flight
    {
        /** As any flying Custom NPC. */
        NORMAL,
        /** Never stops, turns in circles, climbs before it attacks. */
        PLANE,
        /** May hover, turns its hull toward its target, climbs before it attacks. */
        HELICOPTER,
        /** As a helicopter when the NPC shows a rotorcraft model, otherwise as a plane; as Normal without an aircraft model. */
        AUTO
    }

    /** How long a retained wreck stays. Saves hold the index, so a new choice goes at the end. */
    public enum WreckLifetime
    {
        /** The {@code driveableWreckLifetime} of Flan's common configuration, which its driveable wrecks last. */
        SERVER_DEFAULT,
        /** The NPC's own Wreck time. */
        CUSTOM
    }

    /**
     * What pushes an NPC aside when they touch. The NPC still pushes whatever it touches away, as a wall would, only it is not
     * moved itself. Saves hold the index, so a new choice goes at the end.
     */
    public enum Collision
    {
        /** Anything that pushes, as for any mob. */
        EVERYTHING,
        /** Nothing. */
        NOTHING,
        /** Other NPCs only. */
        NPCS,
        /** Players only. */
        PLAYERS,
        /** Other NPCs and players. */
        NPCS_AND_PLAYERS,
        /** Other NPCs that show a Flan's vehicle, mecha, aircraft, ship or gun model, so that vehicles do not sink into each other. */
        VEHICLES;

        /**
         * @param npc
         *            whether the entity is another NPC
         * @param vehicle
         *            whether the entity is another NPC that shows a Flan's driveable model
         * @param player
         *            whether the entity is a player
         * @return whether an NPC with this choice is pushed by the entity
         */
        public boolean movedBy(boolean npc, boolean vehicle, boolean player)
        {
            return switch (this)
            {
                case EVERYTHING -> true;
                case NOTHING -> false;
                case NPCS -> npc;
                case PLAYERS -> player;
                case NPCS_AND_PLAYERS -> npc || player;
                case VEHICLES -> vehicle;
            };
        }
    }

    /**
     * Whom an NPC already fighting turns on when someone other than its target hurts it. Saves hold the index, so a new
     * policy goes at the end.
     */
    public enum Retarget
    {
        /** The attacker, when it is nearer than the target, as Custom NPCs does. */
        NEAREST,
        /** Nobody: the NPC keeps fighting its target. */
        NEVER,
        /** The attacker, when it is nearer than the target, by the chance set beside it. */
        CHANCE,
        /** The attacker, once it has hurt the NPC more in this fight than its target has. */
        MOST_DAMAGE
    }

    /**
     * Whether an NPC is removed for good, as mobs are, once it is far from every player: at once beyond 128 blocks, now and
     * then after a while beyond 32. A hired follower or companion never is. Saves hold the index, so a new choice goes at the end.
     */
    public enum Despawn
    {
        /** Only when its Custom NPCs respawn setting is Naturally, as Custom NPCs gives its natural spawns. */
        RESPAWN_SETTING,
        /** Whatever its respawn setting. */
        YES,
        /** Never, not even when its respawn setting is Naturally. */
        NO
    }

    /** What an NPC that uses up its ammunition does once the gun it holds has none left. */
    public enum WeaponSwitch
    {
        /** Takes another gun it has ammunition for, and a melee weapon once it has none. */
        GUNS_AND_MELEE,
        /** Takes a melee weapon. */
        MELEE_ONLY,
        /** Keeps the empty gun. */
        NONE
    }

    /**
     * How an NPC uses the throwables of one kind it carries: grenades, throwable Flan guns or native throwables. An item of the
     * kind in the projectile slot is always the one the NPC prefers. Saves hold the index, so a new strategy goes at the end.
     */
    public enum Throwing
    {
        /** Only the one in the projectile slot, thrown as the NPC's ranged weapon while it holds none in hand. */
        RANGED_SLOT,
        /** The one in the projectile slot, or else the first one in the inventory, thrown as the NPC's ranged weapon while it holds none in hand. */
        MAIN_WEAPON,
        /** Thrown now and then beside the NPC's other attacks, at any enemy it can reach. */
        FREQUENT,
        /** Thrown from time to time beside the NPC's other attacks; grenades only at enemies close together or a tough one. */
        MODERATE,
        /** Thrown seldom beside the NPC's other attacks; grenades only at a larger group of enemies or a tough one. */
        SPARING,
        /** As Sparing, but a grenade is only thrown from beyond its whole reach, fragments included, plus 3 blocks and at least 6. */
        CAUTIOUS;

        /** @return whether the NPC throws an item of the kind as its ranged weapon, given where the item is */
        public boolean mainWeapon(boolean inProjectileSlot)
        {
            return this == MAIN_WEAPON || this == RANGED_SLOT && inProjectileSlot;
        }

        /** @return whether the NPC throws items of the kind now and then beside its other attacks */
        public boolean occasional()
        {
            return this == FREQUENT || this == MODERATE || this == SPARING || this == CAUTIOUS;
        }
    }

    /**
     * How an NPC that fights at range, with an equipped ranged weapon or a projectile, moves while it fights. A tactic only
     * acts on the kinds of NPC it is written for; on any other, and on an NPC that fights in melee, Custom NPCs' tactical
     * variant applies. Saves hold the index, so a new tactic goes at the end.
     */
    public enum Tactic
    {
        /** As the tactical variant on Custom NPCs' AI page says. */
        CUSTOM_NPCS(EnumSet.allOf(TacticKind.class), false),
        /** Closes in to its tactic distance, or until it sees its target, and stands to fire; it runs while far off. */
        ADVANCE(EnumSet.of(TacticKind.STANDARD, TacticKind.VEHICLE, TacticKind.MECHA), true),
        /** Keeps to where it was placed and fires from there, going back when it is pushed away. */
        HOLD(EnumSet.of(TacticKind.STANDARD, TacticKind.VEHICLE, TacticKind.MECHA, TacticKind.AA_GUN, TacticKind.HELICOPTER), false),
        /** Fights from cover near it: steps out to fire, and back in to reload or when hit. */
        COVER(EnumSet.of(TacticKind.STANDARD), true),
        /** Keeps about its tactic distance from its target, backing away when the target comes closer. */
        STAND_OFF(EnumSet.of(TacticKind.STANDARD, TacticKind.VEHICLE, TacticKind.MECHA, TacticKind.HELICOPTER), true),
        /** Fires a burst standing, then dashes a few blocks closer while it reloads or cools down, until it is close enough. */
        BOUNDING(EnumSet.of(TacticKind.STANDARD), true),
        /** Swings out to one side of its target and attacks from there. */
        FLANK(EnumSet.of(TacticKind.STANDARD), true),
        /** Drives round its target at its tactic distance. */
        CIRCLE(EnumSet.of(TacticKind.VEHICLE, TacticKind.MECHA), true),
        /** Flies over its target firing, carries on past it for its tactic distance and comes round for another pass. */
        STRAFING_RUN(EnumSet.of(TacticKind.PLANE), true),
        /** Circles its target at its tactic distance, firing whenever its guns bear. */
        ORBIT(EnumSet.of(TacticKind.PLANE), true),
        /** Hovers at its tactic distance and side-slips one way and the other while it fires. */
        STRAFE(EnumSet.of(TacticKind.HELICOPTER), true),
        /**
         * Carries the crew it is loaded with to its tactic distance from the target, stops there to put them down and keeps
         * that distance. The one tactic a vehicle without a weapon of its own can follow.
         */
        TRANSPORT(EnumSet.of(TacticKind.VEHICLE), true, false),
        /** Runs straight at its target firing as it goes, and never stops to stand, take cover or wait out fire that pins it. */
        CHARGE(EnumSet.of(TacticKind.STANDARD), false),
        /**
         * Takes the points of its Custom NPCs moving path one after another, fighting the enemies it meets within its tactic
         * distance, and holds the last one. Without a path of two points or more it advances.
         */
        ASSAULT(EnumSet.of(TacticKind.STANDARD, TacticKind.VEHICLE, TacticKind.MECHA), true),
        /**
         * Fights from cover within its cover radius of where it was placed, as one fighting from cover does, but never leaves
         * that ground: without cover there it holds where it was placed. Defenders of a trench spread along it this way.
         */
        HOLD_LINE(EnumSet.of(TacticKind.STANDARD), false);

        private final Set<TacticKind> kinds;
        /** Whether the tactic distance setting means anything to it. */
        private final boolean distanceMatters;
        /** Whether the tactic needs something to fight at range with; one that does not applies to an unarmed NPC too. */
        private final boolean needsWeapon;

        Tactic(Set<TacticKind> kinds, boolean distanceMatters)
        {
            this(kinds, distanceMatters, true);
        }

        Tactic(Set<TacticKind> kinds, boolean distanceMatters, boolean needsWeapon)
        {
            this.kinds = Set.copyOf(kinds);
            this.distanceMatters = distanceMatters;
            this.needsWeapon = needsWeapon;
        }

        public boolean appliesTo(TacticKind kind)
        {
            return kinds.contains(kind);
        }

        public boolean usesDistance()
        {
            return distanceMatters;
        }

        /** @return whether the tactic needs a weapon that fights at range, which an unarmed NPC has none of */
        public boolean needsWeapon()
        {
            return needsWeapon;
        }

        /** @return whether a plane flies the tactic itself rather than following a path */
        public boolean flown()
        {
            return this == STRAFING_RUN || this == ORBIT;
        }
    }

    /** Movement allowed to the additional safety and adaptive combat behaviours. Saved by ordinal; append new choices. */
    public enum MovementFreedom
    {
        HOLD, LOCAL, FREE
    }

    /** What an NPC sees and fires through. */
    public enum Sight
    {
        /** Only what vanilla line of sight lets through. */
        NORMAL,
        /** Sees through transparent blocks, fires only with a clear line. */
        SEE_THROUGH,
        /** Sees and fires through transparent blocks. */
        SEE_AND_FIRE_THROUGH
    }

    /** Whether tracked driving may turn without rolling. */
    public enum StationaryTurn
    {
        ROLLING_ONLY, ALLOW
    }

    /** What a soldier does for its allies besides fighting, as Teams bots do for their squad. Saves hold the index, so a new duty goes at the end. */
    public enum Duty
    {
        /** Fights and nothing else. */
        NONE,
        /** The duty its equipment suggests: a medical tool makes a medic, a repair tool an engineer, and so on. */
        FROM_EQUIPMENT,
        /** Heals hurt allies near it. */
        MEDIC,
        /** Repairs damaged allied vehicles near it, and refuels them from the cans it carries. */
        ENGINEER,
        /** Hands out ammunition to allies near it, and loads what it carries into allied vehicles. */
        SUPPORT,
        /** Goes after enemy vehicles before anything else. */
        ANTI_TANK,
        /** Leads close-range advances; appended to preserve saved duty indices. */
        ASSAULT,
        /** Closes for melee, with an opening throw when equipped. */
        MELEE,
        /** Keeps its distance while using bows or thrown weapons. */
        SKIRMISHER,
        /** Mans the nearest free gun with ammunition and stays at it, with or without an enemy. */
        SENTRY,
        /** Tells allied NPCs around it which enemy it sees. */
        SPOTTER
    }

    public NpcTuning()
    {
        reset();
    }

    public int get(Value value)
    {
        return values[value.ordinal()];
    }

    public void set(Value value, int number)
    {
        values[value.ordinal()] = value.clamp(number);
    }

    public Terrain terrain()
    {
        return Terrain.values()[get(Value.TERRAIN)];
    }

    public Sight sight()
    {
        return Sight.values()[get(Value.SIGHT)];
    }

    public DriveType driveType()
    {
        return DriveType.values()[get(Value.DRIVE_TYPE)];
    }

    public WeaponSwitch weaponSwitch()
    {
        return WeaponSwitch.values()[get(Value.WEAPON_SWITCH)];
    }

    public AircraftRole aircraftRole()
    {
        return AircraftRole.values()[get(Value.AIRCRAFT_ROLE)];
    }

    public Flight flight()
    {
        return Flight.values()[get(Value.FLIGHT_TYPE)];
    }

    public Claim claim()
    {
        return Claim.values()[get(Value.TAKE_DRIVEABLES)];
    }

    public Tactic tactic()
    {
        return Tactic.values()[get(Value.TACTIC)];
    }

    public Duty duty()
    {
        return Duty.values()[get(Value.DUTY)];
    }

    public Collision collision()
    {
        return Collision.values()[get(Value.COLLISION)];
    }

    public Retarget retarget()
    {
        return Retarget.values()[get(Value.RETARGET)];
    }

    /** @return the NPC's own choice; {@link NpcServerRules#airTargets(EntityNPCInterface)} has the rule it follows */
    public AirTargets.Choice airTargets()
    {
        return AirTargets.Choice.values()[get(Value.AIR_TARGETS)];
    }

    public Despawn despawn()
    {
        return Despawn.values()[get(Value.DESPAWN)];
    }

    /** @return the strategy a {@link Throwing} value holds */
    public Throwing throwing(Value value)
    {
        return Throwing.values()[get(value)];
    }

    /** Selects a preset and, unless it is Custom, fills in its driving values. */
    public void applyPreset(DrivePreset preset)
    {
        set(Value.DRIVE_PRESET, preset.ordinal());
        if (preset == DrivePreset.CUSTOM)
            return;
        set(Value.DRIVE_TYPE, preset.type.ordinal());
        set(Value.DRIVE_ACCELERATION, preset.acceleration);
        set(Value.DRIVE_BRAKING, preset.braking);
        set(Value.DRIVE_COASTING, preset.coasting);
        set(Value.TURN_RADIUS, preset.radius);
        set(Value.DRIVE_LOOKAHEAD, preset.lookahead);
        set(Value.CORNER_SPEED, preset.cornerSpeed);
        set(Value.HULL_TURN_RATE, preset.turnRate);
    }

    /** @return a number that changes whenever any value does */
    public int signature()
    {
        return Arrays.hashCode(values);
    }

    public void load(CompoundTag root)
    {
        reset();
        CompoundTag tag = root.getCompound(NBT_KEY);
        for (Value value : Value.values())
        {
            if (tag.contains(value.name(), Tag.TAG_INT))
                set(value, tag.getInt(value.name()));
        }
    }

    public void save(CompoundTag root)
    {
        CompoundTag tag = new CompoundTag();
        for (Value value : Value.values())
        {
            if (get(value) != value.fallback)
                tag.putInt(value.name(), get(value));
        }
        root.put(NBT_KEY, tag);
    }

    private void reset()
    {
        for (Value value : Value.values())
            values[value.ordinal()] = value.fallback;
    }

    public static NpcTuning of(EntityNPCInterface npc)
    {
        return ((NpcWeaponSettings) npc.stats).wolffsmodnpcsTuning();
    }
}
