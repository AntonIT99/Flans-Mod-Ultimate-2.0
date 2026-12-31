package com.flansmodultimate.common.driveables.physics;

import org.jetbrains.annotations.Nullable;

import net.minecraft.world.phys.Vec3;

import java.util.OptionalDouble;

/** Watches one aircraft from where one listener is, and tells shortly before it passes them closely at speed. Client side. */
public final class FlybyWatch
{
    /** Ticks before the closest point at which the sound begins, whose loudest moment comes as long after its start. */
    public static final int LEAD_TICKS = 16;
    /** Ticks in which the same aircraft is not heard passing again. */
    public static final int PAUSE_TICKS = 120;
    /** Blocks in a tick beyond which something was moved rather than flown. */
    private static final double MAX_STEP = 40D;
    /** Least distance in blocks from which a pass is heard, so that its direction does not flip about the listener's head. */
    private static final double MIN_DISTANCE = 8D;

    @Nullable
    private Vec3 aircraft;
    @Nullable
    private Vec3 listener;
    @Nullable
    private Vec3 aircraftMotion;
    @Nullable
    private Vec3 listenerMotion;
    private int pause;

    /** Forgets how both moved, such as while the listener is aboard. */
    public void reset()
    {
        aircraft = null;
        listener = null;
        aircraftMotion = null;
        listenerMotion = null;
    }

    /**
     * Looks at both once a tick.
     *
     * @param aircraftNow
     *            where the aircraft is
     * @param listenerNow
     *            where the listener is
     * @param minSpeed
     *            least speed of the aircraft in blocks per tick, which it must also have towards the listener
     * @param maxDistance
     *            how many blocks away it may pass
     * @return how many blocks away it is about to pass, or empty if it is not
     */
    public OptionalDouble tick(Vec3 aircraftNow, Vec3 listenerNow, double minSpeed, double maxDistance)
    {
        if (pause > 0)
            pause--;
        Vec3 aircraftStep = aircraft == null ? null : aircraftNow.subtract(aircraft);
        Vec3 listenerStep = listener == null ? null : listenerNow.subtract(listener);
        if (aircraftStep != null && aircraftStep.length() > MAX_STEP || listenerStep != null && listenerStep.length() > MAX_STEP)
        {
            reset();
            aircraftStep = null;
        }
        aircraft = aircraftNow;
        listener = listenerNow;
        if (aircraftStep == null || listenerStep == null)
            return OptionalDouble.empty();
        // Positions from the server arrive unevenly, so a single step says little about the speed.
        boolean known = aircraftMotion != null && listenerMotion != null;
        aircraftMotion = known ? aircraftMotion.lerp(aircraftStep, 0.5D) : aircraftStep;
        listenerMotion = known ? listenerMotion.lerp(listenerStep, 0.5D) : listenerStep;

        Vec3 motion = aircraftMotion.subtract(listenerMotion);
        if (!known || pause > 0 || aircraftMotion.length() < minSpeed || motion.length() < minSpeed || motion.lengthSqr() < 1.0E-6D)
            return OptionalDouble.empty();
        Vec3 way = aircraftNow.subtract(listenerNow);
        double ticks = -way.dot(motion) / motion.lengthSqr();
        double distance = way.add(motion.scale(ticks)).length();
        if (ticks <= 0D || ticks > LEAD_TICKS || distance > maxDistance)
            return OptionalDouble.empty();
        pause = PAUSE_TICKS;
        return OptionalDouble.of(distance);
    }

    /**
     * Where a pass is heard from: the direction of the aircraft, but no further away than it passes. The sound itself
     * swells and dies away, which would come on top of the distance, and cut off what follows a fast aircraft.
     */
    public static Vec3 heardAt(Vec3 aircraft, Vec3 listener, double passDistance)
    {
        Vec3 way = aircraft.subtract(listener);
        double distance = Math.max(MIN_DISTANCE, passDistance);
        return way.length() <= distance ? aircraft : listener.add(way.normalize().scale(distance));
    }
}
