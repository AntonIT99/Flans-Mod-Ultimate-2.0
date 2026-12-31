package com.flansmodultimate.common.driveables.physics;

import org.junit.jupiter.api.Test;

import net.minecraft.world.phys.Vec3;

import java.util.OptionalDouble;

import static org.junit.jupiter.api.Assertions.*;

class FlybyWatchTest
{
    private static final double MIN_SPEED = 2D;
    private static final double MAX_DISTANCE = 100D;
    private static final Vec3 STILL = Vec3.ZERO;

    private final FlybyWatch watch = new FlybyWatch();
    private double heardDistance;

    @Test
    void aPassIsHeardShortlyBeforeTheClosestPoint()
    {
        // 200 blocks short at 5 a tick: beside the listener after 40 ticks.
        int heard = fly(new Vec3(-200D, 30D, 40D), new Vec3(5D, 0D, 0D), STILL, 80);
        assertEquals(40 - FlybyWatch.LEAD_TICKS, heard);
        assertEquals(50D, heardDistance, 1.0E-6D);
    }

    @Test
    void whatPassesTooFarAwayTooSlowlyOrFliesAwayIsNotHeard()
    {
        assertEquals(-1, fly(new Vec3(-200D, 0D, 101D), new Vec3(5D, 0D, 0D), STILL, 80));
        assertEquals(-1, fly(new Vec3(-60D, 0D, 20D), new Vec3(1.9D, 0D, 0D), STILL, 80));
        assertEquals(-1, fly(new Vec3(5D, 0D, 20D), new Vec3(5D, 0D, 0D), STILL, 80));
    }

    @Test
    void whoFliesBesideItOrPassesAnAircraftThatHoversHearsNothing()
    {
        assertEquals(-1, fly(new Vec3(-20D, 0D, 20D), new Vec3(5D, 0D, 0D), new Vec3(4.5D, 0D, 0D), 80));
        assertEquals(-1, fly(new Vec3(100D, 0D, 20D), STILL, new Vec3(5D, 0D, 0D), 80));
    }

    @Test
    void twoAircraftThatMeetHearEachOther()
    {
        assertEquals(40 - FlybyWatch.LEAD_TICKS, fly(new Vec3(-400D, 0D, 20D), new Vec3(5D, 0D, 0D), new Vec3(-5D, 0D, 0D), 80));
    }

    @Test
    void itIsHeardOnceUntilThePauseIsOver()
    {
        int heard = 0;
        // It flies back and forth past the listener every 40 ticks.
        for (int tick = 0; tick < FlybyWatch.PAUSE_TICKS; tick++)
        {
            int phase = tick % 80;
            if (watch.tick(new Vec3((phase < 40 ? phase : 80 - phase) * 5D - 100D, 0D, 20D), STILL, MIN_SPEED, MAX_DISTANCE).isPresent())
                heard++;
        }
        assertEquals(1, heard);
    }

    @Test
    void aTeleportIsNoPass()
    {
        fly(new Vec3(-5000D, 0D, 20D), new Vec3(5D, 0D, 0D), STILL, 5);
        assertTrue(watch.tick(new Vec3(-60D, 0D, 20D), STILL, MIN_SPEED, MAX_DISTANCE).isEmpty());
        assertTrue(watch.tick(new Vec3(-60D, 0D, 20D), STILL, MIN_SPEED, MAX_DISTANCE).isEmpty());
    }

    @Test
    void itIsHeardFromItsDirectionButNoFurtherThanItPasses()
    {
        Vec3 near = new Vec3(3D, 0D, 0D);
        assertEquals(near, FlybyWatch.heardAt(near, STILL, 40D));
        assertEquals(new Vec3(40D, 0D, 0D), FlybyWatch.heardAt(new Vec3(500D, 0D, 0D), STILL, 40D));
        assertEquals(new Vec3(8D, 0D, 0D), FlybyWatch.heardAt(new Vec3(500D, 0D, 0D), STILL, 0D));
    }

    /** @return the tick in which the pass was heard, or -1 */
    private int fly(Vec3 start, Vec3 motion, Vec3 listenerMotion, int ticks)
    {
        FlybyWatch fresh = start.x < -4000D ? watch : new FlybyWatch();
        for (int tick = 0; tick < ticks; tick++)
        {
            OptionalDouble distance = fresh.tick(start.add(motion.scale(tick)), listenerMotion.scale(tick), MIN_SPEED, MAX_DISTANCE);
            if (distance.isPresent())
            {
                heardDistance = distance.getAsDouble();
                return tick;
            }
        }
        return -1;
    }
}
