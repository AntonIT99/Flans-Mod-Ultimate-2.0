package com.flansmodultimate.common.abilities;

import com.flansmodultimate.common.abilities.AbilityRescue.Path;
import org.junit.jupiter.api.Test;

import net.minecraft.world.phys.Vec3;

import static org.junit.jupiter.api.Assertions.*;

/** The way on which a rescue carries an ally. */
class AbilityRescueTest
{
    private static final Vec3 AHEAD = new Vec3(0D, 0D, 1D);

    @Test
    void anAllyFliesInABowAndComesDownInFrontOfTheCaster()
    {
        Vec3 from = new Vec3(0D, 0D, 20D);
        Path path = Path.of(from, Vec3.ZERO, AHEAD, 0, 1);
        assertEquals(0D, path.at(0D).distanceTo(from), 1.0E-6D);
        assertEquals(0D, path.at(path.ticks()).distanceTo(path.to()), 1.0E-6D);
        // Later moments do not carry it any farther.
        assertEquals(path.at(path.ticks()), path.at(path.ticks() + 10D));
        assertTrue(path.to().z > 0.5D && path.to().z < 5D);
        assertTrue(path.at(path.ticks() / 2D).y > 1D);
        for (int tick = 1; tick <= path.ticks(); tick++)
            assertTrue(path.at(tick).z < path.at(tick - 1D).z);
    }

    @Test
    void theFartherTheLongerTheFlight()
    {
        assertTrue(Path.of(new Vec3(0D, 0D, 30D), Vec3.ZERO, AHEAD, 0, 1).ticks() > Path.of(new Vec3(0D, 0D, 6D), Vec3.ZERO, AHEAD, 0, 1).ticks());
    }

    @Test
    void severalAlliesComeDownApart()
    {
        Vec3 from = new Vec3(10D, 0D, 10D);
        for (int first = 0; first < 8; first++)
            for (int second = first + 1; second < 8; second++)
                assertTrue(Path.of(from, Vec3.ZERO, AHEAD, first, 8).to().distanceTo(Path.of(from, Vec3.ZERO, AHEAD, second, 8).to()) > 0.9D);
    }

    @Test
    void aLookStraightDownStillHasAPlaceToLand()
    {
        Vec3 to = Path.of(new Vec3(8D, 0D, 0D), Vec3.ZERO, new Vec3(0D, -1D, 0D), 0, 1).to();
        assertTrue(Double.isFinite(to.x) && Double.isFinite(to.z));
    }
}
