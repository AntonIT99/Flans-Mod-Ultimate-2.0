package com.wolffsmod.npcs.sim;

import com.flansmodultimate.api.equipment.FlansAbilities;
import com.flansmodultimate.api.teams.FlansTeams;
import com.wolffsmod.npcs.combat.NpcEquipment;
import com.wolffsmod.npcs.combat.NpcWeaponOptions.Feature;
import com.wolffsmod.npcs.sim.NpcTuning.Value;
import com.wolffsmod.npcs.tactics.NpcInfantryAirDefense;
import com.wolffsmod.npcs.teams.TeamsBots;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import noppes.npcs.entity.EntityNPCInterface;

import net.minecraft.world.entity.LivingEntity;

/**
 * Whom an NPC's settings keep from being fought: an NPC that is never targeted is nobody's target, and an NPC with a chase
 * limit leaves alone whoever is farther than that from its start position. A soldier leaves alone aircraft in the air that it
 * may not fire at with anything it carries. An ability can make either forget an enemy. Server side.
 *
 * <p>
 * Every change of a target passes here through the loader's event, whether a search, return fire, a squad order, a script or
 * another mod asks for it; the searches also ask while they choose, so that they pass over whom they could not take anyway.
 * CNPC-plus-Fix has settings of its own for both. They are stored and applied apart from these, so an NPC given both is held
 * to the stricter one.
 * </p>
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class NpcTargetRules
{
    /** Blocks past the chase limit at which a target already held is let go, so that one on the edge is not dropped and taken in turns. */
    static final int KEEP_MARGIN = 4;
    /** Custom NPCs' movement type of an NPC that follows a path. */
    private static final int MOVING_PATH = 2;

    /** @return whether the settings of both let the attacker, an NPC or any other creature, have the entity as its target */
    public static boolean mayTarget(LivingEntity attacker, LivingEntity target)
    {
        return mayReport(attacker, target) && (!(attacker instanceof EntityNPCInterface npc) || NpcInfantryAirDefense.mayFight(npc, target));
    }

    /** @return whether the attacker could have the entity as its target but for the rule on aircraft, which does not keep it from telling allies of one */
    public static boolean mayReport(LivingEntity attacker, LivingEntity target)
    {
        if (FlansAbilities.forgets(attacker, target))
            return false;
        LivingEntity judged = FlansTeams.getJudged(target);
        // A class horse is no enemy by itself, and counts as its rider while it has one.
        if (judged == target && FlansTeams.isClassHorse(target))
            return false;
        if (judged instanceof EntityNPCInterface hidden && NpcEquipment.enabled(hidden, Feature.NEVER_TARGETED))
            return false;
        return !(attacker instanceof EntityNPCInterface npc) || withinChase(npc, target);
    }

    /**
     * A cheap test ahead of {@link noppes.npcs.ai.selector.NPCAttackSelector}, which may trace a line of sight to an ally
     * before it asks for its faction. It accepts another NPC only when the factions make it an enemy, whatever the NPC's job
     * or role, and never a class horse, whose rider is found by itself; everyone else is left to the selector.
     *
     * @return whether the selector could accept the entity at all
     */
    public static boolean mayPick(EntityNPCInterface npc, LivingEntity candidate)
    {
        if (FlansTeams.isClassHorse(candidate))
            return false;
        return !(candidate instanceof EntityNPCInterface other) || npc.advanced.attackOtherFactions && npc.faction.isAggressiveToNpc(other);
    }

    /** Lets a target go that the NPC may no longer have, and ends its fight so that it returns home. Called every tick. */
    public static void release(EntityNPCInterface npc)
    {
        LivingEntity target = npc.getTarget();
        if (target == null || mayTarget(npc, target))
            return;
        npc.combatHandler.reset();
        npc.getNavigation().stop();
    }

    /** @return blocks from its start position beyond which the NPC leaves enemies alone, or 0 when nothing limits it now */
    public static int chaseLimit(EntityNPCInterface npc)
    {
        int limit = NpcTuning.of(npc).get(Value.CHASE_LIMIT);
        // A follower goes where its owner does, a bot where its squad is ordered, and crew where their vehicle drives.
        return limit <= 0 || npc.hasOwner() || npc.isFollower() || npc.getVehicle() instanceof EntityNPCInterface || TeamsBots.underOrders(npc) ? 0 : limit;
    }

    private static boolean withinChase(EntityNPCInterface npc, LivingEntity target)
    {
        int limit = chaseLimit(npc);
        if (limit == 0)
            return true;
        double x = npc.getStartXPos();
        double z = npc.getStartZPos();
        if (npc.ais.getMovingType() == MOVING_PATH)
        {
            // A patrol is measured from the point of its route it is at, as Custom NPCs measures the reach of its aggro range.
            int[] point = npc.ais.getCurrentMovingPath();
            x = point[0] + 0.5D;
            z = point[2] + 0.5D;
        }
        return within(target.getX() - x, target.getZ() - z, limit, npc.getTarget() == target);
    }

    /** @return whether an enemy that far from the start position, across the ground, is within the limit for a new or a held target */
    static boolean within(double dx, double dz, int limit, boolean held)
    {
        double reach = held ? limit + KEEP_MARGIN : limit;
        return dx * dx + dz * dz <= reach * reach;
    }
}
