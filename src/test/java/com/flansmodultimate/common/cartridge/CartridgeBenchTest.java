package com.flansmodultimate.common.cartridge;

import com.flansmodultimate.common.cartridge.CartridgeConversion.Unloading;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

class CartridgeBenchTest
{
    /** Stands in for a cartridge: an ordinary item that stacks to 64. */
    private static Item cartridge;

    private final Inventory inventory = new Inventory(mock(Player.class));

    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
        cartridge = Items.IRON_NUGGET;
    }

    @Test
    void unloadingTakesExactlyTheRoundsItReturns()
    {
        for (int items = 0; items <= 4; items++)
            for (int each = 0; each <= 7; each++)
                for (int room = 0; room <= 32; room++)
                    for (boolean all : new boolean[]{false, true})
                        checkUnloading(items, each, room, all);
    }

    private static void checkUnloading(int items, int each, int room, boolean all)
    {
        String message = items + "x" + each + " into " + room + (all ? ", all" : "");
        Unloading plan = CartridgeConversion.planUnloading(items, each, room, all);
        int given = plan.cartridges(each);
        int left = items - plan.emptied();
        assertTrue(given >= 0 && given <= room, message);
        assertTrue(left >= 0, message);
        if (plan.partialRounds() > 0)
            assertEquals(1, left, "a stack shares one round count: " + message);
        assertTrue(plan.partialRounds() <= each, message);
        assertEquals(items * each, given + left * each - plan.partialRounds(), message);
        if (all && room >= items * each)
            assertEquals(items * each, given, message);
        if (items == 1 && each > 0 && room > 0)
            assertEquals(Math.min(each, room), given, message);
    }

    @Test
    void fillingNeverUsesMoreCartridgesThanThereAreOrFit()
    {
        for (int items = 1; items <= 4; items++)
            for (int each = 0; each <= 10; each++)
                for (int cartridges = 0; cartridges <= 45; cartridges++)
                {
                    int added = CartridgeConversion.planFilling(items, each, 10, cartridges);
                    assertTrue(added >= 0 && added * items <= cartridges && each + added <= 10);
                }
        assertEquals(20, CartridgeConversion.planFilling(1, 10, 30, Integer.MAX_VALUE));
        assertEquals(0, CartridgeConversion.planFilling(3, 10, 30, 2), "a stack is filled evenly or not at all");
    }

    @Test
    void cartridgesArePaidFromTheInventoryBeforeTheBench()
    {
        inventory.setItem(3, new ItemStack(cartridge, 20));
        inventory.setItem(35, new ItemStack(cartridge, 15));
        inventory.setItem(Inventory.SLOT_OFFHAND, new ItemStack(cartridge, 64));
        ItemStack work = new ItemStack(cartridge, 10);
        assertEquals(35, CartridgeBench.count(inventory, new ItemStack(cartridge)), "the offhand is left alone");

        CartridgeBench.take(inventory, work, new ItemStack(cartridge), 38);
        assertEquals(0, CartridgeBench.count(inventory, new ItemStack(cartridge)));
        assertEquals(7, work.getCount());
        assertEquals(64, inventory.getItem(Inventory.SLOT_OFFHAND).getCount());
    }

    @Test
    void insertedItemsMergeAndTheRestIsKept()
    {
        for (int slot = 2; slot < Inventory.INVENTORY_SIZE; slot++)
            inventory.setItem(slot, new ItemStack(Items.STONE, 64));
        inventory.setItem(0, new ItemStack(cartridge, 60));
        assertEquals(68, CartridgeBench.room(inventory, new ItemStack(cartridge)));

        ItemStack items = new ItemStack(cartridge);
        items.setCount(150);
        CartridgeBench.insert(inventory, items);
        assertEquals(128, CartridgeBench.count(inventory, new ItemStack(cartridge)));
        assertEquals(82, items.getCount());
        assertEquals(64, inventory.getItem(0).getCount());
        assertEquals(64, inventory.getItem(1).getCount());
        assertTrue(inventory.getItem(Inventory.SLOT_OFFHAND).isEmpty());
        assertEquals(0, CartridgeBench.room(inventory, new ItemStack(cartridge)));
    }

    @Test
    void aFullStackHoldsWholeBatches()
    {
        for (EnumCartridge type : EnumCartridge.values())
            assertTrue(type.getBatchSize() > 0 && type.getBatchSize() <= 64, type.getKey());
    }
}
