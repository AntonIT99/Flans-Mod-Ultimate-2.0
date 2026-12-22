package com.wolffsmod.npcs.mixin;

import com.wolffsmod.npcs.teams.PeacefulFaction;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.targeting.TargetingConditions;

/**
 * Vanilla's test of whether a creature may pick an entity as its target, which every target search of mobs and NPCs asks.
 *
 * <ul>
 * <li>Peaceful factions: an NPC of a peaceful faction is no candidate, and one of them finds none, so that a search passes
 * over it to the next enemy rather than settling on a target it cannot have.</li>
 * </ul>
 */
@Mixin(TargetingConditions.class)
public abstract class TargetingConditionsMixin
{
    @Inject(method = "test", at = @At("HEAD"), cancellable = true)
    private void wolffsmodnpcsPeacefulFactions(@Nullable LivingEntity attacker, LivingEntity target, CallbackInfoReturnable<Boolean> callback)
    {
        if (attacker != null && PeacefulFaction.keepsApart(attacker, target))
            callback.setReturnValue(false);
    }
}
