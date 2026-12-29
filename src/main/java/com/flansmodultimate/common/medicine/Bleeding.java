package com.flansmodultimate.common.medicine;

import com.flansmodultimate.common.FlanDamageSources;
import com.flansmodultimate.common.PlayerData;
import com.flansmodultimate.common.entity.Seat;
import com.flansmodultimate.common.item.BloodlessArmor;
import com.flansmodultimate.common.recipe.RecipeIngredient;
import com.flansmodultimate.common.teams.TeamsManager;
import com.flansmodultimate.common.types.ToolType;
import com.flansmodultimate.network.PacketHandler;
import com.flansmodultimate.network.client.PacketBleedingState;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** Bleeding from bullet wounds and its treatment, while the Teams {@code bleeding} rule is on. Server side. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class Bleeding
{
    private static final String MESSAGE = "message.flansmodultimate.medicine.";
    private static final int EFFECT_TICKS = 200;
    private static final int STRONG_EFFECT_TICKS = 400;
    private static final int SENSE_EFFECT_TICKS = 240;

    private static boolean isEnabled()
    {
        return TeamsManager.getInstance().isBleeding();
    }

    /** A bullet hurt someone: opens a wound if it was a player who lived through it. */
    public static void wound(Entity victim, float damage, float bleedMultiplier, @Nullable Entity attacker)
    {
        if (!(victim instanceof ServerPlayer player) || !player.isAlive() || !isEnabled() || BloodlessArmor.isWornBy(player))
            return;
        PlayerData.getInstance(player).getBleeding().wound(damage * bleedMultiplier, attacker == null ? null : attacker.getUUID());
        sendState(player);
    }

    /** Each player tick. Nobody bleeds while seated in a driveable, and nobody in bloodless armor; their wounds stay as they are. */
    public static void tick(Player ticked)
    {
        if (!(ticked instanceof ServerPlayer player) || !player.isAlive())
            return;
        BleedingState state = PlayerData.getInstance(player).getBleeding();
        if (state.isHealthy())
            return;
        if (!isEnabled() || player.isCreative() || player.isSpectator())
        {
            reset(player);
            return;
        }
        if (player.getVehicle() instanceof Seat || BloodlessArmor.isWornBy(player) || !state.tick())
            return;
        if (state.isBledOut())
            bleedOut(player, state);
        else
        {
            weaken(player, state.getBlood());
            sendState(player);
        }
    }

    private static void weaken(ServerPlayer player, float blood)
    {
        if (blood <= 80F)
            player.addEffect(new MobEffectInstance(MobEffects.HUNGER, EFFECT_TICKS));
        if (blood <= 60F)
            player.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, blood <= 45F ? STRONG_EFFECT_TICKS : EFFECT_TICKS));
        if (blood <= 40F)
            player.addEffect(new MobEffectInstance(MobEffects.CONFUSION, SENSE_EFFECT_TICKS));
        if (blood <= BleedingState.NO_RECOVERY)
            player.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, SENSE_EFFECT_TICKS));
    }

    private static void bleedOut(ServerPlayer player, BleedingState state)
    {
        ServerLevel level = player.serverLevel();
        Entity attacker = state.getAttacker() == null ? null : level.getEntity(state.getAttacker());
        // A totem of undying, or a rule that refuses the damage, leaves the player with new blood.
        reset(player);
        if (!hurt(player, FlanDamageSources.createDamageSource(level, null, attacker, FlanDamageSources.BLEEDING)) && attacker != null)
            hurt(player, FlanDamageSources.createDamageSource(level, null, null, FlanDamageSources.BLEEDING));
    }

    private static boolean hurt(ServerPlayer player, DamageSource source)
    {
        return player.hurt(source, (player.getMaxHealth() + player.getAbsorptionAmount()) * 10F);
    }

    /**
     * Uses a medical tool.
     *
     * @return whether it did something, which costs one use
     */
    public static boolean use(ServerPlayer user, Player patient, ToolType tool)
    {
        if (!isEnabled())
            return refuse(user, "off");
        if (tool.isNeedle())
            return drawBlood(user, tool);
        if (!(patient instanceof ServerPlayer treated) || !PlayerData.getInstance(treated).getBleeding().treat(tool))
            return refuse(user, "nothing_to_treat");
        sendState(treated);
        return true;
    }

    private static boolean drawBlood(ServerPlayer user, ToolType tool)
    {
        if (!PlayerData.getInstance(user).getBleeding().draw(tool.getHealAmount()))
            return refuse(user, "too_little_blood");
        RecipeIngredient drawn = tool.getSummonItem();
        ItemStack stack = drawn == null ? ItemStack.EMPTY : drawn.resolve();
        if (!stack.isEmpty() && !user.getInventory().add(stack))
            user.drop(stack, false);
        sendState(user);
        return true;
    }

    private static boolean refuse(ServerPlayer user, String reason)
    {
        user.displayClientMessage(Component.translatable(MESSAGE + reason), true);
        return false;
    }

    /** Closes all wounds and restores the blood, for a new life or a new round. */
    public static void reset(ServerPlayer player)
    {
        PlayerData.getInstance(player).getBleeding().reset();
        sendState(player);
    }

    public static void sendState(ServerPlayer player)
    {
        BleedingState state = PlayerData.getInstance(player).getBleeding();
        PacketHandler.sendTo(new PacketBleedingState(state.getBlood(), state.getSeverity()), player);
    }
}
