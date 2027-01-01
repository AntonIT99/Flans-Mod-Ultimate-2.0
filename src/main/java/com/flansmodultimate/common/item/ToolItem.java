package com.flansmodultimate.common.item;

import com.flansmodultimate.api.parts.FlansRepairs;
import com.flansmodultimate.common.FlanParticles;
import com.flansmodultimate.common.PlayerData;
import com.flansmodultimate.common.driveables.RemoteDroneLink;
import com.flansmodultimate.common.driveables.RepairToolFeedback;
import com.flansmodultimate.common.driveables.collision.DriveableSearch;
import com.flansmodultimate.common.entity.*;
import com.flansmodultimate.common.item.tooltip.TooltipKeys;
import com.flansmodultimate.common.medicine.Bleeding;
import com.flansmodultimate.common.raytracing.hits.BulletHit;
import com.flansmodultimate.common.types.ToolType;
import com.flansmodultimate.network.PacketHandler;
import com.flansmodultimate.network.client.effects.PacketFlak;
import com.flansmodultimate.platform.item.FlanItem;
import com.flansmodultimate.platform.item.ItemStackData;
import com.flansmodultimate.common.eras.EraEnforcement;
import lombok.Getter;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.*;

import java.util.List;
import java.util.UUID;

public class ToolItem extends FlanItem implements IFlanItem<ToolType>
{
    private static final int MEDICINE_COOLDOWN_TICKS = 20;
    public static final String NBT_KEY_STRING = "key";

    @Getter
    protected final ToolType configType;
    protected final String shortname;

    public ToolItem(ToolType configType)
    {
        super(createProperties(configType));
        this.configType = configType;
        shortname = configType.getShortName();
    }

    private static Properties createProperties(ToolType type)
    {
        Properties properties = new Properties().stacksTo(1);
        if (type.getToolLife() > 0)
            properties.durability(type.getToolLife());
        return properties;
    }

    @Override
    protected void appendTooltip(@NotNull ItemStack stack, @NotNull HolderLookup.Provider registries, @NotNull List<Component> tooltipComponents, @NotNull TooltipFlag isAdvanced)
    {
        appendContentPackNameAndItemDescription(stack, tooltipComponents);

        CompoundTag tag = ItemStackData.copy(stack);
        if (tag.contains(NBT_KEY_STRING))
        {
            tooltipComponents.add(Component.literal(tag.getString(NBT_KEY_STRING)).withStyle(ChatFormatting.AQUA));
        }

        if (configType.isHealDriveables())
        {
            tooltipComponents.add(IFlanItem.statLine(Component.translatable(TooltipKeys.REPAIR_AMOUNT), String.valueOf(configType.getHealAmount())));
            appendUses(stack, tooltipComponents);
        }
        else if (configType.isMedical())
        {
            appendMedicalUse(tooltipComponents);
            appendUses(stack, tooltipComponents);
        }
    }

    private void appendUses(ItemStack stack, List<Component> tooltipComponents)
    {
        if (hasFiniteUses())
            tooltipComponents.add(IFlanItem.statLine(Component.translatable(TooltipKeys.TOOL_USES), (configType.getToolLife() - stack.getDamageValue()) + " / " + configType.getToolLife()));
        else
            tooltipComponents.add(IFlanItem.statLine(Component.translatable(TooltipKeys.TOOL_USES), Component.translatable(TooltipKeys.TOOL_USES_UNLIMITED)));
    }

    private void appendMedicalUse(List<Component> tooltipComponents)
    {
        String treatment = null;
        if (configType.isSurgery())
            treatment = TooltipKeys.TREATS_ALL_BLEEDING;
        else if (configType.isSuperBandAid())
            treatment = TooltipKeys.TREATS_HEAVY_BLEEDING;
        else if (configType.isBandAid())
            treatment = TooltipKeys.TREATS_LIGHT_BLEEDING;
        if (treatment != null)
            tooltipComponents.add(Component.translatable(treatment).withStyle(ChatFormatting.GRAY));
        if (configType.isTransfusion())
            tooltipComponents.add(Component.translatable(TooltipKeys.GIVES_BLOOD, configType.getHealAmount()).withStyle(ChatFormatting.GRAY));
        if (configType.isNeedle())
            tooltipComponents.add(Component.translatable(TooltipKeys.DRAWS_BLOOD, configType.getHealAmount()).withStyle(ChatFormatting.GRAY));
    }

    /** Whether a stack is a driveable repair tool, whose use must not be swallowed by entering a seat. */
    public static boolean isRepairTool(ItemStack stack)
    {
        return stack.getItem() instanceof ToolItem tool && tool.getConfigType().isHealDriveables();
    }

    /** Checks both hands: a PASS from the main hand makes vanilla retry the interaction with the off hand. */
    public static boolean isHoldingRepairTool(Player player)
    {
        return isRepairTool(player.getMainHandItem()) || isRepairTool(player.getOffhandItem());
    }

    @Override
    @NotNull
    public InteractionResultHolder<ItemStack> use(@NotNull Level level, Player player, @NotNull InteractionHand hand)
    {
        ItemStack stack = player.getItemInHand(hand);
        if (EraEnforcement.refuses(player, configType))
            return InteractionResultHolder.fail(stack);

        if (configType.getFoodness() > 0)
            return super.use(level, player, hand);

        if (isDepleted(stack) || player.getCooldowns().isOnCooldown(this))
            return InteractionResultHolder.fail(stack);

        // Parachute
        if (configType.isParachute())
        {
            if (level.isClientSide)
                return InteractionResultHolder.success(stack);

            if (Parachute.spawnAndMount(level, player, configType) != null)
            {
                consumeUse(stack, player);
                return InteractionResultHolder.consume(stack);
            }
            return InteractionResultHolder.fail(stack);
        }

        // Remote detonator
        if (configType.isRemote())
            return doDetonateRemoteExplosives(level, player, stack);

        Vec3 start = player.getEyePosition();
        Vec3 dir = player.getViewVector(1.0f);
        double reach = 5.0;
        Vec3 end = start.add(dir.scale(reach));

        if (configType.isRemoteDroneController())
            return useRemoteDroneController(level, player, hand, stack, start, end);

        // Heal driveables
        if (configType.isHealDriveables())
            return level.isClientSide ? InteractionResultHolder.success(stack) : doRepairDriveable(level, player, stack, start, end);

        // Treat wounds; a tool that also heals does both below
        if (configType.isMedical() && !configType.isHealPlayers())
            return useMedicine(level, player, stack, start, end);

        // Heal players
        if (configType.isHealPlayers())
            return healTarget(level, player, stack, start, end);

        // Vehicle key binding / access check
        if (configType.isKey())
        {
            if (level.isClientSide)
                return InteractionResultHolder.success(stack);

            Driveable driveable = pickDriveableTarget(level, player, start, end);
            if (driveable != null && driveable.bindOrCheckKey(player, stack))
            {
                consumeUse(stack, player);
                return InteractionResultHolder.consume(stack);
            }
            return InteractionResultHolder.pass(stack);
        }

        return InteractionResultHolder.pass(stack);
    }

    private InteractionResultHolder<ItemStack> healTarget(Level level, Player player, ItemStack stack, Vec3 start, Vec3 end)
    {
        if (level.isClientSide)
            return InteractionResultHolder.pass(stack);
        LivingEntity target = pickLivingTarget(level, player, start, end);
        ToolHealing.apply(configType, target);
        if (configType.isMedical() && player instanceof ServerPlayer user && target instanceof Player patient)
            Bleeding.use(user, patient, configType);
        spawnHealParticles(level, target);
        consumeUse(stack, player);
        return InteractionResultHolder.consume(stack);
    }

    /** Labjac medicine: treats the player aimed at, or else the user. A use is only spent when it helped. */
    protected InteractionResultHolder<ItemStack> useMedicine(Level level, Player player, ItemStack stack, Vec3 start, Vec3 end)
    {
        if (level.isClientSide || !(player instanceof ServerPlayer user))
            return InteractionResultHolder.pass(stack);
        Player patient = !configType.isNeedle() && pickLivingTarget(level, player, start, end) instanceof Player other ? other : player;
        if (!Bleeding.use(user, patient, configType))
            return InteractionResultHolder.fail(stack);
        if (!configType.isNeedle())
            spawnHealParticles(level, patient);
        // A held button uses an item every four ticks, which would draw blood twice before the player lets go.
        player.getCooldowns().addCooldown(this, MEDICINE_COOLDOWN_TICKS);
        consumeUse(stack, player);
        return InteractionResultHolder.consume(stack);
    }

    /**
     * Labjac drone controller: aimed at a remote drone within reach it links to it, otherwise it starts flying the linked one, which
     * goes on while the controller stays in the main hand.
     */
    protected InteractionResultHolder<ItemStack> useRemoteDroneController(Level level, Player player, InteractionHand hand, ItemStack stack, Vec3 start, Vec3 end)
    {
        if (hand != InteractionHand.MAIN_HAND)
            return InteractionResultHolder.pass(stack);
        if (level.isClientSide || !(player instanceof ServerPlayer serverPlayer) || !(level instanceof ServerLevel serverLevel))
            return InteractionResultHolder.success(stack);
        if (pickDriveableTarget(level, player, start, end) instanceof Plane target && target.isRemoteDrone())
        {
            target.interactWithController(player, stack);
            return InteractionResultHolder.consume(stack);
        }
        UUID drone = RemoteDroneLink.linkedDrone(stack);
        RemoteDroneLink.Outcome outcome;
        if (drone == null)
            outcome = RemoteDroneLink.Outcome.NOT_LINKED;
        else if (serverLevel.getEntity(drone) instanceof Plane plane)
            outcome = plane.startRemoteFlight(serverPlayer, stack);
        else
            outcome = RemoteDroneLink.Outcome.NO_SIGNAL;
        player.displayClientMessage(Component.translatable(outcome.translationKey()), true);
        return outcome == RemoteDroneLink.Outcome.STARTED ? InteractionResultHolder.consume(stack) : InteractionResultHolder.fail(stack);
    }

    protected InteractionResultHolder<ItemStack> doRepairDriveable(Level level, Player player, ItemStack stack, Vec3 start, Vec3 end)
    {
        Entity driveable = FlansRepairs.toolTarget(player, start, end).orElseGet(() -> pickDriveableTarget(level, player, start, end));
        if (driveable == null)
            return InteractionResultHolder.pass(stack);
        List<RepairToolFeedback.PartHealth> before = RepairToolFeedback.parts(driveable);
        if (!FlansRepairs.useTool(player, driveable, stack))
            return InteractionResultHolder.pass(stack);
        if (player instanceof ServerPlayer serverPlayer)
            RepairToolFeedback.show(serverPlayer, driveable, before, start, end);
        return InteractionResultHolder.consume(stack);
    }

    protected void spawnHealParticles(Level level, LivingEntity target)
    {
        Vec3 particlePos = target.position();
        PacketHandler.sendToAllAround(new PacketFlak(particlePos, 5, FlanParticles.HEART), particlePos, 50.0D, level.dimension());
    }

    protected InteractionResultHolder<ItemStack> doDetonateRemoteExplosives(Level level, Player player, ItemStack stack)
    {
        if (level.isClientSide)
            return InteractionResultHolder.pass(stack);

        PlayerData data = PlayerData.getInstance(player);
        if (data.getRemoteExplosives().isEmpty())
            return InteractionResultHolder.pass(stack);

        List<Grenade> remotes = data.getRemoteExplosives();
        for (Grenade g : remotes)
            g.detonate(level);
        remotes.removeIf(Grenade::isDetonated);

        if (!player.getAbilities().instabuild && configType.getToolLife() > 0)
            stack.setDamageValue(stack.getDamageValue() + 1);

        if (configType.getToolLife() > 0 && configType.isDestroyOnEmpty() && stack.getDamageValue() >= configType.getToolLife())
        {
            stack.shrink(1);
            return InteractionResultHolder.consume(stack);
        }
        return InteractionResultHolder.success(stack);
    }

    protected boolean hasFiniteUses()
    {
        return configType.getToolLife() > 0;
    }

    protected boolean isDepleted(ItemStack stack)
    {
        return hasFiniteUses() && stack.getDamageValue() >= configType.getToolLife();
    }

    protected void consumeUse(ItemStack stack, Player player)
    {
        if (!hasFiniteUses())
            return;
        if (player.getAbilities().instabuild)
            return;

        stack.setDamageValue(stack.getDamageValue() + 1);

        if (configType.isDestroyOnEmpty() && stack.getDamageValue() >= configType.getToolLife())
            stack.shrink(1);
    }

    protected LivingEntity pickLivingTarget(Level level, Player user, Vec3 start, Vec3 end)
    {
        LivingEntity chosen = user;
        Vec3 delta = end.subtract(start);

        AABB searchBox = user.getBoundingBox().expandTowards(delta).inflate(1.0D);

        EntityHitResult hit = ProjectileUtil.getEntityHitResult(level, user, start, end, searchBox, e -> e instanceof LivingEntity living && living != user);
        if (hit != null && hit.getEntity() instanceof LivingEntity living)
            chosen = living;

        return chosen;
    }

    @Nullable
    protected Driveable pickDriveableTarget(Level level, Player user, Vec3 start, Vec3 end)
    {
        Vec3 motion = end.subtract(start);
        Driveable best = null;
        float bestTime = Float.POSITIVE_INFINITY;

        for (Driveable candidate : DriveableSearch.reaching(level, null, new AABB(start, end)))
        {
            for (BulletHit hit : candidate.attackFromBullet(start, motion, true))
            {
                float time = hit.getIntersectTime();
                if (time >= 0F && time <= 1F && time < bestTime)
                {
                    best = candidate;
                    bestTime = time;
                }
            }
        }

        AABB proxySearch = new AABB(start, end).inflate(1D);
        EntityHitResult fallback = ProjectileUtil.getEntityHitResult(level, user, start, end, proxySearch, entity -> entity instanceof Driveable || entity instanceof Seat || entity instanceof Wheel);
        if (fallback == null)
            return best;

        Driveable fallbackDriveable = getDriveable(fallback.getEntity());
        if (fallbackDriveable == null)
            return best;
        float fallbackTime = motion.lengthSqr() <= 1.0E-8D ? 0F : (float) (start.distanceTo(fallback.getLocation()) / motion.length());
        return fallbackTime < bestTime ? fallbackDriveable : best;
    }

    @Nullable
    private static Driveable getDriveable(Entity entity)
    {
        if (entity instanceof Driveable driveable)
            return driveable;
        if (entity instanceof Seat seat)
            return seat.getDriveable();
        if (entity instanceof Wheel wheel)
            return wheel.getDriveable();
        return null;
    }
}
