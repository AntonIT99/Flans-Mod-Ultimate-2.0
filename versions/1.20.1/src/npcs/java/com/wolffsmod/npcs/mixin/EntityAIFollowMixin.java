package com.wolffsmod.npcs.mixin;

import com.wolffsmod.npcs.sim.NpcPathWorkers.FollowPath;
import com.wolffsmod.npcs.sim.NpcPathWorkers.Navigator;
import noppes.npcs.ai.EntityAIFollow;
import noppes.npcs.entity.EntityNPCInterface;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.navigation.PathNavigation;

/**
 * Custom NPCs' goal for followers and companions.
 *
 * <ul>
 * <li>Waits for a deferred path search instead of taking it for a failed one.</li>
 * <li>Teleports to the owner only when there is no path and the owner is out of range. The Forge 1.20.1 build of Custom
 * NPCs teleports when either applies, so a follower on its way jumped ahead and one without a path jumped at any
 * distance; its NeoForge 1.21.1 build already requires both.</li>
 * </ul>
 */
@Mixin(value = EntityAIFollow.class, remap = false)
public abstract class EntityAIFollowMixin
{
    /** Custom NPCs' own distance, in blocks, within which a follower without a path stays where it is. */
    @Unique
    private static final double WOLFFSMODNPCS_TELEPORT_RANGE = 16D;

    @Shadow
    private EntityNPCInterface npc;
    @Unique
    private boolean wolffsmodnpcsWaitingForPath;
    /** Whether the current update leaves the NPC to walk or stay rather than teleporting it. */
    @Unique
    private boolean wolffsmodnpcsStaysOnFoot;

    @Inject(method = {"start", "m_8056_"}, at = @At("HEAD"))
    private void wolffsmodnpcsStartFollowing(CallbackInfo callback)
    {
        wolffsmodnpcsWaitingForPath = false;
    }

    @Redirect(method = {"tick", "m_8037_"},
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/ai/navigation/PathNavigation;moveTo(Lnet/minecraft/world/entity/Entity;D)Z", remap = true))
    private boolean wolffsmodnpcsFollowOwner(PathNavigation navigation, Entity owner, double speed)
    {
        wolffsmodnpcsStaysOnFoot = wolffsmodnpcsMoveToOwner(navigation, owner, speed) || npc.isInRange(owner, WOLFFSMODNPCS_TELEPORT_RANGE);
        return wolffsmodnpcsStaysOnFoot;
    }

    /** Repeats the decision made with the move order, so that the result is the same whether the goal joins both checks with "and" or "or". */
    @Redirect(method = {"tick", "m_8037_"},
        at = @At(value = "INVOKE", target = "Lnoppes/npcs/entity/EntityNPCInterface;isInRange(Lnet/minecraft/world/entity/Entity;D)Z"))
    private boolean wolffsmodnpcsWithinTeleportRange(EntityNPCInterface follower, Entity owner, double range)
    {
        return wolffsmodnpcsStaysOnFoot;
    }

    /** @return whether the NPC moves toward its owner or still waits for a path to them */
    @Unique
    private boolean wolffsmodnpcsMoveToOwner(PathNavigation navigation, Entity owner, double speed)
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
