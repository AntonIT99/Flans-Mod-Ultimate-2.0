package com.flansmodultimate.common.entity;

import com.flansmodultimate.common.driveables.companion.WalkSearch;
import it.unimi.dsi.fastutil.longs.Long2DoubleOpenHashMap;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

/** The ground of a world for something wide that walks on it, in the chunks that are loaded. It is only good for a moment, since it remembers what it saw. */
final class WalkTerrain implements WalkSearch.Ground
{
    /** Deepest step down it takes. */
    private static final int DROP = 3;
    /** How much lower the middle may lie than the highest ground below its feet. */
    private static final double UNEVEN = 1.25D;
    private static final double NO_GROUND = Double.NEGATIVE_INFINITY;
    private static final double EPSILON = 1.0E-3D;

    private final ServerLevel level;
    private final Vec3 start;
    private final int reach;
    private final double height;
    private final double step;
    private final Long2DoubleOpenHashMap columns = new Long2DoubleOpenHashMap();
    private final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();

    /**
     * @param start
     *            where it stands now, close to which it may be as close to a wall as it is there
     * @param halfWidth
     *            from its middle to its side
     * @param height
     *            from its feet to its top
     * @param step
     *            highest step up it takes
     */
    WalkTerrain(ServerLevel level, Vec3 start, double halfWidth, double height, double step)
    {
        this.level = level;
        this.start = start;
        reach = Math.max(1, Mth.ceil(halfWidth - 0.5D));
        this.height = height;
        this.step = step;
    }

    @Override
    public double stand(int x, int z, double from)
    {
        boolean near = Math.max(Math.abs(x + 0.5D - start.x), Math.abs(z + 0.5D - start.z)) <= reach + 1D;
        int room = near ? reach - 1 : reach;
        double highest = NO_GROUND;
        for (int i = -room; i <= room; i++)
        {
            for (int j = -room; j <= room; j++)
            {
                double top = column(x + i, z + j, from);
                if (Double.isNaN(top) || top > from + step + EPSILON)
                    return Double.NaN;
                highest = Math.max(highest, top);
            }
        }
        return highest < from - DROP || column(x, z, from) < highest - UNEVEN ? Double.NaN : highest;
    }

    /** @return the top of the highest block between its head and the deepest step down, {@link #NO_GROUND} without one, or NaN where it must not go */
    private double column(int x, int z, double from)
    {
        long key = BlockPos.asLong(x, Mth.floor(from), z);
        if (columns.containsKey(key))
            return columns.get(key);
        double top = look(x, z, Mth.floor(from));
        columns.put(key, top);
        return top;
    }

    private double look(int x, int z, int from)
    {
        LevelChunk chunk = level.getChunkSource().getChunkNow(x >> 4, z >> 4);
        if (chunk == null)
            return Double.NaN;
        for (int y = Mth.floor(from + height); y >= from - DROP - 1; y--)
        {
            BlockState state = chunk.getBlockState(cursor.set(x, y, z));
            if (state.isAir())
                continue;
            if (!state.getFluidState().isEmpty() || state.is(BlockTags.FIRE))
                return Double.NaN;
            VoxelShape shape = state.getCollisionShape(level, cursor);
            if (!shape.isEmpty())
                return y + shape.max(Direction.Axis.Y);
        }
        return NO_GROUND;
    }
}
