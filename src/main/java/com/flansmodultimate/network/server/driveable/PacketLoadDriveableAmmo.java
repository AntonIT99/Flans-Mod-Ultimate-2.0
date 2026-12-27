package com.flansmodultimate.network.server.driveable;

import com.flansmodultimate.common.inventory.DriveableInventoryMenu;
import com.flansmodultimate.common.item.ShootableItem;
import com.flansmodultimate.network.IServerPacket;
import com.flansmodultimate.platform.network.PacketBuffer;
import lombok.AllArgsConstructor;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.NotNull;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/** A creative player's pick from the ammunition picker, for the weapon page the server has open for them. */
@NoArgsConstructor
@AllArgsConstructor
public class PacketLoadDriveableAmmo implements IServerPacket
{
    private int containerId;
    private ResourceLocation ammoItem;
    private int gunSlot;
    private boolean wholePage;

    @Override
    public void encodeInto(PacketBuffer data)
    {
        data.writeVarInt(containerId);
        data.writeResourceLocation(ammoItem);
        data.writeVarInt(gunSlot);
        data.writeBoolean(wholePage);
    }

    @Override
    public void decodeInto(PacketBuffer data)
    {
        containerId = data.readVarInt();
        ammoItem = data.readResourceLocation();
        gunSlot = data.readVarInt();
        wholePage = data.readBoolean();
    }

    @Override
    public void handleServerSide(@NotNull ServerPlayer player, @NotNull ServerLevel level)
    {
        if (player.containerMenu instanceof DriveableInventoryMenu menu && menu.containerId == containerId && BuiltInRegistries.ITEM.get(ammoItem) instanceof ShootableItem item)
            menu.loadPickedAmmo(player, item.getConfigType(), gunSlot, wholePage);
    }
}
