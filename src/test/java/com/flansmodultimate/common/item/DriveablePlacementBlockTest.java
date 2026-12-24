package com.flansmodultimate.common.item;

import com.flansmodultimate.common.types.VehicleType;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class DriveablePlacementBlockTest
{
    // Filled after the bootstrap: Blocks cannot be loaded before it.
    private static List<Block> pumpkins;
    private static List<Block> sponges;

    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
        pumpkins = List.of(Blocks.PUMPKIN, Blocks.CARVED_PUMPKIN, Blocks.JACK_O_LANTERN);
        sponges = List.of(Blocks.SPONGE, Blocks.WET_SPONGE);
    }

    @Test
    void raidVehiclesStandOnPumpkinsOnly()
    {
        VehicleType type = mock(VehicleType.class);
        when(type.isPlaceableOnPumpkin()).thenReturn(true);
        pumpkins.forEach(block -> assertTrue(DriveableItem.isSpecialPlacementBlock(type, block.defaultBlockState())));
        sponges.forEach(block -> assertFalse(DriveableItem.isSpecialPlacementBlock(type, block.defaultBlockState())));
        assertFalse(DriveableItem.isSpecialPlacementBlock(type, Blocks.STONE.defaultBlockState()));
    }

    @Test
    void spongeVehiclesStandOnSpongesOnly()
    {
        VehicleType type = mock(VehicleType.class);
        when(type.isPlaceableOnSponge()).thenReturn(true);
        sponges.forEach(block -> assertTrue(DriveableItem.isSpecialPlacementBlock(type, block.defaultBlockState())));
        pumpkins.forEach(block -> assertFalse(DriveableItem.isSpecialPlacementBlock(type, block.defaultBlockState())));
    }
}
