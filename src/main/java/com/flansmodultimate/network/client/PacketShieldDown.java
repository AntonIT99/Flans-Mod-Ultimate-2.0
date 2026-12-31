package com.flansmodultimate.network.client;

import com.flansmodultimate.common.guns.DeflectorShields;
import com.flansmodultimate.network.IClientPacket;
import com.flansmodultimate.platform.network.PacketBuffer;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.NotNull;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/** The deflector shield of an entity broke down or is switched off for this many ticks, repeated until it is back; zero when it is. */
@NoArgsConstructor
public class PacketShieldDown implements IClientPacket
{
    private int entityId;
    private int ticks;

    public PacketShieldDown(int entityId, int ticks)
    {
        this.entityId = entityId;
        this.ticks = ticks;
    }

    @Override
    public void encodeInto(PacketBuffer data)
    {
        data.writeVarInt(entityId);
        data.writeVarInt(ticks);
    }

    @Override
    public void decodeInto(PacketBuffer data)
    {
        entityId = data.readVarInt();
        ticks = data.readVarInt();
    }

    @Override
    public void handleClientSide(@NotNull Player player, @NotNull Level level)
    {
        if (level.getEntity(entityId) instanceof LivingEntity wearer)
            DeflectorShields.applyClient(wearer, ticks);
    }
}
