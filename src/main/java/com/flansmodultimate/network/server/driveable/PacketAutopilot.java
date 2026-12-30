package com.flansmodultimate.network.server.driveable;

import com.flansmodultimate.common.entity.Plane;
import com.flansmodultimate.common.entity.Seat;
import com.flansmodultimate.network.IServerPacket;
import com.flansmodultimate.platform.network.PacketBuffer;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.NotNull;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/** The autopilot key, pressed shortly or held, by whoever has the flight controls of the aircraft they sit in. */
@NoArgsConstructor
public class PacketAutopilot implements IServerPacket
{
    private boolean held;

    public PacketAutopilot(boolean held)
    {
        this.held = held;
    }

    @Override
    public void encodeInto(PacketBuffer data)
    {
        data.writeBoolean(held);
    }

    @Override
    public void decodeInto(PacketBuffer data)
    {
        held = data.readBoolean();
    }

    @Override
    public void handleServerSide(@NotNull ServerPlayer player, @NotNull ServerLevel level)
    {
        if (player.getVehicle() instanceof Seat seat && seat.getDriveable() instanceof Plane plane && plane.isMovementController(seat) && seat.getRiddenByEntity() == player)
            plane.pressAutopilotKey(player, held);
    }
}
