package com.flansmodultimate.network.client.outside;

import com.flansmodultimate.client.outside.OutsideScene;
import com.flansmodultimate.network.IClientPacket;
import com.flansmodultimate.platform.network.PacketBuffer;
import lombok.AllArgsConstructor;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.NotNull;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.List;

/** What the players around a ship have been sent within one tick, for somebody in its rooms. */
@NoArgsConstructor
@AllArgsConstructor
public class PacketOutsideEvents implements IClientPacket
{
    private List<byte[]> packets = List.of();

    @Override
    public void encodeInto(PacketBuffer data)
    {
        data.writeVarInt(packets.size());
        packets.forEach(data::writeByteArray);
    }

    @Override
    public void decodeInto(PacketBuffer data)
    {
        int count = data.readVarInt();
        List<byte[]> read = new ArrayList<>();
        for (int i = 0; i < count; i++)
            read.add(data.readByteArray());
        packets = read;
    }

    @Override
    public void handleClientSide(@NotNull Player player, @NotNull Level level)
    {
        OutsideScene.receive(packets);
    }
}
