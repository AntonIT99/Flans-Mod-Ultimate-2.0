package com.flansmodultimate.mixin;

import com.flansmodultimate.common.driveables.collision.DriveableCollisionWorld;
import com.flansmodultimate.common.teams.TeamsRegeneration;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

/**
 * Treats a driveable hull as ground for sneaking edge protection and leaves peaceful healing to Teams during rounds.
 *
 * <p>
 * Vanilla only probes blocks for the ground under a sneaking player, so on a
 * deck every step looks like a ledge and the player cannot move at all.
 * </p>
 */
@Mixin(Player.class)
public abstract class PlayerDriveableEdgeMixin
{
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
