package com.flansmodultimate.common.driveables.autopilot;

import com.flansmodultimate.api.driveables.AutopilotEnd;
import com.flansmodultimate.api.driveables.AutopilotGoal;
import com.flansmodultimate.api.driveables.DriveControl;
import com.flansmodultimate.common.driveables.autopilot.LandingSearch.Spot;
import com.flansmodultimate.common.driveables.physics.HoverFlight;
import lombok.Getter;
import org.jetbrains.annotations.Nullable;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;
import java.util.Set;
import java.util.stream.DoubleStream;

/**
 * Flies an aircraft that can hover to its goal with the controls a pilot has. Every way is made of straight legs from one hover to the
 * next: turn the nose, fly, brake so early that the aircraft stands still at the end, and decide again from there. Needs no world of
 * its own. Speeds are in blocks per tick, angles in degrees. One per flight.
 */
public final class Autopilot
{
    /** Height above everything that can be built, at which nothing is in the way. */
    public static final double OPEN_SKY = 320D;
    /** Height it flies far at. */
    static final double CRUISE_HEIGHT = 350D;
    /** Height above the place at which it stops and sinks from. */
    static final double STOP_HEIGHT = 25D;
    /** 250 km/h, as a ship comes out of orbit. */
    static final double APPROACH_SPEED = 3.47D;
    static final double SHIFT_SPEED = 0.25D;
    /** Blocks it may stand beside its place when it begins to sink. */
    static final double STOP_TOLERANCE = 1D;
    private static final double CRUISE_SHARE = 0.7D;
    private static final double CLIMB_ANGLE = 75D;
    private static final double LEAST_CLIMB_ANGLE = 10D;
    private static final double SLOPE = Math.tan(Math.toRadians(30D));
    /** Slope of the ground run of a leg the aircraft may still come down on, a little steeper than the approach it plans. */
    private static final double STEEPEST_DESCENT = Math.tan(Math.toRadians(33D));
    private static final double STEEPEST_CLIMB = Math.tan(Math.toRadians(60D));
    /** Height above the place from which flying a curve is faster than sinking. */
    private static final double LONGEST_SINK = 100D;
    private static final double SHIFT_DISTANCE = 20D;
    private static final double DIRECT_DISTANCE = 600D;
    /** How far before the goal it leaves its orbit, in blocks up there. */
    private static final double DIVE_LEAD = 50D;
    /** So far from where it leaves its orbit, in blocks, it flies there as fast as it can. */
    private static final double LONG_WAY = 2000D;
    /** How much higher than usual it may stop where something is in the way. It still sinks from there instead of flying another curve. */
    private static final double[] RAISED = {0D, 16D, 32D, 64D};
    /** Half the length from which on a hull needs more room than that below bow and stern, when it comes down or climbs at an angle. */
    private static final double LONG_HULL = 64D;
    /** How steeply a long hull climbs out of the atmosphere. It rises in its hover until its stern has the room. */
    private static final double LONG_HULL_CLIMB_ANGLE = 30D;
    /** The flat approach of a long hull, so that it stops low above its place: what it plans, and what it may still come down on. */
    private static final double LONG_HULL_SLOPE = Math.tan(Math.toRadians(10D));
    private static final double LONG_HULL_STEEPEST_DESCENT = Math.tan(Math.toRadians(12D));
    private static final double CLEARANCE = 2D;
    private static final double CLIMB_CLEARANCE = 8D;
    private static final double SAMPLE = 8D;
    private static final double RISE_STEP = 10D;
    private static final double AIMED = 2.5D;
    /** Off by less than this, an aircraft in flight flies on instead of stopping first. */
    private static final double IN_FLIGHT = 10D;
    private static final int LOOK_AHEAD_TICKS = 40;
    private static final int NO_PROGRESS_TICKS = 400;
    private static final int NOT_LOADED_TICKS = 600;
    private static final int CHECK_TICKS = 20;
    private static final int MAX_ATTEMPTS = 3;
    private static final float IDLE = 0.03F;

    /** What the aircraft does at the moment. */
    public enum Step
    {
        /** Decides, once it hovers. */
        PLANNING,
        LOOKING, RISING, TURNING, FLYING, BRAKING, SINKING, KEEPING_DIRECTION
    }

    /** What only the aircraft itself can do. */
    public enum Action
    {
        LIFT_OFF, HOVER,
        /** Leaves the hover, in flight mode. */
        FLY,
        GEAR_UP, GEAR_DOWN, ENGINE_OFF
    }

    /** How the search for a place to land stands. */
    public enum Search
    {
        LOOKING, FOUND, NOTHING, NOT_LOADED
    }

    /**
     * The aircraft in this tick.
     *
     * @param topSpeed
     *            what it reaches here at full throttle
     * @param takeoffSpeed
     *            from which on it carries itself and is no longer held
     * @param throttleResponse
     *            exponent that makes a share of its thrust of the throttle
     */
    public record Flight(Vec3 position, Vec3 velocity, Vec3 nose, Vec3 up, float throttle, HoverFlight.State hover, boolean grounded, double topSpeed, double takeoffSpeed,
        double throttleResponse)
    {}

    /**
     * What it does about it.
     *
     * @param end
     *            why it stops flying, or null while it goes on
     */
    public record Orders(Set<DriveControl> controls, Set<Action> actions, @Nullable AutopilotEnd end)
    {}

    /** What it has to know of the world. */
    public interface Surroundings
    {
        /** @return the height of the ground and everything on it, negative infinity where there is none, or NaN where it is not loaded */
        double surface(double x, double z);

        boolean isInsideBorder(double x, double z);

        /** Looks for a landing place around a point in the goal's dimension, a little further with every call. */
        Search search(double x, double z);

        /** @return the landing place reserved for the aircraft, or null */
        @Nullable
        Spot place();

        /** @return whether it can still land on its place */
        boolean isPlaceFree();

        /** Gives the place back, so that the next search looks for another one. */
        void forgetPlace();
    }

    /** One straight leg. Without a target it leads on in its direction until something ends it. */
    private record Leg(Vec3 direction, @Nullable Vec3 target, double speed)
    {}

    @Getter
    private final AutopilotGoal goal;
    private final FlightHull hull;
    private final double radius;
    /** Half the length of a long hull, or 0 for all others. */
    private final double longHull;
    private final double climbAngle;
    private final double slope;
    private final double steepestDescent;
    private final double[] raises;
    private final double longestSink;
    private final FlightControl control = new FlightControl();
    @Getter
    private Step step = Step.PLANNING;
    /** What the last orders contain; collected anew in every tick. */
    private Set<DriveControl> controls = EnumSet.noneOf(DriveControl.class);
    private Set<Action> actions = EnumSet.noneOf(Action.class);
    @Nullable
    private AutopilotEnd end;
    private Flight flight;
    private Surroundings world;

    private Leg leg;
    private double riseTo;
    /** Whether the aircraft turned to the heading it lands with. */
    private boolean aligned;
    /** Whether it climbs back because its place is no longer free. */
    private boolean givingUpPlace;
    private int attempts;
    private int ticks;
    private double closest;
    private int closestTick;
    private int unknownTicks;
    private boolean started;

    public Autopilot(AutopilotGoal goal, FlightHull hull)
    {
        this.goal = goal;
        this.hull = hull;
        radius = hull.radius();
        longHull = hull.halfLength() > LONG_HULL ? hull.halfLength() : 0D;
        climbAngle = longHull > 0D ? LONG_HULL_CLIMB_ANGLE : CLIMB_ANGLE;
        slope = longHull > 0D ? LONG_HULL_SLOPE : SLOPE;
        steepestDescent = longHull > 0D ? LONG_HULL_STEEPEST_DESCENT : STEEPEST_DESCENT;
        raises = longHull > 0D ? DoubleStream.concat(DoubleStream.of(RAISED), DoubleStream.of(Math.ceil(longHull * Math.sin(Math.atan(steepestDescent))))).toArray() : RAISED;
        longestSink = Math.max(LONGEST_SINK, raises[raises.length - 1] + STOP_HEIGHT + RISE_STEP);
    }

    /** Decides on the controls of one tick. */
    public Orders tick(Flight flight, Surroundings world)
    {
        this.flight = flight;
        this.world = world;
        controls = EnumSet.noneOf(DriveControl.class);
        actions = EnumSet.noneOf(Action.class);
        ticks++;
        if (!started)
        {
            started = true;
            start();
        }
        switch (step)
        {
            case PLANNING -> plan();
            case LOOKING -> look();
            case RISING -> rise();
            case TURNING -> turn();
            case FLYING -> fly();
            case BRAKING -> brake();
            case SINKING -> sink();
            case KEEPING_DIRECTION -> keepDirection();
        }
        return new Orders(controls, actions, end);
    }

    /** @return the way still to go in blocks, sideways to a landing place, or the height while climbing and sinking */
    public double remaining()
    {
        Spot place = world == null ? null : world.place();
        if (flight == null || goal instanceof AutopilotGoal.Climb || place == null)
            return flight == null ? 0D : flight.position.y;
        if (step == Step.SINKING)
            return Math.max(0D, flight.position.y - place.y());
        if (goal instanceof AutopilotGoal.Descend descend)
            return Math.hypot(place.x() - flight.position.x * descend.scale(), place.z() - flight.position.z * descend.scale());
        return Math.hypot(place.x() - flight.position.x, place.z() - flight.position.z);
    }

    /** @return whether the nose points where a {@link AutopilotGoal.Turn} wants it, to so many degrees */
    public boolean isAligned(double degrees)
    {
        return flight != null && goal instanceof AutopilotGoal.Turn wanted && angle(flight.nose, wanted.direction()) <= degrees;
    }

    // Deciding

    private void start()
    {
        if (goal instanceof AutopilotGoal.Turn)
            enter(Step.KEEPING_DIRECTION);
        else if (flight.grounded)
        {
            actions.add(Action.LIFT_OFF);
            riseTo = Double.NEGATIVE_INFINITY;
            enter(Step.RISING);
        }
        else if (flight.hover.isHovering())
            enter(Step.BRAKING);
        else if (!flyOn())
        {
            actions.add(Action.HOVER);
            enter(Step.BRAKING);
        }
    }

    /** Goes on without a stop where the aircraft already flies towards its goal. */
    private boolean flyOn()
    {
        if (goal instanceof AutopilotGoal.Climb)
        {
            Vec3 direction = climbDirection(Math.toDegrees(Math.atan2(-flight.nose.x, flight.nose.z)));
            if (!isClimbFree(direction))
                return false;
            leg = new Leg(direction, null, Double.POSITIVE_INFINITY);
            actions.add(Action.GEAR_UP);
            enter(Step.FLYING);
            return true;
        }
        Spot place = world.place();
        if (!(goal instanceof AutopilotGoal.Land) || place == null)
            return false;
        return flyOnTo(stopAbove(place, 0D)) || longHull > 0D && flyOnTo(stopAbove(place, raises[raises.length - 1]));
    }

    /** @return where it stops above its place. A long hull flies there level rather than with its stern in the ground for a little height. */
    private Vec3 stopAbove(Spot place, double raised)
    {
        double height = STOP_HEIGHT + raised;
        return above(place, longHull > 0D ? Math.min(height, Math.max(STOP_HEIGHT, flight.position.y - place.y())) : height);
    }

    private boolean flyOnTo(Vec3 stop)
    {
        Vec3 way = stop.subtract(flight.position);
        double distance = way.horizontalDistance();
        if (angle(flight.nose, way) > IN_FLIGHT || distance < stoppingDistance(flight.velocity) + SHIFT_DISTANCE || !isSlopeFlyable(-way.y, distance) || !isFree(flight.position, stop))
            return false;
        leg = new Leg(way.normalize(), stop, approachSpeed());
        enter(Step.FLYING);
        return true;
    }

    private void plan()
    {
        if (goal instanceof AutopilotGoal.Climb)
            planClimb();
        else if (world.place() == null)
            enter(Step.LOOKING);
        else if (goal instanceof AutopilotGoal.Descend descend)
            planDive(descend, world.place());
        else
            planLanding(world.place());
    }

    private void planClimb()
    {
        double heading = Math.toDegrees(Math.atan2(-flight.nose.x, flight.nose.z));
        for (int turn = 0; turn < 16; turn++)
        {
            Vec3 direction = climbDirection(heading + LandingSearch.sideways(turn) * 22.5D);
            if (isClimbFree(direction))
            {
                begin(new Leg(direction, null, Double.POSITIVE_INFINITY));
                return;
            }
        }
        riseFrom(flight.position.y + RISE_STEP);
    }

    private Vec3 climbDirection(double heading)
    {
        return Vec3.directionFromRotation((float) -climbAngle, (float) heading);
    }

    /** Dives at 45 degrees at most, so that it leaves the orbit before the place and heads for it. */
    private void planDive(AutopilotGoal.Descend descend, Spot place)
    {
        Vec3 below = new Vec3(place.x() / descend.scale(), descend.border(), place.z() / descend.scale());
        Vec3 way = below.subtract(flight.position).multiply(1D, 0D, 1D);
        double distance = way.length();
        double depth = Math.max(0D, flight.position.y - descend.border());
        Vec3 ahead = distance < 1D ? horizontal(flight.nose) : way.scale(1D / distance);
        Vec3 border = below.subtract(ahead.scale(DIVE_LEAD));
        double speed = flight.topSpeed * (Math.hypot(distance, depth) > LONG_WAY ? 1D : CRUISE_SHARE);
        if (distance >= DIVE_LEAD + depth)
            begin(new Leg(border.subtract(flight.position).normalize(), null, speed));
        else
        {
            Vec3 start = below.subtract(ahead.scale(DIVE_LEAD + depth * 1.1D + SHIFT_DISTANCE));
            begin(toTarget(new Vec3(start.x, flight.position.y, start.z), speed));
        }
    }

    private void planLanding(Spot place)
    {
        Vec3 position = flight.position;
        double distance = Math.hypot(place.x() - position.x, place.z() - position.z);
        double above = position.y - place.y();
        if (above <= longestSink && above >= CLEARANCE)
        {
            if (distance <= STOP_TOLERANCE)
            {
                aligned = false;
                givingUpPlace = false;
                enter(Step.SINKING);
                return;
            }
            Vec3 beside = new Vec3(place.x(), position.y, place.z());
            if (distance <= SHIFT_DISTANCE && isFree(position, beside))
            {
                begin(toTarget(beside, SHIFT_SPEED));
                return;
            }
        }
        // From high up the approach is as long as it has to be to come down at its slope.
        boolean near = distance > STOP_TOLERANCE && distance <= Math.max(DIRECT_DISTANCE, (above - STOP_HEIGHT) / slope + SHIFT_DISTANCE);
        if (near && approach(place, distance))
            return;
        if (position.y < CRUISE_HEIGHT - RISE_STEP)
            climbToCruise(place);
        else
            cruise(place);
    }

    /** Flies straight to where it sinks to the place. @return whether there is a free way */
    private boolean approach(Spot place, double distance)
    {
        for (double raised : raises)
        {
            Vec3 stop = stopAbove(place, raised);
            if (isSlopeFlyable(flight.position.y - stop.y, distance) && isFree(flight.position, stop))
            {
                begin(toTarget(stop, Math.min(approachSpeed(), Math.max(SHIFT_SPEED, distance / 25D))));
                return true;
            }
        }
        return false;
    }

    /** Climbs at 45 degrees, if possible towards the place. */
    private void climbToCruise(Spot place)
    {
        double height = CRUISE_HEIGHT - flight.position.y;
        double heading = Math.toDegrees(Math.atan2(flight.position.x - place.x(), place.z() - flight.position.z));
        for (int turn = 0; turn < 8; turn++)
        {
            Vec3 ahead = Vec3.directionFromRotation(0F, (float) (heading + LandingSearch.sideways(turn) * 45D));
            Vec3 target = flight.position.add(ahead.scale(height)).add(0D, height, 0D);
            if (isFree(flight.position, target) && world.isInsideBorder(target.x, target.z))
            {
                begin(toTarget(target, Math.min(approachSpeed(), height / 25D + SHIFT_SPEED)));
                return;
            }
        }
        riseFrom(flight.position.y + RISE_STEP);
    }

    /** Flies high to where the approach begins. Of eight directions it takes the free one with the shortest way. */
    private void cruise(Spot place)
    {
        Vec3 position = flight.position;
        for (double raised : raises)
        {
            Vec3 stop = stopAbove(place, raised);
            double run = Math.max(SHIFT_DISTANCE, (position.y - stop.y) / slope);
            Vec3 best = null;
            double shortest = Double.POSITIVE_INFINITY;
            double heading = Math.toDegrees(Math.atan2(position.x - place.x(), place.z() - position.z));
            for (int turn = 0; turn < 8; turn++)
            {
                Vec3 start = stop.subtract(Vec3.directionFromRotation(0F, (float) (heading + turn * 45D)).scale(run));
                start = new Vec3(start.x, position.y, start.z);
                double way = start.distanceTo(position);
                if (way < shortest && way > STOP_TOLERANCE && world.isInsideBorder(start.x, start.z) && isFree(start, stop))
                {
                    best = start;
                    shortest = way;
                }
            }
            if (best != null)
            {
                begin(toTarget(best, Math.min(flight.topSpeed * CRUISE_SHARE, Math.max(approachSpeed(), shortest / 25D))));
                return;
            }
        }
        end = AutopilotEnd.BLOCKED;
    }

    private void begin(Leg next)
    {
        leg = next;
        if (next.target == null || next.target.distanceTo(flight.position) > STOP_HEIGHT * 2D)
            actions.add(Action.GEAR_UP);
        enter(Step.TURNING);
    }

    private Leg toTarget(Vec3 target, double speed)
    {
        return new Leg(target.subtract(flight.position).normalize(), target, speed);
    }

    private void riseFrom(double height)
    {
        riseTo = height;
        enter(Step.RISING);
    }

    private void enter(Step next)
    {
        step = next;
        closest = Double.POSITIVE_INFINITY;
        closestTick = ticks;
        unknownTicks = 0;
        control.reset();
    }

    // Doing

    private void look()
    {
        if (!isStill())
            return;
        double x = flight.position.x;
        double z = flight.position.z;
        if (goal instanceof AutopilotGoal.Land land)
        {
            x = land.x();
            z = land.z();
        }
        else if (goal instanceof AutopilotGoal.Descend descend)
        {
            x = descend.x();
            z = descend.z();
        }
        switch (world.search(x, z))
        {
            case FOUND -> enter(Step.PLANNING);
            case NOTHING -> end = AutopilotEnd.NO_PLACE;
            case NOT_LOADED -> end = AutopilotEnd.NOT_LOADED;
            case LOOKING ->
            {
                // The answer comes in a later tick.
            }
        }
    }

    /** Climbs in hover, and raises the nose meanwhile as far as the tail has room. */
    private void rise()
    {
        if (flight.hover == HoverFlight.State.LIFTING_OFF || actions.contains(Action.LIFT_OFF))
            return;
        boolean there = flight.position.y >= riseTo;
        if (!there)
        {
            controls.add(DriveControl.FORWARD);
            if (goal instanceof AutopilotGoal.Climb)
                steer(raisedNose());
        }
        if (there && (goal instanceof AutopilotGoal.Climb || isStill()))
            enter(Step.PLANNING);
        else if (makesNoProgress(riseTo - flight.position.y))
            stopAt(AutopilotEnd.BLOCKED);
    }

    private Vec3 raisedNose()
    {
        double ground = highestAround(flight.position, radius);
        double room = flight.position.y - (Double.isNaN(ground) ? flight.position.y : ground) - hull.depth() - CLEARANCE;
        double angle = Math.min(climbAngle, Math.toDegrees(Math.asin(Mth.clamp(room / hull.halfLength(), 0D, 1D))));
        return Vec3.directionFromRotation((float) -angle, (float) Math.toDegrees(Math.atan2(-flight.nose.x, flight.nose.z)));
    }

    private void turn()
    {
        steer(leg.direction);
        double off = angle(flight.nose, leg.direction);
        if (off <= AIMED && isStill())
        {
            actions.add(Action.FLY);
            enter(Step.FLYING);
        }
        else if (makesNoProgress(off))
            stopAt(AutopilotEnd.BLOCKED);
    }

    private void fly()
    {
        Vec3 velocity = flight.velocity;
        Vec3 direction = leg.direction;
        double speed = leg.speed;
        double left;
        if (leg.target != null)
        {
            Vec3 way = leg.target.subtract(flight.position);
            left = way.horizontalDistance();
            Vec3 stop = stop(velocity);
            Vec3 ahead = horizontal(leg.direction);
            // One tick more would take it further past the target than it is short of it now.
            if (stop.add(velocity.scale(0.5D)).dot(ahead) >= way.dot(ahead))
            {
                actions.add(Action.HOVER);
                enter(Step.BRAKING);
                return;
            }
            direction = towards(way, velocity);
        }
        else if (goal instanceof AutopilotGoal.Climb)
        {
            left = -flight.position.y;
            direction = climbing(velocity.length());
        }
        else
            left = flight.position.y;
        double known = lookAhead(velocity);
        if (known < 0D)
        {
            stopShort();
            return;
        }
        if (known < Double.POSITIVE_INFINITY)
        {
            // Slow enough to stop before the area that is not there yet.
            speed = Math.min(speed, Math.max(0.05D, known * HoverFlight.BRAKE_SHARE * 0.7D));
            closestTick = ticks;
            if (++unknownTicks > NOT_LOADED_TICKS)
            {
                stopAt(AutopilotEnd.NOT_LOADED);
                return;
            }
        }
        else
            unknownTicks = 0;
        steer(direction, throttle(speed, velocity.length()));
        if (makesNoProgress(left))
            stopAt(AutopilotEnd.BLOCKED);
    }

    /**
     * Lowers the nose from the steep climb the slower the aircraft gets, down to an almost level one at its takeoff speed. A weak one so
     * ends up at the angle it can keep.
     */
    private Vec3 climbing(double speed)
    {
        double fast = Math.max(flight.topSpeed / 3D, flight.takeoffSpeed * 1.5D);
        // The start from the hover is slow without being too steep.
        double share = flight.hover == HoverFlight.State.FLYING ? Mth.clamp((speed - flight.takeoffSpeed) / (fast - flight.takeoffSpeed), 0D, 1D) : 1D;
        double angle = Mth.lerp(share, LEAST_CLIMB_ANGLE, climbAngle);
        return Vec3.directionFromRotation((float) -angle, (float) Math.toDegrees(Math.atan2(-leg.direction.x, leg.direction.z)));
    }

    /** @return where to point the nose so that the way flown leads to the target, though the aircraft does not go exactly where it points */
    private static Vec3 towards(Vec3 way, Vec3 velocity)
    {
        Vec3 direct = way.normalize();
        if (velocity.lengthSqr() < 0.01D || way.lengthSqr() < 1D)
            return direct;
        return direct.scale(2D).subtract(velocity.normalize()).normalize();
    }

    private void brake()
    {
        // An aircraft that began to hover levels out, and one a pilot turned in its hover keeps its attitude.
        if (isStill() && (flight.hover == HoverFlight.State.HOVERING || Math.abs(flight.nose.y) < 0.1D))
            enter(Step.PLANNING);
        else if (makesNoProgress(flight.velocity.length() + Math.abs(flight.nose.y)))
            stopAt(AutopilotEnd.CANNOT_FLY);
    }

    private void sink()
    {
        Spot place = world.place();
        if (place == null)
        {
            enter(Step.PLANNING);
            return;
        }
        if (givingUpPlace)
        {
            climbBack(place);
            return;
        }
        if (flight.grounded)
        {
            actions.add(Action.ENGINE_OFF);
            end = AutopilotEnd.ARRIVED;
            return;
        }
        if (ticks % CHECK_TICKS == 0 && !world.isPlaceFree())
        {
            givingUpPlace = true;
            closest = Double.POSITIVE_INFINITY;
            return;
        }
        actions.add(Action.GEAR_DOWN);
        Vec3 heading = Vec3.directionFromRotation(0F, place.heading());
        double off = angle(flight.nose, heading);
        aligned |= off <= AIMED;
        if (off > 0.5D)
            steer(heading);
        if (aligned)
            controls.add(DriveControl.BACKWARD);
        if (makesNoProgress(aligned ? flight.position.y : off + 1.0E4D))
            stopAt(AutopilotEnd.BLOCKED);
    }

    /** Rises to where it began to sink, and looks for another place there. */
    private void climbBack(Spot place)
    {
        if (flight.position.y < place.y() + STOP_HEIGHT)
        {
            controls.add(DriveControl.FORWARD);
            if (makesNoProgress(place.y() + STOP_HEIGHT - flight.position.y))
                stopAt(AutopilotEnd.BLOCKED);
            return;
        }
        givingUpPlace = false;
        world.forgetPlace();
        if (++attempts >= MAX_ATTEMPTS)
            end = AutopilotEnd.NO_PLACE;
        else
            enter(Step.LOOKING);
    }

    private void keepDirection()
    {
        // Whoever flies keeps the throttle as it is.
        steer(((AutopilotGoal.Turn) goal).direction());
    }

    /** Something came in the way: stops and decides again, but not forever. */
    private void stopShort()
    {
        if (++attempts > MAX_ATTEMPTS)
        {
            stopAt(AutopilotEnd.BLOCKED);
            return;
        }
        actions.add(Action.HOVER);
        enter(Step.BRAKING);
    }

    private void stopAt(AutopilotEnd reason)
    {
        end = reason;
    }

    private boolean makesNoProgress(double left)
    {
        if (left < closest - 0.5D)
        {
            closest = left;
            closestTick = ticks;
        }
        return ticks - closestTick > NO_PROGRESS_TICKS;
    }

    // Steering

    private void steer(Vec3 direction)
    {
        steer(direction, flight.throttle);
    }

    /** Presses the keys that turn the nose to a direction, the wings level, and move the throttle to where it is wanted. */
    private void steer(Vec3 direction, float throttle)
    {
        Vec3 wanted = direction.normalize();
        Vec3 right = flight.nose.cross(flight.up);
        double ahead = wanted.dot(flight.nose);
        double aside = wanted.dot(right);
        // Of a target behind, the height as seen from the aircraft grows with every degree the nose drops. Against the horizon it does not.
        float pitch = ahead < 0D && flight.up.y > 0.5D ? (float) (elevation(wanted) - elevation(flight.nose)) : (float) elevation(wanted.dot(flight.up));
        float yaw = Math.hypot(ahead, aside) < 0.2D ? 0F : (float) Math.toDegrees(Math.atan2(aside, ahead));
        // Which way is up means nothing to an aircraft that points straight at it.
        float bank = Math.hypot(right.y, flight.up.y) < 0.2D ? 0F : (float) Math.toDegrees(Math.atan2(-right.y, flight.up.y));
        controls.addAll(control.hold(new FlightControl.State(-pitch, bank, -yaw, flight.throttle), new FlightControl.Command(0F, 0F, 0F, throttle)));
    }

    private static double elevation(Vec3 direction)
    {
        return elevation(direction.y);
    }

    private static double elevation(double up)
    {
        return Math.toDegrees(Math.asin(Mth.clamp(up, -1D, 1D)));
    }

    /** @return the throttle that brings the aircraft to a speed. It is never closed, as that ends a start from the hover. */
    private float throttle(double wanted, double speed)
    {
        if (wanted == Double.POSITIVE_INFINITY)
            return 1F;
        double thrust = Mth.clamp((wanted - speed) / wanted * 4D, 0D, Mth.clamp(wanted / 1.5D, 0.1D, 1D));
        return (float) Math.max(IDLE, Math.pow(thrust, 1D / Math.max(1.0E-3D, flight.throttleResponse)));
    }

    // The way

    private double approachSpeed()
    {
        // Below its takeoff speed the hover still carries it, which keeps it exactly on its line.
        double held = flight.takeoffSpeed * 0.9D;
        return held >= 1.4D ? Math.min(APPROACH_SPEED, held) : APPROACH_SPEED;
    }

    private boolean isSlopeFlyable(double down, double distance)
    {
        return down <= distance * steepestDescent && -down <= distance * STEEPEST_CLIMB;
    }

    private static Vec3 above(Spot place, double height)
    {
        return new Vec3(place.x(), place.y() + height, place.z());
    }

    private boolean isStill()
    {
        return flight.hover.isHovering() && flight.velocity.lengthSqr() < 1.0E-4D;
    }

    /** @return the way a hover that begins now takes to stand still */
    public static Vec3 stop(Vec3 velocity)
    {
        Vec3 way = Vec3.ZERO;
        for (Vec3 left = HoverFlight.brake(velocity); left.lengthSqr() > 0D; left = HoverFlight.brake(left))
            way = way.add(left);
        return way;
    }

    private static double stoppingDistance(Vec3 velocity)
    {
        return stop(velocity).horizontalDistance();
    }

    /** @return whether the steep climb in a direction stays clear of the ground and inside the border */
    private boolean isClimbFree(Vec3 direction)
    {
        double wide = radius + CLIMB_CLEARANCE;
        double tail = hull.halfLength() * Math.sin(Math.toRadians(climbAngle)) + hull.depth() + CLEARANCE;
        for (double height = flight.position.y; height < OPEN_SKY; height += SAMPLE * 2D)
        {
            Vec3 place = flight.position.add(direction.scale((height - flight.position.y) / direction.y));
            if (highestAround(place, wide) > height - tail)
                return false;
        }
        Vec3 away = flight.position.add(horizontal(direction).scale(1000D));
        return world.isInsideBorder(away.x, away.z);
    }

    /** @return whether the hull passes everything known between two points. What is not loaded yet is looked at on the way. */
    private boolean isFree(Vec3 from, Vec3 to)
    {
        Vec3 way = to.subtract(from);
        double distance = way.horizontalDistance();
        double room = room(way);
        if (highestAround(from, radius) > from.y - Math.min(room, hull.depth() + CLEARANCE) || highestAround(to, radius) > to.y - room)
            return false;
        int steps = Mth.ceil(distance / SAMPLE);
        for (int i = 1; i < steps; i++)
        {
            Vec3 place = from.add(way.scale((double) i / steps));
            if (place.y - room < OPEN_SKY && highestAcross(place, way) > place.y - room)
                return false;
        }
        return true;
    }

    /** @return the room the hull needs below its position when the nose points along a way */
    private double room(Vec3 way)
    {
        double length = way.length();
        return hull.depth() + CLEARANCE + (length < 1.0E-6D ? 0D : Math.abs(way.y) / length * hull.halfLength());
    }

    /**
     * Looks at the ground the aircraft reaches soon.
     *
     * @return negative if something is in the way, how far the ground is known if part of it is not loaded, or else infinity
     */
    private double lookAhead(Vec3 velocity)
    {
        double speed = velocity.horizontalDistance();
        Vec3 ahead = horizontal(speed < 0.01D ? leg.direction : velocity);
        double slope = speed < 0.01D ? 0D : velocity.y / speed;
        // The bow of a long hull is there well before its middle.
        double reach = stoppingDistance(velocity) + speed * LOOK_AHEAD_TICKS + SAMPLE + longHull;
        if (leg.target != null)
            reach = Math.min(reach, leg.target.subtract(flight.position).horizontalDistance() + longHull);
        double room = Math.min(room(velocity), hull.depth() + STOP_HEIGHT / 2D);
        for (double distance = 0D; distance <= reach; distance += SAMPLE)
        {
            Vec3 place = flight.position.add(ahead.scale(distance)).add(0D, slope * distance, 0D);
            double ground = world.surface(place.x, place.z);
            if (Double.isNaN(ground))
                return Math.max(0D, distance - longHull);
            // Under the start itself the ground may still be close.
            if (distance > 0D && place.y - hull.depth() < OPEN_SKY && ground > place.y - Math.min(room, hull.depth() + CLEARANCE))
                return -1D;
        }
        return Double.POSITIVE_INFINITY;
    }

    /** @return the highest ground on a line across the way, as wide as the hull */
    private double highestAcross(Vec3 place, Vec3 way)
    {
        Vec3 ahead = horizontal(way);
        double highest = Double.NEGATIVE_INFINITY;
        double spacing = Math.max(4D, radius / 4D);
        for (double side = -radius; side <= radius; side += spacing)
            highest = higher(highest, world.surface(place.x - ahead.z * side, place.z + ahead.x * side));
        return highest;
    }

    private double highestAround(Vec3 place, double reach)
    {
        double highest = Double.NEGATIVE_INFINITY;
        double spacing = Math.max(3D, reach / 5D);
        for (double x = -reach; x <= reach; x += spacing)
        {
            for (double z = -reach; z <= reach; z += spacing)
            {
                if (x * x + z * z <= reach * reach)
                    highest = higher(highest, world.surface(place.x + x, place.z + z));
            }
        }
        return highest;
    }

    private static double higher(double highest, double ground)
    {
        return Double.isNaN(ground) ? highest : Math.max(highest, ground);
    }

    private static Vec3 horizontal(Vec3 direction)
    {
        Vec3 flat = new Vec3(direction.x, 0D, direction.z);
        return flat.lengthSqr() < 1.0E-8D ? new Vec3(0D, 0D, 1D) : flat.normalize();
    }

    /** @return the angle between two directions, in degrees */
    private static double angle(Vec3 first, Vec3 second)
    {
        return Math.toDegrees(Math.acos(Mth.clamp(first.normalize().dot(second.normalize()), -1D, 1D)));
    }
}
