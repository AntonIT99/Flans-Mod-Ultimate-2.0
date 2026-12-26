package com.flansmodultimate.network.client;

import com.flansmodultimate.client.jetpack.JetpackClient;
import com.flansmodultimate.network.IClientPacket;
import com.flansmodultimate.platform.network.PacketBuffer;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.NotNull;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/** Whether the jetpack of an entity that is no player thrusts, sent to everyone who sees it when that changes or it comes into view. */
@NoArgsConstructor
public class PacketMobJetpack implements IClientPacket
{
    private int entityId;
    private boolean thrusting;

    public PacketMobJetpack(int entityId, boolean thrusting)
    {
        this.entityId = entityId;
        this.thrusting = thrusting;
    }

    @Override
    public void encodeInto(PacketBuffer data)
    {
        data.writeInt(entityId);
        data.writeBoolean(thrusting);
    }

    @Override
    public void decodeInto(PacketBuffer data)
    {
        entityId = data.readInt();
        thrusting = data.readBoolean();
    }

    @Override
    public void handleClientSide(@NotNull Player player, @NotNull Level level)
    {
        JetpackClient.receive(level.getEntity(entityId), thrusting);
    }
}
