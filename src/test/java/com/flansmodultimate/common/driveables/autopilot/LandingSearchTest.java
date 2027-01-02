package com.flansmodultimate.common.driveables.autopilot;

import com.flansmodultimate.common.driveables.autopilot.FlightHull.Leg;
import com.flansmodultimate.common.driveables.autopilot.FlightHull.Part;
import com.flansmodultimate.common.driveables.autopilot.LandingSearch.Ground;
import com.flansmodultimate.common.driveables.autopilot.LandingSearch.Spot;
import com.flansmodultimate.common.driveables.autopilot.LandingSearch.Terrain;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Test;

import net.minecraft.world.level.ChunkPos;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

class LandingSearchTest
{
    /** A hull of 13 by 9 blocks on three legs, its belly two blocks above the ground. */
    private static final FlightHull HULL = new FlightHull(List.of(new Part(-6D, 7D, -2D, 2D, 0D, 3D), new Part(-5D, 0D, -4.5D, 4.5D, 0.5D, 1.5D)),
        List.of(new Leg(5D, 0D), new Leg(-4D, -3D), new Leg(-4D, 3D)), -2D);

    /** Ground of one kind, with columns of its own here and there. */
    private static final class Land implements Terrain
    {
        private record Column(int height, Ground ground)
        {}

        private final Column rest;
        private final Map<Long, Column> columns = new HashMap<>();

        private Land(int height, Ground ground)
        {
            rest = new Column(height, ground);
        }

        private Land with(int fromX, int toX, int fromZ, int toZ, int height, Ground ground)
        {
            for (int x = fromX; x <= toX; x++)
            {
                for (int z = fromZ; z <= toZ; z++)
                    columns.put(key(x, z), new Column(height, ground));
            }
            return this;
        }

        private static long key(int x, int z)
        {
            return (long) x << 32 ^ z & 0xFFFFFFFFL;
        }

        private Column column(int x, int z)
        {
            return columns.getOrDefault(key(x, z), rest);
        }

        @Override
        public int height(int x, int z)
        {
            return column(x, z).height;
        }

        @Override
        public Ground ground(int x, int z)
        {
            return column(x, z).ground;
        }
    }

    @Nullable
    private static Spot find(Terrain terrain)
    {
        LandingSearch search = new LandingSearch(HULL, 0D, 0D, 48, 100F, spot -> true);
        assertTrue(search.run(terrain, Long.MAX_VALUE));
        return search.getFound();
    }

    @Test
    void onAPlainItLandsRightThereWithTheHeadingItHas()
    {
        assertEquals(new Spot(0.5D, 66D, 0.5D, 90F), find(new Land(64, Ground.SOLID)));
    }

    @Test
    void waterLavaAndTreetopsCarryNoLeg()
    {
        assertNull(find(new Land(64, Ground.LIQUID)));
        assertNull(find(new Land(80, Ground.UNFIT)));
    }

    @Test
    void atTheCoastItLandsOnTheBeachAndMayHangOverTheWater()
    {
        Spot spot = find(new Land(64, Ground.LIQUID).with(20, 80, -80, 80, 64, Ground.SOLID));
        assertNotNull(spot);
        assertTrue(spot.x() > 20D && spot.x() < 32D, spot.toString());
    }

    @Test
    void aClearingHasToBeLargeEnough()
    {
        // Trees all around: the hull is 13 long and 9 wide and wants two blocks on every side.
        assertNotNull(find(new Land(75, Ground.UNFIT).with(-10, 10, -8, 8, 64, Ground.SOLID)));
        assertNull(find(new Land(75, Ground.UNFIT).with(-6, 6, -6, 6, 64, Ground.SOLID)));
    }

    @Test
    void aStepOfOneBlockIsFineAndASlopeIsNot()
    {
        assertNotNull(find(new Land(64, Ground.SOLID).with(-80, 0, -80, 80, 65, Ground.SOLID)));
        Terrain slope = new Terrain()
        {
            @Override
            public int height(int x, int z)
            {
                return 200 + Math.floorDiv(x, 2) + Math.floorDiv(z, 2);
            }

            @Override
            public Ground ground(int x, int z)
            {
                return Ground.SOLID;
            }
        };
        assertNull(find(slope));
    }

    @Test
    void aLargeRoofIsGroundAndASmallOneIsInTheWay()
    {
        Spot roof = find(new Land(64, Ground.LIQUID).with(-15, 15, -15, 15, 90, Ground.SOLID));
        assertNotNull(roof);
        assertEquals(92D, roof.y());
        Spot beside = find(new Land(64, Ground.SOLID).with(-3, 3, -3, 3, 70, Ground.SOLID));
        assertNotNull(beside);
        assertEquals(66D, beside.y());
        assertTrue(Math.hypot(beside.x(), beside.z()) > 6D, beside.toString());
    }

    @Test
    void whatIsTakenIsPassedOver()
    {
        LandingSearch search = new LandingSearch(HULL, 0D, 0D, 48, 0F, spot -> Math.hypot(spot.x(), spot.z()) > 20D);
        assertTrue(search.run(new Land(64, Ground.SOLID), Long.MAX_VALUE));
        assertNotNull(search.getFound());
        assertEquals(20D, Math.hypot(search.getFound().x(), search.getFound().z()), 2D);
    }

    @Test
    void itGoesOnWhereItStoppedAndFindsTheSame()
    {
        Land land = new Land(64, Ground.LIQUID).with(30, 60, -10, 10, 64, Ground.SOLID);
        LandingSearch search = new LandingSearch(HULL, 0D, 0D, 48, 100F, spot -> true);
        int ticks = 1;
        while (!search.run(land, 0L))
            ticks++;
        assertTrue(ticks > 10);
        assertEquals(find(land), search.getFound());
    }

    @Test
    void onAThousandMadeUpGroundsItNeverBreaksARule()
    {
        long found = IntStream.range(0, 1000).parallel().filter(ground ->
        {
            Random random = new Random(ground);
            Land land = new Land(64, Ground.SOLID);
            int things = 100 + random.nextInt(1800);
            for (int i = 0; i < things; i++)
            {
                int x = random.nextInt(130) - 65;
                int z = random.nextInt(130) - 65;
                int kind = random.nextInt(4);
                int size = random.nextInt(6);
                land.with(x, x + size, z, z + size, kind == 0 ? 64 : 63 + random.nextInt(8), kind == 0 ? Ground.LIQUID : kind == 1 ? Ground.UNFIT : Ground.SOLID);
            }
            Spot spot = find(land);
            if (spot != null)
                check(land, spot);
            return spot != null;
        }).count();
        assertTrue(found > 200 && found < 1000, "found " + found);
    }

    /** Looks at the place anew, with fine points over the hull instead of the search's own columns. */
    private static void check(Land land, Spot spot)
    {
        double aheadX = -Math.sin(Math.toRadians(spot.heading()));
        double aheadZ = Math.cos(Math.toRadians(spot.heading()));
        int low = Integer.MAX_VALUE;
        int high = Integer.MIN_VALUE;
        for (Leg leg : HULL.legs())
        {
            int x = (int) Math.floor(spot.x() + leg.ahead() * aheadX - leg.side() * aheadZ);
            int z = (int) Math.floor(spot.z() + leg.ahead() * aheadZ + leg.side() * aheadX);
            assertEquals(Ground.SOLID, land.ground(x, z));
            low = Math.min(low, land.height(x, z));
            high = Math.max(high, land.height(x, z));
        }
        assertTrue(high - low <= 1);
        assertEquals(high + 2D, spot.y());
        for (Part part : HULL.parts())
        {
            for (double ahead = part.minAhead(); ahead <= part.maxAhead(); ahead += 0.25D)
            {
                for (double side = part.minSide(); side <= part.maxSide(); side += 0.25D)
                {
                    int height = land.height((int) Math.floor(spot.x() + ahead * aheadX - side * aheadZ), (int) Math.floor(spot.z() + ahead * aheadZ + side * aheadX));
                    assertTrue(height <= spot.y() + part.bottom() - 0.5D, "hull at " + spot + " over " + height);
                }
            }
        }
    }

    /** Ground that is not loaded counts as unfit, so a large ship would give up every place again. */
    @Test
    void allGroundBelowALargeHullIsAskedFor()
    {
        FlightHull ship = new FlightHull(List.of(new Part(-400D, 400D, -200D, 200D, -59D, 90D)), List.of(new Leg(350D, 0D)), -59D);
        for (float heading = 0F; heading < 360F; heading += 45F)
        {
            Set<ChunkPos> chunks = new HashSet<>(ship.chunksBelow(1000D, -3000D, heading));
            double aheadX = -Math.sin(Math.toRadians(heading));
            double aheadZ = Math.cos(Math.toRadians(heading));
            for (double ahead = -402D; ahead <= 402D; ahead += 6D)
            {
                for (double side = -202D; side <= 202D; side += 4D)
                {
                    int x = (int) Math.floor(1000D + ahead * aheadX - side * aheadZ);
                    int z = (int) Math.floor(-3000D + ahead * aheadZ + side * aheadX);
                    assertTrue(chunks.contains(new ChunkPos(x >> 4, z >> 4)), heading + " " + ahead + " " + side);
                }
            }
            assertTrue(chunks.size() < 2000, "only what is below it: " + chunks.size());
        }
    }
}
