package com.flansmodultimate.network.server.driveable;

import com.flansmodultimate.common.driveables.CentralGunControl;
import com.flansmodultimate.common.entity.Driveable;
import com.flansmodultimate.network.IServerPacket;
import com.flansmodultimate.platform.network.PacketBuffer;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.NotNull;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/**
 * The player at the controls pressed or released the key that fires the empty gun seats, or pressed the one that locks the
 * passenger seats. It names the driveable, as a remote drone's pilot does not sit in theirs.
 */
@NoArgsConstructor
public class PacketCentralGunOrder implements IServerPacket
{
    private int driveableId;
    private CentralGunControl.Order order = CentralGunControl.Order.NONE;
    private boolean held;

    public PacketCentralGunOrder(int driveableId, CentralGunControl.Order order, boolean held)
    {
        this.driveableId = driveableId;
        this.order = order;
        this.held = held;
    }

    @Override
    public void encodeInto(PacketBuffer data)
    {
        data.writeInt(driveableId);
        data.writeByte(order.ordinal());
        data.writeBoolean(held);
    }

    @Override
    public void decodeInto(PacketBuffer data)
    {
        driveableId = data.readInt();
        int ordinal = data.readByte();
        CentralGunControl.Order[] orders = CentralGunControl.Order.values();
        order = ordinal >= 0 && ordinal < orders.length ? orders[ordinal] : CentralGunControl.Order.NONE;
        held = data.readBoolean();
    }

    @Override
    public void handleServerSide(@NotNull ServerPlayer player, @NotNull ServerLevel level)
    {
        if (level.getEntity(driveableId) instanceof Driveable driveable)
            driveable.orderCentralGuns(player, order, held);
    }
}
