package com.flansmodultimate.network.server.abilities;

import com.flansmodultimate.common.abilities.AbilitySupport;
import com.flansmodultimate.network.IServerPacket;
import com.flansmodultimate.platform.network.PacketBuffer;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.NotNull;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/** The player pressed or released the key of an ability slot. */
@NoArgsConstructor
public class PacketAbilityUse implements IServerPacket
{
    private int slot;
    private boolean pressed;

    public PacketAbilityUse(int slot, boolean pressed)
    {
        this.slot = slot;
        this.pressed = pressed;
    }

    @Override
    public void encodeInto(PacketBuffer data)
    {
        data.writeByte(slot);
        data.writeBoolean(pressed);
    }

    @Override
    public void decodeInto(PacketBuffer data)
    {
        slot = data.readByte();
        pressed = data.readBoolean();
    }

    @Override
    public void handleServerSide(@NotNull ServerPlayer player, @NotNull ServerLevel level)
    {
        AbilitySupport.key(player, slot, pressed);
    }
}
