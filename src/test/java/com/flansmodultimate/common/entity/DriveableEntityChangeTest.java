package com.flansmodultimate.common.entity;

import com.flansmodultimate.common.driveables.LegacyDriveableCoordinates;
import org.junit.jupiter.api.Test;

import net.minecraft.nbt.CompoundTag;

import static org.junit.jupiter.api.Assertions.*;

class DriveableEntityChangeTest
{
    @Test
    void shipSavedAsPlaneKeepsItsHeadingAndTrim()
    {
        for (float yaw : new float[]{0F, 35F, 90F, 179F, -120F})
        {
            CompoundTag state = state(yaw, 4F, -3F);
            DriveableEntityChange.convertState(state, true, false);

            assertEquals(LegacyDriveableCoordinates.renderedForwardYaw(yaw, true), LegacyDriveableCoordinates.renderedForwardYaw(state.getFloat(Driveable.NBT_YAW), false), 0.001F);
            assertEquals(LegacyDriveableCoordinates.renderedForwardPitch(4F, true), LegacyDriveableCoordinates.renderedForwardPitch(state.getFloat(Driveable.NBT_PITCH), false), 0.001F);
            assertEquals(LegacyDriveableCoordinates.renderedViewRoll(-3F, true), LegacyDriveableCoordinates.renderedViewRoll(state.getFloat(Driveable.NBT_ROLL), false), 0.001F);
        }
    }

    @Test
    void keepsCargoButNotAimsOfTheOldSeats()
    {
        CompoundTag state = state(10F, 0F, 0F);
        state.putString(Driveable.NBT_TYPE, "ship");
        state.putIntArray(Driveable.NBT_SEAT_AIMS, new int[]{1, 2});
        state.putInt(Driveable.NBT_MODE, 1);
        DriveableEntityChange.convertState(state, false, false);

        assertEquals(10F, state.getFloat(Driveable.NBT_YAW));
        assertEquals("ship", state.getString(Driveable.NBT_TYPE));
        assertFalse(state.contains(Driveable.NBT_SEAT_AIMS));
        assertFalse(state.contains(Driveable.NBT_MODE));
    }

    private static CompoundTag state(float yaw, float pitch, float roll)
    {
        CompoundTag state = new CompoundTag();
        state.putFloat(Driveable.NBT_YAW, yaw);
        state.putFloat(Driveable.NBT_PITCH, pitch);
        state.putFloat(Driveable.NBT_ROLL, roll);
        return state;
    }
}
