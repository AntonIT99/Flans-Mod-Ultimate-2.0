package com.flansmodultimate.client;

import com.flansmodultimate.config.ModClientConfig;
import com.flansmodultimate.network.PacketHandler;
import com.flansmodultimate.network.server.teams.PacketClassSkinPreference;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.client.Minecraft;

/** Sends the player's own choice to wear the skin of their class to the server, which shows it to everyone. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ClassSkinPreferenceSync
{
    public static void sendToServer()
    {
        ModClientConfig config = ModClientConfig.get();
        // The client config is baked before the game exists, and there is nothing to tell while not connected
        if (config == null || Minecraft.getInstance().getConnection() == null)
            return;

        PacketHandler.sendToServer(new PacketClassSkinPreference(config.wearClassSkin));
    }
}
