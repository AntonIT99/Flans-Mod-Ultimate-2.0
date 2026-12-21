package com.flansmodultimate.apocalyse.common.world;

import com.flansmodultimate.apocalyse.common.world.AbandonedVillageLayout.Kind;
import com.flansmodultimate.apocalyse.common.world.AbandonedVillageLayout.Plot;
import org.junit.jupiter.api.Test;

import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class AbandonedVillageLayoutTest
{
    private static final int SEEDS = 300;
    private static final Map<Kind, Integer> LIMITS = Map.of(Kind.WELL, 1, Kind.GARDEN_HOUSE, 4, Kind.CHURCH, 1, Kind.LIBRARY, 2, Kind.HUT, 5, Kind.HALL, 2, Kind.LARGE_FIELD, 4, Kind.FIELD, 4,
        Kind.SMITHY, 1, Kind.HOUSE, 3);

    private static List<Plot> plan(long seed)
    {
        return AbandonedVillageLayout.plan(RandomSource.create(seed), 34, -62, box -> true);
    }

    @Test
    void plotsNeverOverlapAndStayWithinReachOfTheWell()
    {
        for (long seed = 0; seed < SEEDS; seed++)
        {
            List<Plot> plots = plan(seed);
            BoundingBox well = plots.get(0).box();
            for (int i = 0; i < plots.size(); i++)
            {
                BoundingBox box = plots.get(i).box();
                assertTrue(Math.abs(box.minX() - well.minX()) <= AbandonedVillageLayout.MAX_REACH && Math.abs(box.maxX() - well.minX()) <= AbandonedVillageLayout.MAX_REACH);
                assertTrue(Math.abs(box.minZ() - well.minZ()) <= AbandonedVillageLayout.MAX_REACH && Math.abs(box.maxZ() - well.minZ()) <= AbandonedVillageLayout.MAX_REACH);
                for (int j = i + 1; j < plots.size(); j++)
                    assertFalse(box.intersects(plots.get(j).box()), "seed " + seed + ": " + plots.get(i) + " and " + plots.get(j));
            }
        }
    }

    @Test
    void everyBuildingTypeAppearsWithinItsLegacyLimit()
    {
        Set<Kind> seen = EnumSet.noneOf(Kind.class);
        for (long seed = 0; seed < SEEDS; seed++)
        {
            Map<Kind, Integer> counts = new EnumMap<>(Kind.class);
            plan(seed).forEach(plot -> counts.merge(plot.kind(), 1, Integer::sum));
            seen.addAll(counts.keySet());
            LIMITS.forEach((kind, limit) -> assertTrue(counts.getOrDefault(kind, 0) <= limit, kind::name));
        }
        assertEquals(EnumSet.allOf(Kind.class), seen);
    }

    @Test
    void theSameSeedPlansTheSameVillage()
    {
        assertEquals(plan(7L), plan(7L));
    }

    @Test
    void landThatSuitsNoVillageGetsNone()
    {
        assertTrue(AbandonedVillageLayout.plan(RandomSource.create(7L), 0, 0, box -> false).isEmpty());
    }

    @Test
    void nothingIsPlannedOnUnsuitableLand()
    {
        List<Plot> plots = AbandonedVillageLayout.plan(RandomSource.create(3L), 0, 0, box -> box.minX() >= -20);

        assertTrue(plots.size() > 3);
        assertTrue(plots.stream().allMatch(plot -> plot.box().minX() >= -20));
    }
}
