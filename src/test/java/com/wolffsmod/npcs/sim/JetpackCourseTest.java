package com.wolffsmod.npcs.sim;

import com.flansmodultimate.common.types.JetpackType;
import com.wolffsmod.npcs.sim.JetpackCourse.Air;
import org.junit.jupiter.api.Test;

import net.minecraft.world.phys.Vec3;

import java.util.function.DoubleUnaryOperator;

import static org.junit.jupiter.api.Assertions.*;

class JetpackCourseTest
{
    private static final double CLIMB = 8D;
    private static final double FLIGHT = 10D;
    private static final double SECONDS = 5D;
    private static final double HEIGHT = 1.8D;
    private static final Vec3 START = new Vec3(0.5D, 64D, 0.5D);

    /** Ground along the x axis, of the height at each place, for a wearer 0.6 blocks wide, under a ceiling. */
    private static Air air(DoubleUnaryOperator top, double ceiling)
    {
        return feet -> feet.y >= Math.max(top.applyAsDouble(Math.floor(feet.x - 0.3D)), top.applyAsDouble(Math.floor(feet.x + 0.3D))) && feet.y + HEIGHT <= ceiling;
    }

    private static Air wall(double top)
    {
        return air(x -> x == 5D ? top : 64D, 320D);
    }

    @Test
    void fliesAsLowAsWhatIsInTheWayLetsIt()
    {
        Vec3 landing = START.add(10D, 0D, 0D);
        assertEquals(65D, JetpackCourse.plan(wall(64D), START, landing, CLIMB, FLIGHT, SECONDS).orElseThrow().height());
        assertEquals(74D, JetpackCourse.plan(wall(74D), START, landing, CLIMB, FLIGHT, SECONDS).orElseThrow().height());
    }

    @Test
    void staysOnTheGroundWithoutTheFuelOrTheRoom()
    {
        Vec3 landing = START.add(10D, 0D, 0D);
        assertTrue(JetpackCourse.plan(wall(120D), START, landing, CLIMB, FLIGHT, SECONDS).isEmpty());
        assertTrue(JetpackCourse.plan(wall(64D), START, START.add(60D, 0D, 0D), CLIMB, FLIGHT, SECONDS).isEmpty());
        assertTrue(JetpackCourse.plan(air(x -> x == 5D ? 68D : 64D, 69D), START, landing, CLIMB, FLIGHT, SECONDS).isEmpty());
    }

    /** Flies the course with the real jetpack physics: over a wall, onto a roof and down from it. */
    @Test
    void arrivesOverTheLanding()
    {
        assertArrives(wall(72D), START.add(10D, 0D, 0D));
        assertArrives(air(x -> x >= 6D ? 76D : 64D, 320D), new Vec3(8.5D, 76D, 0.5D));
        assertArrives(air(x -> x >= 6D ? 40D : 64D, 320D), new Vec3(12.5D, 40D, 0.5D));
    }

    private static void assertArrives(Air air, Vec3 landing)
    {
        JetpackType jetpack = new JetpackType();
        JetpackCourse course = JetpackCourse.plan(air, START, landing, jetpack.getClimbSpeed(), jetpack.getFlightSpeed(), SECONDS).orElseThrow();
        Vec3 feet = START;
        Vec3 motion = Vec3.ZERO;
        int ticks = 0;
        for (Vec3 wanted; (wanted = course.steer(air, feet, jetpack.getClimbSpeed() / 20D, jetpack.getFlightSpeed() / 20D).orElse(null)) != null; ticks++)
        {
            assertTrue(ticks < course.seconds() * 20D + 60D, "still flying at " + feet);
            motion = jetpack.steered(motion, wanted);
            feet = feet.add(motion);
            assertTrue(air.free(feet), "ran into something at " + feet);
            motion = new Vec3(motion.x * 0.91D, (motion.y - 0.08D) * 0.98D, motion.z * 0.91D);
        }
        assertTrue(feet.subtract(landing).horizontalDistance() <= JetpackCourse.ARRIVED);
        assertTrue(ticks <= SECONDS * 20D, "took " + ticks + " ticks of fuel");
    }

    @Test
    void aFasterFallNeedsMoreHeightAndAStrongerJetpackLess()
    {
        assertEquals(0, NpcJetpacks.stopping(0.3D, 2D).ticks());
        assertTrue(NpcJetpacks.stopping(2D, 2D).blocks() > NpcJetpacks.stopping(1D, 2D).blocks());
        assertTrue(NpcJetpacks.stopping(2D, 3D).blocks() < NpcJetpacks.stopping(2D, 2D).blocks());
        // The default jetpack stops the longest fall there is on half a tank.
        assertTrue(NpcJetpacks.stopping(3.92D, 2D).ticks() <= 60);
        assertTrue(Double.isFinite(NpcJetpacks.stopping(2D, 0.5D).blocks()));
    }
}
