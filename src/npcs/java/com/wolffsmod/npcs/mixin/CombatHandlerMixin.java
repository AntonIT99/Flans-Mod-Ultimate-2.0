package com.wolffsmod.npcs.mixin;

import com.wolffsmod.npcs.tactics.NpcRetargeting;
import com.wolffsmod.npcs.tactics.NpcThreats;
import com.wolffsmod.npcs.tactics.NpcWeaponRange;
import noppes.npcs.NoppesUtilServer;
import noppes.npcs.ai.CombatHandler;
import noppes.npcs.entity.EntityNPCInterface;
import noppes.npcs.entity.data.DataStats;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;

import java.util.Map;

/**
 * Hooks into the combat handler, which lets an NPC's target go once it is beyond the NPC's aggro range:
 * <ul>
 * <li>Weapon ranges: an NPC whose firing range comes from its weapon keeps targets as far as that weapon reaches.</li>
 * <li>Threats: an NPC that was hit records its attacker as its threat, and keeps a threat it remembers as its target
 * wherever it shoots from.</li>
 * <li>Retargeting: once a hit is counted, an NPC already fighting turns on its attacker or not, as its retarget policy says.</li>
 * </ul>
 */
@Mixin(value = CombatHandler.class, remap = false)
public abstract class CombatHandlerMixin
{
    @Shadow
    private EntityNPCInterface npc;
    @Shadow
    private Map<LivingEntity, Float> aggressors;

    // Weapon ranges

    @Redirect(method = "isValidTarget", at = @At(value = "FIELD", target = "Lnoppes/npcs/entity/data/DataStats;aggroRange:I", opcode = Opcodes.GETFIELD))
    private int wolffsmodnpcsWeaponAggroRange(DataStats stats)
    {
        return NpcWeaponRange.aggro(npc);
    }

    // Threats

    @Inject(method = "isValidTarget", at = @At("RETURN"), cancellable = true)
    private void wolffsmodnpcsKeepThreat(LivingEntity target, CallbackInfoReturnable<Boolean> callback)
    {
        if (!callback.getReturnValueZ() && target != null && NpcThreats.keeps(npc, target))
            callback.setReturnValue(true);
    }

    @Inject(method = "damage", at = @At("TAIL"))
    private void wolffsmodnpcsRecordThreat(DamageSource source, float amount, CallbackInfo callback)
    {
        if (NoppesUtilServer.GetDamageSourcee(source) instanceof LivingEntity attacker)
        {
            // Before the threat is recorded, which notes the target the NPC fights.
            NpcRetargeting.hit(npc, attacker, aggressors);
            NpcThreats.hit(npc, attacker);
        }
    }
}
