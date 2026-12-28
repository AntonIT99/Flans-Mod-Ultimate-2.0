package com.flansmodultimate.common.entity;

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

    @Nullable
    private Vec3 place;
    private int lease;
    /** Velocity of a throw, null while there is none */
    @Nullable
    private Vec3 flight;
    @Nullable
    private Consumer<Vec3> onImpact;
    private int age;

    public boolean isActive()
    {
        return lease > 0 || flight != null;
    }

    /** Carries the driveable towards the place for the next moment. Has to be called again every tick. */
    public void to(Vec3 place)
    {
        if (!isActive())
            age = 0;
        this.place = place;
        lease = LEASE_TICKS;
        flight = null;
        onImpact = null;
    }

    /**
     * Throws the driveable.
     *
     * @param onImpact
     *            told the velocity with which it strikes something, if it does
     */
    public void hurl(Vec3 velocity, @Nullable Consumer<Vec3> onImpact)
    {
        flight = velocity;
        this.onImpact = onImpact;
        lease = 0;
        age = 0;
    }

    public void stop()
    {
        lease = 0;
        flight = null;
        onImpact = null;
    }

    /** @return whether it moved the driveable this tick */
    boolean tick(Driveable driveable)
    {
        if (!isActive())
            return false;
        age++;
        driveable.releaseTieDown();
        driveable.resetFallDistance();
        if (flight == null)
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
