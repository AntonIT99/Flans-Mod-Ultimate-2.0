package com.wolffsmod.npcs.mixin;

import com.wolffsmod.npcs.sim.NpcPathWorkers.FollowPath;
import com.wolffsmod.npcs.sim.NpcPathWorkers.Navigator;
import noppes.npcs.ai.EntityAIFollow;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.navigation.PathNavigation;

/** Lets Custom NPCs' follow goal wait for a deferred path search while preserving its teleport range checks. */
@Mixin(value = EntityAIFollow.class, remap = false)
public abstract class EntityAIFollowMixin
{
    @Unique
    private boolean wolffsmodnpcsWaitingForPath;

    @Inject(method = {"start", "m_8056_"}, at = @At("HEAD"))
    private void wolffsmodnpcsStartFollowing(CallbackInfo callback)
    {
        wolffsmodnpcsWaitingForPath = false;
    }

    @Redirect(method = {"tick", "m_8037_"},
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/ai/navigation/PathNavigation;moveTo(Lnet/minecraft/world/entity/Entity;D)Z", remap = true))
    private boolean wolffsmodnpcsFollowOwner(PathNavigation navigation, Entity owner, double speed)
    {
        if (navigation instanceof Navigator paths)
        {
            FollowPath result = paths.wolffsmodnpcsFollow(owner, speed);
            wolffsmodnpcsWaitingForPath = result == FollowPath.PENDING;
            return result != FollowPath.FAILED;
        }
        wolffsmodnpcsWaitingForPath = false;
        return navigation.moveTo(owner, speed);
    }

    @Redirect(method = {"canContinueToUse", "m_8045_"},
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/ai/navigation/PathNavigation;isDone()Z", remap = true))
    private boolean wolffsmodnpcsFinishedFollowing(PathNavigation navigation)
    {
        return !wolffsmodnpcsWaitingForPath && navigation.isDone();
    }
}
