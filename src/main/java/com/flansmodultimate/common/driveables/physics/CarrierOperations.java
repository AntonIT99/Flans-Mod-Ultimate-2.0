package com.flansmodultimate.common.driveables.physics;

import lombok.Setter;

import java.util.function.BooleanSupplier;
import java.util.function.DoubleSupplier;

/**
 * Arrested landings and catapult launches of carrier aircraft on a moving deck. Speeds are in blocks per tick,
 * relative to the deck. The provider of moving decks supplies the tuning; without one nothing here applies.
 */
public final class CarrierOperations
{
    public static final double DEFAULT_ARREST_DECELERATION_MS2 = 29.4D;
    public static final double DEFAULT_CATAPULT_SPEED_FACTOR = 1.2D;
    /** Throttle below which a touchdown is a landing rather than a touch-and-go. */
    public static final float ARREST_THROTTLE = 0.2F;
    /** Speed at which an arrested aircraft counts as stopped and is secured. */
    public static final double STOPPED_SPEED = 0.02D;
    /** Speed above which braking on a deck counts as an arrested landing, so taxiing never secures an aircraft. */
    public static final double LANDING_SPEED = 0.3D;
    /** Ticks the pilot holds the throttle forward on a secured aircraft to call the launch. */
    public static final int CATAPULT_HOLD_TICKS = 20;
    /** Ticks of a catapult stroke. */
    public static final int CATAPULT_TICKS = 40;
    /** Launch speed for a type without a usable takeoff speed. */
    static final double FALLBACK_LAUNCH_SPEED = 1.5D;
    private static final double TICKS_PER_SECOND = 20D;

    @Setter
    private static BooleanSupplier enabled = () -> true;

    @Setter
    private static DoubleSupplier arrestDecelerationMs2 = () -> DEFAULT_ARREST_DECELERATION_MS2;

    @Setter
    private static DoubleSupplier catapultSpeedFactor = () -> DEFAULT_CATAPULT_SPEED_FACTOR;

    private CarrierOperations() {}

    public static boolean enabled()
    {
        return enabled.getAsBoolean();
    }

    /** Deck speed of an arresting aircraft one tick on. */
    public static double arrestedSpeed(double speed)
    {
        return arrestedSpeed(speed, arrestDecelerationMs2.getAsDouble());
    }

    static double arrestedSpeed(double speed, double decelerationMs2)
    {
        return Math.max(0D, speed - Math.max(0D, decelerationMs2) / (TICKS_PER_SECOND * TICKS_PER_SECOND));
    }

    /** Speed along the nose a catapult adds this tick to an aircraft already doing {@code forwardSpeed}. */
    public static double catapultStep(double forwardSpeed, double takeoffSpeed)
    {
        return catapultStep(forwardSpeed, takeoffSpeed, catapultSpeedFactor.getAsDouble());
    }

    static double catapultStep(double forwardSpeed, double takeoffSpeed, double factor)
    {
        double launch = (Double.isFinite(takeoffSpeed) && takeoffSpeed > 0D ? takeoffSpeed : FALLBACK_LAUNCH_SPEED) * Math.max(1D, factor);
        // Reaches launch speed a quarter short of the stroke, leaving the rest to hold it against drag.
        return Math.max(0D, Math.min(launch - forwardSpeed, launch / (CATAPULT_TICKS * 0.75D)));
    }
}
