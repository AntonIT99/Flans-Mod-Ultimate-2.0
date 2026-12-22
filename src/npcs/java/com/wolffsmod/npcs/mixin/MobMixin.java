package com.wolffsmod.npcs.mixin;

import com.wolffsmod.npcs.combat.NpcEquipmentRangedGoal;
import com.wolffsmod.npcs.sim.NpcTickLod;
import com.wolffsmod.npcs.teams.PeacefulFaction;
import noppes.npcs.entity.EntityNPCInterface;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;

/**
 * Vanilla's server-side AI step, which every NPC runs through, and every mob's choice of target.
 *
 * <ul>
 * <li>Tick level of detail: an NPC far from every player works out its decisions only every few ticks, as
 * {@link NpcTickLod} decides. The rest of its tick, its movement and its physics among it, is untouched, so a skipped
 * decision leaves it steering where it already was. An active equipped weapon continues aiming, firing and reloading
 * every tick, without selecting another weapon or running the movement goals.</li>
 * <li>Peaceful factions: an NPC of a peaceful faction takes no target, and no NPC or mob takes one of them; a target either
 * already had, as when the faction has just been made peaceful, is let go.</li>
 * </ul>
 */
@Mixin(Mob.class)
@SuppressWarnings("DataFlowIssue") // Mixin merges this class into Mob, so the self-cast is valid.
public abstract class MobMixin
{
    // Peaceful factions

    @Inject(method = "setTarget", at = @At("HEAD"), cancellable = true)
    private void wolffsmodnpcsPeacefulTarget(@Nullable LivingEntity target, CallbackInfo callback)
    {
        if (target != null && PeacefulFaction.keepsApart((Mob) (Object) this, target))
            callback.cancel();
    }

    // Peaceful factions and tick level of detail

    @Inject(method = "serverAiStep", at = @At("HEAD"), cancellable = true)
    private void wolffsmodnpcsAiStep(CallbackInfo callback)
    {
        // A peaceful faction's target is let go here, on every step, also those the level of detail skips below.
        Mob mob = (Mob) (Object) this;
        LivingEntity target = mob.getTarget();
        if (target != null && PeacefulFaction.keepsApart(mob, target))
            mob.setTarget(null);
        if (!NpcTickLod.decides(mob))
        {
            NpcEquipmentRangedGoal.of((EntityNPCInterface) (Object) this).ifPresent(NpcEquipmentRangedGoal::tickBetweenDecisions);
            callback.cancel();
        }
    }
}
