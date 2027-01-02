package com.flansmodultimate.common.driveables.weapons;

import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CargoAmmoLoaderTest
{
    @BeforeAll
    static void bootstrapRegistries() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    private static List<Integer> slots(Item round)
    {
        return round == Items.ARROW || round == Items.SPECTRAL_ARROW ? List.of(0, 1, 2, 3) : List.of();
    }

    private static boolean load(SimpleContainer weapons, SimpleContainer cargo)
    {
        return CargoAmmoLoader.loadSlot(weapons, cargo, CargoAmmoLoaderTest::slots);
    }

    @Test
    void oneSlotIsFilledAtATimeAndTheKindsAreMixed()
    {
        SimpleContainer weapons = new SimpleContainer(4);
        SimpleContainer cargo = new SimpleContainer(new ItemStack(Items.STICK, 9), new ItemStack(Items.ARROW, 64), new ItemStack(Items.ARROW, 64), new ItemStack(Items.ARROW, 64),
            new ItemStack(Items.SPECTRAL_ARROW, 64), new ItemStack(Items.SPECTRAL_ARROW, 64));
        for (int slot = 0; slot < 4; slot++)
        {
            assertTrue(load(weapons, cargo));
            assertEquals(slot + 1, 4 - (int) java.util.stream.IntStream.range(0, 4).filter(index -> weapons.getItem(index).isEmpty()).count());
        }
        assertEquals(128, weapons.countItem(Items.ARROW));
        assertEquals(128, weapons.countItem(Items.SPECTRAL_ARROW));
        assertFalse(load(weapons, cargo));
        assertEquals(64, cargo.countItem(Items.ARROW));
        assertEquals(9, cargo.countItem(Items.STICK));
    }

    @Test
    void aStartedSlotIsFilledUpBeforeAnEmptyOne()
    {
        SimpleContainer weapons = new SimpleContainer(4);
        weapons.setItem(2, new ItemStack(Items.ARROW, 60));
        SimpleContainer cargo = new SimpleContainer(new ItemStack(Items.ARROW, 10));
        assertTrue(load(weapons, cargo));
        assertEquals(64, weapons.getItem(2).getCount());
        assertTrue(load(weapons, cargo));
        assertEquals(6, weapons.getItem(0).getCount());
        assertFalse(load(weapons, cargo));
    }

    @Test
    void otherRoundsStayLoadedAndAnythingElseStaysInTheCargo()
    {
        SimpleContainer weapons = new SimpleContainer(new ItemStack(Items.ARROW, 64), new ItemStack(Items.ARROW, 64), new ItemStack(Items.ARROW, 64), new ItemStack(Items.ARROW, 64));
        SimpleContainer cargo = new SimpleContainer(new ItemStack(Items.SPECTRAL_ARROW, 64), new ItemStack(Items.STICK));
        assertFalse(load(weapons, cargo));
        assertEquals(64, cargo.countItem(Items.SPECTRAL_ARROW));
    }
}
