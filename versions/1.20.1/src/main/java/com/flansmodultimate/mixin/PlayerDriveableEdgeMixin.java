package com.flansmodultimate.mixin;

import com.flansmodultimate.common.driveables.collision.DriveableCollisionWorld;
import com.flansmodultimate.common.species.Species;
import com.flansmodultimate.common.species.SpeciesSize;
import com.flansmodultimate.common.teams.TeamsRegeneration;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

/**
 * Treats a driveable hull as ground for sneaking edge protection, leaves peaceful healing to Teams during rounds and
 * sizes a player's box after their species, whose skin is always seen whole.
 *
 * <p>
 * Vanilla only probes blocks for the ground under a sneaking player, so on a
 * deck every step looks like a ledge and the player cannot move at all.
 * </p>
 */
@Mixin(Player.class)
public abstract class PlayerDriveableEdgeMixin
{
    // Player replaces LivingEntity.getDimensions without calling it, so the hook of LivingEntityWaterWalkingMixin never sees a player.
    @ModifyReturnValue(method = "getDimensions", at = @At("RETURN"))
    @SuppressWarnings("DataFlowIssue") // Mixin merges this class into the target, so the self-cast is valid.
    private EntityDimensions flansmodultimateSpeciesSize(EntityDimensions dimensions)
    {
        return SpeciesSize.scale((Player) (Object) this, dimensions);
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

    @WrapOperation(method = {"maybeBackOffFromEdge",
        "isAboveGround"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;noCollision(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;)Z"))
    private boolean flansmodultimateNoDriveableHullBelow(Level level, Entity entity, AABB box, Operation<Boolean> original)
    {
        return original.call(level, entity, box) && !DriveableCollisionWorld.intersectsHull(entity, box);
    }
}
