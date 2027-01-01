package com.flansmodultimate.common.entity;

import com.flansmodultimate.common.driveables.VehicleClamps;
import com.flansmodultimate.common.driveables.VehicleClamps.Attitude;
import org.jetbrains.annotations.Nullable;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.function.Consumer;

/**
 * Moves a driveable through the air in place of its own engine and wheels: to where somebody wants it for as long as they renew it, and
 * after a throw until it strikes something. Server side; the driver's client stops predicting meanwhile.
 */
public final class DriveableCarry
{
    /** Ticks it goes on without being renewed. */
    private static final int LEASE_TICKS = 2;
    private static final double PULL = 0.22D;
    private static final double MAX_SPEED = 1D;
    private static final double GRAVITY = 0.07D;
    private static final double DRAG = 0.99D;
    /** Longest flight, after which the driveable falls or flies on by itself. */
    private static final int LONGEST_FLIGHT = 80;
    private static final float TILT = 9F;
    private static final float TURN = 0.7F;
    /** Share of the way to the attitude of its aircraft a hoisted vehicle turns in a tick. */
    private static final float HOIST_TURN = 0.08F;
    /** Longest time a vehicle is let down. */
    private static final int LONGEST_LOWERING = 120;
    /** Share of its speed over the ground a vehicle keeps in a tick while it is let down. */
    private static final double LOWERING_DRAG = 0.9D;

    @Nullable
    private Vec3 place;
    private int lease;
    /** Velocity of a throw, null while there is none */
    @Nullable
    private Vec3 flight;
    @Nullable
    private Consumer<Vec3> onImpact;
    private int age;
    /** Velocity and attitude on the cables of an aircraft, null while there is none */
    @Nullable
    private Vec3 hoist;
    @Nullable
    private Attitude hoistAttitude;
    private boolean lowering;

    public boolean isActive()
    {
        return lease > 0 || flight != null || lowering;
    }

    /** Carries the driveable towards the place for the next moment. Has to be called again every tick. */
    public void to(Vec3 place)
    {
        if (!isActive())
            age = 0;
        clear();
        this.place = place;
        lease = LEASE_TICKS;
    }

    /**
     * Throws the driveable.
     *
     * @param onImpact
     *            told the velocity with which it strikes something, if it does
     */
    public void hurl(Vec3 velocity, @Nullable Consumer<Vec3> onImpact)
    {
        clear();
        flight = velocity;
        this.onImpact = onImpact;
        age = 0;
    }

    /** Pulls a vehicle on the cables of an aircraft for the next moment. Has to be called again every tick. */
    public void hoist(Vec3 velocity, Attitude attitude)
    {
        clear();
        hoist = velocity;
        hoistAttitude = attitude;
        lease = LEASE_TICKS;
    }

    /** Lets a vehicle down on the cables of an aircraft until it stands. */
    public void lower()
    {
        clear();
        lowering = true;
        age = 0;
    }

    public void stop()
    {
        clear();
    }

    private void clear()
    {
        lease = 0;
        place = null;
        flight = null;
        onImpact = null;
        hoist = null;
        hoistAttitude = null;
        lowering = false;
    }

    /** @return whether it moved the driveable this tick */
    boolean tick(Driveable driveable)
    {
        if (!isActive())
            return false;
        age++;
        driveable.releaseTieDown();
        driveable.resetFallDistance();
        if (lowering)
            letDown(driveable);
        else if (hoist != null && hoistAttitude != null)
            pull(driveable, hoist, hoistAttitude);
        else if (flight == null)
            follow(driveable);
        else
            fly(driveable, flight);
        return true;
    }

    private void follow(Driveable driveable)
    {
        lease--;
        if (place == null)
            return;
        Vec3 velocity = place.subtract(driveable.position()).scale(PULL);
        if (velocity.length() > MAX_SPEED)
            velocity = velocity.normalize().scale(MAX_SPEED);
        tilt(driveable, TILT * Mth.sin(age * 0.09F), TILT * Mth.sin(age * 0.067F + 1F), TURN);
        driveable.moveWithCollisions(velocity);
    }

    private void pull(Driveable driveable, Vec3 velocity, Attitude attitude)
    {
        lease--;
        driveable.setThrottle(0F);
        turn(driveable, attitude);
        driveable.moveWithCollisions(velocity);
    }

    private void letDown(Driveable driveable)
    {
        Vec3 velocity = driveable.getDeltaMovement();
        driveable.setThrottle(0F);
        turn(driveable, new Attitude(driveable.getYaw(), 0F, 0F));
        driveable.moveWithCollisions(new Vec3(velocity.x * LOWERING_DRAG, -VehicleClamps.LOWER_SPEED, velocity.z * LOWERING_DRAG));
        if (driveable.verticalCollision || driveable.isInWater() || age > LONGEST_LOWERING)
            stop();
    }

    private static void turn(Driveable driveable, Attitude attitude)
    {
        driveable.setOrientation(Mth.rotLerp(HOIST_TURN, driveable.getYaw(), attitude.yaw()), Mth.lerp(HOIST_TURN, driveable.getPitch(), attitude.pitch()),
            Mth.rotLerp(HOIST_TURN, driveable.getRoll(), attitude.roll()));
    }

    private void fly(Driveable driveable, Vec3 thrown)
    {
        Vec3 velocity = thrown.scale(DRAG).subtract(0D, GRAVITY, 0D);
        tilt(driveable, TILT * 1.5F, TILT * 2F, TURN * 2F);
        driveable.moveWithCollisions(velocity);
        if (driveable.horizontalCollision || driveable.verticalCollision)
        {
            Consumer<Vec3> told = onImpact;
            stop();
            if (told != null)
                told.accept(velocity);
        }
        else if (age > LONGEST_FLIGHT)
            stop();
        else
            flight = velocity;
    }

    private static void tilt(Driveable driveable, float pitch, float roll, float turn)
    {
        driveable.setOrientation(driveable.getYaw() + turn, Mth.lerp(0.08F, driveable.getPitch(), pitch), Mth.rotLerp(0.08F, driveable.getRoll(), roll));
    }
}
