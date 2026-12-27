package com.flansmodultimate.common.item;

import com.flansmodultimate.common.driveables.TroopHold;
import com.flansmodultimate.common.entity.bot.BotOrder;
import com.flansmodultimate.common.entity.bot.BotRecruiter;
import com.flansmodultimate.common.teams.TeamsEraScope;
import com.flansmodultimate.common.types.InfoType;
import com.flansmodultimate.common.types.PlayerClass;
import com.flansmodultimate.common.types.Team;
import com.flansmodultimate.hooks.ClientHooks;
import com.flansmodultimate.platform.item.FlanItem;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Optional;

/**
 * Places soldiers of any player class, or a mixed squad of a team, so that a content pack needs no item for each of its soldiers.
 * Which ones is written on the stack as a {@link BotOrder}, picked on a screen that opens when it is used in the air, while
 * sneaking or without an order.
 */
public final class RecruitmentItem extends FlanItem
{
    private static final String TOOLTIP = "tooltip.flansmodultimate.recruitment.";
    private static final String MESSAGE = "message.flansmodultimate.recruitment.";

    public RecruitmentItem()
    {
        super(new Properties().stacksTo(1));
    }

    @Override
    @NotNull
    public InteractionResultHolder<ItemStack> use(@NotNull Level level, @NotNull Player player, @NotNull InteractionHand hand)
    {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide)
            ClientHooks.PLAYER.openRecruitment(player, stack, hand);
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    @NotNull
    public InteractionResult useOn(@NotNull UseOnContext context)
    {
        Player player = context.getPlayer();
        Optional<BotOrder> order = BotOrder.of(context.getItemInHand());
        if (player == null || player.isSecondaryUseActive() || order.isEmpty())
            return InteractionResult.PASS;
        if (!(context.getLevel() instanceof ServerLevel level) || !(player instanceof ServerPlayer placer))
            return InteractionResult.SUCCESS;

        BlockPos clicked = context.getClickedPos();
        BlockPos pos = level.getBlockState(clicked).getCollisionShape(level, clicked).isEmpty() ? clicked : clicked.relative(context.getClickedFace());
        Component problem = place(level, placer, order.get(), pos);
        if (problem != null)
        {
            placer.displayClientMessage(problem.copy().withStyle(ChatFormatting.RED), true);
            return InteractionResult.FAIL;
        }
        if (!placer.getAbilities().instabuild)
            context.getItemInHand().shrink(1);
        level.gameEvent(placer, GameEvent.ENTITY_PLACE, pos);
        return InteractionResult.CONSUME;
    }

    /** @return why no soldier was placed, or null when at least one was */
    @Nullable
    private static Component place(ServerLevel level, ServerPlayer placer, BotOrder order, BlockPos pos)
    {
        if (!order.isValid())
            return Component.translatable(MESSAGE + "unknown");
        if (order.independent() && level.getDifficulty() == Difficulty.PEACEFUL)
            return Component.translatable(MESSAGE + "peaceful");
        PlayerClass playerClass = order.resolveClass();
        List<InfoType> blocked = playerClass == null ? List.of() : TeamsEraScope.blockedTypes(placer, playerClass);
        if (playerClass != null && !blocked.isEmpty())
            return Component.translatable("message.flansmodultimate.teams.class_era_blocked", playerClass.getNameComponent(), TeamsEraScope.names(blocked));
        Team team = order.resolveTeam();
        if (order.isSquad() && team != null && BotRecruiter.candidates(team, placer).isEmpty())
            return Component.translatable(MESSAGE + "era_blocked", team.getDisplayComponent());

        int limit = BotOrder.MAX_SQUAD;
        // Survival players command no more soldiers than a troop transport lets them deploy.
        if (!placer.getAbilities().instabuild && !order.independent())
            limit = TroopHold.MAX_DEPLOYED_PER_PLAYER - TroopHold.countDeployed(level, placer);
        if (limit <= 0)
            return Component.translatable("message.flansmodultimate.troops.too_many", TroopHold.MAX_DEPLOYED_PER_PLAYER);
        return BotRecruiter.recruit(level, Vec3.atBottomCenterOf(pos), order, placer, limit) > 0 ? null : Component.translatable(MESSAGE + "no_room");
    }

    @Override
    protected void appendTooltip(@NotNull ItemStack stack, @NotNull HolderLookup.Provider registries, @NotNull List<Component> tooltip, @NotNull TooltipFlag flag)
    {
        Optional<BotOrder> written = BotOrder.of(stack);
        if (written.isEmpty())
        {
            tooltip.add(Component.translatable(TOOLTIP + "blank").withStyle(ChatFormatting.GRAY));
            return;
        }
        BotOrder order = written.get();
        if (!order.isValid())
            tooltip.add(Component.translatable(MESSAGE + "unknown").withStyle(ChatFormatting.RED));
        else
        {
            Team team = order.resolveTeam();
            PlayerClass playerClass = order.resolveClass();
            if (playerClass != null)
                tooltip.add(playerClass.getNameComponent().copy().withStyle(ChatFormatting.YELLOW));
            else
                tooltip.add(Component.translatable(TOOLTIP + "squad", order.squadSize()).withStyle(ChatFormatting.YELLOW));
            if (team != null)
                tooltip.add(team.getDisplayComponent().copy().withStyle(ChatFormatting.GRAY));
            tooltip.add(Component.translatable(TOOLTIP + (order.independent() ? "independent" : "yours"), order.skill().getDisplayName()).withStyle(ChatFormatting.GRAY));
        }
        tooltip.add(Component.translatable(TOOLTIP + "place").withStyle(ChatFormatting.DARK_GRAY));
        tooltip.add(Component.translatable(TOOLTIP + "change").withStyle(ChatFormatting.DARK_GRAY));
    }
}
