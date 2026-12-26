package com.wolffsmod.npcs.sim;

import net.minecraft.world.phys.Vec3;

import java.util.Optional;

/**
 * A flight from one standing place to another with a jetpack: up until nothing is in the way, across, and down.
 *
 * @param landing
 *            where the wearer comes down, at its feet
 * @param height
 *            how high its feet are while it flies across
 * @param seconds
 *            seconds of thrust the flight takes
 */
record JetpackCourse(Vec3 landing, double height, double seconds)
{
    /** Blocks the wearer flies above the higher of its two standing places. */
    private static final double CLEARANCE = 1D;
    /** Blocks between two looks along the way. */
    private static final double STEP = 1D;
    /** Blocks across the ground from the landing within which the wearer lets itself down. */
    static final double ARRIVED = 0.6D;
    /** Blocks ahead that have to be free before a climbing wearer flies forward. */
    private static final double AHEAD = 1.5D;
    /** Share of what is left of the way flown in one tick, which slows the wearer down as it arrives. */
    private static final double APPROACH = 0.2D;
    /** Blocks a climbing wearer aims above its height, so that it gets there rather than only ever closer. */
    private static final double OVERSHOOT = 0.5D;

    /** Whether the wearer fits in with its feet at a place. */
    @FunctionalInterface
    interface Air
    {
        boolean free(Vec3 feet);
    }

    /**
     * @param climbSpeed
     *            in blocks per second, as the flight speed is
     * @param seconds
     *            seconds of thrust the wearer can spend
     * @return the lowest way over whatever stands between the two places; empty with a ceiling in the way or too little fuel
     */
    static Optional<JetpackCourse> plan(Air air, Vec3 from, Vec3 landing, double climbSpeed, double flightSpeed, double seconds)
    {
        double across = landing.subtract(from).horizontalDistance();
        double lowest = Math.max(from.y, landing.y) + CLEARANCE;
        if (!rises(air, from, from.y, lowest) || !rises(air, landing, landing.y, lowest))
            return Optional.empty();
        for (double height = lowest;; height += STEP)
        {
            double needed = (height - from.y) / climbSpeed + across / flightSpeed;
            if (needed > seconds || !air.free(at(from, height)) || !air.free(at(landing, height)))
                return Optional.empty();
            if (crosses(air, at(from, height), at(landing, height), across))
                return Optional.of(new JetpackCourse(landing, height, needed));
        }
    }

    private static boolean rises(Air air, Vec3 place, double from, double to)
    {
        for (double y = from + STEP; y < to; y += STEP)
        {
            if (!air.free(at(place, y)))
                return false;
        }
        return air.free(at(place, to));
    }

    private static boolean crosses(Air air, Vec3 from, Vec3 to, double distance)
    {
        for (double flown = STEP; flown < distance; flown += STEP)
        {
            if (!air.free(from.lerp(to, flown / distance)))
                return false;
        }
        return true;
    }

    private static Vec3 at(Vec3 place, double height)
    {
        return new Vec3(place.x, height, place.z);
    }

    /**
     * @param climb
     *            fastest climb in blocks per tick, as the level flight is
     * @return the velocity to thrust toward from the wearer's feet; empty once it is over its landing and only has to come down
     */
    Optional<Vec3> steer(Air air, Vec3 feet, double climb, double flight)
    {
        Vec3 way = new Vec3(landing.x - feet.x, 0D, landing.z - feet.z);
        double left = way.length();
        if (left <= ARRIVED && feet.y >= landing.y)
            return Optional.empty();
        Vec3 heading = left <= ARRIVED ? Vec3.ZERO : way.scale(1D / left);
        // It cuts the corner of its way as soon as it can see over what it climbs.
        boolean clear = feet.y >= height || air.free(feet.add(heading.scale(Math.min(left, AHEAD))));
        Vec3 across = clear ? heading.scale(Math.min(flight, left * APPROACH)) : Vec3.ZERO;
        return Optional.of(new Vec3(across.x, Math.max(0D, Math.min(climb, (height + OVERSHOOT - feet.y) * APPROACH)), across.z));
    }
}
