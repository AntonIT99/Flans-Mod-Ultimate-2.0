package com.flansmodultimate.network.client.driveable;

import com.flansmodultimate.hooks.ClientHooks;
import com.flansmodultimate.network.IClientPacket;
import com.flansmodultimate.platform.network.PacketBuffer;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.NotNull;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/**
 * The remote drone this player flew was lost or flew out of range, so its camera feed cuts to static, with the drone's
 * {@code RemoteDroneStaticSound}. The server decides why a flight ended; the static itself is purely visual.
 */
@NoArgsConstructor
public class PacketRemoteDroneFeedLost implements IClientPacket
{
    private static final int MAX_SOUND_LENGTH = 256;

    private String staticSound = "";

    public PacketRemoteDroneFeedLost(String staticSound)
    {
        this.staticSound = staticSound;
    }

    @Override
    public void encodeInto(PacketBuffer data)
    {
        data.writeUtf(staticSound, MAX_SOUND_LENGTH);
    }

    @Override
    public void decodeInto(PacketBuffer data)
    {
        staticSound = data.readUtf(MAX_SOUND_LENGTH);
    }

    @Override
    public void handleClientSide(@NotNull Player player, @NotNull Level level)
    {
        ClientHooks.RENDER.remoteDroneFeedLost(staticSound);
    }
}
