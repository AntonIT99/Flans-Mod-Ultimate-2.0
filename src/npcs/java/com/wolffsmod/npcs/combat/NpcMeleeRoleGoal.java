package com.wolffsmod.npcs.combat;

import com.flansmodultimate.api.equipment.EquippedBlockProperties;
import com.flansmodultimate.api.equipment.FlansEquipment;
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
import noppes.npcs.entity.EntityNPCInterface;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ProjectileWeaponItem;

import java.util.EnumSet;

/** Melee soldiers close while an opening javelin throw runs independently, then use ordinary item melee attacks. */
public final class NpcMeleeRoleGoal extends Goal
{
    private final EntityNPCInterface npc;
    private long attackAt;
    private long repathAt;
    /** Whether the NPC covers itself with a partial guard, such as a sword's, until its next strike */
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
        return automatic(npc) && target != null && target.isAlive() && target.level() == npc.level() && hasMelee(npc) && !NpcMountedGoal.leads(npc);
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
            npc.getNavigation().moveTo(target, 1D);
        }
        boolean strike = inReach && now >= attackAt && npc.getSensing().hasLineOfSight(target);
        updateBlock(target, inReach, strike);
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
     * it, or while a melee enemy in reach waits out its own attack delay, and lowers it to strike. A block that runs out is raised
     * again on the next tick that calls for it. A partial guard, such as a sword's, is no use against shots, and only covers every
     * other of its strikes on average, so that duels do not drag on.
     */
    private void updateBlock(LivingEntity target, boolean inReach, boolean strike)
    {
        InteractionHand hand = NpcEquipment.meleeHand(npc);
        EquippedBlockProperties block = FlansEquipment.getBlockProperties(npc.getItemInHand(hand)).orElse(null);
        if (block != null && !strike && npc.getSensing().hasLineOfSight(target) && threatens(target, inReach, block))
            FlansEquipment.raiseMeleeBlock(npc, hand);
        else if (FlansEquipment.isMeleeBlocking(npc))
            FlansEquipment.lowerMeleeBlock(npc);
    }

    /** @return whether the target can hurt the NPC in a way its block helps against */
    private boolean threatens(LivingEntity target, boolean inReach, EquippedBlockProperties block)
    {
        if (ranged(target))
            return block.stopsProjectiles() || block.deflectChance() > 0D;
        return inReach && (block.damageReduction() >= 1D || guarding);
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
        return NpcInfantryRole.of(npc) == ClassRole.MELEE && TacticKind.of(npc) == TacticKind.STANDARD && !NpcMounts.seated(npc) && NpcTuning.of(npc).tactic() == NpcTuning.Tactic.CUSTOM_NPCS
            && CustomNpcsPlatform.tacticalVariant(npc) == 0 && NpcCombatMovement.allowed(npc) && !NpcDuties.retreating(npc);
    }

    private boolean permits(LivingEntity target)
    {
        NpcCombatIntent assigned = NpcCombatAdvance.assigned(npc);
        return NpcCombatMovement.permits(npc, target.position()) && (assigned == null || assigned.permits(npc.position(), target.position()));
    }

    /** @return whether the NPC holds or carries a melee weapon */
    public static boolean hasMelee(EntityNPCInterface npc)
    {
        return NpcEquipment.meleeWeapon(NpcEquipment.meleeWeapon(npc)) || NpcAmmunition.inventory(npc).stream().anyMatch(NpcEquipment::meleeWeapon);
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
