package com.flansmodultimate.network.server.recruitment;

import com.flansmodultimate.common.entity.bot.BotOrder;
import com.flansmodultimate.common.entity.bot.BotSkill;
import com.flansmodultimate.common.item.RecruitmentItem;
import com.flansmodultimate.network.IServerPacket;
import com.flansmodultimate.platform.network.PacketBuffer;
import lombok.NoArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.NotNull;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;

/** The player wrote down which soldiers the recruitment orders in their hand place. */
@NoArgsConstructor
public class PacketRecruitmentOrder implements IServerPacket
{
    private InteractionHand hand = InteractionHand.MAIN_HAND;
    private BotOrder order = new BotOrder(StringUtils.EMPTY, StringUtils.EMPTY, StringUtils.EMPTY, BotSkill.REGULAR, 0, false);

    public PacketRecruitmentOrder(InteractionHand hand, BotOrder order)
    {
        this.hand = hand;
        this.order = order;
    }

    @Override
    public void encodeInto(PacketBuffer data)
    {
        data.writeEnum(hand);
        order.encode(data);
    }

    @Override
    public void decodeInto(PacketBuffer data)
    {
        hand = data.readEnum(InteractionHand.class);
        order = BotOrder.decode(data);
    }

    @Override
    public void handleServerSide(@NotNull ServerPlayer player, @NotNull ServerLevel level)
    {
        ItemStack stack = player.getItemInHand(hand);
        if (stack.getItem() instanceof RecruitmentItem && order.isValid())
            order.write(stack);
    }
}
