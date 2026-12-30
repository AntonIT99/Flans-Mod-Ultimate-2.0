package com.flansmodultimate.mixin;

import com.flansmodultimate.common.driveables.collision.DriveableCollisionWorld;
import com.flansmodultimate.common.species.Species;
import com.flansmodultimate.common.teams.TeamsRegeneration;
import com.flansmodultimate.event.handler.CommonEventHandler;
import com.flansmodultimate.platform.neoforge.NeoForgeDamageContext;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

/**
 * Treats a driveable hull as ground for sneaking edge protection, leaves peaceful healing to Teams during rounds and
 * applies Flan damage modifiers to players. Shows the skin of a species whole.
 *
 * <p>
 * Vanilla only probes blocks for the ground under a sneaking player, so on a
 * deck every step looks like a ledge and the player cannot move at all.
 * </p>
 *
 * <p>
 * {@code Player} replaces {@code LivingEntity.actuallyHurt} without calling it, so the hook of
 * {@link LivingEntityWaterWalkingMixin} never sees a player and is repeated here.
 * </p>
 */
@Mixin(Player.class)
public abstract class PlayerDriveableEdgeMixin extends LivingEntity
{
    private PlayerDriveableEdgeMixin(EntityType<? extends LivingEntity> type, Level level)
    {
        super(type, level);
    }

    @Inject(method = "actuallyHurt", at = @At(value = "INVOKE", target = "Ljava/util/Stack;peek()Ljava/lang/Object;", ordinal = 0, remap = false), cancellable = true)
    private void flansmodultimateApplyPlayerHurt(DamageSource source, float amount, CallbackInfo callback)
    {
        NeoForgeDamageContext damage = new NeoForgeDamageContext(this, damageContainers.peek());
        CommonEventHandler.applyLivingHurt(damage);
        if (damage.isCanceled() || damage.amount() <= 0F)
            callback.cancel();
    }

    /** The hair and jacket of a species belong to its skin, so a player who hides the second layer of their own skin still has them. */
    @ModifyReturnValue(method = "isModelPartShown", at = @At("RETURN"))
    @SuppressWarnings("DataFlowIssue") // Mixin merges this class into the target, so the self-cast is valid.
    private boolean flansmodultimateSpeciesLayers(boolean shown, PlayerModelPart part)
    {
        return shown || part != PlayerModelPart.CAPE && Species.of((Player) (Object) this).hasSkin();
    }

    @WrapOperation(method = "aiStep", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;heal(F)V"))
    private void flansmodultimatePeacefulRoundRegeneration(Player player, float pHealAmount, Operation<Void> original)
    {
        if (!TeamsRegeneration.applies(player))
            original.call(player, pHealAmount);
    }

    // Sable replaces the noCollision call. Compose with the final verdict from the block collision check.
    @ModifyReturnValue(method = "canFallAtLeast", at = @At("RETURN"))
    private boolean flansmodultimateNoDriveableHullBelow(boolean canFall, double x, double z, float distance)
    {
        if (!canFall)
            return false;
        Entity player = (Player) (Object) this;
        AABB bounds = player.getBoundingBox();
        AABB below = new AABB(bounds.minX + x, bounds.minY - distance - 1.0E-5F, bounds.minZ + z, bounds.maxX + x, bounds.minY, bounds.maxZ + z);
        return !DriveableCollisionWorld.intersectsHull(player, below);
    }
}
