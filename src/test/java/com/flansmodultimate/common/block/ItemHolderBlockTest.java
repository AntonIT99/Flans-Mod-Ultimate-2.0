package com.flansmodultimate.common.block;

import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ItemHolderBlockTest
{
    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @Test
    void dropsItselfWithoutALootTable()
    {
        ItemHolderBlock block = mock(ItemHolderBlock.class);
        when(block.asItem()).thenReturn(Items.STONE);
        when(block.getDrops(any(), any())).thenCallRealMethod();

        List<ItemStack> drops = block.getDrops(mock(BlockState.class), mock(LootParams.Builder.class));

        assertEquals(1, drops.size());
        assertTrue(drops.get(0).is(Items.STONE));
        assertEquals(1, drops.get(0).getCount());
    }
}
