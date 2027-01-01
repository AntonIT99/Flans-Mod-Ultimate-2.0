package com.flansmodultimate.common.entity;

import com.flansmodultimate.common.driveables.autopilot.CrashPrevention;
import com.flansmodultimate.common.driveables.autopilot.CrashPrevention.Flight;
import com.flansmodultimate.common.driveables.autopilot.CrashPrevention.Handling;
import com.flansmodultimate.common.driveables.autopilot.CrashPrevention.Order;
import com.flansmodultimate.common.driveables.autopilot.FlightHull;
import com.flansmodultimate.common.types.PlaneType;
import it.unimi.dsi.fastutil.longs.Long2DoubleMap;
import it.unimi.dsi.fastutil.longs.Long2DoubleOpenHashMap;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;

/** What {@link CrashPrevention} has to know of one aircraft and the ground below it. Server side. */
final class PlaneCrashPrevention
{
    /** Places looked up per check where the ground is not loaded, as the world generator takes its time. */
    private static final int LOOKUPS = 4;
    private static final int MOST_KNOWN = 4096;

    private final Plane plane;
    private final PlaneType type;
    private final CrashPrevention prevention;
    /** Height of the ground as the world generator makes it, by chunk. */
    private final Long2DoubleMap generated = new Long2DoubleOpenHashMap();
    private int lookups;

    PlaneCrashPrevention(Plane plane, PlaneType type)
    {
        this.plane = plane;
        this.type = type;
        prevention = new CrashPrevention(FlightHull.of(type));
    }

    PlaneType getType()
    {
        return type;
    }

    void reset()
    {
        prevention.reset();
    }

    Order look(Flight flight, Handling handling)
    {
        lookups = LOOKUPS;
        return prevention.look(flight, handling, this::surface);
    }

    private double surface(double x, double z)
    {
        ServerLevel level = (ServerLevel) plane.level();
        int blockX = Mth.floor(x);
        int blockZ = Mth.floor(z);
        LevelChunk chunk = level.getChunkSource().getChunkNow(blockX >> 4, blockZ >> 4);
        if (chunk != null)
            return above(level, chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, blockX & 15, blockZ & 15) + 1);
        long key = ChunkPos.asLong(blockX >> 4, blockZ >> 4);
        if (generated.containsKey(key))
            return generated.get(key);
        if (lookups <= 0)
            return Double.NaN;
        lookups--;
        if (generated.size() >= MOST_KNOWN)
            generated.clear();
        double height = above(level, level.getChunkSource().getGenerator().getBaseHeight((blockX & ~15) + 8, (blockZ & ~15) + 8, Heightmap.Types.WORLD_SURFACE_WG, level,
            level.getChunkSource().randomState()));
        generated.put(key, height);
        return height;
    }

    /** @return the height, or negative infinity at the bottom of an empty orbit, which is nothing to fly into */
    private static double above(ServerLevel level, int height)
    {
        return height <= level.getMinBuildHeight() ? Double.NEGATIVE_INFINITY : height;
    }
}
