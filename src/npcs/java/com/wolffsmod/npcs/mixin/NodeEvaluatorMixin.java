package com.wolffsmod.npcs.mixin;

import com.wolffsmod.npcs.mounts.NpcMounts;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.PathNavigationRegion;
import net.minecraft.world.level.pathfinder.NodeEvaluator;

/**
 * What every path search measures its mob by.
 *
 * <ul>
 * <li>A horse an NPC rides needs room for the rider too: vanilla measures the horse alone and would lead it below ceilings
 * the rider's head sticks in.</li>
 * </ul>
 */
@Mixin(NodeEvaluator.class)
public abstract class NodeEvaluatorMixin
{
    @Shadow
    protected int entityHeight;

    @Inject(method = "prepare", at = @At("TAIL"))
    private void wolffsmodnpcsRoomForTheRider(PathNavigationRegion region, Mob mob, CallbackInfo callback)
    {
        if (NpcMounts.carriesNpc(mob) && mob.getFirstPassenger() != null)
            entityHeight = Math.max(entityHeight, Mth.floor(mob.getFirstPassenger().getBoundingBox().maxY - mob.getY() + 1D));
    }
}
