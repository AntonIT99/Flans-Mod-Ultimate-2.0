package com.flansmodultimate.network;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import com.flansmodultimate.client.outside.OutsideScene;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ClientPacketDispatcher
{
    public static void dispatch(IClientPacket packet)
    {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        LocalPlayer player = mc.player;
        if (level != null && player != null && (packet.isSeenFromShips() || !OutsideScene.isActive()))
            packet.handleClientSide(player, level);
    }
}
