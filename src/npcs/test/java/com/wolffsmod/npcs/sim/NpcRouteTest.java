package com.wolffsmod.npcs.sim;

import org.junit.jupiter.api.Test;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.Vec3;

import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class NpcRouteTest
{
    @Test
    void aPathReachesClientsWithTheMiddleOfItsBlocks()
    {
        NpcRoute route = NpcRoute.read(NpcRoute.write(List.of(new int[]{1, 64, -2}, new int[]{5, 65, 8}), true, false, true)).orElseThrow();
        assertEquals(List.of(new Vec3(1.5D, 64D, -1.5D), new Vec3(5.5D, 65D, 8.5D)), route.points());
        assertTrue(route.closed());
        assertFalse(route.grounded());
        assertTrue(route.used());
    }

    @Test
    void aPathTooLongToSendIsCutOffAndNoLongerCloses()
    {
        NpcRoute route = NpcRoute.read(NpcRoute.write(Collections.nCopies(NpcRoute.MAX_POINTS + 1, new int[]{0, 0, 0}), true, true, true)).orElseThrow();
        assertEquals(NpcRoute.MAX_POINTS, route.points().size());
        assertFalse(route.closed());
    }

    @Test
    void customNpcsGetsThePathBackBlockByBlock()
    {
        List<int[]> blocks = NpcRoute.blocks(NpcRoute.write(List.of(new int[]{1, 64, -2}, new int[]{5, 65, 8}), true, true, true));
        assertEquals(2, blocks.size());
        assertArrayEquals(new int[]{1, 64, -2}, blocks.get(0));
        assertArrayEquals(new int[]{5, 65, 8}, blocks.get(1));
        // Custom NPCs adds an NPC's start position to a path without points.
        assertDoesNotThrow(() -> NpcRoute.blocks(new CompoundTag()).add(new int[]{0, 0, 0}));
    }

    @Test
    void nothingIsDrawnWithoutTwoPoints()
    {
        assertTrue(NpcRoute.read(new CompoundTag()).isEmpty());
        assertTrue(NpcRoute.read(NpcRoute.write(List.of(new int[]{1, 2, 3}), true, true, true)).isEmpty());
    }
}
