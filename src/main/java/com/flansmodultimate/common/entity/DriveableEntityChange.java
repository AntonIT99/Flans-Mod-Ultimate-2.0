package com.flansmodultimate.common.entity;

import com.flansmodultimate.common.driveables.LegacyDriveableCoordinates;
import com.flansmodultimate.common.types.DriveableType;
import com.flansmodultimate.common.types.PlaneType;
import com.flansmodultimate.common.types.VehicleType;
import com.flansmodultimate.util.FlansLog;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.NotNull;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

/**
 * Replaces a saved driveable whose content pack has since moved its definition
 * to another kind, as a ship once defined as a plane and now as a vehicle. It
 * keeps its place, heading, damage, cargo and owner.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class DriveableEntityChange
{
    /** State that only means something to the kind of driveable, or to the seats and guns, that saved it. */
    private static final String[] KIND_STATE = {Driveable.NBT_MODE, Driveable.NBT_SEAT_AIMS, Driveable.NBT_TURRET_YAW, Driveable.NBT_TURRET_PITCH, Driveable.NBT_TIE_DOWN};

    /** @return whether this is the entity its type is played with */
    static boolean matches(@NotNull Driveable driveable, @NotNull DriveableType type)
    {
        if (type instanceof PlaneType)
            return driveable instanceof Plane;
        if (type instanceof VehicleType)
            return driveable instanceof Vehicle;
        return driveable instanceof Mecha;
    }

    /** Puts the entity the type is played with in the place of one saved for another kind. */
    static void replace(@NotNull Driveable saved, @NotNull ServerLevel level)
    {
        DriveableType type = saved.getConfigType();
        if (saved.isRemoved() || type == null || matches(saved, type))
            return;
        Driveable replacement = Driveable.create(level, type, saved.getX(), saved.getY(), saved.getZ(), saved.getYaw(), null, ItemStack.EMPTY);
        if (replacement == null)
            return;
        CompoundTag state = saved.saveWithoutId(new CompoundTag());
        convertState(state, saved instanceof Plane, replacement instanceof Plane);
        replacement.load(state);
        // Both share one id, which the level only gives out again once the saved entity is gone.
        saved.discard();
        if (level.addFreshEntity(replacement))
            FlansLog.log.info("Replaced a saved {} by the kind of driveable its content pack now defines", type.getShortName());
        else
            FlansLog.log.error("Could not replace the saved {} at {}", type.getShortName(), saved.blockPosition());
    }

    /** Planes are drawn facing the other way along their axis, so the angles change for the front to stay where it was. */
    static void convertState(@NotNull CompoundTag state, boolean fromPlane, boolean toPlane)
    {
        for (String key : KIND_STATE)
            state.remove(key);
        if (fromPlane == toPlane)
            return;
        float heading = LegacyDriveableCoordinates.renderedForwardYaw(state.getFloat(Driveable.NBT_YAW), fromPlane);
        state.putFloat(Driveable.NBT_YAW, Mth.wrapDegrees(LegacyDriveableCoordinates.driveableYawFromRenderedForward(heading, toPlane)));
        state.putFloat(Driveable.NBT_PITCH, -state.getFloat(Driveable.NBT_PITCH));
        state.putFloat(Driveable.NBT_ROLL, -state.getFloat(Driveable.NBT_ROLL));
    }
}
