package com.flansmodultimate.common.driveables.companion;

import lombok.Getter;
import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;

/** Looks for a way over the ground for something wide that walks. It can be spread over as many ticks as wanted and needs no world itself. */
public final class WalkSearch
{
    /** Places looked at before it gives up. */
    private static final int MOST_PLACES = 6000;
    /** Places looked at between two looks at the clock. */
    private static final int BATCH = 8;
    /** What a block up or down costs besides its distance. */
    private static final double SLOPE_COST = 0.6D;
    /** Height difference to the goal at which it still counts as reached. */
    private static final double GOAL_HEIGHT = 5D;
    private static final int[][] STEPS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1}};

    /** The ground as the search sees it. */
    public interface Ground
    {
        /** @return the height it stands at in the middle of this block when it comes from the height given, or NaN if it cannot get there */
        double stand(int x, int z, double from);
    }

    private record Place(int x, int z, double y, double walked, double guess, @Nullable Place before)
    {
        private Vec3 middle()
        {
            return new Vec3(x + 0.5D, y, z + 0.5D);
        }
    }

    private final Vec3 goal;
    private final double near;
    private final PriorityQueue<Place> open = new PriorityQueue<>((one, other) -> Double.compare(one.guess, other.guess));
    private final Map<Long, Double> walked = new HashMap<>();
    private int looked;
    /** The way to the goal without the place it starts at, or null while there is none. */
    @Getter
    @Nullable
    private List<Vec3> way;

    /**
     * @param near
     *            distance from the goal along the ground at which it is reached
     */
    public WalkSearch(Vec3 start, Vec3 goal, double near)
    {
        this.goal = goal;
        this.near = near;
        add(new Place(Mth.floor(start.x), Mth.floor(start.z), start.y, 0D, 0D, null));
    }

    private double left(int x, int z)
    {
        return Math.hypot(x + 0.5D - goal.x, z + 0.5D - goal.z);
    }

    private void add(Place place)
    {
        long key = BlockPos.asLong(place.x, Mth.floor(place.y), place.z);
        Double known = walked.get(key);
        if (known != null && known <= place.walked)
            return;
        walked.put(key, place.walked);
        open.add(place);
    }

    /**
     * Goes on with the search.
     *
     * @param nanos
     *            time to spend, in nanoseconds
     * @return whether it is over: a way was found, or there is none
     */
    public boolean run(Ground ground, long nanos)
    {
        long start = System.nanoTime();
        while (way == null && !open.isEmpty() && looked < MOST_PLACES)
        {
            look(ground, open.poll());
            if (looked % BATCH == 0 && System.nanoTime() - start > nanos)
                return way != null || open.isEmpty() || looked >= MOST_PLACES;
        }
        return true;
    }

    private void look(Ground ground, Place here)
    {
        looked++;
        if (left(here.x, here.z) <= near && Math.abs(here.y - goal.y) <= GOAL_HEIGHT)
        {
            way = trace(here);
            return;
        }
        // A shorter way to it was found meanwhile.
        if (walked.get(BlockPos.asLong(here.x, Mth.floor(here.y), here.z)) < here.walked)
            return;
        for (int[] step : STEPS)
        {
            int x = here.x + step[0];
            int z = here.z + step[1];
            double y = ground.stand(x, z, here.y);
            if (Double.isNaN(y))
                continue;
            double cost = here.walked + Math.hypot(step[0], step[1]) + Math.abs(y - here.y) * SLOPE_COST;
            add(new Place(x, z, y, cost, cost + left(x, z), here));
        }
    }

    private static List<Vec3> trace(Place end)
    {
        List<Vec3> places = new ArrayList<>();
        for (Place place = end; place.before != null; place = place.before)
            places.add(place.middle());
        Collections.reverse(places);
        return List.copyOf(places);
    }
}
