package com.flansmodultimate.network.server.abilities;

import com.flansmodultimate.common.abilities.AbilitySupport;
import com.flansmodultimate.network.IServerPacket;
import com.flansmodultimate.platform.network.PacketBuffer;
import lombok.NoArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.NotNull;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/** The player wants their abilities arranged differently, used at another level, raised or given up. */
@NoArgsConstructor
public class PacketAbilityEdit implements IServerPacket
{
    private AbilitySupport.Edit edit;
    private String ability = StringUtils.EMPTY;
    private int value;

    public PacketAbilityEdit(AbilitySupport.Edit edit, String ability, int value)
    {
        this.edit = edit;
        this.ability = ability;
        this.value = value;
    }

    @Override
    public void encodeInto(PacketBuffer data)
    {
        data.writeEnum(edit);
        data.writeUtf(ability);
        data.writeByte(value);
    }

    @Override
    public void decodeInto(PacketBuffer data)
    {
        edit = data.readEnum(AbilitySupport.Edit.class);
        ability = data.readUtf();
        value = data.readByte();
    }

    @Override
    public void handleServerSide(@NotNull ServerPlayer player, @NotNull ServerLevel level)
    {
        AbilitySupport.edit(player, edit, ability, value);
    }
}
