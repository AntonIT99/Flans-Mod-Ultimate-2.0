package com.wolffsmod.npcs.combat;

import com.flansmodultimate.api.equipment.EquippedBlockProperties;
import com.flansmodultimate.api.equipment.FlansEquipment;
import com.flansmodultimate.api.projectiles.FlansProjectiles;
import com.wolffsmod.npcs.mounts.NpcMountedGoal;
import com.wolffsmod.npcs.mounts.NpcMounts;
import com.wolffsmod.npcs.platform.CustomNpcsPlatform;
import com.wolffsmod.npcs.sim.NpcTuning;
import com.wolffsmod.npcs.sim.TacticKind;
import com.wolffsmod.npcs.tactics.NpcCombatAdvance;
import com.wolffsmod.npcs.tactics.NpcCombatIntent;
import com.wolffsmod.npcs.tactics.NpcCombatMovement;
import com.wolffsmod.npcs.tactics.NpcInfantryRole;
import com.wolffsmod.npcs.tactics.NpcTacticState;
import com.wolffsmod.npcs.teams.BotSettings.ClassRole;
import com.wolffsmod.npcs.teams.NpcDuties;
import com.wolffsmod.npcs.teams.NpcSuppression;
import com.wolffsmod.npcs.teams.TeamsBots;
import noppes.npcs.entity.EntityNPCInterface;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ProjectileWeaponItem;

import java.util.EnumSet;

/**
 * Melee soldiers close while an opening javelin throw runs independently, then use ordinary item melee attacks. So does any soldier with
 * nothing but a melee weapon that stops shots, such as a lightsaber or an electrostaff: it comes on behind its raised weapon.
 */
public final class NpcMeleeRoleGoal extends Goal
{
    /** Speed factor of Custom NPCs' own melee charge */
    private static final double CHARGE_SPEED = 1.3D;
    /** Blocks within which any melee weapon may be about to strike */
    private static final double STRIKING_DISTANCE = 6D;
    /** Blocks beyond its own reach at which an enemy closing in makes the NPC raise its guard */
    private static final double GUARD_MARGIN = 2D;
    /** Ticks within which the NPC strikes once the target comes into reach */
    private static final int HESITATION = 4;
    /** Least ticks a guarding NPC lets the enemy's blow come before it strikes back */
    private static final int GUARDED_WAIT = 4;
    /** Ticks that wait varies by */
    private static final int GUARDED_WAIT_VARIATION = 8;

    private final EntityNPCInterface npc;
    private long attackAt;
    private long repathAt;
    /** When the NPC strikes at the earliest after the target came into reach */
    private long readyAt;
    private boolean wasInReach;
    /** Whether the NPC covers itself from melee enemies until its next strike */
    private boolean guarding;

    public NpcMeleeRoleGoal(EntityNPCInterface npc)
    {
        this.npc = npc;
        setFlags(EnumSet.of(Flag.MOVE));
    }

    @Override
    public boolean canUse()
    {
        LivingEntity target = npc.getTarget();
        return target != null && target.isAlive() && target.level() == npc.level() && takesOver(npc);
    }

    /** @return whether this goal, rather than Custom NPCs' own, leads the NPC's melee */
    public static boolean takesOver(EntityNPCInterface npc)
    {
        return automatic(npc) && hasMelee(npc) && !NpcMountedGoal.leads(npc);
    }

    @Override
    public boolean requiresUpdateEveryTick()
    {
        return true;
    }

    @Override
    public void tick()
    {
        LivingEntity target = npc.getTarget();
        if (target == null)
            return;
        long now = npc.level().getGameTime();
        if (committed(npc, target) || !NpcEquipment.meleeWeapon(NpcEquipment.meleeWeapon(npc)))
            selectMelee(npc);
        npc.getLookControl().setLookAt(target, 30F, 30F);
        boolean inReach = npc.isInRange(target, reach(npc));
        if (inReach || NpcSuppression.isPinned(npc) || !permits(target))
            npc.getNavigation().stop();
        else if (now >= repathAt && npc.getSensing().hasLineOfSight(target))
        {
            repathAt = now + 10L;
            npc.getNavigation().moveTo(target, CHARGE_SPEED);
        }
        if (inReach && !wasInReach)
            readyAt = now + hesitation();
        wasInReach = inReach;
        boolean strike = inReach && now >= Math.max(attackAt, readyAt) && npc.getSensing().hasLineOfSight(target);
        updateBlock(target, inReach || npc.isInRange(target, reach(npc) + GUARD_MARGIN), strike);
        if (strike)
        {
            attackAt = now + strike(npc, target);
            guarding = npc.getRandom().nextBoolean();
        }
    }

    /** @return blocks within which the NPC strikes with its melee weapon */
    public static double reach(EntityNPCInterface npc)
    {
        return Math.max(0D, NpcEquipment.itemMelee(npc, EquipmentProperty.MELEE_REACH) ? NpcEquipmentStats.meleeReach(NpcEquipment.meleeWeapon(npc)) : npc.stats.melee.getRange());
    }

    /** @return whether the NPC's target is about as near as its blows reach, whatever it fights with */
    public static boolean inStrikingDistance(EntityNPCInterface npc)
    {
        LivingEntity target = npc.getTarget();
        return target != null && npc.isInRange(target, Math.max(STRIKING_DISTANCE, npc.stats.melee.getRange() + GUARD_MARGIN));
    }

    /**
     * A blow knocks both soldiers of a duel out of reach, and they come back into it on the same tick. Without a pause they would strike
     * together for the whole duel, each as the other lowers its guard.
     *
     * @return ticks before the NPC strikes a target that just came into reach
     */
    private int hesitation()
    {
        return FlansEquipment.isMeleeBlocking(npc) ? GUARDED_WAIT + npc.getRandom().nextInt(GUARDED_WAIT_VARIATION) : npc.getRandom().nextInt(HESITATION);
    }

    /** @return ticks until the NPC may strike again */
    public static int strike(EntityNPCInterface npc, LivingEntity target)
    {
        int delay = NpcEquipment.itemMelee(npc, EquipmentProperty.MELEE_DELAY) ? NpcEquipment.meleeDelay(NpcEquipment.meleeWeapon(npc)) : npc.stats.melee.getDelay();
        npc.swing(NpcEquipment.meleeHand(npc));
        npc.doHurtTarget(target);
        return Math.max(1, delay);
    }

    @Override
    public void stop()
    {
        npc.getNavigation().stop();
        FlansEquipment.lowerMeleeBlock(npc);
    }

    /**
     * A soldier whose melee weapon can block, such as a lightsaber, keeps its guard up while a ranged enemy it can see is in front of
     * it, and lowers it to strike. A block that runs out is raised again on the next tick that calls for it. A sword's guard is no use
     * against shots. Against a melee enemy closing in or in reach the NPC guards after every other of its strikes on average, so that
     * duels come to an end.
     */
    private void updateBlock(LivingEntity target, boolean near, boolean strike)
    {
        InteractionHand hand = NpcEquipment.meleeHand(npc);
        EquippedBlockProperties block = FlansEquipment.getBlockProperties(npc.getItemInHand(hand)).orElse(null);
        if (block != null && !strike && npc.getSensing().hasLineOfSight(target) && threatens(target, near, block))
            FlansEquipment.raiseMeleeBlock(npc, hand);
        else if (FlansEquipment.isMeleeBlocking(npc))
            FlansEquipment.lowerMeleeBlock(npc);
    }

    /** @return whether the target can hurt the NPC in a way its block helps against */
    private boolean threatens(LivingEntity target, boolean near, EquippedBlockProperties block)
    {
        if (ranged(target))
            return stopsShots(block);
        return near && guarding;
    }

    /** @return whether the target holds a weapon that strikes from afar, Flan's or vanilla */
    private static boolean ranged(LivingEntity target)
    {
        ItemStack held = target.getMainHandItem();
        return held.getItem() instanceof ProjectileWeaponItem || FlansEquipment.getWeaponKind(held).filter(kind -> kind.ranged() && !kind.shield()).isPresent();
    }

    /** One opening throw per target; near melee the weapon is retained for striking. */
    public static boolean committed(EntityNPCInterface npc, LivingEntity target)
    {
        return automatic(npc) && hasMelee(npc) && (npc.isInRange(target, 8D) || target.getUUID().equals(NpcTacticState.of(npc).getMeleeThrowTarget()));
    }

    private static boolean automatic(EntityNPCInterface npc)
    {
        return (NpcInfantryRole.of(npc) == ClassRole.MELEE || stopsShots(npc) && meleeOnly(npc)) && TacticKind.of(npc) == TacticKind.STANDARD && !NpcMounts.seated(npc) && NpcTuning.of(npc).tactic() == NpcTuning.Tactic.CUSTOM_NPCS
            && CustomNpcsPlatform.tacticalVariant(npc) == 0 && NpcCombatMovement.allowed(npc) && !NpcDuties.retreating(npc);
    }

    /** @return whether the NPC's melee weapon can turn away or stop shots while it is raised, as a lightsaber or an electrostaff does */
    private static boolean stopsShots(EntityNPCInterface npc)
    {
        return FlansEquipment.getBlockProperties(NpcEquipment.meleeWeapon(npc)).filter(NpcMeleeRoleGoal::stopsShots).isPresent();
    }

    private static boolean stopsShots(EquippedBlockProperties block)
    {
        return block.stopsProjectiles() || block.deflectChance() > 0D;
    }

    private boolean permits(LivingEntity target)
    {
        // The area of a squad's task is a place to shoot from. Kept to it, a melee soldier would stand and be shot at.
        if (charges(npc))
            return true;
        NpcCombatIntent assigned = NpcCombatAdvance.assigned(npc);
        return NpcCombatMovement.permits(npc, target.position()) && (assigned == null || assigned.permits(npc.position(), target.position()));
    }

    /** @return whether the NPC holds or carries a melee weapon */
    public static boolean hasMelee(EntityNPCInterface npc)
    {
        return NpcEquipment.meleeWeapon(NpcEquipment.meleeWeapon(npc)) || NpcAmmunition.inventory(npc).stream().anyMatch(NpcEquipment::meleeWeapon);
    }

    /** @return whether the NPC can fight by hand only: it has a melee weapon and, but for grenades, nothing to shoot or throw */
    public static boolean meleeOnly(EntityNPCInterface npc)
    {
        return NpcEquipment.weaponAuthority(npc) && hasMelee(npc) && NpcAmmunition.supplies(npc).stream().noneMatch(item -> NpcEquipment.ranged(item) && !FlansProjectiles.isGrenade(item));
    }

    /**
     * @return whether the NPC runs at its enemy through fire and beyond the area of its squad's task: a soldier that can fight by hand only, unless a player's order or a tactic
     *         tells it otherwise or it falls back badly hurt
     */
    public static boolean charges(EntityNPCInterface npc)
    {
        return TeamsBots.inAutonomousSquad(npc) && NpcTuning.of(npc).tactic() == NpcTuning.Tactic.CUSTOM_NPCS && !NpcDuties.retreating(npc) && meleeOnly(npc);
    }

    /** Takes the best melee weapon the NPC carries in hand. */
    public static void selectMelee(EntityNPCInterface npc)
    {
        var items = NpcAmmunition.inventory(npc);
        double current = meleeScore(npc.getMainHandItem());
        int slot = NpcAmmunition.best(items, NpcMeleeRoleGoal::meleeScore, Math.max(0D, current));
        if (slot >= 0)
        {
            NpcAmmunition.swap(npc, 0, slot);
            npc.updateClient = true;
        }
    }

    private static double meleeScore(ItemStack item)
    {
        return NpcEquipment.meleeWeapon(item) ? NpcEquipment.meleeDamage(item) : -1D;
    }
}
