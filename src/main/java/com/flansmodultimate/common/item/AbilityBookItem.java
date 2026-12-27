package com.flansmodultimate.common.item;

import com.flansmodultimate.common.abilities.AbilityBooks;
import com.flansmodultimate.common.eras.EraEnforcement;
import com.flansmodultimate.common.item.tooltip.TooltipKeys;
import com.flansmodultimate.common.types.AbilityBookType;
import com.flansmodultimate.common.types.AbilityType;
import com.flansmodultimate.hooks.ClientHooks;
import com.flansmodultimate.platform.item.FlanItem;
import lombok.Getter;
import org.jetbrains.annotations.NotNull;

import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;

/** Lets whoever uses it choose one of its abilities, and is used up by that. */
public class AbilityBookItem extends FlanItem implements IFlanItem<AbilityBookType>
{
    @Getter
    protected final AbilityBookType configType;

    public AbilityBookItem(AbilityBookType configType)
    {
        super(new Properties().stacksTo(1).rarity(Rarity.RARE));
        this.configType = configType;
    }

    @Override
    @NotNull
    public InteractionResultHolder<ItemStack> use(@NotNull Level level, @NotNull Player player, @NotNull InteractionHand hand)
    {
        ItemStack stack = player.getItemInHand(hand);
        if (EraEnforcement.refuses(player, configType) || configType.getOffered().isEmpty())
            return InteractionResultHolder.fail(stack);
        if (player instanceof ServerPlayer serverPlayer)
            AbilityBooks.use(serverPlayer, configType, stack);
        else
            ClientHooks.PLAYER.chooseFromAbilityBook(player, configType, hand);
        return InteractionResultHolder.consume(stack);
    }

    @Override
    protected void appendTooltip(@NotNull ItemStack stack, @NotNull HolderLookup.Provider registries, @NotNull List<Component> tooltipComponents, @NotNull TooltipFlag isAdvanced)
    {
        appendContentPackNameAndItemDescription(stack, tooltipComponents);
        tooltipComponents.add(IFlanItem.statLine(Component.translatable(TooltipKeys.ABILITY_SIDE), configType.getSideComponent().copy().withStyle(style -> style.withColor(configType.getSide().getColour()))));
        tooltipComponents.add(Component.translatable(TooltipKeys.ABILITY_BOOK_LEARN).withStyle(ChatFormatting.DARK_AQUA));
        for (AbilityType type : configType.getOffered())
            tooltipComponents.add(Component.literal(" ").append(type.getNameComponent()).withStyle(style -> style.withColor(type.getSide().getColour())));
        if (configType.getSparePoints() > 0)
            tooltipComponents.add(Component.translatable(TooltipKeys.ABILITY_BOOK_SPARE, configType.getSparePoints()).withStyle(ChatFormatting.DARK_GRAY));
    }
}
