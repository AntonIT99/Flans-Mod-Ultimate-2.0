package com.flansmodultimate.common.driveables.companion;

import com.flansmodultimate.common.driveables.companion.WalkSearch.Ground;
import org.junit.jupiter.api.Test;

import net.minecraft.world.phys.Vec3;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WalkSearchTest
{
    private static final Vec3 START = new Vec3(0.5D, 64D, 0.5D);
    private static final Vec3 GOAL = new Vec3(20.5D, 64D, 0.5D);
    private static final Ground FLAT = (x, z, from) -> 64D;

    private static List<Vec3> search(Vec3 goal, Ground ground)
    {
        WalkSearch search = new WalkSearch(START, goal, 3D);
        assertTrue(search.run(ground, Long.MAX_VALUE));
        return search.getWay();
    }

    @Test
    void goesStraightOverOpenGround()
    {
        List<Vec3> way = search(GOAL, FLAT);
        assertEquals(17, way.size(), "three blocks short of the goal");
        assertTrue(way.stream().allMatch(place -> place.z == 0.5D));
    }

    @Test
    void goesAroundAWall()
    {
        List<Vec3> way = search(GOAL, (x, z, from) -> x == 10 && Math.abs(z) < 6 ? Double.NaN : 64D);
        assertTrue(way.stream().anyMatch(place -> Math.abs(Math.floor(place.z)) >= 6D));
        assertTrue(way.stream().noneMatch(place -> place.x == 10.5D && Math.abs(Math.floor(place.z)) < 6D));
    }

    @Test
    void givesUpWhenTheGoalIsWalledIn()
    {
        assertNull(search(GOAL, (x, z, from) -> Math.max(Math.abs(x - 20), Math.abs(z)) == 5 ? Double.NaN : 64D));
    }

    @Test
    void doesNotCountTheRoofAboveItsOwner()
    {
        assertNull(search(GOAL.add(0D, 12D, 0D), (x, z, from) -> Math.max(Math.abs(x), Math.abs(z)) > 30 ? Double.NaN : 64D));
    }

    @Test
    void canBeSpreadOverTicks()
    {
        WalkSearch search = new WalkSearch(START, GOAL, 3D);
        int ticks = 1;
        while (!search.run(FLAT, 0L))
            ticks++;
        assertTrue(ticks > 1);
        assertEquals(search(GOAL, FLAT), search.getWay());
    }
}
