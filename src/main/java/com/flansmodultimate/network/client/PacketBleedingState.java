package com.flansmodultimate.network.client;

import com.flansmodultimate.common.PlayerData;
import com.flansmodultimate.common.medicine.BleedingState;
import com.flansmodultimate.network.IClientPacket;
import com.flansmodultimate.platform.network.PacketBuffer;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.NotNull;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/** Tells a player how much blood they have left and how badly they bleed. */
@NoArgsConstructor
public class PacketBleedingState implements IClientPacket
{
    private float blood;
    private BleedingState.Severity severity;

    public PacketBleedingState(float blood, BleedingState.Severity severity)
    {
        this.blood = blood;
        this.severity = severity;
    }

    @Override
    public void encodeInto(PacketBuffer data)
    {
        data.writeFloat(blood);
        data.writeEnum(severity);
    }

    @Override
    public void decodeInto(PacketBuffer data)
    {
        blood = data.readFloat();
        severity = data.readEnum(BleedingState.Severity.class);
    }

    @Override
    public void handleClientSide(@NotNull Player player, @NotNull Level level)
    {
        PlayerData.getInstance(player).getBleeding().show(blood, severity);
    }
}
