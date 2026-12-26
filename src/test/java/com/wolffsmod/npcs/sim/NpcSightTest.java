package com.wolffsmod.npcs.sim;

import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.ChunkSource;
import net.minecraft.world.level.chunk.LevelChunk;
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

        assertTrue(NpcSight.loaded(level, new Vec3(-16D, 70D, 1D), new Vec3(31.9D, 70D, 1D)));
        assertTrue(NpcSight.loaded(level, new Vec3(31.9D, 70D, 1D), new Vec3(-16D, 70D, 1D)));
        assertFalse(NpcSight.loaded(level, new Vec3(0D, 70D, 1D), new Vec3(32D, 70D, 1D)));
        assertFalse(NpcSight.loaded(level, new Vec3(0D, 70D, 1D), new Vec3(0D, 70D, -0.1D)));
        verify(level, never()).getChunk(anyInt(), anyInt());
    }
}
