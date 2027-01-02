package com.flansmodultimate.common.distant;

import org.junit.jupiter.api.Test;

import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LineOfFireLoaderTest
{
    @Test
    void everyChunkBetweenMuzzleAndTargetIsLoaded()
    {
        LineOfFireLoader loader = new LineOfFireLoader();
        loader.addLine(new Vec3(8D, 100D, 8D), new Vec3(168D, 100D, 8D));
        assertTrue(loader.muzzleChunks().contains(ChunkPos.asLong(0, 0)));
        // The chunk of the muzzle has a ticket of its own.
        for (int x = 1; x <= 10; x++)
            assertTrue(loader.lineChunks().contains(ChunkPos.asLong(x, 0)), "chunk " + x);
        assertEquals(10, loader.lineChunks().size());
    }

    @Test
    void theGunsOfABatteryShareTheirChunks()
    {
        LineOfFireLoader loader = new LineOfFireLoader();
        for (int gun = 0; gun < 4; gun++)
            loader.addLine(new Vec3(4D + gun, 100D, 8D), new Vec3(168D, 100D, 8D));
        assertEquals(1, loader.muzzleChunks().size());
        assertEquals(11, loader.lineChunks().size());
    }

    @Test
    void manyGunsInAllDirectionsStayWithinTheLimit()
    {
        LineOfFireLoader loader = new LineOfFireLoader();
        for (int gun = 0; gun < 64; gun++)
            loader.addLine(Vec3.ZERO, new Vec3(Math.cos(gun) * 512D, 0D, Math.sin(gun) * 512D));
        assertEquals(LineOfFireLoader.MAX_LINE_CHUNKS, loader.lineChunks().size());
    }
}
