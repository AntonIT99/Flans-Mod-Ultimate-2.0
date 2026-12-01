package com.flansmodultimate.network.server.driveable;

import com.flansmodultimate.common.driveables.TroopHold;
import com.flansmodultimate.common.entity.Seat;
import com.flansmodultimate.network.IServerPacket;
import com.flansmodultimate.platform.network.PacketBuffer;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.NotNull;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/** The driver pressed or released the key that has the troop hold put its soldiers out, or take soldiers aboard. */
@NoArgsConstructor
public class PacketTroopOrder implements IServerPacket
{
    private TroopHold.Order order = TroopHold.Order.NONE;
    private boolean held;

    public PacketTroopOrder(TroopHold.Order order, boolean held)
    {
        this.order = order;
        this.held = held;
    }

    @Override
    public void encodeInto(PacketBuffer data)
    {
        data.writeByte(order.ordinal());
        data.writeBoolean(held);
    }

    @Override
    public void decodeInto(PacketBuffer data)
    {
        int ordinal = data.readByte();
        TroopHold.Order[] orders = TroopHold.Order.values();
        order = ordinal >= 0 && ordinal < orders.length ? orders[ordinal] : TroopHold.Order.NONE;
        held = data.readBoolean();
    }

    @Override
    public void handleServerSide(@NotNull ServerPlayer player, @NotNull ServerLevel level)
    {
        if (order != TroopHold.Order.NONE && player.getVehicle() instanceof Seat seat && seat.isDriverSeat() && seat.getDriveable() != null)
            seat.getDriveable().orderTroops(player, order, held);
    }
}
