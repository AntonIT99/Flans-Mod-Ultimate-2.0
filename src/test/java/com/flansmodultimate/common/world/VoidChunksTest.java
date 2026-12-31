package com.flansmodultimate.common.world;

import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ImposterProtoChunk;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;

import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class VoidChunksTest
{
    private static Level orbit;

    private LevelChunkSection upperSection;
    private LevelChunk chunk;

    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
        orbit = mock(Level.class);
        // Registrations stay for the life of the JVM, so this one answers for its own level only.
        VoidChunks.register(level -> level == orbit);
    }

    @BeforeEach
    void emptyChunk()
    {
        LevelChunkSection lowerSection = section(true);
        upperSection = section(true);
        chunk = mock(LevelChunk.class);
        when(chunk.getSectionsCount()).thenReturn(2);
        when(chunk.getSection(0)).thenReturn(lowerSection);
        when(chunk.getSection(1)).thenReturn(upperSection);
        when(chunk.getBlockEntitiesPos()).thenReturn(Set.of());
        when(chunk.getAllStarts()).thenReturn(Map.of());
    }

    @Test
    void onlyTheVoidOfRegisteredDimensionsIsLeftOut()
    {
        assertTrue(VoidChunks.isUntouched(orbit, chunk));
        assertFalse(VoidChunks.isUntouched(mock(Level.class), chunk));
    }

    @Test
    void oneBlockIsEnoughToBeSaved()
    {
        when(upperSection.hasOnlyAir()).thenReturn(false);
        assertFalse(VoidChunks.isUntouched(orbit, chunk));
    }

    @Test
    void aBlockEntityIsEnoughToBeSaved()
    {
        when(chunk.getBlockEntitiesPos()).thenReturn(Set.of(BlockPos.ZERO));
        assertFalse(VoidChunks.isUntouched(orbit, chunk));
    }

    @Test
    void theStandInOfAFullChunkCountsAsThatChunk()
    {
        ImposterProtoChunk standIn = mock(ImposterProtoChunk.class);
        when(standIn.getWrapped()).thenReturn(chunk);
        assertTrue(VoidChunks.isUntouched(orbit, standIn));
        when(upperSection.hasOnlyAir()).thenReturn(false);
        assertFalse(VoidChunks.isUntouched(orbit, (ChunkAccess) standIn));
    }

    private static LevelChunkSection section(boolean onlyAir)
    {
        LevelChunkSection section = mock(LevelChunkSection.class);
        when(section.hasOnlyAir()).thenReturn(onlyAir);
        return section;
    }
}
