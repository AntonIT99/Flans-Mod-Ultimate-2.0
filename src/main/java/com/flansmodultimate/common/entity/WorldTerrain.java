package com.flansmodultimate.common.entity;

import com.flansmodultimate.common.driveables.autopilot.LandingSearch.Ground;
import com.flansmodultimate.common.driveables.autopilot.LandingSearch.Terrain;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.shapes.VoxelShape;

/** The surface of a level as a landing aircraft sees it, copied from the chunks as they are asked for. Server thread. */
final class WorldTerrain implements Terrain
{
    /** Height of a block's top from which it carries a leg, such as a path or soul sand. */
    private static final double LEAST_TOP = 0.5D;

    @SuppressWarnings("java:S6218") // never compared
    private record Surface(int[] heights, Ground[] grounds)
    {}

    private final ServerLevel level;
    private final Long2ObjectOpenHashMap<Surface> surfaces = new Long2ObjectOpenHashMap<>();
    private final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
    private long lastChunk = ChunkPos.INVALID_CHUNK_POS;
    private Surface last;

    WorldTerrain(ServerLevel level)
    {
        this.level = level;
    }

    @Override
    public int height(int x, int z)
    {
        return surface(x, z).heights[index(x, z)];
    }

    @Override
    public Ground ground(int x, int z)
    {
        Surface surface = surface(x, z);
        int index = index(x, z);
        if (surface.grounds[index] == null)
            surface.grounds[index] = groundBelow(x, surface.heights[index], z);
        return surface.grounds[index];
    }

    private static int index(int x, int z)
    {
        return (x & 15) << 4 | z & 15;
    }

    private Surface surface(int x, int z)
    {
        long key = ChunkPos.asLong(x >> 4, z >> 4);
        if (key != lastChunk || last == null)
        {
            last = surfaces.computeIfAbsent(key, unused -> read(x >> 4, z >> 4));
            lastChunk = key;
        }
        return last;
    }

    private Surface read(int chunkX, int chunkZ)
    {
        Surface surface = new Surface(new int[256], new Ground[256]);
        LevelChunk chunk = level.getChunkSource().getChunkNow(chunkX, chunkZ);
        for (int x = 0; x < 16; x++)
        {
            for (int z = 0; z < 16; z++)
            {
                // What is not there cannot be judged, so nothing lands there.
                surface.heights[index(x, z)] = chunk == null ? level.getMaxBuildHeight() : chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) + 1;
                if (chunk == null)
                    surface.grounds[index(x, z)] = Ground.UNFIT;
            }
        }
        return surface;
    }

    private Ground groundBelow(int x, int height, int z)
    {
        BlockState above = level.getBlockState(cursor.set(x, height, z));
        BlockState ground = level.getBlockState(cursor.set(x, height - 1, z));
        if (!ground.getFluidState().isEmpty())
            return Ground.LIQUID;
        if (above.getBlock() instanceof BaseFireBlock || above.is(Blocks.POWDER_SNOW) || ground.is(Blocks.CACTUS) || ground.is(BlockTags.LEAVES))
            return Ground.UNFIT;
        VoxelShape shape = ground.getCollisionShape(level, cursor);
        if (shape.isEmpty())
            return Ground.UNFIT;
        boolean wide = shape.bounds().getXsize() > 0.99D && shape.bounds().getZsize() > 0.99D;
        return wide && shape.bounds().maxY >= LEAST_TOP ? Ground.SOLID : Ground.UNFIT;
    }
}
