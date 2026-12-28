package com.flansmodultimate.common.block;

import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.phys.AABB;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PropBlockTest
{
    /** Two blocks wide to the right of the placer and thin against the far side of the block. */
    private static final float[] HITBOX = {0F, 0F, 0F, 32F, 8F, 4F};

    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @Test
    void theHitboxTurnsWithThePlacer()
    {
        assertEquals(new AABB(0D, 0D, 0D, 2D, 0.5D, 0.25D), bounds(Direction.NORTH));
        assertEquals(new AABB(0.75D, 0D, 0D, 1D, 0.5D, 2D), bounds(Direction.EAST));
        assertEquals(new AABB(-1D, 0D, 0.75D, 1D, 0.5D, 1D), bounds(Direction.SOUTH));
        assertEquals(new AABB(0D, 0D, -1D, 0.25D, 0.5D, 1D), bounds(Direction.WEST));
    }

    @Test
    void dropsItselfWithoutALootTable()
    {
        PropBlock block = mock(PropBlock.class);
        when(block.asItem()).thenReturn(Items.STONE);
        when(block.getDrops(any(), any())).thenCallRealMethod();

        List<ItemStack> drops = block.getDrops(mock(BlockState.class), mock(LootParams.Builder.class));

        assertEquals(1, drops.size());
        assertTrue(drops.get(0).is(Items.STONE));
    }

    @Test
    void aDoubleSlabDropsBothSlabs()
    {
        PropSlabBlock block = mock(PropSlabBlock.class);
        when(block.asItem()).thenReturn(Items.STONE);
        when(block.getDrops(any(), any())).thenCallRealMethod();

        for (SlabType type : SlabType.values())
        {
            BlockState state = mock(BlockState.class);
            when(state.getValue(SlabBlock.TYPE)).thenReturn(type);

            List<ItemStack> drops = block.getDrops(state, mock(LootParams.Builder.class));

            assertEquals(1, drops.size());
            assertEquals(type == SlabType.DOUBLE ? 2 : 1, drops.get(0).getCount(), type.getSerializedName());
        }
    }

    private static AABB bounds(Direction facing)
    {
        return PropBlock.shape(HITBOX, facing).bounds();
    }
}
