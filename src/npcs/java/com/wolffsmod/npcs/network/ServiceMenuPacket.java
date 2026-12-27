package com.wolffsmod.npcs.network;

import com.wolffsmod.npcs.platform.network.NpcPacketIO;
import com.wolffsmod.npcs.services.ServiceMenu;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/** Shows a player what a service NPC offers. */
public record ServiceMenuPacket(int entityId, ServiceMenu menu)
{
    public void write(FriendlyByteBuf buffer)
    {
        buffer.writeVarInt(entityId);
        NpcPacketIO.writeComponent(buffer, menu.title());
        NpcPacketIO.writeComponent(buffer, menu.hint());
        List<ServiceMenu.Row> rows = menu.rows().stream().limit(ServiceMenu.MAX_ROWS).toList();
        buffer.writeVarInt(rows.size());
        for (ServiceMenu.Row row : rows)
        {
            buffer.writeVarInt(row.action());
            NpcPacketIO.writeComponent(buffer, row.label());
            NpcPacketIO.writeComponent(buffer, row.price());
            NpcPacketIO.writeComponent(buffer, row.tooltip());
            buffer.writeBoolean(row.enabled());
        }
    }

    public static ServiceMenuPacket read(FriendlyByteBuf buffer)
    {
        int entityId = buffer.readVarInt();
        Component title = NpcPacketIO.readComponent(buffer);
        Component hint = NpcPacketIO.readComponent(buffer);
        int count = buffer.readVarInt();
        if (count < 0 || count > ServiceMenu.MAX_ROWS)
            throw new IllegalArgumentException("Too many service rows: " + count);
        List<ServiceMenu.Row> rows = new ArrayList<>(count);
        for (int index = 0; index < count; index++)
            rows.add(new ServiceMenu.Row(buffer.readVarInt(), NpcPacketIO.readComponent(buffer), NpcPacketIO.readComponent(buffer), NpcPacketIO.readComponent(buffer), buffer.readBoolean()));
        return new ServiceMenuPacket(entityId, new ServiceMenu(title, hint, rows));
    }
}
