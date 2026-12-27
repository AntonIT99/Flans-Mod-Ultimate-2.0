package com.flansmodultimate.network.client.abilities;

import com.flansmodultimate.client.abilities.AbilityClient;
import com.flansmodultimate.common.abilities.AbilityEnergy;
import com.flansmodultimate.network.IClientPacket;
import com.flansmodultimate.platform.network.PacketBuffer;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.NotNull;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/** The energy and cooldowns of the player's abilities, sent after each use; the client counts them along in between. */
@NoArgsConstructor
public class PacketAbilityEnergy implements IClientPacket
{
    private CompoundTag energy;

    public PacketAbilityEnergy(AbilityEnergy energy)
    {
        this.energy = energy.save();
    }

    @Override
    public void encodeInto(PacketBuffer data)
    {
        data.writeNbt(energy);
    }

    @Override
    public void decodeInto(PacketBuffer data)
    {
        energy = data.readNbt();
    }

    @Override
    public void handleClientSide(@NotNull Player player, @NotNull Level level)
    {
        if (energy != null)
            AbilityClient.receive(player, AbilityEnergy.load(energy));
    }
}
