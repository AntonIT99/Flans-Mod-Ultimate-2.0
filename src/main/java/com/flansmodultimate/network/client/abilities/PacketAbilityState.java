package com.flansmodultimate.network.client.abilities;

import com.flansmodultimate.client.abilities.AbilityClient;
import com.flansmodultimate.common.abilities.AbilityProgress;
import com.flansmodultimate.network.IClientPacket;
import com.flansmodultimate.platform.network.PacketBuffer;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.NotNull;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/** All a player needs to know about their own abilities: levels, slots, points and energy. Sent when any of it but the energy changes. */
@NoArgsConstructor
public class PacketAbilityState implements IClientPacket
{
    private CompoundTag progress;
    private boolean inRound;

    public PacketAbilityState(AbilityProgress progress, boolean inRound)
    {
        this.progress = progress.save();
        this.inRound = inRound;
    }

    @Override
    public void encodeInto(PacketBuffer data)
    {
        data.writeNbt(progress);
        data.writeBoolean(inRound);
    }

    @Override
    public void decodeInto(PacketBuffer data)
    {
        progress = data.readNbt();
        inRound = data.readBoolean();
    }

    @Override
    public void handleClientSide(@NotNull Player player, @NotNull Level level)
    {
        AbilityClient.receive(player, AbilityProgress.load(progress == null ? new CompoundTag() : progress), inRound);
    }
}
