package com.flansmodultimate.apocalyse.common.world;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * Plans an abandoned village as 1.12.2 did: roads leave a well in all four directions, buildings line both sides of
 * every road, and a road with buildings on it may branch at its far end until every building type is used up.
 *
 * <p>
 * Plots are planned on one nominal level. {@link AbandonedVillageStructure} puts each of them on the ground.
 * </p>
 */
public final class AbandonedVillageLayout
{
    /** What stands on a plot, with its size as seen from the road. */
    @Getter
    @RequiredArgsConstructor
    public enum Kind
    {
        WELL(6, 15, 6),
        ROAD(3, 3, 0),
        LAMP(3, 4, 2),
        GARDEN_HOUSE(5, 6, 5),
        CHURCH(5, 12, 9),
        LIBRARY(9, 9, 6),
        HUT(4, 6, 5),
        HALL(9, 7, 11),
        LARGE_FIELD(13, 4, 9),
        FIELD(7, 4, 9),
        SMITHY(10, 6, 7),
        HOUSE(9, 7, 12);

        private final int width;
        private final int height;
        /** Zero for roads, which come in several lengths. */
        private final int depth;
    }

    /** One planned plot, leading away from the road in the direction it faces. */
    public record Plot(Kind kind, Direction facing, BoundingBox box)
    {}

    /** How many buildings of one type are still to be placed. */
    private static final class Quota
    {
        private final Kind kind;
        private final int weight;
        private int remaining;

        private Quota(Kind kind, int weight, int remaining)
        {
            this.kind = kind;
            this.weight = weight;
            this.remaining = remaining;
        }
    }

    /**
     * How far from the well anything may reach. A chunk only builds structures that start within eight chunks of it,
     * so whatever lay beyond that would be cut off.
     */
    static final int MAX_REACH = 120;
    private static final int NOMINAL_Y = 64;
    private static final int MAX_START_DISTANCE = 112;
    private static final int ROAD_SECTION = 7;
    private static final int ROAD_END_MARGIN = 8;
    private static final int PLACEMENT_ATTEMPTS = 5;
    /** The well and one more plot do not make a village. */
    private static final int MIN_PLOTS = 3;

    private final RandomSource random;
    private final Predicate<BoundingBox> buildable;
    private final List<Plot> plots = new ArrayList<>();
    private final List<Plot> pendingRoads = new ArrayList<>();
    private final List<Quota> quotas = new ArrayList<>();
    private final BoundingBox wellBox;
    @Nullable
    private Quota lastPlaced;

    private AbandonedVillageLayout(RandomSource random, int x, int z, Predicate<BoundingBox> buildable)
    {
        this.random = random;
        this.buildable = buildable;
        addQuota(Kind.GARDEN_HOUSE, 4, 2, 4);
        addQuota(Kind.CHURCH, 20, 0, 1);
        addQuota(Kind.LIBRARY, 20, 0, 2);
        addQuota(Kind.HUT, 3, 2, 5);
        addQuota(Kind.HALL, 15, 0, 2);
        addQuota(Kind.LARGE_FIELD, 3, 1, 4);
        addQuota(Kind.FIELD, 3, 2, 4);
        addQuota(Kind.SMITHY, 15, 0, 1);
        addQuota(Kind.HOUSE, 8, 0, 3);
        wellBox = new BoundingBox(x, NOMINAL_Y, z, x + Kind.WELL.width - 1, NOMINAL_Y + Kind.WELL.height - 1, z + Kind.WELL.depth - 1);
    }

    /**
     * Plans a village whose well has its lowest corner at {@code x}, {@code z}.
     *
     * @param buildable
     *            whether the land under a plot suits a village
     * @return the plots in building order, or none when too few of them found a place
     */
    public static List<Plot> plan(RandomSource random, int x, int z, Predicate<BoundingBox> buildable)
    {
        AbandonedVillageLayout layout = new AbandonedVillageLayout(random, x, z, buildable);
        layout.grow();
        long built = layout.plots.stream().filter(plot -> plot.kind() != Kind.ROAD).count();
        return built < MIN_PLOTS ? List.of() : List.copyOf(layout.plots);
    }

    private void addQuota(Kind kind, int weight, int min, int max)
    {
        int count = Mth.nextInt(random, min, max);
        if (count > 0)
            quotas.add(new Quota(kind, weight, count));
    }

    private void grow()
    {
        plots.add(new Plot(Kind.WELL, Direction.Plane.HORIZONTAL.getRandomDirection(random), wellBox));
        int y = wellBox.maxY() - 4;
        addRoad(wellBox.minX() - 1, y, wellBox.minZ() + 1, Direction.WEST);
        addRoad(wellBox.maxX() + 1, y, wellBox.minZ() + 1, Direction.EAST);
        addRoad(wellBox.minX() + 1, y, wellBox.minZ() - 1, Direction.NORTH);
        addRoad(wellBox.minX() + 1, y, wellBox.maxZ() + 1, Direction.SOUTH);
        while (!pendingRoads.isEmpty())
            lineRoad(pendingRoads.remove(random.nextInt(pendingRoads.size())));
    }

    /** Lines both sides of a road, then may continue it to either side of its far end. */
    private void lineRoad(Plot road)
    {
        Direction left = road.facing().getAxis() == Direction.Axis.Z ? Direction.WEST : Direction.NORTH;
        Direction right = left.getOpposite();
        boolean linedLeft = lineSide(road.box(), left);
        boolean linedRight = lineSide(road.box(), right);
        if (!linedLeft && !linedRight)
            return;
        if (random.nextInt(3) > 0)
            branch(road, left);
        if (random.nextInt(3) > 0)
            branch(road, right);
    }

    private boolean lineSide(BoundingBox road, Direction side)
    {
        boolean roadAlongZ = side.getAxis() == Direction.Axis.X;
        int length = Math.max(road.getXSpan(), road.getZSpan());
        boolean lined = false;
        int offset = random.nextInt(5);
        while (offset < length - ROAD_END_MARGIN)
        {
            int x = roadAlongZ ? besideX(road, side) : road.minX() + offset;
            int z = roadAlongZ ? road.minZ() + offset : besideZ(road, side);
            BoundingBox building = addBuilding(x, road.minY(), z, side);
            if (building != null)
            {
                offset += Math.max(building.getXSpan(), building.getZSpan());
                lined = true;
            }
            offset += 2 + random.nextInt(5);
        }
        return lined;
    }

    private void branch(Plot road, Direction side)
    {
        BoundingBox box = road.box();
        switch (road.facing())
        {
            case SOUTH -> addRoad(besideX(box, side), box.minY(), box.maxZ() - 2, side);
            case EAST -> addRoad(box.maxX() - 2, box.minY(), besideZ(box, side), side);
            case WEST -> addRoad(box.minX(), box.minY(), besideZ(box, side), side);
            default -> addRoad(besideX(box, side), box.minY(), box.minZ(), side);
        }
    }

    private static int besideX(BoundingBox box, Direction side)
    {
        return side == Direction.WEST ? box.minX() - 1 : box.maxX() + 1;
    }

    private static int besideZ(BoundingBox box, Direction side)
    {
        return side == Direction.NORTH ? box.minZ() - 1 : box.maxZ() + 1;
    }

    /** Lays the longest road that fits, if there is room and the land allows it. */
    private void addRoad(int x, int y, int z, Direction facing)
    {
        if (isTooFar(x, z))
            return;
        BoundingBox box = null;
        for (int length = ROAD_SECTION * Mth.nextInt(random, 3, 5); box == null && length >= ROAD_SECTION; length -= ROAD_SECTION)
        {
            BoundingBox candidate = BoundingBox.orientBox(x, y, z, 0, 0, 0, Kind.ROAD.width, Kind.ROAD.height, length, facing);
            if (isFree(candidate))
                box = candidate;
        }
        if (box == null || !buildable.test(box))
            return;
        Plot road = new Plot(Kind.ROAD, facing, box);
        plots.add(road);
        pendingRoads.add(road);
    }

    /** Puts a building, or failing that a lamp, beside a road. Once every type is used up, nothing more is built. */
    @Nullable
    private BoundingBox addBuilding(int x, int y, int z, Direction facing)
    {
        if (isTooFar(x, z) || quotas.isEmpty())
            return null;
        int totalWeight = quotas.stream().mapToInt(quota -> quota.weight).sum();
        Plot plot = null;
        for (int attempt = 0; plot == null && attempt < PLACEMENT_ATTEMPTS; attempt++)
            plot = pickBuilding(random.nextInt(totalWeight), x, y, z, facing);
        if (plot == null)
            plot = fit(Kind.LAMP, x, y, z, facing);
        if (plot == null || !buildable.test(plot.box()))
            return null;
        plots.add(plot);
        return plot.box();
    }

    /** The building type the roll lands on, or the next one in line that fits. */
    @Nullable
    private Plot pickBuilding(int roll, int x, int y, int z, Direction facing)
    {
        int left = roll;
        for (Quota quota : quotas)
        {
            left -= quota.weight;
            if (left >= 0)
                continue;
            // Never the same type twice in a row while there is a choice.
            if (quota == lastPlaced && quotas.size() > 1)
                return null;
            Plot plot = fit(quota.kind, x, y, z, facing);
            if (plot != null)
            {
                lastPlaced = quota;
                quota.remaining--;
                if (quota.remaining == 0)
                    quotas.remove(quota);
                return plot;
            }
        }
        return null;
    }

    @Nullable
    private Plot fit(Kind kind, int x, int y, int z, Direction facing)
    {
        BoundingBox box = BoundingBox.orientBox(x, y, z, 0, 0, 0, kind.width, kind.height, kind.depth, facing);
        return isFree(box) ? new Plot(kind, facing, box) : null;
    }

    private boolean isTooFar(int x, int z)
    {
        return Math.abs(x - wellBox.minX()) > MAX_START_DISTANCE || Math.abs(z - wellBox.minZ()) > MAX_START_DISTANCE;
    }

    private boolean isFree(BoundingBox box)
    {
        boolean withinReach = box.minX() >= wellBox.minX() - MAX_REACH && box.maxX() <= wellBox.minX() + MAX_REACH && box.minZ() >= wellBox.minZ() - MAX_REACH
            && box.maxZ() <= wellBox.minZ() + MAX_REACH;
        return withinReach && plots.stream().noneMatch(plot -> plot.box().intersects(box));
    }
}
