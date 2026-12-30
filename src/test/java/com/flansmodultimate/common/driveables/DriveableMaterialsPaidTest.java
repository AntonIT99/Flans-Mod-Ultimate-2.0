package com.flansmodultimate.common.driveables;

import com.flansmodultimate.common.types.VehicleType;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import com.flansmodultimate.platform.item.ItemStackData;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class DriveableMaterialsPaidTest
{
    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @Test
    void materialsTravelWithTheDriveable()
    {
        DriveableData crafted = data();
        crafted.setMaterialsPaid(List.of(new ItemStack(Items.IRON_INGOT, 6), new ItemStack(Items.NETHER_STAR), new ItemStack(Items.IRON_INGOT, 2)));

        DriveableData placed = data();
        placed.load(crafted.save(new CompoundTag()));
        List<ItemStack> paid = placed.getMaterialsPaid();
        assertEquals(2, paid.size());
        assertTrue(paid.get(0).is(Items.IRON_INGOT));
        assertEquals(8, paid.get(0).getCount());
        assertTrue(paid.get(1).is(Items.NETHER_STAR));
        assertEquals(1, paid.get(1).getCount());
    }

    @Test
    void largeAmountsStayInStacksThatCanBeSaved()
    {
        DriveableData crafted = data();
        crafted.setMaterialsPaid(List.of(new ItemStack(Items.IRON_INGOT, 100), new ItemStack(Items.IRON_INGOT, 100)));
        List<ItemStack> paid = crafted.getMaterialsPaid();
        assertTrue(paid.stream().allMatch(stack -> stack.getCount() <= stack.getMaxStackSize()));
        assertEquals(200, paid.stream().mapToInt(ItemStack::getCount).sum());
    }

    @Test
    void onlyCopiesAreHandedOut()
    {
        DriveableData crafted = data();
        ItemStack material = new ItemStack(Items.IRON_INGOT, 6);
        crafted.setMaterialsPaid(List.of(material));
        material.shrink(6);
        crafted.getMaterialsPaid().get(0).shrink(6);
        assertEquals(6, crafted.getMaterialsPaid().get(0).getCount());
    }

    @Test
    void nothingIsNotedForOneThatWasNotCrafted()
    {
        CompoundTag saved = data().save(new CompoundTag());
        assertFalse(saved.getCompound(DriveableData.NBT_DATA).contains("materials_paid"));
        DriveableData loaded = data();
        loaded.setMaterialsPaid(List.of(new ItemStack(Items.STICK)));
        loaded.load(saved);
        assertTrue(loaded.getMaterialsPaid().isEmpty());
    }

    private static DriveableData data()
    {
        VehicleType type = mock(VehicleType.class);
        when(type.getShortName()).thenReturn("ship");
        return new DriveableData(type, ItemStackData.builtInRegistries());
    }
}
