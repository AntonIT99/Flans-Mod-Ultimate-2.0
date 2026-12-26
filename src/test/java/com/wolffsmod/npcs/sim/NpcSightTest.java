package com.wolffsmod.npcs.sim;

import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.ChunkSource;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class NpcSightTest
{
    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @Test
    void aLineIsLoadedOnlyWhileEveryChunkUnderItIsReady()
    {
        Level level = mock(Level.class);
        ChunkSource chunks = mock(ChunkSource.class);
        LevelChunk chunk = mock(LevelChunk.class);
        when(level.getChunkSource()).thenReturn(chunks);
        // Ready from chunk -1 to 1; the chunk source also reports chunk 2, which is still being generated.
        when(chunks.getChunkNow(intThat(x -> x >= -1 && x <= 1), eq(0))).thenReturn(chunk);
        when(chunks.hasChunk(anyInt(), anyInt())).thenReturn(true);

        assertTrue(NpcSight.loaded(level, new Vec3(-15.9D, 70D, 1D), new Vec3(31.9D, 70D, 1D)));
        assertTrue(NpcSight.loaded(level, new Vec3(31.9D, 70D, 1D), new Vec3(-15.9D, 70D, 1D)));
        assertFalse(NpcSight.loaded(level, new Vec3(0D, 70D, 1D), new Vec3(32D, 70D, 1D)));
        assertFalse(NpcSight.loaded(level, new Vec3(0D, 70D, 1D), new Vec3(0D, 70D, -0.1D)));
        verify(level, never()).getChunk(anyInt(), anyInt());
    }

    @Test
    void onlyTheChunksALineCrossesHaveToBeLoaded()
    {
        Level level = mock(Level.class);
        ChunkSource chunks = mock(ChunkSource.class);
        LevelChunk chunk = mock(LevelChunk.class);
        when(level.getChunkSource()).thenReturn(chunks);
        // The corner the line turns past, and nothing at the other one.
        when(chunks.getChunkNow(0, 0)).thenReturn(chunk);
        when(chunks.getChunkNow(1, 0)).thenReturn(chunk);
        when(chunks.getChunkNow(1, 1)).thenReturn(chunk);

        assertTrue(NpcSight.loaded(level, new Vec3(8D, 70D, 1D), new Vec3(30D, 70D, 20D)));
        assertFalse(NpcSight.loaded(level, new Vec3(1D, 70D, 8D), new Vec3(20D, 70D, 30D)));
        // Straight up, a line stays in the chunk it starts in.
        assertTrue(NpcSight.loaded(level, new Vec3(8D, 70D, 8D), new Vec3(8D, 90D, 8D)));
        assertFalse(NpcSight.loaded(level, new Vec3(-8D, 70D, 8D), new Vec3(-8D, 90D, 8D)));
    }

    @Test
    void aLineThroughTerrainThatIsNotLoadedIsObstructedWithoutTracingIt()
    {
        Level level = mock(Level.class);
        ChunkSource chunks = mock(ChunkSource.class);
        LevelChunk chunk = mock(LevelChunk.class);
        when(level.getChunkSource()).thenReturn(chunks);
        when(chunks.getChunkNow(0, 0)).thenReturn(chunk);
        Vec3 from = new Vec3(1D, 70D, 1D);
        Vec3 near = new Vec3(9D, 70D, 1D);
        when(level.clip(any())).thenReturn(BlockHitResult.miss(near, Direction.EAST, BlockPos.containing(near)));
        Entity viewer = mock(Entity.class);

        assertFalse(NpcSight.unobstructed(level, from, new Vec3(40D, 70D, 1D), viewer));
        verify(level, never()).clip(any());
        assertTrue(NpcSight.unobstructed(level, from, near, viewer));
        when(level.clip(any())).thenReturn(new BlockHitResult(near, Direction.WEST, BlockPos.containing(near), false));
        assertFalse(NpcSight.unobstructed(level, from, near, viewer));
    }
}
