package com.flansmodultimate.common.item;

import com.flansmodultimate.common.abilities.AbilitySupport;
import com.flansmodultimate.common.eras.EraEnforcement;
import com.flansmodultimate.common.item.tooltip.TooltipKeys;
import com.flansmodultimate.common.types.AbilityType;
import com.flansmodultimate.network.PacketHandler;
import com.flansmodultimate.network.client.abilities.PacketAbilityCast;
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
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;

/** Teaches its ability to whoever uses it, and is used up by that. */
public class AbilityItem extends FlanItem implements IFlanItem<AbilityType>
{
    @Getter
    protected final AbilityType configType;
    protected final String shortname;

    public AbilityItem(AbilityType configType)
    {
        super(new Properties().stacksTo(1));
        this.configType = configType;
        shortname = configType.getShortName();
    }

    @Override
    @NotNull
    public InteractionResultHolder<ItemStack> use(@NotNull Level level, @NotNull Player player, @NotNull InteractionHand hand)
    {
        ItemStack stack = player.getItemInHand(hand);
        if (EraEnforcement.refuses(player, configType))
            return InteractionResultHolder.fail(stack);
        if (player instanceof ServerPlayer serverPlayer)
        {
            if (!AbilitySupport.learn(serverPlayer, configType))
                return InteractionResultHolder.fail(stack);
            PacketHandler.sendToTracking(PacketAbilityCast.learned(player, configType), player);
            if (!player.getAbilities().instabuild)
                stack.shrink(1);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    protected void appendTooltip(@NotNull ItemStack stack, @NotNull HolderLookup.Provider registries, @NotNull List<Component> tooltipComponents, @NotNull TooltipFlag isAdvanced)
    {
        appendContentPackNameAndItemDescription(stack, tooltipComponents);
        tooltipComponents.add(IFlanItem.statLine(Component.translatable(configType.getKind().isTrained() ? TooltipKeys.ABILITY_SIDE : TooltipKeys.ABILITY_KIND), configType.getSideComponent().copy().withStyle(style -> style.withColor(configType.getSide().getColour()))));
        tooltipComponents.add(Component.translatable(TooltipKeys.ABILITY_LEARN).withStyle(ChatFormatting.DARK_AQUA));
    }
}
