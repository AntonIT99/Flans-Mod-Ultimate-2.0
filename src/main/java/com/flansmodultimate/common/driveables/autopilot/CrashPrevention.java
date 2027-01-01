package com.flansmodultimate.common.driveables.autopilot;

import com.flansmodultimate.common.driveables.LegacyDriveableCoordinates;
import com.flansmodultimate.common.driveables.physics.AircraftPerformancePhysics;
import com.flansmodultimate.common.driveables.physics.HoverFlight;
import com.flansmodultimate.common.driveables.physics.LegacyPlanePhysics;
import com.flansmodultimate.common.driveables.physics.VehiclePhysicsConstants;
import com.flansmodultimate.common.raytracing.RotatedAxes;
import lombok.RequiredArgsConstructor;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * Finds out when an aircraft has to be pulled up so that it does not fly into the ground. It flies the pull-up ahead in its head with the
 * controls, the inertia and the speed the aircraft has: as long as one that begins a little later still clears the ground, the pilot
 * flies on undisturbed. Speeds are in blocks per tick, angles in degrees. One per aircraft.
 */
@RequiredArgsConstructor
public final class CrashPrevention
{
    /** Ticks between two looks ahead. */
    public static final int CHECK_TICKS = 3;
    /** How much later than now a pull-up has to work for the pilot to be left alone: until the next look, and for the client to follow. */
    static final int REACTION_TICKS = CHECK_TICKS + 5;
    /** The same once it pulls up, so that it does not let go and take over again all the time. */
    static final int RELEASE_TICKS = 20;
    /** How far it looks ahead at most. */
    private static final int LONGEST_TICKS = 600;
    /** How long it follows the climb once it no longer sinks, for what rises ahead. */
    private static final int CLIMB_TICKS = 60;
    /** Blocks it stays clear of the ground, and ticks of flight more. */
    private static final double MARGIN = 2D;
    private static final double MARGIN_TICKS = 0.5D;
    /** Share of the height it has now that it may lose, so that flying low and level is not taken for a crash. */
    private static final double LOW_FLIGHT = 0.5D;
    /** What it keeps clear of the ground in any case, or it would come down to it bit by bit under a pilot who pushes on. */
    private static final double LEAST_MARGIN = 1.5D;
    /** Climb in degrees it pulls up to, and how far below that it begins to ease off, as the nose swings on for a while. */
    private static final double CLIMB_ANGLE = 40D;
    private static final double EASING_ANGLE = 30D;
    /** From here on the aircraft is on its back, and pulling would take it down instead of up. */
    private static final double ON_ITS_BACK = -0.35D;
    private static final double ROLL_GAIN = 3D;
    /** Landing: up to this share above its takeoff speed, and this descent, which is harmless to its gear. */
    private static final double LANDING_SPEED_SHARE = 1.5D;
    private static final double LANDING_SINK = 0.3D;
    private static final int STOP_STEPS = 12;
    private static final Vec3 NOSE = LegacyDriveableCoordinates.applyPlaneModelFacing(LegacyDriveableCoordinates.toLocal(new Vec3(1D, 0D, 0D)));
    private static final Vec3 UP = LegacyDriveableCoordinates.toLocal(new Vec3(0D, 1D, 0D));
    private static final float SPIN_KEPT = 0.99F;

    /** What to do about the ground. */
    public enum Order
    {
        NONE, PULL_UP,
        /** Too late or too slow to pull up: stop in the air. */
        STOP
    }

    /** The surface below the aircraft. */
    @FunctionalInterface
    public interface Ground
    {
        /** @return the height of the ground and everything on it, negative infinity where there is none, or NaN where it is not known */
        double surface(double x, double z);
    }

    /** The turn rates of the aircraft's type, in the order of the controls of {@link LegacyPlanePhysics#derivedControlRates}. */
    public record Handling(float lookUp, float lookDown, float rollLeft, float rollRight, float response, double topSpeed, double takeoffSpeed)
    {}

    /**
     * The aircraft in this tick.
     *
     * @param stickPitch
     *            what the pilot wants of its controls, in the units of {@link LegacyPlanePhysics#flap}
     * @param flapPitch
     *            how far its controls are, as the flaps of both sides have in common
     * @param thrust
     *            speed its engines add per tick, which makes the pull-up wider
     * @param held
     *            whether its hover still carries it, so that it goes where its nose points
     * @param landing
     *            whether it is ready to touch down
     */
    public record Flight(Vec3 position, Vec3 velocity, RotatedAxes axes, float stickPitch, float stickRoll, float flapPitch, float flapRoll, float spinPitch, float spinRoll, double thrust, boolean held, boolean landing)
    {}

    private final FlightHull hull;
    private boolean pulling;

    /** @return the pitch axis that pulls the aircraft up, from -1 to 1 */
    public static float pitchControl(Vec3 nose, Vec3 up)
    {
        double elevation = Math.toDegrees(Math.asin(Mth.clamp(nose.y, -1D, 1D)));
        return up.y < ON_ITS_BACK ? 0F : (float) Mth.clamp((CLIMB_ANGLE - elevation) / EASING_ANGLE, -1D, 1D);
    }

    /** @return the roll axis that levels its wings, from -1 for a roll to the left to 1 for one to the right */
    public static float rollControl(Vec3 nose, Vec3 up)
    {
        double right = nose.cross(up).y;
        if (up.y < ON_ITS_BACK)
            return right < 0D ? -1F : 1F;
        return (float) Mth.clamp(right * ROLL_GAIN, -1D, 1D);
    }

    /** Looks at what is ahead of the aircraft. */
    public Order look(Flight flight, Handling handling, Ground ground)
    {
        double air = clearance(flight.position, nose(flight.axes), up(flight.axes), ground, new double[]{Double.NEGATIVE_INFINITY});
        if (isLanding(flight, handling) || !pulling && air <= 0D)
        {
            pulling = false;
            return Order.NONE;
        }
        double margin = Math.max(LEAST_MARGIN, Math.min(MARGIN + MARGIN_TICKS * flight.velocity.length(), air * LOW_FLIGHT));
        // A long hull swings its stern down when it pulls up, so one that goes on safely must not be made to.
        if (pullUp(flight, handling, ground, pulling ? RELEASE_TICKS : REACTION_TICKS) >= margin || !pulling && pullUp(flight, handling, ground, LONGEST_TICKS) >= margin)
        {
            pulling = false;
            return Order.NONE;
        }
        pulling = true;
        double left = pullUp(flight, handling, ground, 0);
        // It stops only where the pull-up fails, and only when it has to: until then pulling up may still turn out well.
        return left < 0D && stop(flight, ground, REACTION_TICKS) < margin && stop(flight, ground, 0) > left ? Order.STOP : Order.PULL_UP;
    }

    public void reset()
    {
        pulling = false;
    }

    private static boolean isLanding(Flight flight, Handling handling)
    {
        return flight.landing && flight.velocity.length() < handling.takeoffSpeed * LANDING_SPEED_SHARE && flight.velocity.y > -LANDING_SINK;
    }

    /**
     * @param wait
     *            ticks in which the aircraft still does what its pilot wants now
     * @return the least air below the hull on the way, if the aircraft is pulled up after that
     */
    private double pullUp(Flight flight, Handling handling, Ground ground, int wait)
    {
        Pullup pullup = new Pullup(flight, handling);
        double[] known = {Double.NEGATIVE_INFINITY};
        double least = Double.POSITIVE_INFINITY;
        int climbing = 0;
        for (int tick = 0; tick < LONGEST_TICKS && climbing < CLIMB_TICKS; tick++)
        {
            pullup.step(tick >= wait);
            least = Math.min(least, clearance(pullup.position, nose(pullup.axes), up(pullup.axes), ground, known));
            if (least < 0D)
                return least;
            climbing = tick >= wait && pullup.velocity.y >= 0D ? climbing + 1 : 0;
        }
        return least;
    }

    /** @return the least air below the hull if the aircraft brakes into its hover instead, after that many ticks */
    private double stop(Flight flight, Ground ground, int wait)
    {
        Vec3 way = flight.velocity.scale((1D - HoverFlight.BRAKE_SHARE) / HoverFlight.BRAKE_SHARE + wait);
        double[] known = {Double.NEGATIVE_INFINITY};
        double least = Double.POSITIVE_INFINITY;
        for (int step = 1; step <= STOP_STEPS; step++)
            least = Math.min(least, clearance(flight.position.add(way.scale((double) step / STOP_STEPS)), nose(flight.axes), up(flight.axes), ground, known));
        return least;
    }

    /**
     * @param known
     *            the last height of the ground that was known on the way, which stands for what is not
     * @return the air below bow, middle, stern and both sides of the hull, negative in the ground
     */
    private double clearance(Vec3 position, Vec3 nose, Vec3 up, Ground ground, double[] known)
    {
        Vec3 right = nose.cross(up);
        Vec3 keel = position.subtract(up.scale(hull.depth()));
        double length = hull.halfLength();
        double width = hull.halfWidth();
        double least = air(keel, ground, known);
        least = Math.min(least, air(keel.add(nose.scale(length)), ground, known));
        least = Math.min(least, air(keel.add(nose.scale(length / 2D)), ground, known));
        for (int side = -1; side <= 1; side++)
            least = Math.min(least, air(keel.subtract(nose.scale(length)).add(right.scale(side * width)), ground, known));
        return least;
    }

    private static double air(Vec3 place, Ground ground, double[] known)
    {
        double surface = ground.surface(place.x, place.z);
        if (!Double.isNaN(surface))
            known[0] = surface;
        return place.y - known[0];
    }

    static Vec3 nose(RotatedAxes axes)
    {
        return direction(NOSE, axes);
    }

    static Vec3 up(RotatedAxes axes)
    {
        return direction(UP, axes);
    }

    private static Vec3 direction(Vec3 local, RotatedAxes axes)
    {
        return LegacyDriveableCoordinates.modelLocalToWorldDirection(local, axes.getYaw(), axes.getPitch(), axes.getRoll()).normalize();
    }

    /** The aircraft while it is pulled up. */
    static final class Pullup
    {
        private final Handling handling;
        private final boolean held;
        private final double thrust;
        float stickPitch;
        float stickRoll;
        float flapPitch;
        float flapRoll;
        float spinPitch;
        float spinRoll;
        RotatedAxes axes;
        Vec3 position;
        Vec3 velocity;

        Pullup(Flight flight, Handling handling)
        {
            this.handling = handling;
            held = flight.held;
            thrust = flight.thrust;
            stickPitch = flight.stickPitch;
            stickRoll = flight.stickRoll;
            flapPitch = flight.flapPitch;
            flapRoll = flight.flapRoll;
            spinPitch = flight.spinPitch;
            spinRoll = flight.spinRoll;
            axes = flight.axes;
            position = flight.position;
            velocity = flight.velocity;
        }

        void step(boolean pulled)
        {
            Vec3 before = nose(axes);
            Vec3 up = up(axes);
            flapPitch = LegacyPlanePhysics.flap(flapPitch, pulled ? pitchControl(before, up) : stickPitch);
            flapRoll = LegacyPlanePhysics.flap(flapRoll, pulled ? rollControl(before, up) : stickRoll);
            double speed = velocity.length();
            float authority = AircraftPerformancePhysics.normalizedControlAuthority(speed, handling.topSpeed);
            LegacyPlanePhysics.ControlRates rates = LegacyPlanePhysics.derivedControlRates(authority, 0F, flapPitch, flapRoll, 0F, 0F, handling.lookUp, handling.lookDown, handling.rollLeft,
                handling.rollRight);
            spinPitch = LegacyPlanePhysics.approachMomentum(spinPitch, rates.pitch(), handling.response);
            spinRoll = LegacyPlanePhysics.approachMomentum(spinRoll, rates.roll(), handling.response);
            RotatedAxes turned = new RotatedAxes(axes.getYaw(), axes.getPitch(), axes.getRoll());
            turned.rotateLocalPitch(spinPitch);
            turned.rotateLocalRoll(-spinRoll);
            axes = new RotatedAxes(turned.getYaw(), turned.getPitch(), turned.getRoll());
            spinPitch *= SPIN_KEPT;
            spinRoll *= SPIN_KEPT;
            Vec3 nose = nose(axes);
            if (held)
                velocity = nose.scale(speed);
            else
                velocity = glide(nose, speed);
            double reached = velocity.length();
            if (reached > 0D)
                velocity = velocity.scale(Math.min(Math.max(speed, handling.topSpeed), reached + thrust) / reached);
            position = position.add(velocity);
        }

        /** Swings the velocity towards the nose as far as the wings bite. */
        private Vec3 glide(Vec3 nose, double speed)
        {
            double along = Math.max(0D, velocity.dot(nose)) / handling.takeoffSpeed;
            double lift = along * along;
            double swing = Mth.clamp(0.12D + 0.6D * lift, 0.05D, 0.85D);
            double weight = VehiclePhysicsConstants.DERIVED_FLIGHT_GRAVITY_BLOCKS_PER_TICK2;
            return velocity.scale(1D - swing).add(nose.scale(swing * speed)).add(0D, weight * (Math.min(1D, lift) * Math.abs(up(axes).y) - 1D), 0D);
        }
    }
}
