package com.wolffsmod.npcs.client;

import com.wolffsmod.npcs.client.NpcRouteLines.Line;
import com.wolffsmod.npcs.sim.NpcRoute;
import org.junit.jupiter.api.Test;

import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.function.UnaryOperator;

import static org.junit.jupiter.api.Assertions.*;

class NpcRouteLinesTest
{
    private static final Vec3 A = new Vec3(0D, 64D, 0D);
    private static final Vec3 B = new Vec3(4D, 64D, 0D);
    private static final Vec3 C = new Vec3(4D, 64D, 4D);

    @Test
    void aClosedPathLeadsBackToItsFirstPoint()
    {
        assertFalse(connects(lines(false, A, B, C), C, A));
        assertTrue(connects(lines(true, A, B, C), C, A));
    }

    @Test
    void theFirstPointHasTheTallestPost()
    {
        List<Line> lines = lines(false, A, B);
        double first = lines.get(0).to().y - lines.get(0).from().y;
        double second = lines.get(1).to().y - lines.get(1).from().y;
        assertEquals(A, lines.get(0).from());
        assertTrue(first > second && second > 0D);
    }

    @Test
    void arrowsPointTheWayTheNpcGoes()
    {
        // Two posts, four steps, and one arrow of two strokes behind its tip.
        List<Line> lines = lines(false, A, B);
        assertEquals(8, lines.size());
        List<Line> strokes = lines.stream().filter(line -> line.to().x < line.from().x).toList();
        assertEquals(2, strokes.size());
        assertEquals(strokes.get(0).from(), strokes.get(1).from());
        assertEquals(-strokes.get(0).to().z, strokes.get(1).to().z, 1.0E-9D);
    }

    @Test
    void evenAWayOfOneBlockHasAnArrow()
    {
        assertEquals(2 + 1 + 2, lines(false, A, A.add(1D, 0D, 0D)).size());
    }

    @Test
    void aWayStraightUpAndRepeatedPointsDrawNoArrows()
    {
        assertEquals(2 + 4, lines(false, A, A.add(0D, 4D, 0D)).size());
        assertEquals(2, lines(false, A, A).size());
    }

    @Test
    void whatIsTooFarAwayIsNeitherDrawnNorLookedUp()
    {
        List<Line> lines = NpcRouteLines.of(new NpcRoute(List.of(A, new Vec3(100000D, 64D, 0D)), false, true, true), place ->
        {
            assertTrue(place.x <= 10D);
            return place;
        }, place -> place.x <= 10D);
        assertTrue(lines.size() <= NpcRouteLines.MAX_STEPS);
        assertTrue(lines.stream().allMatch(line -> line.to().x <= 10D));
    }

    private static List<Line> lines(boolean closed, Vec3... points)
    {
        return NpcRouteLines.of(new NpcRoute(List.of(points), closed, true, true), UnaryOperator.identity(), place -> true);
    }

    /** @return whether a step of the way starts at one point and leads toward the other */
    private static boolean connects(List<Line> lines, Vec3 from, Vec3 to)
    {
        Vec3 way = to.subtract(from).normalize();
        return lines.stream().anyMatch(line -> line.from().equals(from) && line.to().subtract(from).normalize().dot(way) > 0.99D);
    }
}
