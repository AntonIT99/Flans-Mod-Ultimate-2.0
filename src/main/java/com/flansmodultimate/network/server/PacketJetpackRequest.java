package com.flansmodultimate.network.server;

import com.flansmodultimate.common.entity.JetpackSupport;
import com.flansmodultimate.network.IServerPacket;
import com.flansmodultimate.platform.network.PacketBuffer;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.NotNull;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/** The wearer of a jetpack asks the server to thrust or to stop; the server decides and answers. */
@NoArgsConstructor
public class PacketJetpackRequest implements IServerPacket
{
    private boolean thrust;

    public PacketJetpackRequest(boolean thrust)
    {
        this.thrust = thrust;
    }

    @Override
    public void encodeInto(PacketBuffer data)
    {
        data.writeBoolean(thrust);
    }

    @Override
    public void decodeInto(PacketBuffer data)
    {
        thrust = data.readBoolean();
    }

    @Override
    public void handleServerSide(@NotNull ServerPlayer player, @NotNull ServerLevel level)
    {
        JetpackSupport.request(player, thrust);
    }
}
