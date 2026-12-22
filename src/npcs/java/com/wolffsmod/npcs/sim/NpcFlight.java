package com.wolffsmod.npcs.sim;

import com.flansmodultimate.api.FlansModApi;
import com.flansmodultimate.api.content.IContentType;
import com.flansmodultimate.api.driveables.*;
import com.flansmodultimate.api.entity.FlansEntityTypes;
import com.wolffsmod.npcs.combat.*;
import com.wolffsmod.npcs.combat.NpcWeaponOptions.Feature;
import com.wolffsmod.npcs.drivers.WeaponAim;
import com.wolffsmod.npcs.model.FlanModelEntity;
import com.wolffsmod.npcs.sim.NpcTuning.*;
import com.wolffsmod.npcs.tactics.NpcTactics;
import lombok.Getter;
import noppes.npcs.entity.EntityNPCInterface;
import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import java.util.Optional;

/**
 * Makes a flying NPC fly like a plane or a helicopter instead of drifting like a ghast.
 *
 * <p>
 * Both keep a minimum altitude above the terrain under and ahead of them and hold their fire, without giving their
 * target up, while they are below it. A plane never stops: it flies along its heading and comes round in a circle,
 * toward its target or about its home while it has none, or, roaming, about where it is, moving on now and then; never
 * tighter than it turns at its speed, and it keeps its target for as far as coming round carries it. Its tactic may instead
 * circle its target, turning in for a gun pass now and then,
 * or carry it on past the target after each pass, holding its fire, before it comes round again. On a gun run it dives or
 * climbs to put its nose on the target, as its fixed guns need; a bomber flies over its target level. A helicopter may
 * hover and turns its hull toward its target. Custom NPCs' flying movement still supplies the climb and descent toward its own goals in between. An aircraft model
 * flies at its definition's speeds, climb rate and control rates: a plane with nothing to fight cruises just above the speed
 * it needs to fly and builds up to its top speed to fight, though no faster than lets it come round within its aggro
 * range, gains speed in a dive and loses it in a climb, never below the
 * speed it needs to fly, and turns as tightly as its steepest bank allows at its speed. Before its turns carry it out of the
 * area the server simulates, where it would stop dead in the air, a plane slows down and turns back toward the nearest player.
 * One instance per NPC, server side.
 * </p>
 */
public final class NpcFlight
{
    private static final int SAMPLE_INTERVAL = 10;
    /**
     * Blocks above the attack altitude each type settles at. An aircraft settles up to {@link #CLIMB_DEADBAND} below that
     * height, which has to leave it above {@link #ATTACK_HYSTERESIS}, or one that has dropped below its attack altitude
     * never fires again.
     */
    static final double PLANE_MARGIN = 5D;
    static final double HELICOPTER_MARGIN = 4D;
    /**
     * Blocks above the attack altitude a plane setting up a diving gun run holds instead, so that the dive has height to
     * spend without taking the plane under the altitude it may fire from.
     */
    static final double GUN_RUN_MARGIN = 18D;
    /** Blocks an aircraft has to climb past its attack altitude before it fires again, so that it does not flicker. */
    static final double ATTACK_HYSTERESIS = 2D;
    /** Blocks below the height it should hold within which an aircraft no longer climbs. */
    static final double CLIMB_DEADBAND = 0.5D;
    /** Degrees inside the steepest its guns reach that a helicopter keeps its shot, and blocks per tick it backs off at least to keep it there. */
    static final float STEEP_MARGIN = 5F;
    static final double BACK_OFF_SPEED = 0.15D;
    /** Blocks per tick: a plane left to itself neither stalls below the first nor outruns the second. */
    static final double STALL_SPEED = 0.13D;
    static final double TOP_SPEED = 0.42D;
    private static final double MIN_LOITER_RADIUS = 16D;
    /** Blocks a plane without a walking range circles its home at, wide enough that it does not seem to spin over one spot. */
    static final double HOME_CIRCLE_RADIUS = 64D;
    /** Ticks a roaming plane circles one point before it moves on, how many circle radii on from it the next point lies, and the most degrees off its heading. */
    static final int ROAM_INTERVAL = 600;
    static final double ROAM_STEP = 2D;
    static final float ROAM_SPREAD = 60F;
    /** Degrees per tick a plane turns at least and, without a turn rate or a model, at most. */
    static final float MIN_PLANE_TURN = 0.25F;
    static final float MAX_PLANE_TURN = 2F;
    /** How much more a plane can turn than the circle it flies takes, so that it can come back onto it when it drifts off. */
    static final double CIRCLE_MARGIN = 1.25D;
    private static final float HELICOPTER_TURN = 3F;
    /** Blocks across the ground within which a plane on a strafing run has passed over its target, and the least it carries on past it. */
    static final double PASS_DISTANCE = 10D;
    static final double MIN_EXTEND = 24D;
    /** Degrees per tick a plane raises or lowers its nose, and the steepest it dives or climbs at a target. */
    static final float PITCH_RATE = 2.5F;
    static final float MAX_DIVE = 45F;
    static final float MAX_CLIMB = 30F;
    /** Degrees off its heading within which a plane noses over toward its target rather than first turning to it. */
    static final float DIVE_CONE = 30F;
    /** Degrees a plane banks per degree a tick it turns, the steepest bank, and degrees a tick it rolls toward it. */
    static final float BANK_PER_TURN = 20F;
    static final float MAX_BANK = 45F;
    static final float ROLL_RATE = 3F;
    /**
     * Degrees a plane raises its nose or banks at most per block it is above the terrain. A plane taking off from the ground
     * would otherwise swing its tail and wing tips into it, where its solid hull is held fast.
     */
    static final float ATTITUDE_PER_BLOCK = 2F;
    /** Ticks an orbiting plane circles its target before it turns in for a gun pass, and the longest a pass lasts. */
    static final int ORBIT_PASS_INTERVAL = 120;
    static final int MAX_PASS_TICKS = 300;
    /** Blocks per tick a plane climbs at most, and a helicopter, without a climb rate of their own. */
    static final double PLANE_CLIMB = 0.24D;
    static final double HELICOPTER_CLIMB = 0.30D;
    /** Share of the gap to the speed it is throttled to that a plane flying its model closes each tick. */
    static final double THRUST_RESPONSE = 0.02D;
    /** How far above the least speed its model flies at a plane with nothing to fight cruises, so that a climb does not hold it at that speed. */
    static final double CRUISE_MARGIN = 1.1D;
    /** Speed a plane gains per tick per unit of the sine of its dive, as gravity pulls it along its flight path. */
    static final double PATH_GRAVITY = 0.098D;
    /** Fastest a plane flying its model turns, in degrees per tick, however slow it is. */
    static final float MAX_COORDINATED_TURN = 6F;
    /**
     * Ticks of flight beyond the circle it turns in that a plane looks ahead for the edge of the area the server simulates,
     * and degrees off the way back within which one turning back has come round. An entity stops dead beyond that edge, frozen
     * in the air until a player comes near, and a fast plane's turns are wide enough to carry it there.
     */
    static final int EDGE_LOOKAHEAD = 20;
    public static final float HOMED_ANGLE = 45F;
    /** Fastest combat speed looked for, in blocks per tick, and halvings that find it. */
    private static final double MAX_COMBAT_SPEED = 64D;
    private static final int COMBAT_SPEED_STEPS = 32;
    /** Least and most a model's control rates scale the default pitch and roll rates by. */
    private static final double MIN_AUTHORITY = 0.25D;
    private static final double MAX_AUTHORITY = 3D;
    /** Longest an aircraft may take to come down, in ticks, before it is written off where it is. */
    static final int MAX_CRASH_TICKS = 1200;
    /** Share of a windmilling rotor's lift a dead helicopter keeps on its way down, as a driveable's wreck does. */
    private static final float WRECK_ROTOR_LIFT = 0.3F;
    /** Least size of the fireball an aircraft going in makes, in blocks, and its size against the aircraft's width. */
    private static final float MIN_CRASH_RADIUS = 3F;
    private static final float CRASH_RADIUS_PER_WIDTH = 1.5F;

    private int sampledAt = Integer.MIN_VALUE;
    /** Height of the highest terrain under and ahead of the aircraft. */
    @Getter
    private int terrain;
    /** Blocks between the aircraft and that terrain. */
    @Getter
    private double clearance;
    private boolean attackAllowed = true;
    /** Whether a plane on a strafing run carries on past its target, holding its fire, before it comes round again. */
    private boolean extending;
    /** Whether a plane flies straight on because its target lies too close beside it to turn onto, until it has room to. */
    private boolean gainingRoom;
    /** Whether a plane is turning back, slowed to its cruise speed, toward where the server still simulates it. */
    private boolean homing;
    private boolean flying;
    @Getter
    private final NpcAirCombat airCombat = new NpcAirCombat();
    private float yaw;
    /**
     * Degrees a plane's nose points below the horizon, negative above it, as Minecraft counts pitch: along its flight path,
     * or at its target during an attack run. Its fixed guns point there.
     */
    @Getter
    private float pitch;
    /** Degrees a plane is rolled to its right, the right wing down, negative to its left, as it banks into its turns. */
    @Getter
    private float bank;
    /** Whether an orbiting plane has turned in on its target for a gun pass. */
    private boolean passing;
    /** Ticks an orbiting plane has circled since its last pass, or spent on the pass it is making. */
    private int orbitTicks;
    /** Blocks per tick a plane flying its model flies at; 0 until it takes off from its measured speed. */
    private double airspeed;
    /** Point a roaming plane circles, moved on now and then; null until it roams. */
    @Nullable
    private Vec3 roamCentre;
    /** Ticks a roaming plane has circled its point. */
    private int roamTicks;
    /** Blocks per tick a plane flew at this tick, the radius of the tightest circle it turns at that speed, and of the one it flies; 0 while it does not fly as a plane. */
    @Getter
    private double flownSpeed;
    @Getter
    private double tightestCircle;
    @Getter
    private double circle;
    /** Motion of the aircraft coming down, crippled or dead, as a driveable comes down; null while it flies. */
    @Nullable
    private CrashMotion crash;
    /** Ticks the aircraft has been coming down. */
    private int crashTicks;
    /** Whether it has already come down this life, so that a wreck thrown back into the air is not brought down twice. */
    private boolean crashed;

    /** @return how the NPC flies: as its flight type says, Automatic resolved by its model; Normal unless it moves by flying */
    public static Flight type(EntityNPCInterface npc)
    {
        if (npc.ais.movementType != 1)
            return Flight.NORMAL;
        Flight flight = NpcTuning.of(npc).flight();
        return flight == Flight.AUTO ? automatic(model(npc)) : flight;
    }

    /** @return Helicopter for a rotorcraft model, Plane for any other aircraft model, Normal for anything else, a ship among them */
    static Flight automatic(@Nullable IContentType model)
    {
        if (!(model instanceof IDriveableType driveable) || driveable.getDriveableKind() != DriveableKind.PLANE || driveable.isShip())
            return Flight.NORMAL;
        boolean rotorcraft = FlansEntityTypes.getFlightPerformance(model).map(FlightPerformance::rotorcraft).orElse(driveable.isHelicopter());
        return rotorcraft ? Flight.HELICOPTER : Flight.PLANE;
    }

    /** @return how the aircraft model the NPC shows flies, when it flies as its model and takes the model's properties */
    public static Optional<FlightPerformance> performance(EntityNPCInterface npc)
    {
        NpcWeaponOptions options = ((NpcWeaponSettings) npc.stats).wolffsmodnpcsWeaponOptions();
        IContentType model = model(npc);
        if (model == null || !options.enabled(Feature.MODEL_FLIGHT) || !options.enabled(Feature.TYPE_PROPERTIES))
            return Optional.empty();
        return FlansEntityTypes.getFlightPerformance(model);
    }

    @Nullable
    private static IContentType model(EntityNPCInterface npc)
    {
        FlanModelEntity model = NpcModels.flan(npc);
        return model == null ? null : model.getInfoType();
    }

    /** @return degrees per second the aircraft model turns at its top speed, as the editor shows it while the turn rate is inherited */
    public static double modelTurnRate(FlightPerformance model)
    {
        return (model.rotorcraft() ? HELICOPTER_TURN : coordinatedTurn(model.topSpeed())) * 20D;
    }

    /** @return blocks per tick the aircraft climbs at most: its climb rate setting, its model's, or the default of its type */
    public static double maxClimb(NpcTuning tuning, @Nullable FlightPerformance model, Flight type)
    {
        int tenths = tuning.get(Value.CLIMB_RATE);
        if (tenths > 0)
            return tenths / 200D;
        if (model != null && model.climbRate().isPresent())
            return model.climbRate().getAsDouble();
        return type == Flight.PLANE ? PLANE_CLIMB : HELICOPTER_CLIMB;
    }

    /**
     * @return blocks beyond its aggro range a plane keeps its target: as far as coming round in its tightest circle carries it,
     *         so a fast plane does not lose its target on every turn; 0 while it does not fly as a plane
     */
    public double keepMargin()
    {
        return tightestCircle * 2D;
    }

    private void forgetCircle()
    {
        flownSpeed = 0D;
        tightestCircle = 0D;
        circle = 0D;
    }

    /** @return whether the aircraft is too low to attack and climbing back, or coming down */
    public boolean holdsFire()
    {
        return crash != null || flying && (!attackAllowed || extending);
    }

    /** @return whether the aircraft is coming down, crippled or dead */
    public boolean isCrashing()
    {
        return crash != null;
    }

    /**
     * Brings a crippled aircraft down rather than letting it die where it was hit: from here it comes down as an airframe,
     * as a driveable does, its nose into the wind, spiralling over a lost wing or spinning without its tail, until it
     * strikes the ground. Server side.
     *
     * @return whether it is coming down, and so lives until it strikes; false when it cannot fall, standing on the ground,
     *         not flying, or with realistic aircraft damage off, and should die where it is
     */
    public boolean bringDown(EntityNPCInterface npc)
    {
        if (crash != null)
            return true;
        if (crashed || !FlansAircraftCrashes.realisticDamageEnabled() || npc.ais.movementType != 1 || type(npc) == Flight.NORMAL || npc.onGround() || npc.isInWater())
            return false;
        Vec3 heading = Vec3.directionFromRotation(pitch, yaw);
        // A plane carries on at the speed it flew, along its nose; a helicopter with whatever it was drifting by.
        Vec3 velocity = airspeed > 0D ? heading.scale(airspeed) : npc.getDeltaMovement();
        crash = CrashMotion.of(velocity);
        crashTicks = 0;
        stopNavigating(npc);
        return true;
    }

    /** One tick of the aircraft coming down: the shared fall, then the impact once it strikes something. */
    private void comeDown(EntityNPCInterface npc, Flight type)
    {
        AircraftMode mode = type == Flight.HELICOPTER ? AircraftMode.ROTORCRAFT : AircraftMode.FIXED_WING;
        AircraftDamage damage = damageOf(npc);
        CrashMode falling = FlansAircraftCrashes.wreckMode(damage, mode);
        float lift = FlansAircraftCrashes.fallLift(damage, mode) * (mode == AircraftMode.ROTORCRAFT ? WRECK_ROTOR_LIFT : 1F);
        DriveableAttitude attitude = DriveableAttitude.of(yaw, -pitch, bank);
        double gravity = 0.08D * FlansModApi.getGravityFactor(npc.level());
        boolean mirrored = (npc.getId() & 1) != 0;
        crash = FlansAircraftCrashes.fall(crash, attitude, falling, lift, gravity, mirrored);
        attitude = FlansAircraftCrashes.rotate(attitude, crash.rotation());
        yaw = attitude.heading();
        pitch = -attitude.pitch();
        bank = attitude.roll();
        npc.setDeltaMovement(crash.velocity());
        stopNavigating(npc);
        npc.setYRot(yaw);
        npc.setYBodyRot(yaw);
        boolean impact = npc.onGround() || npc.horizontalCollision || npc.isInWater();
        if (++crashTicks > MAX_CRASH_TICKS || impact)
            strike(npc, impact);
    }

    /** @return what is left of the parts that keep the aircraft in the air; whole for an NPC without a part body */
    private static AircraftDamage damageOf(EntityNPCInterface npc)
    {
        if (!(npc instanceof NpcVehicleStateHolder))
            return AircraftDamage.INTACT;
        return NpcVehicleState.of(npc).getParts().body().map(body -> NpcPartEffects.aircraftDamage(body.getParts())).orElse(AircraftDamage.INTACT);
    }

    /** Gives up whatever path the NPC was following, so that its own movement does not fight the fall. */
    private static void stopNavigating(EntityNPCInterface npc)
    {
        PathNavigation navigation = npc.getNavigation();
        if (navigation != null)
            navigation.stop();
    }

    /** Ends the fall, with a blast at impact; the airborne timeout only retires the aircraft. */
    private void strike(EntityNPCInterface npc, boolean impact)
    {
        crash = null;
        crashed = true;
        if (impact && npc.level() instanceof ServerLevel server)
        {
            // Vehicle NPCs have no fuel inventory. Keep their impact blast bounded and leave terrain intact.
            float radius = Math.max(MIN_CRASH_RADIUS, npc.getBbWidth() * CRASH_RADIUS_PER_WIDTH);
            server.explode(npc, npc.getX(), npc.getY(), npc.getZ(), Math.min(4F, radius * 0.4F), false, Level.ExplosionInteraction.NONE);
            FlansAircraftCrashes.crash(server, npc.position(), radius, npc.isInWater());
        }
        npc.setDeltaMovement(npc.getDeltaMovement().multiply(0.3D, 0D, 0.3D));
        if (!npc.isKilled() && npc.getHealth() > 0F)
            npc.setHealth(0F);
    }

    /** @return one word for what the aircraft is doing, for the movement debug log */
    public String state(EntityNPCInterface npc)
    {
        if (crash != null)
            return "CRASHING";
        if (!flying)
            return "NORMAL";
        if (!attackAllowed)
            return "ALTITUDE_RECOVERY";
        if (type(npc) == Flight.PLANE)
            return planeState(npc);
        return npc.getNavigation().isDone() ? "HOVERING" : "REPOSITIONING";
    }

    private String planeState(EntityNPCInterface npc)
    {
        if (homing)
            return "HOMING";
        if (npc.getTarget() == null)
            return roams(npc) ? "ROAM" : "LOITER";
        if (extending)
            return "EXTEND";
        if (gainingRoom)
            return "GAINING_ROOM";
        return NpcTactics.of(npc) == Tactic.ORBIT && !passing ? "ORBIT" : "ATTACK_RUN";
    }

    /** @return whether the aircraft is coming down as a crashing airframe, which then flies this tick instead of its pilot */
    private boolean tickCrash(EntityNPCInterface npc, Flight type)
    {
        if (!npc.isKilled() && npc.getHealth() > 0F && crash == null)
            crashed = false;
        // An aircraft killed in the air, its core shot through, comes down as an airframe too.
        if (npc.isKilled() && crash == null)
            bringDown(npc);
        if (crash == null)
            return false;
        comeDown(npc, type);
        return true;
    }

    /** Runs once per tick after the NPC has moved. */
    public void tick(EntityNPCInterface npc)
    {
        Flight type = type(npc);
        if (tickCrash(npc, type))
            return;
        // Custom NPCs' flying travel keeps running after death, but never applies gravity itself.
        // Even the Normal flight setting must let a destroyed aircraft model fall.
        if (npc.isKilled() && npc.ais.movementType == 1 && (type != Flight.NORMAL || automatic(model(npc)) != Flight.NORMAL))
            npc.setDeltaMovement(npc.getDeltaMovement().add(0D, -0.08D * FlansModApi.getGravityFactor(npc.level()), 0D));
        if (type == Flight.NORMAL || npc.isKilled())
        {
            flying = false;
            attackAllowed = true;
            extending = false;
            gainingRoom = false;
            homing = false;
            passing = false;
            orbitTicks = 0;
            pitch = 0F;
            bank = 0F;
            airspeed = 0D;
            roamCentre = null;
            forgetCircle();
            return;
        }
        if (!flying)
        {
            flying = true;
            yaw = npc.getYRot();
            sampledAt = Integer.MIN_VALUE;
        }
        airCombat.tick(npc);
        NpcTuning tuning = NpcTuning.of(npc);
        int minimum = attackAltitude(npc, tuning);
        sample(npc, type, minimum);
        Vec3 motion = npc.getDeltaMovement();
        FlightPerformance model = performance(npc).orElse(null);
        LivingEntity target = npc.getTarget();
        double vertical = flightHeight(npc, tuning, model, type, target, motion.y, minimum);
        boolean engaged = target != null && target.isAlive();
        if (type == Flight.PLANE)
            flyPlane(npc, tuning, model, engaged ? target : null, vertical, minimum);
        else
        {
            forgetCircle();
            flyHelicopter(npc, tuning, model, engaged ? target : null, vertical);
        }
        npc.setYRot(yaw);
        npc.setYBodyRot(yaw);
    }

    private static int attackAltitude(EntityNPCInterface npc, NpcTuning tuning)
    {
        int minimum = tuning.get(Value.ATTACK_ALTITUDE);
        return NpcVehicleState.of(npc).isBombRun() ? Math.max(minimum, (int) Math.ceil(NpcBlastSafety.standoff(npc)) + 4) : minimum;
    }

    private double flightHeight(EntityNPCInterface npc, NpcTuning tuning, @Nullable FlightPerformance model, Flight type, @Nullable LivingEntity target, double vertical, int minimum)
    {
        double height = terrain + minimum + (type == Flight.PLANE ? planeMargin(npc, target) : HELICOPTER_MARGIN);
        boolean intercept = target != null && NpcAirCombat.airborne(target);
        if (intercept)
            height = Math.max(terrain + minimum + PLANE_MARGIN, target.getBoundingBox().getCenter().y);
        return climb(vertical, height - npc.getY(), type, !intercept && npc.getNavigation().isDone(), maxClimb(tuning, model, type));
    }

    /**
     * The attack altitude is the lowest a plane fires from, and its nose goes no lower than that, so a plane holding just
     * above it has almost no height to spend on a dive and its fixed guns barely bear before it levels off again. One
     * setting up a gun run therefore holds high enough that the whole dive stays above the altitude it may fire from.
     *
     * @return blocks above the attack altitude a plane holds
     */
    private static double planeMargin(EntityNPCInterface npc, @Nullable LivingEntity target)
    {
        return gunRun(npc, target) ? GUN_RUN_MARGIN : PLANE_MARGIN;
    }

    /** @return whether the plane is setting up a diving gun run: it fights a target on the ground and is not bombing it */
    private static boolean gunRun(EntityNPCInterface npc, @Nullable LivingEntity target)
    {
        return target != null && target.isAlive() && !NpcAirCombat.airborne(target) && !NpcVehicleState.of(npc).isBombRun();
    }

    /**
     * Turns a helicopter's hull toward its target, or along its travel, and holds its height; it flies no faster than its
     * model does. It backs off from a target further below or above it than its guns reach.
     *
     * @param model
     *            how the helicopter's model flies, when it flies as its model; null for the defaults
     * @param target
     *            the living target the helicopter fights, or null
     * @param vertical
     *            the vertical speed that holds its altitude
     */
    private void flyHelicopter(EntityNPCInterface npc, NpcTuning tuning, @Nullable FlightPerformance model, @Nullable LivingEntity target, double vertical)
    {
        Vec3 motion = npc.getDeltaMovement();
        Vec3 patrol = airCombat.getPatrol();
        if (target == null && patrol != null)
        {
            Vec3 across = patrol.subtract(npc.position()).multiply(1D, 0D, 1D);
            double speed = Math.min(0.4D, across.length() / 20D);
            motion = across.normalize().scale(speed);
        }
        pitch = 0F;
        bank = 0F;
        float wanted = yaw;
        NpcVehicleState state = NpcVehicleState.of(npc);
        Vec3 aim = target == null ? Vec3.ZERO : state.aimDirection().orElse(target.position().subtract(npc.position()));
        // Its guns fire along its hull, so it faces where their rounds have to go.
        if (target != null)
            wanted = MountMotion.yaw(aim);
        else if (motion.horizontalDistanceSqr() > 4.0E-4D)
            wanted = MountMotion.yaw(motion);
        int turnRate = tuning.get(Value.FLIGHT_TURN_RATE);
        yaw = MountMotion.turn(yaw, wanted, turnRate > 0 ? turnRate / 20F : HELICOPTER_TURN);
        double top = model == null ? Double.POSITIVE_INFINITY : model.topSpeed();
        // It backs off from a target its guns cannot reach down or up to, and from one so close that its own rounds would catch it.
        if (target != null && (tooSteep(MountMotion.relative(aim, 0F).pitch(), state.hoverShotPitch()) || NpcBlastSafety.tooClose(npc, target, state.blastReach())))
            motion = backOff(motion, away(npc.position(), target.position(), yaw), Math.min(BACK_OFF_SPEED, top));
        double horizontal = Math.sqrt(motion.x * motion.x + motion.z * motion.z);
        double cap = horizontal > top ? top / horizontal : 1D;
        npc.setDeltaMovement(motion.x * cap, vertical, motion.z * cap);
    }

    /**
     * @param shot
     *            degrees below the horizon the shot has to leave at, negative above it
     * @return whether the shot lies beyond the steepest the helicopter's guns reach, or within {@link #STEEP_MARGIN} of it
     */
    static boolean tooSteep(float shot, NpcVehicleState.ShotPitch reach)
    {
        return shot > reach.lowest() - STEEP_MARGIN || shot < reach.highest() + STEEP_MARGIN;
    }

    /**
     * @param heading
     *            the helicopter's heading, which it backs off against when right over or under its target
     * @return the direction across the ground from the target to the helicopter, along which it backs off
     */
    static Vec3 away(Vec3 position, Vec3 target, float heading)
    {
        Vec3 across = new Vec3(position.x - target.x, 0D, position.z - target.z);
        if (across.lengthSqr() < 1.0E-4D)
            return Vec3.directionFromRotation(0F, heading).scale(-1D);
        return across.normalize();
    }

    /** @return the motion with at least the given speed along the direction, keeping the rest of it */
    static Vec3 backOff(Vec3 motion, Vec3 direction, double speed)
    {
        double along = motion.x * direction.x + motion.z * direction.z;
        return along >= speed ? motion : motion.add(direction.scale(speed - along));
    }

    /**
     * Flies a plane along its heading, coming round toward its target or about its home. On an attack run with its guns it
     * puts its nose on where its rounds have to go, diving or climbing as steeply as the run allows; otherwise its nose
     * follows its flight path. It banks into its turns.
     *
     * @param model
     *            how the plane's model flies, when it flies as its model; null for the defaults
     * @param target
     *            the living target the plane fights, or null
     * @param vertical
     *            the vertical speed that holds the plane's altitude
     * @param minimum
     *            blocks above the terrain the plane must stay to attack
     */
    private void flyPlane(EntityNPCInterface npc, NpcTuning tuning, @Nullable FlightPerformance model, @Nullable LivingEntity target, double vertical, int minimum)
    {
        Vec3 motion = npc.getDeltaMovement();
        // Guns are led at where the target will be; a bomber flies over where its bomb meets the target.
        NpcVehicleState state = NpcVehicleState.of(npc);
        // Only a bomber steers for the drop point; a plane making a gun run flies at the target, bombs beside its guns or not.
        Vec3 toTarget = attackPoint(npc, target, state, motion).subtract(npc.position());
        Vec3 aim = target != null && !state.isBombRun() ? state.aimDirection().orElse(toTarget) : toTarget;
        // The horizontal speed of a diving or climbing plane is only part of its airspeed.
        int turnRate = tuning.get(Value.FLIGHT_TURN_RATE);
        // Turning back from the edge of the simulated area, it slows to its cruise speed to come round in its tightest circle.
        double combat = target == null || homing ? 0D : combatSpeed(NpcTargetSearch.range(npc), turnRate);
        double speed = flightSpeed(tuning, model, combat, motion.horizontalDistance() / Math.max(0.5D, Math.cos(Math.toRadians(pitch))));
        aim = flightAim(npc, target, state, speed, aim);
        flownSpeed = speed;
        // No circle is tighter than the plane turns at its speed, with some turn to spare to stay on it.
        tightestCircle = turnRadius(speed, maxTurn(turnRate, speed, model != null)) * CIRCLE_MARGIN;
        circle = Math.max(tightestCircle, target != null && NpcTactics.of(npc) == Tactic.ORBIT ? orbitRadius(npc) : loiterRadius(npc));
        float wanted;
        if (target != null)
        {
            // After the fight a roaming plane circles wherever the fight has left it.
            roamCentre = null;
            wanted = attackYaw(npc, target, aim, circle);
        }
        else
        {
            wanted = idleYaw(npc, circle);
            extending = false;
            gainingRoom = false;
            passing = false;
            orbitTicks = 0;
        }
        if (npc.level() instanceof ServerLevel level)
            wanted = keepSimulated(npc, level, speed, wanted);
        else
            homing = false;
        float before = yaw;
        yaw = MountMotion.turn(yaw, wanted, planeTurn(turnRate, speed, circle, model != null));
        // Close to the ground it keeps its tail and wing tips out of it.
        float lean = groundAttitude(npc.getY() - terrain);
        float wantedBank = Mth.clamp(Mth.wrapDegrees(yaw - before) * BANK_PER_TURN, -MAX_BANK, MAX_BANK);
        float rollRate = ROLL_RATE * authority(model == null ? 1D : model.rollAuthority());
        float pitchRate = PITCH_RATE * authority(model == null ? 1D : model.pitchAuthority());
        bank = Mth.clamp(bank + Mth.clamp(wantedBank - bank, -rollRate, rollRate), -lean, lean);
        double climb = vertical;
        double horizontal = speed;
        if (target != null && attacks(npc, aim))
        {
            // The nose goes no lower than lets the plane fly level along its attack altitude, which is also the lowest it may
            // fire from. A plane setting up a gun run holds {@link #GUN_RUN_MARGIN} above that, so the dive has room to spend.
            float dive = Mth.clamp(MountMotion.relative(aim, yaw).pitch(), -MAX_CLIMB, MAX_DIVE);
            if (npc.getY() - terrain <= minimum + 1D)
                dive = Math.min(dive, 0F);
            pitch = Math.max(pitch + Mth.clamp(dive - pitch, -pitchRate, pitchRate), -lean);
            climb = -speed * Math.sin(Math.toRadians(pitch));
            horizontal = speed * Math.cos(Math.toRadians(pitch));
        }
        else
            pitch = Math.max(pitch + Mth.clamp((float) -Math.toDegrees(Math.atan2(climb, speed)) - pitch, -pitchRate, pitchRate), -lean);
        Vec3 forward = Vec3.directionFromRotation(0F, yaw);
        npc.setDeltaMovement(forward.x * horizontal, climb, forward.z * horizontal);
    }

    /**
     * Turns a plane back before it flies out of the area the server simulates, where it would stop dead in the air: toward
     * the nearest player, round whom that area lies, or its home without one. It keeps turning back until it heads that way
     * and has room ahead again.
     *
     * @param wanted
     *            the heading the plane wants otherwise
     * @return the heading it flies toward
     */
    private float keepSimulated(EntityNPCInterface npc, ServerLevel level, double speed, float wanted)
    {
        Vec3 forward = Vec3.directionFromRotation(0F, yaw);
        double reach = tightestCircle + speed * EDGE_LOOKAHEAD;
        boolean edge = !level.isPositionEntityTicking(BlockPos.containing(npc.getX() + forward.x * reach, npc.getY(), npc.getZ() + forward.z * reach));
        if (!edge && !homing)
            return wanted;
        Vec3 anchor = simulationAnchor(level, npc.position(), new Vec3(npc.getStartXPos(), npc.getY(), npc.getStartZPos()));
        float back = MountMotion.yaw(anchor.subtract(npc.position()));
        homing = edge || Math.abs(Mth.wrapDegrees(back - yaw)) > HOMED_ANGLE;
        return homing ? back : wanted;
    }

    /** @return the nearest player who is not a spectator, round whom the server simulates the world, or home without one */
    public static Vec3 simulationAnchor(Level level, Vec3 position, Vec3 home)
    {
        Vec3 nearest = home;
        double best = Double.POSITIVE_INFINITY;
        for (Player player : level.players())
        {
            double x = player.getX() - position.x;
            double z = player.getZ() - position.z;
            double distance = x * x + z * z;
            if (!player.isSpectator() && distance < best)
            {
                best = distance;
                nearest = player.position();
            }
        }
        return nearest;
    }

    /**
     * @param height
     *            blocks the plane is above the terrain under and ahead of it
     * @return degrees it may raise its nose or bank that low: none standing on the ground, more with every block it gains
     */
    static float groundAttitude(double height)
    {
        return (float) Mth.clamp(height * ATTITUDE_PER_BLOCK, 0D, 90D);
    }

    private static Vec3 attackPoint(EntityNPCInterface npc, @Nullable LivingEntity target, NpcVehicleState state, Vec3 motion)
    {
        Vec3 point = target == null ? npc.position() : target.position();
        if (state.isBombRun())
            return WeaponAim.bombApproach(npc.position(), motion, target == null ? point : state.bombPoint().orElse(point));
        return point;
    }

    private static Vec3 flightAim(EntityNPCInterface npc, @Nullable LivingEntity target, NpcVehicleState state, double speed, Vec3 fallback)
    {
        if (target == null || !NpcAirCombat.airborne(target))
            return fallback;
        return intercept(target.getBoundingBox().getCenter().subtract(npc.position()), state.motionOf(target).map(TargetMotion::velocity).orElse(target.getDeltaMovement()), speed);
    }

    /** Leads an aircraft's flight path separately from its guns' much faster projectile solution. */
    static Vec3 intercept(Vec3 displacement, Vec3 velocity, double speed)
    {
        double a = velocity.lengthSqr() - speed * speed;
        double b = 2D * displacement.dot(velocity);
        double c = displacement.lengthSqr();
        double time = 0D;
        if (Math.abs(a) < 1.0E-6D)
            time = b < -1.0E-6D ? -c / b : 0D;
        else
        {
            double discriminant = b * b - 4D * a * c;
            if (discriminant >= 0D)
            {
                double first = (-b - Math.sqrt(discriminant)) / (2D * a);
                double second = (-b + Math.sqrt(discriminant)) / (2D * a);
                time = first > 0D && second > 0D ? Math.min(first, second) : Math.max(first, second);
            }
        }
        return displacement.add(velocity.scale(Mth.clamp(time, 0D, 80D)));
    }

    /**
     * @param combat
     *            blocks per tick the plane fights at most, so that it comes round within its aggro range; 0 while it has
     *            nothing to fight, and cruises
     * @param measured
     *            blocks per tick the plane flew along its flight path during the last tick
     * @return blocks per tick the plane flies at this tick: its set cruise or plane speed, the airspeed its model builds up
     *         toward its cruise speed or, fighting, its top speed held to the combat speed, or its own between stall and top speed
     */
    private double flightSpeed(NpcTuning tuning, @Nullable FlightPerformance model, double combat, double measured)
    {
        boolean idle = combat <= 0D;
        int set = tuning.get(Value.FLIGHT_SPEED);
        int cruise = idle ? tuning.get(Value.CRUISE_SPEED) : 0;
        if (model == null || (set > 0 && cruise == 0))
            return planeSpeed(cruise > 0 ? cruise : set, measured);
        // Below the least speed its model flies at, the combat speed holds it at that speed: it can turn no tighter.
        double throttle = idle ? cruiseSpeed(cruise, model) : Math.min(model.topSpeed(), combat);
        airspeed = modelSpeed(airspeed > 0D ? airspeed : measured, model.minimumSpeed(), throttle, model.topSpeed(), pitch);
        return airspeed;
    }

    /**
     * @param tenthsPerSecond
     *            the cruise speed setting; 0 for none
     * @return blocks per tick a plane flying its model cruises at with nothing to fight: its cruise speed setting, or just above
     *         the least speed it flies at; never below that speed nor above its top speed
     */
    public static double cruiseSpeed(int tenthsPerSecond, FlightPerformance model)
    {
        double top = model.topSpeed();
        double cruise = tenthsPerSecond > 0 ? tenthsPerSecond / 200D : Math.max(STALL_SPEED, model.minimumSpeed() * CRUISE_MARGIN);
        return Mth.clamp(cruise, Math.min(model.minimumSpeed(), top), top);
    }

    /**
     * The heading of a plane with nothing to fight: round its home, or, roaming, round where it is, moving that point on now and
     * then. Custom NPCs' wandering picks no points for an aircraft that holds its altitude, as it only takes ground within a few
     * blocks of the NPC's height.
     *
     * @param radius
     *            blocks the plane circles at
     */
    private float idleYaw(EntityNPCInterface npc, double radius)
    {
        Vec3 mission = airCombat.getPatrol();
        if (mission != null)
        {
            roamCentre = null;
            return loiterYaw(npc.position(), mission, radius, (npc.getId() & 1) == 0, yaw);
        }
        if (!roams(npc))
        {
            roamCentre = null;
            return loiterYaw(npc.position(), new Vec3(npc.getStartXPos(), npc.getY(), npc.getStartZPos()), radius, (npc.getId() & 1) == 0, yaw);
        }
        if (roamCentre == null)
        {
            roamCentre = npc.position();
            roamTicks = 0;
        }
        else if (++roamTicks >= ROAM_INTERVAL)
        {
            roamCentre = nextRoamCentre(npc.position(), yaw, radius * ROAM_STEP, (npc.getRandom().nextFloat() * 2F - 1F) * ROAM_SPREAD);
            roamTicks = 0;
        }
        return loiterYaw(npc.position(), new Vec3(roamCentre.x, npc.getY(), roamCentre.z), radius, (npc.getId() & 1) == 0, yaw);
    }

    /** @return whether the plane roams: it has unlimited wandering and does not return to its start */
    static boolean roams(EntityNPCInterface npc)
    {
        return npc.ais.walkingRange == 0 && !npc.ais.returnToStart;
    }

    /**
     * @param heading
     *            degrees the plane flies toward now
     * @param distance
     *            blocks on from the plane the next point lies
     * @param turn
     *            degrees off its heading the next point lies
     * @return the next point a roaming plane circles
     */
    static Vec3 nextRoamCentre(Vec3 position, float heading, double distance, float turn)
    {
        Vec3 direction = Vec3.directionFromRotation(0F, heading + turn);
        return position.add(direction.x * distance, 0D, direction.z * distance);
    }

    /**
     * The heading of a plane with a target, by its tactic: at the target, round it, or straight on past it after a pass. An
     * orbiting plane turns in for a pass now and then. Custom NPCs' own tactics fly at it.
     *
     * @param radius
     *            blocks an orbiting plane circles its target at
     */
    private float attackYaw(EntityNPCInterface npc, LivingEntity target, Vec3 aim, double radius)
    {
        gainingRoom = false;
        Tactic tactic = NpcTactics.of(npc);
        if (NpcAirCombat.airborne(target))
        {
            extending = false;
            passing = false;
            orbitTicks = 0;
            return MountMotion.yaw(aim);
        }
        double horizontal = Math.sqrt(npc.distanceToSqr(target.getX(), npc.getY(), target.getZ()));
        // A plane carrying something explosive breaks off before it flies into its own blast, as one on a run breaks off past its target.
        boolean bombRun = NpcVehicleState.of(npc).isBombRun();
        // A bomb run must cross the release line; ground strafing breaks off before reaching the target instead.
        double pass = bombRun ? 0D : Math.max(PASS_DISTANCE, NpcBlastSafety.standoff(npc));
        if (bombRun && bombEscape(npc, target, horizontal, radius))
            return yaw;
        if (!bombRun && tactic == Tactic.ORBIT)
        {
            if (!orbitPass(horizontal, radius, pass))
                return loiterYaw(npc.position(), new Vec3(target.getX(), npc.getY(), target.getZ()), radius, (npc.getId() & 1) == 0, yaw);
        }
        else if (!bombRun)
            groundPass(npc, tactic, horizontal, pass);
        if (extending || horizontal <= 1D)
            return yaw;
        // A target inside the circle the plane would turn on toward it cannot be reached by turning, only circled: it flies
        // straight on until the target lies outside that circle, and turns in for its run from there.
        Vec3 approach = bombRun ? NpcVehicleState.of(npc).bombPoint().orElse(target.position()) : target.position();
        gainingRoom = insideTurn(npc.position(), yaw, approach, tightestCircle);
        return gainingRoom ? yaw : MountMotion.yaw(aim);
    }

    private void groundPass(EntityNPCInterface npc, Tactic tactic, double horizontal, double pass)
    {
        passing = false;
        orbitTicks = 0;
        boolean runs = tactic == Tactic.STRAFING_RUN;
        double extend = Math.max(MIN_EXTEND, runs ? NpcTactics.engagement(npc).preferred() : pass);
        extending = (runs || pass > PASS_DISTANCE) && extending(extending, horizontal, extend, pass);
    }

    private boolean bombEscape(EntityNPCInterface npc, LivingEntity target, double horizontal, double radius)
    {
        Vec3 forward = Vec3.directionFromRotation(0F, yaw);
        Vec3 toTarget = NpcVehicleState.of(npc).bombPoint().orElse(target.position()).subtract(npc.position());
        boolean passed = toTarget.x * forward.x + toTarget.z * forward.z < -PASS_DISTANCE;
        extending = (extending || passed) && horizontal < Math.max(MIN_EXTEND, radius);
        passing = false;
        orbitTicks = 0;
        return extending;
    }

    /**
     * @param heading
     *            degrees the plane flies toward
     * @param radius
     *            blocks across from its centre the circle is that the plane turns on
     * @return whether the point lies inside the circle the plane would turn on toward it, on the side the point lies
     */
    static boolean insideTurn(Vec3 position, float heading, Vec3 point, double radius)
    {
        Vec3 forward = Vec3.directionFromRotation(0F, heading);
        double x = point.x - position.x;
        double z = point.z - position.z;
        // The plane turns toward the side the point lies on, round a centre a radius off that side.
        double side = forward.x * z - forward.z * x >= 0D ? radius : -radius;
        double fromCentreX = x + forward.z * side;
        double fromCentreZ = z - forward.x * side;
        return fromCentreX * fromCentreX + fromCentreZ * fromCentreZ < radius * radius;
    }

    /**
     * Counts an orbiting plane's time circling its target, and turns it in on the target for a gun pass every
     * {@link #ORBIT_PASS_INTERVAL} ticks, from far enough out to line up. Once it has passed over the target, or the pass has
     * lasted {@link #MAX_PASS_TICKS}, it carries on straight, its guns silent, until it is back out at its circle.
     *
     * @param horizontal
     *            blocks to the target across the ground
     * @param radius
     *            blocks the plane circles its target at
     * @return whether the plane is making a pass or carrying on after one, rather than circling
     */
    boolean orbitPass(double horizontal, double radius)
    {
        return orbitPass(horizontal, radius, PASS_DISTANCE);
    }

    /**
     * @param pass
     *            blocks from the target at which the pass is over: its own blast keeps a plane with explosive rounds
     *            further out than {@link #PASS_DISTANCE}
     */
    boolean orbitPass(double horizontal, double radius, double pass)
    {
        if (extending)
        {
            extending = horizontal < radius;
            return extending;
        }
        if (passing)
        {
            if (horizontal >= pass && ++orbitTicks <= MAX_PASS_TICKS)
                return true;
            passing = false;
            orbitTicks = 0;
            extending = horizontal < radius;
            return extending;
        }
        if (++orbitTicks < ORBIT_PASS_INTERVAL || horizontal < radius * 0.75D)
            return false;
        passing = true;
        orbitTicks = 0;
        return true;
    }

    /**
     * @param aim
     *            the world direction the plane's guns have to fire along
     * @return whether the plane makes an attack run with its guns: high enough to attack, neither carrying on past its target
     *         nor circling it outside a pass nor bombing it, and headed close enough at it to put its nose on it
     */
    private boolean attacks(EntityNPCInterface npc, Vec3 aim)
    {
        boolean circling = NpcTactics.of(npc) == Tactic.ORBIT && !passing;
        return attackAllowed && !extending && !circling && !NpcVehicleState.of(npc).isBombRun() && Math.abs(MountMotion.relative(aim, yaw).yaw()) <= DIVE_CONE;
    }

    /**
     * @param extending
     *            whether the plane is carrying on past its target after a pass
     * @param horizontal
     *            blocks to the target across the ground
     * @param extend
     *            blocks the plane carries on to before it turns back
     * @return whether it is carrying on past its target now: from the moment it passes over the target until it is far enough beyond
     */
    static boolean extending(boolean extending, double horizontal, double extend)
    {
        return extending(extending, horizontal, extend, PASS_DISTANCE);
    }

    /**
     * @param pass
     *            blocks from the target at which the plane breaks off: its own blast keeps one with explosive rounds
     *            further out than {@link #PASS_DISTANCE}
     */
    static boolean extending(boolean extending, double horizontal, double extend, double pass)
    {
        return extending ? horizontal < extend : horizontal < pass;
    }

    private static double loiterRadius(EntityNPCInterface npc)
    {
        return loiterRadius(npc.ais.walkingRange);
    }

    /** @return blocks a plane is told to circle its home at, before its turn widens the circle: its walking range, or a wide circle without one */
    static double loiterRadius(int walkingRange)
    {
        return walkingRange > 0 ? Math.max(MIN_LOITER_RADIUS, walkingRange) : HOME_CIRCLE_RADIUS;
    }

    /** @return blocks an orbiting plane is told to circle its target at, before its turn widens the circle */
    private static double orbitRadius(EntityNPCInterface npc)
    {
        return Math.max(MIN_LOITER_RADIUS, NpcTactics.engagement(npc).preferred());
    }

    /**
     * @param vertical
     *            the aircraft's vertical speed
     * @param error
     *            blocks it is below the height it should hold; negative above it
     * @return the vertical speed that brings it back: a firm climb when too low, a gentle descent only when far too
     *         high, and a helicopter with nowhere to go settles into a hover
     */
    static double climb(double vertical, double error, Flight type, boolean idle)
    {
        return climb(vertical, error, type, idle, type == Flight.PLANE ? PLANE_CLIMB : HELICOPTER_CLIMB);
    }

    /**
     * @param maxClimb
     *            blocks per tick the aircraft climbs at most
     */
    static double climb(double vertical, double error, Flight type, boolean idle, double maxClimb)
    {
        boolean plane = type == Flight.PLANE;
        if (error > CLIMB_DEADBAND)
            return Math.max(vertical, Math.min(maxClimb, 0.06D + error * 0.035D));
        if (error < -5D)
            return Math.min(vertical, Math.max(plane ? -0.12D : -0.16D, error * 0.025D));
        return !plane && idle ? vertical * 0.55D : vertical;
    }

    /** @return blocks per tick a plane flies at: its set speed, or its own between stall and top speed */
    static double planeSpeed(int tenthsPerSecond, double current)
    {
        return tenthsPerSecond > 0 ? tenthsPerSecond / 200D : Mth.clamp(current, STALL_SPEED, TOP_SPEED);
    }

    /**
     * @param current
     *            blocks per tick it flies at now
     * @param minimum
     *            least it flies at, below which its wing no longer carries it
     * @param throttle
     *            speed it is throttled to fly level at: its top speed at full throttle, its cruise speed when idle
     * @param top
     *            fastest it flies level at full throttle
     * @param pitch
     *            degrees its nose points below the horizon, negative above it
     * @return blocks per tick a plane flying its model flies at next: building up or slowing down to the speed it is
     *         throttled to, faster in a dive and slower in a climb, never below the least it flies at nor above its top speed
     */
    static double modelSpeed(double current, double minimum, double throttle, double top, float pitch)
    {
        double next = current + (throttle - current) * THRUST_RESPONSE + PATH_GRAVITY * Math.sin(Math.toRadians(pitch));
        return Mth.clamp(next, Math.min(minimum, top), top);
    }

    /**
     * A plane flying its model fights no faster than lets it come round within its aggro range: at full speed a fast plane
     * turns hundreds of blocks wide, which carries it away from its fight and out of the area the server simulates.
     *
     * @param aggroRange
     *            blocks out to which the plane looks for and fights its target
     * @param turnRate
     *            the turn rate setting; 0 for none
     * @return blocks per tick at which the circle the plane turns in at its tightest is as wide as its aggro range
     */
    static double combatSpeed(double aggroRange, int turnRate)
    {
        double radius = aggroRange * 0.5D / CIRCLE_MARGIN;
        // The circle widens with speed, so the fastest speed that still fits is found by halving.
        double low = 0D;
        double high = 1D;
        while (turnRadius(high, maxTurn(turnRate, high, true)) < radius && high < MAX_COMBAT_SPEED)
            high *= 2D;
        for (int step = 0; step < COMBAT_SPEED_STEPS; step++)
        {
            double middle = (low + high) * 0.5D;
            if (turnRadius(middle, maxTurn(turnRate, middle, true)) <= radius)
                low = middle;
            else
                high = middle;
        }
        return Math.max(STALL_SPEED, low);
    }

    /**
     * @return degrees per tick a plane turns: what flying its circle at its speed takes, with some turn to spare to stay on it,
     *         so it never spins in place
     */
    static float planeTurn(double speed, double radius)
    {
        return (float) Mth.clamp(Math.toDegrees(speed / Math.max(1D, radius)) * CIRCLE_MARGIN, MIN_PLANE_TURN, MAX_PLANE_TURN);
    }

    /**
     * @param degreesPerSecond
     *            the turn rate setting; 0 for none
     * @param modelled
     *            whether the plane flies as its model, and turns as tightly as its steepest bank allows
     * @return degrees per tick a plane turns at most at its speed
     */
    static float maxTurn(int degreesPerSecond, double speed, boolean modelled)
    {
        if (degreesPerSecond > 0)
            return degreesPerSecond / 20F;
        return modelled ? coordinatedTurn(speed) : MAX_PLANE_TURN;
    }

    /** @return blocks across from its centre the tightest circle is that a plane flies turning so many degrees a tick */
    static double turnRadius(double speed, float degreesPerTick)
    {
        return speed / Math.toRadians(Math.max(MIN_PLANE_TURN, degreesPerTick));
    }

    /**
     * @param degreesPerSecond
     *            the turn rate setting; 0 for none
     * @param modelled
     *            whether the plane flies as its model, and turns as tightly as its steepest bank allows
     * @return degrees per tick a plane turns
     */
    static float planeTurn(int degreesPerSecond, double speed, double radius, boolean modelled)
    {
        if (degreesPerSecond > 0)
            return degreesPerSecond / 20F;
        return modelled ? coordinatedTurn(speed) : planeTurn(speed, radius);
    }

    /** @return degrees per tick a plane turns banked at its steepest without losing height: the slower, the tighter */
    static float coordinatedTurn(double speed)
    {
        double rate = Math.toDegrees(PATH_GRAVITY * Math.tan(Math.toRadians(MAX_BANK)) / Math.max(1.0E-3D, speed));
        return (float) Mth.clamp(rate, 0.25D, MAX_COORDINATED_TURN);
    }

    /** @return the share a model's control rate scales a default rate by, within reasonable bounds */
    static float authority(double modelRate)
    {
        return (float) Mth.clamp(modelRate, MIN_AUTHORITY, MAX_AUTHORITY);
    }

    /**
     * @param centre
     *            the point to circle
     * @param current
     *            the heading kept while the plane is right over the centre
     * @return the heading that flies a circle of the given radius: along the tangent, leaning in when outside the
     *         circle and out when inside
     */
    static float loiterYaw(Vec3 position, Vec3 centre, double radius, boolean clockwise, float current)
    {
        double dx = position.x - centre.x;
        double dz = position.z - centre.z;
        double distance = Math.sqrt(dx * dx + dz * dz);
        if (distance < 1D)
            return current;
        double radialX = dx / distance;
        double radialZ = dz / distance;
        double tangentX = clockwise ? -radialZ : radialZ;
        double tangentZ = clockwise ? radialX : -radialX;
        double correction = Mth.clamp((distance - radius) / radius, -0.75D, 0.75D) * 1.5D;
        return MountMotion.yaw(new Vec3(tangentX - radialX * correction, 0D, tangentZ - radialZ * correction));
    }

    /** Measures the terrain every few ticks, at a moment of the NPC's own: under a helicopter and round it, under a plane and ahead of it. */
    private void sample(EntityNPCInterface npc, Flight type, int minimum)
    {
        if (sampledAt != Integer.MIN_VALUE && (npc.tickCount + npc.getId()) % SAMPLE_INTERVAL != 0 && npc.tickCount - sampledAt < SAMPLE_INTERVAL * 2)
            return;
        sampledAt = npc.tickCount;
        int x = npc.getBlockX();
        int z = npc.getBlockZ();
        int highest = surface(npc, x, z);
        if (type == Flight.HELICOPTER)
        {
            for (int[] offset : new int[][]{{3, 0}, {-3, 0}, {0, 3}, {0, -3}})
                highest = Math.max(highest, surface(npc, x + offset[0], z + offset[1]));
        }
        else
        {
            Vec3 forward = Vec3.directionFromRotation(0F, yaw);
            for (int distance = 8; distance <= 24; distance += 8)
                highest = Math.max(highest, surface(npc, Mth.floor(npc.getX() + forward.x * distance), Mth.floor(npc.getZ() + forward.z * distance)));
        }
        terrain = highest;
        clearance = npc.getY() - highest;
        attackAllowed = clearance >= minimum + (attackAllowed ? 0D : ATTACK_HYSTERESIS);
    }

    /** @return the height of the ground or water at a column; the aircraft's own height where the chunk is not loaded */
    private static int surface(EntityNPCInterface npc, int x, int z)
    {
        Level level = npc.level();
        return level.hasChunk(x >> 4, z >> 4) ? level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) : npc.getBlockY();
    }
}
