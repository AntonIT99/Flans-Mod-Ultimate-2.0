package com.wolffsmod.npcs.network;

import com.wolffsmod.npcs.services.NpcServices;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;

/** What a player chose in a service NPC's menu; the server checks whether it is still on offer. */
public record ServiceChoicePacket(int entityId, int action)
{
    public void write(FriendlyByteBuf buffer)
    {
        buffer.writeVarInt(entityId);
        buffer.writeVarInt(action);
    }

    public static ServiceChoicePacket read(FriendlyByteBuf buffer)
    {
        return new ServiceChoicePacket(buffer.readVarInt(), buffer.readVarInt());
    }

    public static void handle(ServiceChoicePacket packet, ServerPlayer player)
    {
        NpcServices.choose(player, packet.entityId, packet.action);
    }
}
