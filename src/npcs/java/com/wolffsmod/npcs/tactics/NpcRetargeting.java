package com.wolffsmod.npcs.tactics;

import com.wolffsmod.npcs.sim.NpcTuning;
import com.wolffsmod.npcs.sim.NpcTuning.Retarget;
import com.wolffsmod.npcs.sim.NpcTuning.Value;
import com.wolffsmod.npcs.teams.FriendlyFire;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import noppes.npcs.entity.EntityNPCInterface;

import net.minecraft.world.entity.LivingEntity;

import java.util.Map;

/**
 * Whom an NPC already fighting turns on when someone other than its target hurts it, as its retarget policy says.
 *
 * <p>
 * While the NPC is hurt, Custom NPCs turns it on any attacker nearer than its target. That rule stands for the default policy;
 * for the others it is held back, and the choice is made here instead once the combat handler has counted the hit, so that
 * the damage each enemy has dealt in this fight is known. Server thread.
 * </p>
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class NpcRetargeting
{
    /** @return whether Custom NPCs' own turn to a nearer attacker stands for the NPC */
    public static boolean customNpcsDecides(EntityNPCInterface npc)
    {
        return NpcTuning.of(npc).retarget() == Retarget.NEAREST;
    }

    /**
     * The attacker has hurt the NPC, and the combat handler has added the hit to the damage of the fight.
     *
     * @param damage the damage each enemy has dealt the NPC in this fight, as the combat handler keeps it
     */
    public static void hit(EntityNPCInterface npc, LivingEntity attacker, Map<LivingEntity, Float> damage)
    {
        LivingEntity target = npc.getTarget();
        if (customNpcsDecides(npc) || !npc.isAttacking() || target == null || target == attacker || npc.isKilled() || !NpcThreats.valid(npc, attacker)
            || FriendlyFire.areFriends(npc, attacker))
            return;
        NpcTuning tuning = NpcTuning.of(npc);
        if (turns(tuning.retarget(), tuning.get(Value.RETARGET_CHANCE), npc.getRandom().nextInt(100), npc.distanceToSqr(target), npc.distanceToSqr(attacker), damage.getOrDefault(target, 0F),
            damage.getOrDefault(attacker, 0F)))
            npc.setTarget(attacker);
    }

    /**
     * @param chance percent chance of the chance policy
     * @param roll a number from 0 to 99, drawn at random
     * @return whether an NPC with the policy turns from its target on the attacker
     */
    static boolean turns(Retarget policy, int chance, int roll, double targetDistanceSqr, double attackerDistanceSqr, float targetDamage, float attackerDamage)
    {
        boolean nearer = attackerDistanceSqr < targetDistanceSqr;
        return switch (policy)
        {
            case NEAREST -> nearer;
            case NEVER -> false;
            case CHANCE -> nearer && roll < chance;
            case MOST_DAMAGE -> attackerDamage > targetDamage;
        };
    }
}
