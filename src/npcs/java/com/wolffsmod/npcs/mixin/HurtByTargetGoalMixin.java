package com.wolffsmod.npcs.mixin;

import com.wolffsmod.npcs.tactics.NpcRetargeting;
import noppes.npcs.entity.EntityNPCInterface;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.TargetGoal;

/**
 * Vanilla's turn of a creature on whoever hurt it last, which Custom NPCs gives every NPC ahead of its own target search and
 * which takes the attacker however far away it is.
 *
 * <ul>
 * <li>Retargeting: an NPC already fighting leaves the choice to its retarget policy, and a ground vehicle holds a dangerous target
 * against an attacker that cannot harm it, as {@link NpcRetargeting} decides. The hit stays pending, so the attacker is still
 * taken on if the target falls soon after.</li>
 * </ul>
 */
@Mixin(HurtByTargetGoal.class)
public abstract class HurtByTargetGoalMixin extends TargetGoal
{
    protected HurtByTargetGoalMixin(Mob mob, boolean mustSee)
    {
        super(mob, mustSee);
    }

    @Inject(method = "canUse", at = @At("RETURN"), cancellable = true)
    private void wolffsmodnpcsHoldTarget(CallbackInfoReturnable<Boolean> callback)
    {
        LivingEntity attacker = mob.getLastHurtByMob();
        if (callback.getReturnValueZ() && attacker != null && mob instanceof EntityNPCInterface npc && NpcRetargeting.ignoresLastAttacker(npc, attacker))
            callback.setReturnValue(false);
    }
}
