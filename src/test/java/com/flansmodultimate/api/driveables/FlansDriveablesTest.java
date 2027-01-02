package com.flansmodultimate.api.driveables;

import com.flansmodultimate.common.driveables.DriveableData;
import com.flansmodultimate.common.entity.Driveable;
import com.flansmodultimate.common.entity.Seat;
import com.flansmodultimate.common.entity.Wheel;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class FlansDriveablesTest
{
    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @Test
    void savedHyperdriveFuelChangesOnlyInADriveable()
    {
        CompoundTag data = new CompoundTag();
        data.putString("Engine", "any");
        CompoundTag saved = new CompoundTag();
        FlansDriveables.setSavedHyperdriveFuel(saved, 5F);
        assertTrue(saved.isEmpty());
        saved.put(DriveableData.NBT_DATA, data);
        FlansDriveables.setSavedHyperdriveFuel(saved, 5F);
        assertEquals(5F, saved.getCompound(DriveableData.NBT_DATA).getFloat(DriveableData.NBT_HYPERDRIVE_FUEL));
        FlansDriveables.setSavedHyperdriveFuel(saved, -1F);
        assertEquals(0F, saved.getCompound(DriveableData.NBT_DATA).getFloat(DriveableData.NBT_HYPERDRIVE_FUEL));
    }

    @Test
    void seatsAndWheelsBelongToADriveable()
    {
        assertTrue(FlansDriveables.isDriveablePart(mock(Seat.class)));
        assertTrue(FlansDriveables.isDriveablePart(mock(Wheel.class)));
        assertFalse(FlansDriveables.isDriveablePart(mock(Driveable.class)));
    }

    @Test
    void otherEntitiesHaveNothingOfADriveable()
    {
        Entity entity = mock(Entity.class);
        assertDoesNotThrow(() -> FlansDriveables.setFuelShare(entity, 1F));
        assertTrue(FlansDriveables.getInventory(entity).isEmpty());
        assertTrue(FlansDriveables.getAccessRamp(entity).isEmpty());
        assertTrue(FlansDriveables.watchControls(entity).isEmpty());
    }
}
