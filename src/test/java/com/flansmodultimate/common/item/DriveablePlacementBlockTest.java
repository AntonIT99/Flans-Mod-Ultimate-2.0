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
    private static final List<Block> PUMPKINS = List.of(Blocks.PUMPKIN, Blocks.CARVED_PUMPKIN, Blocks.JACK_O_LANTERN);
    private static final List<Block> SPONGES = List.of(Blocks.SPONGE, Blocks.WET_SPONGE);

    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @Test
    void raidVehiclesStandOnPumpkinsOnly()
    {
        VehicleType type = mock(VehicleType.class);
        when(type.isPlaceableOnPumpkin()).thenReturn(true);
        PUMPKINS.forEach(block -> assertTrue(DriveableItem.isSpecialPlacementBlock(type, block.defaultBlockState())));
        SPONGES.forEach(block -> assertFalse(DriveableItem.isSpecialPlacementBlock(type, block.defaultBlockState())));
        assertFalse(DriveableItem.isSpecialPlacementBlock(type, Blocks.STONE.defaultBlockState()));
    }

    @Test
    void spongeVehiclesStandOnSpongesOnly()
    {
        VehicleType type = mock(VehicleType.class);
        when(type.isPlaceableOnSponge()).thenReturn(true);
        SPONGES.forEach(block -> assertTrue(DriveableItem.isSpecialPlacementBlock(type, block.defaultBlockState())));
        PUMPKINS.forEach(block -> assertFalse(DriveableItem.isSpecialPlacementBlock(type, block.defaultBlockState())));
    }
}
