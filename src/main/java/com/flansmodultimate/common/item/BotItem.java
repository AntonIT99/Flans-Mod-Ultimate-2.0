package com.flansmodultimate.common.item;

import com.flansmodultimate.common.entity.bot.FlanBot;
import com.flansmodultimate.common.eras.EraEnforcement;
import com.flansmodultimate.common.types.BotType;
import com.flansmodultimate.platform.item.FlanItem;
import lombok.Getter;
import org.jetbrains.annotations.NotNull;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** Places the soldier of a content-pack bot type where it is used, fighting for the player who placed it. */
public class BotItem extends FlanItem implements IFlanItem<BotType>
{
    @Getter
    protected final BotType configType;

    public BotItem(BotType configType)
    {
        super(new Properties());
        this.configType = configType;
    }

    @Override
    @NotNull
    public InteractionResult useOn(@NotNull UseOnContext context)
    {
        Player player = context.getPlayer();
        if (player != null && EraEnforcement.refuses(player, configType))
            return InteractionResult.FAIL;
        if (!(context.getLevel() instanceof ServerLevel level))
            return InteractionResult.SUCCESS;

        BlockPos clicked = context.getClickedPos();
        BlockPos pos = level.getBlockState(clicked).getCollisionShape(level, clicked).isEmpty() ? clicked : clicked.relative(context.getClickedFace());
        FlanBot bot = FlanBot.place(level, configType, Vec3.atBottomCenterOf(pos), player);
        if (bot == null)
            return InteractionResult.FAIL;
        if (player == null || !player.getAbilities().instabuild)
            context.getItemInHand().shrink(1);
        level.gameEvent(player, GameEvent.ENTITY_PLACE, pos);
        return InteractionResult.CONSUME;
    }

    @Override
    protected void appendTooltip(@NotNull ItemStack stack, @NotNull HolderLookup.Provider registries, @NotNull List<Component> tooltip, @NotNull TooltipFlag flag)
    {
        appendContentPackNameAndItemDescription(stack, tooltip);
    }
}
