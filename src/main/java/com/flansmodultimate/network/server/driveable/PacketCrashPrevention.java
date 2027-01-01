package com.flansmodultimate.network.server.driveable;

import com.flansmodultimate.common.entity.Plane;
import com.flansmodultimate.common.entity.Seat;
import com.flansmodultimate.network.IServerPacket;
import com.flansmodultimate.platform.network.PacketBuffer;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.NotNull;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/** The key that switches the crash prevention of an aircraft off or on, by whoever has its flight controls. */
@NoArgsConstructor
public class PacketCrashPrevention implements IServerPacket
{
    @Override
    public void encodeInto(PacketBuffer data)
    {
        // The key says it all.
    }

    @Override
    public void decodeInto(PacketBuffer data)
    {
        // The key says it all.
    }

    @Override
    public void handleServerSide(@NotNull ServerPlayer player, @NotNull ServerLevel level)
    {
        if (player.getVehicle() instanceof Seat seat && seat.getDriveable() instanceof Plane plane && plane.isMovementController(seat) && seat.getRiddenByEntity() == player)
            plane.toggleCrashPrevention();
    }
}
