package com.flansmodultimate.common.driveables.autopilot;

import com.flansmodultimate.common.driveables.autopilot.FlightHull.Leg;
import com.flansmodultimate.common.driveables.autopilot.FlightHull.Part;
import lombok.Getter;
import org.jetbrains.annotations.Nullable;

import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;

/**
 * Looks for open ground an aircraft can come straight down on, from a point outwards and with eight headings at each place. It works
 * on heights and kinds of ground alone, needs no world, and can be spread over as many ticks as wanted.
 */
public final class LandingSearch
{
    /** Distance between two places looked at, in blocks. */
    public static final int STEP = 4;
    private static final int HEADINGS = 8;
    /** Free room around the hull, in blocks. */
    private static final double MARGIN = 2D;
    /** Air between the ground and whatever of the hull hangs over it, in blocks. */
    private static final double CLEARANCE = 1D;
    /** Height difference between the legs that the ship still stands nearly level on, in blocks. */
    private static final int LEG_DIFFERENCE = 1;
    /** Places looked at between two looks at the clock. */
    private static final int BATCH = 2;

    /** What the highest block of a column is to a landing leg. */
    public enum Ground
    {
        SOLID,
        /** Water or lava. The hull may hang over it. */
        LIQUID,
        /** Leaves, fire, cactus and the like. The hull may hang over it as well. */
        UNFIT
    }

    /** The ground as the search sees it. Every column asked for has to be known. */
    public interface Terrain
    {
        /** @return the height of the first free block above everything that is in the way or liquid */
        int height(int x, int z);

        Ground ground(int x, int z);
    }

    /**
     * Where an aircraft stands: its own position there and the way its nose points.
     *
     * @param heading
     *            Minecraft's yaw of the nose, in degrees
     */
    public record Spot(double x, double y, double z, float heading)
    {}

    private record Offset(int x, int z)
    {}

    private final FlightHull hull;
    private final double centreX;
    private final double centreZ;
    private final float heading;
    private final Predicate<Spot> allowed;
    private final List<Offset> offsets = new ArrayList<>();
    private int next;
    /** The first place that fits, or null while there is none. */
    @Getter
    @Nullable
    private Spot found;

    /**
     * @param radius
     *            how far around the goal to look, in blocks
     * @param heading
     *            where the nose points now; of the headings the nearest one is tried first
     * @param allowed
     *            asked last, for what the ground does not tell: somebody in the way, or a place that is taken
     */
    public LandingSearch(FlightHull hull, double x, double z, int radius, float heading, Predicate<Spot> allowed)
    {
        this.hull = hull;
        centreX = Mth.floor(x) + 0.5D;
        centreZ = Mth.floor(z) + 0.5D;
        this.heading = Math.round(heading / 45F) * 45F;
        this.allowed = allowed;
        int steps = radius / STEP;
        for (int i = -steps; i <= steps; i++)
        {
            for (int j = -steps; j <= steps; j++)
            {
                if (i * i + j * j <= steps * steps)
                    offsets.add(new Offset(i * STEP, j * STEP));
            }
        }
        offsets.sort(Comparator.comparingInt(offset -> offset.x * offset.x + offset.z * offset.z));
    }

    /**
     * Goes on with the search.
     *
     * @param nanos
     *            time to spend, in nanoseconds
     * @return whether it is over: a place was found, or there is none
     */
    public boolean run(Terrain terrain, long nanos)
    {
        long start = System.nanoTime();
        int tried = 0;
        while (found == null && next < offsets.size())
        {
            Offset offset = offsets.get(next++);
            found = tryPlace(terrain, centreX + offset.x, centreZ + offset.z);
            if (++tried % BATCH == 0 && System.nanoTime() - start > nanos)
                return found != null || next >= offsets.size();
        }
        return true;
    }

    /** Steps to one side and the other by turns: 0, 1, -1, 2, -2 and so on. */
    static int sideways(int turn)
    {
        int steps = (turn + 1) / 2;
        return turn % 2 == 0 ? -steps : steps;
    }

    @Nullable
    private Spot tryPlace(Terrain terrain, double x, double z)
    {
        for (int turn = 0; turn < HEADINGS; turn++)
        {
            // The nearest headings first: 0, 45, -45, 90, ...
            float direction = Mth.wrapDegrees(heading + sideways(turn) * 45F);
            double y = standingHeight(terrain, x, z, direction);
            if (Double.isNaN(y))
                continue;
            Spot spot = new Spot(x, y, z, direction);
            if (allowed.test(spot))
                return spot;
        }
        return null;
    }

    /** @return whether an aircraft can still stand at a place it was going to land on */
    public static boolean fits(FlightHull hull, Terrain terrain, Spot spot)
    {
        double y = new LandingSearch(hull, spot.x, spot.z, 0, spot.heading, any -> true).standingHeight(terrain, spot.x, spot.z, spot.heading);
        return !Double.isNaN(y) && Math.abs(y - spot.y) <= LEG_DIFFERENCE;
    }

    /** @return the height of the aircraft's position when it stands there, or NaN if it cannot */
    private double standingHeight(Terrain terrain, double x, double z, float direction)
    {
        double aheadX = -Math.sin(direction * Mth.DEG_TO_RAD);
        double aheadZ = Math.cos(direction * Mth.DEG_TO_RAD);
        int lowest = Integer.MAX_VALUE;
        int highest = Integer.MIN_VALUE;
        for (Leg leg : hull.legs())
        {
            int legX = Mth.floor(x + leg.ahead() * aheadX - leg.side() * aheadZ);
            int legZ = Mth.floor(z + leg.ahead() * aheadZ + leg.side() * aheadX);
            if (terrain.ground(legX, legZ) != Ground.SOLID)
                return Double.NaN;
            int ground = terrain.height(legX, legZ);
            lowest = Math.min(lowest, ground);
            highest = Math.max(highest, ground);
            if (highest - lowest > LEG_DIFFERENCE)
                return Double.NaN;
        }
        if (hull.legs().isEmpty())
            return Double.NaN;
        double y = highest - hull.legBottom();
        for (Part part : hull.parts())
        {
            if (!isClear(terrain, x, z, aheadX, aheadZ, part, Math.max(lowest, Mth.floor(y + part.bottom() - CLEARANCE))))
                return Double.NaN;
        }
        return y;
    }

    /** @return whether no column below a part of the hull, or beside it, is higher than allowed */
    private static boolean isClear(Terrain terrain, double x, double z, double aheadX, double aheadZ, Part part, int limit)
    {
        double ahead = (part.minAhead() + part.maxAhead()) / 2D;
        double side = (part.minSide() + part.maxSide()) / 2D;
        double halfLength = (part.maxAhead() - part.minAhead()) / 2D + MARGIN;
        double halfWidth = (part.maxSide() - part.minSide()) / 2D + MARGIN;
        double middleX = x + ahead * aheadX - side * aheadZ;
        double middleZ = z + ahead * aheadZ + side * aheadX;
        double reachX = halfLength * Math.abs(aheadX) + halfWidth * Math.abs(aheadZ);
        double reachZ = halfLength * Math.abs(aheadZ) + halfWidth * Math.abs(aheadX);
        for (int blockX = Mth.floor(middleX - reachX); blockX <= Mth.floor(middleX + reachX); blockX++)
        {
            for (int blockZ = Mth.floor(middleZ - reachZ); blockZ <= Mth.floor(middleZ + reachZ); blockZ++)
            {
                double fromX = blockX + 0.5D - middleX;
                double fromZ = blockZ + 0.5D - middleZ;
                boolean under = Math.abs(fromX * aheadX + fromZ * aheadZ) <= halfLength + 0.5D && Math.abs(fromZ * aheadX - fromX * aheadZ) <= halfWidth + 0.5D;
                if (under && terrain.height(blockX, blockZ) > limit)
                    return false;
            }
        }
        return true;
    }
}
