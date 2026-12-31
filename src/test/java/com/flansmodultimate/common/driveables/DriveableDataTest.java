package com.flansmodultimate.common.driveables;

import com.flansmodultimate.common.driveables.collision.CollisionBox;
import com.flansmodultimate.common.item.IPaintableItem;
import com.flansmodultimate.common.types.VehicleType;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import com.flansmodultimate.platform.item.ItemStackData;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class DriveableDataTest
{
    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @Test
    void aNewDriveableItemLoadsWholeFullAndPainted()
    {
        CollisionBox hull = mock(CollisionBox.class);
        when(hull.getHealth()).thenReturn(400F);
        VehicleType type = mock(VehicleType.class);
        when(type.getShortName()).thenReturn("ship");
        when(type.getHealth()).thenReturn(Map.of(EnumDriveablePart.CORE, hull));
        when(type.getCrewComplements()).thenReturn(Map.of(EnumDriveablePart.CORE, 20));
        when(type.getFuelTankSize()).thenReturn(1000);
        when(type.getHyperdriveTankSize()).thenReturn(500);
        when(type.getTroopType()).thenReturn("trooper");
        when(type.getTroopCapacity()).thenReturn(12);
        when(type.getNumCargoSlots()).thenReturn(9);

        ItemStack stack = new ItemStack(Items.STICK);
        ItemStackData.update(stack, tag -> tag.putInt(IPaintableItem.NBT_PAINTJOB_ID, 3));
        DriveableData loaded = DriveableData.fromStack(type, DriveableData.fillUpNew(type, stack), ItemStackData.builtInRegistries());

        DriveableData expected = new DriveableData(type, ItemStackData.builtInRegistries());
        expected.setFuelInTank(1000F);
        expected.setHyperdriveFuel(500F);
        expected.setPaintjobID(3);
        assertEquals(expected.save(new CompoundTag()), loaded.save(new CompoundTag()));
        assertEquals(400F, loaded.getPart(EnumDriveablePart.CORE).getHealth());
        assertEquals(1000F, loaded.getFuelInTank());
        assertEquals(12, loaded.getStockTroops());
    }

    @Test
    void migratesPilotFirstAmmoSlotsToLegacyPassengerFirstOrder()
    {
        assertEquals(2, DriveableData.remapPilotFirstAmmoIndex(0, 2, 2));
        assertEquals(3, DriveableData.remapPilotFirstAmmoIndex(1, 2, 2));
        assertEquals(0, DriveableData.remapPilotFirstAmmoIndex(2, 2, 2));
        assertEquals(1, DriveableData.remapPilotFirstAmmoIndex(3, 2, 2));
        assertEquals(2, DriveableData.remapPilotFirstAmmoIndex(0, 1, 2));
        assertEquals(0, DriveableData.remapPilotFirstAmmoIndex(1, 1, 2));
        assertEquals(1, DriveableData.remapPilotFirstAmmoIndex(2, 1, 2));
    }

    @Test
    void rejectsInvalidHistoricalAmmoIndices()
    {
        assertEquals(-1, DriveableData.remapPilotFirstAmmoIndex(-1, 2, 2));
        assertEquals(-1, DriveableData.remapPilotFirstAmmoIndex(4, 2, 2));
    }
}
