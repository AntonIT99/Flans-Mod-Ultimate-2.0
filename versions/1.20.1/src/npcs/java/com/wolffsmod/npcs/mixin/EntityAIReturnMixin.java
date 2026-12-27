package com.wolffsmod.npcs.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.wolffsmod.npcs.combat.NpcEquipment;
import com.wolffsmod.npcs.combat.NpcWeaponOptions.Feature;
import com.wolffsmod.npcs.drivers.NpcDrivers;
import com.wolffsmod.npcs.mounts.NpcMounts;
import com.wolffsmod.npcs.platform.NpcPlatform;
import com.wolffsmod.npcs.sim.NpcReturnHome;
import noppes.npcs.ai.EntityAIReturn;
import noppes.npcs.entity.EntityNPCInterface;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Custom NPCs' goal that takes an NPC back to where it belongs.
 *
 * <ul>
 * <li>Treats zero wandering range as unlimited for distance returns.</li>
 * <li>Optionally replaces teleport recovery with bounded physical retries.</li>
 * <li>An NPC at the wheel of a vehicle, mecha or ship drives back: to where it stood before a fight, and into its
 * wandering range. Custom NPCs lets no rider return, which left it wherever the fight had taken it. One that stands
 * guard keeps its driveable where it is rather than driving it onto the spot it was set down on foot.</li>
 * </ul>
 */
@Mixin(value = EntityAIReturn.class, remap = false)
@SuppressWarnings({"AddedMixinMembersNamePattern", "UnresolvedMixinReference"})
public abstract class EntityAIReturnMixin
{
    /** Ticks after which Custom NPCs gives up walking home. */
    @Unique
    private static final int WOLFFSMODNPCS_RETURN_TICKS = 600;

    @Shadow @Final
    private EntityNPCInterface npc;
    @Shadow @SuppressWarnings("FieldCanBeLocal") // Resets the target goal's continuation timeout; this is not a local counter.
    private int totalTicks;
    @Shadow
    private boolean wasAttacked;
    @Unique
    private final NpcReturnHome wolffsmodnpcsReturn = new NpcReturnHome();

    @Shadow
    private void navigate(boolean intermediate)
    {
        throw new AssertionError();
    }

    @Shadow
    private boolean isTooFar()
    {
        throw new AssertionError();
    }

    @Redirect(method = {"canUse", "m_8036_"}, at = @At(value = "INVOKE", target = "Lnoppes/npcs/entity/EntityNPCInterface;isInRange(DDDD)Z"))
    private boolean wolffsmodnpcsUnlimitedWanderingRange(EntityNPCInterface entity, double x, double y, double z, double range)
    {
        // This call only checks the wandering radius; the earlier post-combat return remains intact.
        return range == 0 || entity.isInRange(x, y, z, range);
    }

    // Both the test to start and the test to go on ask whether the NPC rides.
    @WrapOperation(method = {"canUse", "m_8036_", "canContinueToUse",
        "m_8045_"}, at = @At(value = "INVOKE", target = "Lnoppes/npcs/entity/EntityNPCInterface;isPassenger()Z", remap = true), require = 2)
    private boolean wolffsmodnpcsReturnAtTheWheel(EntityNPCInterface entity, Operation<Boolean> riding)
    {
        return riding.call(entity) && !NpcDrivers.drivesErrands(entity) && !NpcMounts.mounted(entity);
    }

    /**
     * CNPCPlus-Fix decides on its own whether the goal goes on and ends it for every rider. An NPC driving home keeps Custom
     * NPCs' own conditions instead; one on foot is left to CNPCPlus-Fix.
     */
    @WrapMethod(method = {"canContinueToUse", "m_8045_"})
    private boolean wolffsmodnpcsKeepDrivingHome(Operation<Boolean> goesOn)
    {
        if (!NpcPlatform.hasCnpcPlus() || !NpcDrivers.drivesErrands(npc) && !NpcMounts.mounted(npc))
            return goesOn.call();
        if (npc.isFollower() || npc.isKilled() || npc.isAttacking() || npc.isVeryNearAssignedPlace() || npc.isInteracting())
            return false;
        return totalTicks <= WOLFFSMODNPCS_RETURN_TICKS && (!npc.getNavigation().isDone() || !wasAttacked || isTooFar());
    }

    @WrapOperation(method = {"canUse", "m_8036_"}, at = @At(value = "INVOKE", target = "Lnoppes/npcs/entity/EntityNPCInterface;isVeryNearAssignedPlace()Z"))
    private boolean wolffsmodnpcsDriveableKeepsItsPost(EntityNPCInterface entity, Operation<Boolean> atPost)
    {
        return NpcDrivers.drivesErrands(entity) || (NpcMounts.mounted(entity) ? NpcMounts.atPost(entity) : atPost.call(entity));
    }

    /** A rider cannot be put back at its post without its horse, so it rides all the way. */
    @Unique
    private boolean wolffsmodnpcsWalksHome()
    {
        return NpcMounts.mounted(npc) || !NpcEquipment.enabled(npc, Feature.RETURN_HOME_TELEPORT);
    }

    @Inject(method = {"canUse", "m_8036_"}, at = @At("RETURN"), cancellable = true)
    private void wolffsmodnpcsWaitBeforeRestart(CallbackInfoReturnable<Boolean> callback)
    {
        if (wolffsmodnpcsWalksHome() && !wolffsmodnpcsReturn.ready(npc.level().getGameTime()))
            callback.setReturnValue(false);
    }

    @Inject(method = {"start", "m_8056_"}, at = @At("TAIL"))
    private void wolffsmodnpcsInitialAttempt(CallbackInfo callback)
    {
        wolffsmodnpcsReturn.attempted(npc.level().getGameTime());
    }

    @Inject(method = {"tick", "m_8037_"}, at = @At("HEAD"), cancellable = true)
    private void wolffsmodnpcsPhysicalReturn(CallbackInfo callback)
    {
        if (!wolffsmodnpcsWalksHome())
            return;
        // The dependency's continuation test must not expire this goal after 600 ticks.
        totalTicks = 0;
        long tick = npc.level().getGameTime();
        if (npc.getNavigation().isDone() && wolffsmodnpcsReturn.ready(tick))
        {
            wolffsmodnpcsReturn.attempted(tick);
            navigate(wolffsmodnpcsReturn.nextDetour());
        }
        callback.cancel();
    }
}
