package com.flansmodultimate.network.server.abilities;

import com.flansmodultimate.common.abilities.AbilityBooks;
import com.flansmodultimate.network.IServerPacket;
import com.flansmodultimate.platform.network.PacketBuffer;
import lombok.NoArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.NotNull;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;

/** The player chose the ability to learn from what they hold in the hand. */
@NoArgsConstructor
public class PacketAbilityBookChoice implements IServerPacket
{
    private InteractionHand hand = InteractionHand.MAIN_HAND;
    private String ability = StringUtils.EMPTY;

    public PacketAbilityBookChoice(InteractionHand hand, String ability)
    {
        this.hand = hand;
        this.ability = ability;
    }

    @Override
    public void encodeInto(PacketBuffer data)
    {
        data.writeEnum(hand);
        data.writeUtf(ability);
    }

    @Override
    public void decodeInto(PacketBuffer data)
    {
        hand = data.readEnum(InteractionHand.class);
        ability = data.readUtf();
    }

    @Override
    public void handleServerSide(@NotNull ServerPlayer player, @NotNull ServerLevel level)
    {
        AbilityBooks.choose(player, hand, ability);
    }
}
