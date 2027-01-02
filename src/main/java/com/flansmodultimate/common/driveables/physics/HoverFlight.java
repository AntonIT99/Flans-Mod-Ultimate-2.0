package com.flansmodultimate.common.driveables.physics;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * An aircraft on repulsorlifts: it brakes until it stands still in the air, turns on the spot, and climbs or sinks. Nothing here
 * needs a world, so the server and the pilot's own screen calculate the same. Speeds are in blocks per tick, angles in degrees.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class HoverFlight
{
    /** Fastest climb and descent in hover: three blocks per second. */
    public static final double LIFT_SPEED = 0.15D;
    /** Change of the climb or descent in a tick, which reaches {@link #LIFT_SPEED} within a second and a half. */
    public static final double LIFT_STEP = LIFT_SPEED / 30D;
    /** Share of the speed lost each tick. */
    public static final double BRAKE_SHARE = 0.06D;
    /** Speed lost each tick on top of that, so that the aircraft really stops. */
    public static final double BRAKE_STEP = 0.004D;
    /** Air below the hull from which a sinking aircraft levels out. */
    public static final int LANDING_CLEARANCE = 10;
    /** Air below the hull at which it stops sinking until it is level. What is left of its descent takes it down another block. */
    public static final int WAITING_CLEARANCE = 3;
    /** Height the autopilot lifts an aircraft off the ground to, in blocks. */
    public static final double LIFT_OFF_HEIGHT = 5D;
    /** Throttle at which a hovering aircraft keeps its height. It climbs above and sinks below that. */
    public static final float HOLD_THROTTLE = 0.5F;
    /** How far the throttle may be off that without an effect. */
    public static final float HOLD_TOLERANCE = 0.05F;
    /** Keeps a throttle right at that limit on its inner side, whatever the subtraction rounds to. */
    private static final float ROUNDING = 1.0E-4F;
    /** More ticks than it takes to stop from any speed, should one be endless. */
    private static final int LONGEST_BRAKING = 2000;
    private static final float SETTLED_THROTTLE = 0.05F;
    private static final double SETTLED_SPEED = 0.05D;
    private static final float LEVEL_SHARE = 0.1F;
    private static final float MIN_LEVEL_STEP = 0.5F;
    private static final float MAX_LEVEL_STEP = 3F;
    /** How far bow and stern move in a tick at most while the aircraft levels out, in blocks, so that its deck keeps whoever stands there. */
    private static final double MAX_LEVEL_ARC = 2.5D;

    /** What an aircraft does about hovering. The order is the one it is synchronized with. */
    public enum State
    {
        FLYING,
        /** Hovering, and levelling out until the pilot turns the aircraft. */
        LEVELLING,
        HOVERING,
        /** Held without weight until it can fly by itself again. */
        STARTING,
        /** Rising from the ground to the height it then hovers at. */
        LIFTING_OFF,
        /** Standing on the ground, ready to hover: the throttle lifts it straight up and does not push it forward. */
        LANDED,
        /** Walking on its legs: the throttle stays closed, and its keys walk the aircraft. */
        WALKING;

        private static final State[] STATES = values();

        public static State byId(int id)
        {
            return id < 0 || id >= STATES.length ? FLYING : STATES[id];
        }

        /** @return whether hovering alone moves the aircraft */
        public boolean isHovering()
        {
            return this == LEVELLING || this == HOVERING || this == LIFTING_OFF;
        }
    }

    /** How much air there is below the hull. The order is the one it is synchronized with. */
    public enum Clearance
    {
        FAR, LANDING, WAITING;

        private static final Clearance[] CLEARANCES = values();

        public static Clearance byId(int id)
        {
            return id < 0 || id >= CLEARANCES.length ? FAR : CLEARANCES[id];
        }
    }

    /** @return the speed after one tick of braking: in the same direction, but sinking is braked twice as hard */
    @SuppressWarnings("java:S1940") // a speed that is no number stops the aircraft as well
    public static Vec3 brake(Vec3 velocity)
    {
        double speed = velocity.length();
        double left = speed * (1D - BRAKE_SHARE) - BRAKE_STEP;
        if (!(left > 0D))
            return Vec3.ZERO;
        double kept = left / speed;
        return new Vec3(velocity.x * kept, velocity.y * (velocity.y < 0D ? kept * kept : kept), velocity.z * kept);
    }

    /** @return how far an aircraft still moves until it stands still */
    public static Vec3 brakingWay(Vec3 velocity)
    {
        Vec3 way = Vec3.ZERO;
        Vec3 now = brake(velocity);
        for (int tick = 0; tick < LONGEST_BRAKING && now.lengthSqr() > 0D; tick++)
        {
            way = way.add(now);
            now = brake(now);
        }
        return way;
    }

    /**
     * @param lift 1 to climb, -1 to sink, 0 to stand still. It has no effect until the aircraft stands still sideways.
     * @return the speed after one tick of hovering
     */
    public static Vec3 velocity(Vec3 velocity, int lift)
    {
        return climb(velocity, lift);
    }

    /**
     * @param share share of {@link #LIFT_SPEED} to climb with, negative to sink. It has no effect until the aircraft stands still sideways.
     * @return the speed after one tick of hovering
     */
    public static Vec3 climb(Vec3 velocity, double share)
    {
        Vec3 braked = brake(velocity);
        if (share == 0D || velocity.x != 0D || velocity.z != 0D)
            return braked;
        double direction = Math.signum(share);
        double wanted = Math.abs(share) * LIFT_SPEED;
        double before = velocity.y * direction;
        double slowed = braked.y * direction;
        if (before > wanted)
            return new Vec3(0D, Math.max(wanted, slowed) * direction, 0D);
        double from = before < 0D ? slowed : before;
        return new Vec3(0D, Math.min(wanted, from + LIFT_STEP) * direction, 0D);
    }

    /** @return the share of {@link #LIFT_SPEED} a throttle asks for: 1 for wide open, 0 around the middle, -1 for closed */
    public static double lever(float throttle)
    {
        float off = throttle - HOLD_THROTTLE;
        if (Math.abs(off) <= HOLD_TOLERANCE + ROUNDING)
            return 0D;
        return Mth.clamp(off / HOLD_THROTTLE, -1F, 1F);
    }

    /** @return whether a change of the throttle goes past the place where the aircraft keeps its height, at which the lever stops */
    public static boolean passesHold(float before, float now)
    {
        return before < HOLD_THROTTLE && now > HOLD_THROTTLE || before > HOLD_THROTTLE && now < HOLD_THROTTLE;
    }

    /**
     * @param canClimb whether there is an engine and fuel to climb with
     * @param level whether the aircraft is level, as it has to be to touch the ground
     * @return the direction the throttle moves the aircraft in, for {@link #velocity}
     */
    public static int lift(boolean up, boolean down, boolean canClimb, Clearance clearance, boolean level)
    {
        if (up == down)
            return 0;
        if (up)
            return canClimb ? 1 : 0;
        return clearance == Clearance.WAITING && !level ? 0 : -1;
    }

    /**
     * @param reach how far the hull reaches from its centre, in blocks
     * @return the pitch or roll one tick closer to level
     */
    public static float level(float angle, double reach)
    {
        float rest = Mth.wrapDegrees(angle);
        float longest = (float) Math.min(MAX_LEVEL_STEP, Math.toDegrees(MAX_LEVEL_ARC / Math.max(1D, reach)));
        float step = Math.min(longest, Math.max(Math.abs(rest) * LEVEL_SHARE, MIN_LEVEL_STEP));
        return Mth.approach(rest, 0F, step);
    }

    public static boolean isLevel(float pitch, float roll)
    {
        return Mth.wrapDegrees(pitch) == 0F && Mth.wrapDegrees(roll) == 0F;
    }

    /** @return whether the aircraft levels out by itself instead of keeping its attitude */
    public static boolean levels(State state, boolean sinking, Clearance clearance)
    {
        return state == State.LEVELLING || state == State.LIFTING_OFF || state == State.HOVERING && sinking && clearance != Clearance.FAR;
    }

    /**
     * @param canFly whether the engine could carry the aircraft away from its hover
     * @return what the hover key makes of the state. Whether an aircraft in flight may hover is for the caller to decide.
     */
    public static State afterKey(State state, boolean canFly)
    {
        return state.isHovering() && canFly ? State.STARTING : hoveringFrom(state);
    }

    /**
     * @param direction the way the throttle keys move the lever, positive to open it
     * @return whether that starts an engine that is off, as the autopilot leaves it after a landing
     */
    public static boolean startsEngine(State state, int direction)
    {
        return state == State.LANDED && direction > 0;
    }

    /** @return what the state is once nobody flies the aircraft any more */
    public static State afterLeaving(State state)
    {
        if (state == State.WALKING)
            return State.LANDED;
        return state == State.FLYING || state == State.LANDED ? state : State.LEVELLING;
    }

    /**
     * @param risen height above the place it stood at, in blocks
     * @param stopped whether the pilot throttles down or something above keeps it from rising
     * @return what the state is while an aircraft lifts off: it hovers at its height, or where it was stopped
     */
    public static State afterRising(State state, double risen, boolean stopped)
    {
        return state == State.LIFTING_OFF && (stopped || risen >= LIFT_OFF_HEIGHT) ? State.LEVELLING : state;
    }

    /** @return what the state is once the pilot turned the aircraft */
    public static State afterTurning(State state)
    {
        return state == State.LEVELLING ? State.HOVERING : state;
    }

    /** @return what a change of the throttle makes of the state: closing it again while starting goes back to hovering */
    public static State afterThrottle(State state, float before, float now)
    {
        return state == State.STARTING && before > 0F && now <= 0F ? State.LEVELLING : state;
    }

    /**
     * @param speed speed over the ground, in blocks per tick
     * @return whether an aircraft on its wheels has landed, and is not still rolling out or under way to its take-off
     */
    public static boolean hasSettled(float throttle, double speed)
    {
        return Math.abs(throttle) <= SETTLED_THROTTLE && speed <= SETTLED_SPEED;
    }

    private static State hoveringFrom(State state)
    {
        return state == State.HOVERING ? State.HOVERING : State.LEVELLING;
    }

    /**
     * Moves an aircraft that is starting again without its weight: on its wings along its nose only, in lift mode with what its lift
     * pushes it sideways. Whatever else it moves by is braked, and until its throttle is open that is everything.
     *
     * @param winged whether it flies on its wings rather than on its lift
     * @param before velocity before this tick
     * @param after velocity its own flight gives it this tick
     * @param weight downward velocity in it that is weight
     */
    public static Vec3 starting(boolean winged, float throttle, Vec3 nose, Vec3 before, Vec3 after, double weight)
    {
        if (throttle <= 0F)
            return brake(before);
        if (!winged)
        {
            Vec3 braked = brake(before);
            return new Vec3(after.x * HoverHold.DRIFT_RETENTION, braked.y, after.z * HoverHold.DRIFT_RETENTION);
        }
        double along = before.dot(nose);
        double pushed = after.add(0D, weight, 0D).dot(nose);
        return nose.scale(pushed).add(brake(before.subtract(nose.scale(along))));
    }

    /**
     * @param before velocity before this tick
     * @param after velocity its own flight gives it this tick
     * @return whether the aircraft flies by itself: on its lift once that outweighs it, on its wings from its takeoff speed on
     */
    public static boolean carriesItself(boolean winged, float throttle, Vec3 nose, Vec3 before, Vec3 after, double takeoffSpeed)
    {
        if (throttle <= 0F)
            return false;
        return winged ? after.dot(nose) >= takeoffSpeed : after.y > before.y;
    }
}
