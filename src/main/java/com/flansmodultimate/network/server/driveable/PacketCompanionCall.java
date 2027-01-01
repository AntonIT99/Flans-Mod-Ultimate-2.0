package com.flansmodultimate.network.server.driveable;

import com.flansmodultimate.common.entity.Companions;
import com.flansmodultimate.network.IServerPacket;
import com.flansmodultimate.platform.network.PacketBuffer;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.NotNull;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/** The companion key, pressed by a player on foot. */
@NoArgsConstructor
public class PacketCompanionCall implements IServerPacket
{
    @Override
    public void encodeInto(PacketBuffer data)
    {
        // Who sent it says everything.
    }

    @Override
    public void decodeInto(PacketBuffer data)
    {
        // Who sent it says everything.
    }

    @Override
    public void handleServerSide(@NotNull ServerPlayer player, @NotNull ServerLevel level)
    {
        Companions.call(player);
    }
}
