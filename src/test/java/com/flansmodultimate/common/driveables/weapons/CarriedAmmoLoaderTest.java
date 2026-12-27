package com.flansmodultimate.common.driveables.weapons;

import com.flansmodultimate.common.item.ShootableItem;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import com.flansmodultimate.platform.item.ItemStackData;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mockStatic;

class CarriedAmmoLoaderTest
{
    private static final String ROUNDS = "rounds";

    @BeforeAll
    static void bootstrapRegistries() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @Test
    void slotsShareWhatIsCarriedAndNothingIsMadeUp()
    {
        SimpleContainer weapons = new SimpleContainer(3);
        SimpleContainer carrier = new SimpleContainer(new ItemStack(Items.ARROW, 2), new ItemStack(Items.STICK, 5), new ItemStack(Items.ARROW, 3));

        assertTrue(CarriedAmmoLoader.load(weapons, List.of(0, 1, 2), carrier, Items.ARROW).isEmpty());
        assertEquals(List.of(2, 2, 1), List.of(weapons.getItem(0).getCount(), weapons.getItem(1).getCount(), weapons.getItem(2).getCount()));
        assertEquals(0, CarriedAmmoLoader.count(carrier, Items.ARROW));
        assertEquals(5, carrier.getItem(1).getCount());
    }

    @Test
    void otherRoundsAreHandedBackAndASlotStaysAsItIsWithoutCarriedRounds()
    {
        SimpleContainer weapons = new SimpleContainer(new ItemStack(Items.STICK, 4), new ItemStack(Items.STICK, 7));
        SimpleContainer carrier = new SimpleContainer(new ItemStack(Items.ARROW));

        List<ItemStack> displaced = CarriedAmmoLoader.load(weapons, List.of(0, 1), carrier, Items.ARROW);
        assertEquals(1, displaced.size());
        assertEquals(4, displaced.get(0).getCount());
        assertTrue(weapons.getItem(0).is(Items.ARROW));
        assertEquals(7, weapons.getItem(1).getCount());
    }

    @Test
    void aLoadedSlotIsToppedUpToItsLimit()
    {
        SimpleContainer weapons = new SimpleContainer(new ItemStack(Items.ARROW, 60));
        SimpleContainer carrier = new SimpleContainer(new ItemStack(Items.ARROW, 10));

        assertTrue(CarriedAmmoLoader.load(weapons, List.of(0), carrier, Items.ARROW).isEmpty());
        assertEquals(64, weapons.getItem(0).getCount());
        assertEquals(6, carrier.getItem(0).getCount());
    }

    @Test
    void theFullestMagazineIsLoadedAndOnlyExchangedForAFullerOne()
    {
        try (var items = mockStatic(ShootableItem.class))
        {
            items.when(() -> ShootableItem.getTotalRounds(any())).thenAnswer(call -> ItemStackData.copy(call.getArgument(0)).getInt(ROUNDS));
            SimpleContainer weapons = new SimpleContainer(magazine(10));
            SimpleContainer carrier = new SimpleContainer(magazine(5), magazine(30), magazine(20));

            List<ItemStack> displaced = CarriedAmmoLoader.load(weapons, List.of(0), carrier, Items.IRON_SWORD);
            assertEquals(10, rounds(displaced.get(0)));
            assertEquals(30, rounds(weapons.getItem(0)));

            assertTrue(CarriedAmmoLoader.load(weapons, List.of(0), carrier, Items.IRON_SWORD).isEmpty());
            assertEquals(30, rounds(weapons.getItem(0)));
            assertEquals(2, CarriedAmmoLoader.count(carrier, Items.IRON_SWORD));
        }
    }

    @Test
    void theOffhandDoesNotCount()
    {
        SimpleContainer carrier = new SimpleContainer(Inventory.SLOT_OFFHAND + 1);
        carrier.setItem(Inventory.SLOT_OFFHAND, new ItemStack(Items.ARROW, 5));
        assertEquals(0, CarriedAmmoLoader.count(carrier, Items.ARROW));
    }

    private static ItemStack magazine(int rounds)
    {
        ItemStack stack = new ItemStack(Items.IRON_SWORD);
        ItemStackData.update(stack, tag -> tag.putInt(ROUNDS, rounds));
        return stack;
    }

    private static int rounds(ItemStack stack)
    {
        return ItemStackData.copy(stack).getInt(ROUNDS);
    }
}
