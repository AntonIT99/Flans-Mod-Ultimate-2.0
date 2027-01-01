package com.flansmodultimate.common.driveables.autopilot;

import com.flansmodultimate.common.raytracing.RotatedAxes;
import com.flansmodultimate.api.driveables.AutopilotEnd;
import com.flansmodultimate.api.driveables.DriveControl;
import com.flansmodultimate.common.driveables.EnumPlaneMode;
import com.flansmodultimate.common.driveables.LegacyDriveableCoordinates;
import com.flansmodultimate.common.driveables.autopilot.Autopilot.Action;
import com.flansmodultimate.common.driveables.autopilot.Autopilot.Orders;
import com.flansmodultimate.common.driveables.autopilot.Autopilot.Search;
import com.flansmodultimate.common.driveables.autopilot.LandingSearch.Ground;
import com.flansmodultimate.common.driveables.autopilot.LandingSearch.Spot;
import com.flansmodultimate.common.driveables.autopilot.LandingSearch.Terrain;
import com.flansmodultimate.common.driveables.physics.AircraftPerformancePhysics;
import com.flansmodultimate.common.driveables.physics.HoverFlight;
import com.flansmodultimate.common.driveables.physics.LegacyPlanePhysics;
import com.flansmodultimate.common.driveables.physics.ThrottleLeverRamp;
import com.flansmodultimate.common.driveables.physics.VehiclePhysicsConstants;
import org.jetbrains.annotations.Nullable;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.Set;
import java.util.function.IntBinaryOperator;

/**
 * An aircraft that moves by the hover and turning code of the real one and by thrust, drag, weight and lift as weak and as slow to turn
 * its flight path as those of the real one, above made-up ground, with an autopilot at its controls.
 */
final class FlightSimulator implements Autopilot.Surroundings, Terrain
{
    private static final Vec3 NOSE = LegacyDriveableCoordinates.applyPlaneModelFacing(LegacyDriveableCoordinates.toLocal(new Vec3(1D, 0D, 0D)));
    /** The usual setting: little thrust until the throttle is far open. */
    private static final double THROTTLE_RESPONSE = 3D;
    private static final Vec3 UP = LegacyDriveableCoordinates.toLocal(new Vec3(0D, 1D, 0D));

    /** What makes one ship fly differently from another. */
    record Ship(String name, FlightHull hull, double topSpeed, double takeoffSpeed, double thrust, float turn, float inertia)
    {}

    final Ship ship;
    final IntBinaryOperator ground;
    Vec3 position;
    Vec3 velocity = Vec3.ZERO;
    RotatedAxes axes;
    float throttle;
    HoverFlight.State hover = HoverFlight.State.HOVERING;
    boolean grounded;
    double liftOffFrom;
    float flapYaw;
    float flapPitch;
    float flapRoll;
    float yawRate;
    float pitchRate;
    float rollRate;
    private final ThrottleLeverRamp ramp = new ThrottleLeverRamp();

    final Autopilot autopilot;
    Spot place;
    LandingSearch search;
    int radius = 48;
    boolean loaded = true;
    /** In an orbit there is no ground at all. */
    boolean bottomless;
    boolean placeFree = true;
    double touchdown;
    double fastest;
    double leastClearance = Double.POSITIVE_INFINITY;
    int ticks;

    FlightSimulator(Ship ship, Autopilot autopilot, Vec3 position, float yaw, IntBinaryOperator ground)
    {
        this.ship = ship;
        this.autopilot = autopilot;
        this.position = position;
        this.ground = ground;
        axes = new RotatedAxes(yaw, 0F, 0F);
    }

    /** @return why the autopilot stopped, or null if it still flies after so many ticks or reached a height */
    @Nullable
    AutopilotEnd fly(int maxTicks, double height)
    {
        for (ticks = 0; ticks < maxTicks; ticks++)
        {
            Orders orders = autopilot.tick(new Autopilot.Flight(position, velocity, nose(), up(), throttle, hover, grounded, ship.topSpeed, ship.takeoffSpeed, THROTTLE_RESPONSE), this);
            if (orders.end() != null)
                return orders.end();
            act(orders.actions());
            step(orders.controls());
            if (position.y >= height)
                return null;
        }
        return null;
    }

    Vec3 nose()
    {
        return LegacyDriveableCoordinates.modelLocalToWorldDirection(NOSE, axes.getYaw(), axes.getPitch(), axes.getRoll()).normalize();
    }

    Vec3 up()
    {
        return LegacyDriveableCoordinates.modelLocalToWorldDirection(UP, axes.getYaw(), axes.getPitch(), axes.getRoll()).normalize();
    }

    private void act(Set<Action> actions)
    {
        if (actions.contains(Action.LIFT_OFF))
        {
            hover = HoverFlight.State.LIFTING_OFF;
            liftOffFrom = position.y;
            throttle = 0F;
        }
        if (actions.contains(Action.HOVER))
        {
            hover = HoverFlight.State.LEVELLING;
            throttle = 0F;
        }
        if (actions.contains(Action.FLY))
            hover = HoverFlight.State.STARTING;
    }

    private static float axis(Set<DriveControl> controls, DriveControl positive, DriveControl negative)
    {
        return (controls.contains(positive) ? 1F : 0F) - (controls.contains(negative) ? 1F : 0F);
    }

    private void step(Set<DriveControl> controls)
    {
        flapYaw = LegacyPlanePhysics.flap(flapYaw, axis(controls, DriveControl.RIGHT, DriveControl.LEFT));
        flapPitch = LegacyPlanePhysics.flap(flapPitch, axis(controls, DriveControl.ASCEND, DriveControl.DESCEND));
        flapRoll = LegacyPlanePhysics.flap(flapRoll, axis(controls, DriveControl.ROLL_RIGHT, DriveControl.ROLL_LEFT));
        int lever = (int) axis(controls, DriveControl.FORWARD, DriveControl.BACKWARD);
        float step = ramp.advance(lever, ThrottleLeverRamp.PLANE_MAX_STEP_MULTIPLIER);
        float before = throttle;
        throttle = Mth.clamp(throttle + (lever > 0 ? 0.002F : 0.005F) * lever * step, 0F, 1F);
        if (HoverFlight.afterThrottle(hover, before, throttle) != hover)
            hover = HoverFlight.State.LEVELLING;
        if (hover.isHovering())
        {
            throttle = 0F;
            hover(controls);
        }
        else
            flyFreely();
        move();
    }

    private void hover(Set<DriveControl> controls)
    {
        if (hover == HoverFlight.State.LIFTING_OFF)
            hover = HoverFlight.afterRising(hover, position.y - liftOffFrom, controls.contains(DriveControl.BACKWARD));
        boolean turning = axis(controls, DriveControl.RIGHT, DriveControl.LEFT) != 0F || axis(controls, DriveControl.ASCEND, DriveControl.DESCEND) != 0F
            || axis(controls, DriveControl.ROLL_RIGHT, DriveControl.ROLL_LEFT) != 0F;
        if (turning)
            hover = HoverFlight.afterTurning(hover);
        boolean raising = controls.contains(DriveControl.FORWARD) || hover == HoverFlight.State.LIFTING_OFF;
        boolean sinking = controls.contains(DriveControl.BACKWARD);
        double air = position.y + ship.hull.legBottom() - ground.applyAsInt(Mth.floor(position.x), Mth.floor(position.z));
        HoverFlight.Clearance clearance = air > HoverFlight.LANDING_CLEARANCE ? HoverFlight.Clearance.FAR
            : air > HoverFlight.WAITING_CLEARANCE ? HoverFlight.Clearance.LANDING : HoverFlight.Clearance.WAITING;
        boolean still = hover == HoverFlight.State.LEVELLING;
        if (HoverFlight.levels(hover, sinking && !raising, clearance))
        {
            yawRate = still ? 0F : LegacyPlanePhysics.approachMomentum(yawRate, rates().yaw(), ship.inertia);
            RotatedAxes heading = new RotatedAxes(axes.getYaw(), 0F, 0F);
            heading.rotateLocalYaw(yawRate);
            axes = new RotatedAxes(heading.getYaw(), HoverFlight.level(axes.getPitch(), ship.hull.radius()), HoverFlight.level(axes.getRoll(), ship.hull.radius()));
            pitchRate = 0F;
            rollRate = 0F;
            yawRate *= 0.95F;
        }
        else
            turn();
        velocity = HoverFlight.velocity(velocity, HoverFlight.lift(raising, sinking, true, clearance, HoverFlight.isLevel(axes.getPitch(), axes.getRoll())));
    }

    private LegacyPlanePhysics.ControlRates rates()
    {
        float authority = hover.isHovering() ? 0.5F : (float) Mth.clamp(velocity.length() / ship.topSpeed * 3D, 0.2D, 1D);
        return LegacyPlanePhysics.controlRates(EnumPlaneMode.HELI, 0F, 0F, authority, flapYaw, flapPitch, flapRoll, ship.turn, ship.turn, ship.turn, ship.turn, ship.turn, ship.turn);
    }

    private void turn()
    {
        LegacyPlanePhysics.ControlRates rates = rates();
        yawRate = LegacyPlanePhysics.approachMomentum(yawRate, rates.yaw(), ship.inertia);
        pitchRate = LegacyPlanePhysics.approachMomentum(pitchRate, rates.pitch(), ship.inertia);
        rollRate = LegacyPlanePhysics.approachMomentum(rollRate, rates.roll(), ship.inertia);
        axes.rotateLocalYaw(yawRate);
        axes.rotateLocalPitch(pitchRate);
        axes.rotateLocalRoll(-rollRate);
        axes = new RotatedAxes(axes.getYaw(), axes.getPitch(), axes.getRoll());
        yawRate *= 0.95F;
        pitchRate *= 0.95F;
        rollRate *= 0.95F;
    }

    private void flyFreely()
    {
        turn();
        Vec3 nose = nose();
        double speed = velocity.length();
        double share = speed / ship.topSpeed;
        double pushed = Math.max(0D, speed + ship.thrust * (Math.pow(throttle, THROTTLE_RESPONSE) - share * share));
        double weight = VehiclePhysicsConstants.DERIVED_FLIGHT_GRAVITY_BLOCKS_PER_TICK2;
        double air = Math.max(0D, velocity.dot(nose));
        double carried = air * air / ship.takeoffSpeed / ship.takeoffSpeed;
        double lift = Math.min(1D, carried) * weight * Math.abs(up().y);
        double swing = hover == HoverFlight.State.STARTING ? 1D : Mth.clamp(0.12D + 0.6D * carried, 0.05D, 0.85D);
        Vec3 after = velocity.scale(1D - swing).add(nose.scale(swing * pushed)).add(0D, lift - weight, 0D);
        double path = after.length();
        if (path > 1.0E-6D)
            after = after.subtract(after.scale(AircraftPerformancePhysics.liftWorkAlongPath(lift, after.y, path) / path));
        if (hover == HoverFlight.State.STARTING)
        {
            if (HoverFlight.carriesItself(true, throttle, nose, velocity, after, ship.takeoffSpeed))
                hover = HoverFlight.State.FLYING;
            else
                after = HoverFlight.starting(true, throttle, nose, velocity, after, weight);
        }
        velocity = after;
    }

    private void move()
    {
        fastest = Math.max(fastest, velocity.length());
        position = position.add(velocity);
        double floor = ground.applyAsInt(Mth.floor(position.x), Mth.floor(position.z)) - ship.hull.legBottom();
        if (autopilot.getStep() != Autopilot.Step.SINKING)
            leastClearance = Math.min(leastClearance, position.y - floor);
        grounded = position.y <= floor;
        if (grounded)
        {
            touchdown = Math.max(touchdown, -velocity.y);
            position = new Vec3(position.x, floor, position.z);
            velocity = Vec3.ZERO;
        }
    }

    // The world

    @Override
    public double surface(double x, double z)
    {
        if (bottomless)
            return Double.NEGATIVE_INFINITY;
        return loaded ? ground.applyAsInt(Mth.floor(x), Mth.floor(z)) : Double.NaN;
    }

    @Override
    public boolean isInsideBorder(double x, double z)
    {
        return true;
    }

    @Override
    public Search search(double x, double z)
    {
        if (search == null)
            search = new LandingSearch(ship.hull, x, z, radius, (float) Math.toDegrees(Math.atan2(-nose().x, nose().z)), spot -> true);
        if (!search.run(this, Long.MAX_VALUE))
            return Search.LOOKING;
        place = search.getFound();
        search = null;
        return place == null ? Search.NOTHING : Search.FOUND;
    }

    @Override
    public Spot place()
    {
        return place;
    }

    @Override
    public boolean isPlaceFree()
    {
        return placeFree;
    }

    @Override
    public void forgetPlace()
    {
        place = null;
    }

    @Override
    public int height(int x, int z)
    {
        return ground.applyAsInt(x, z);
    }

    @Override
    public Ground ground(int x, int z)
    {
        return Ground.SOLID;
    }
}
