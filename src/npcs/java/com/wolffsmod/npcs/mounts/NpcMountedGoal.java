package com.wolffsmod.npcs.mounts;

import com.wolffsmod.npcs.combat.NpcEquipment;
import com.wolffsmod.npcs.combat.NpcMeleeRoleGoal;
import com.wolffsmod.npcs.platform.CustomNpcsPlatform;
import com.wolffsmod.npcs.sim.NpcTuning;
import com.wolffsmod.npcs.sim.TacticKind;
import com.wolffsmod.npcs.tactics.Engagement;
import com.wolffsmod.npcs.tactics.NpcCombatAdvance;
import com.wolffsmod.npcs.tactics.NpcCombatIntent;
import com.wolffsmod.npcs.tactics.NpcCombatMovement;
import com.wolffsmod.npcs.tactics.NpcInfantryRole;
import com.wolffsmod.npcs.tactics.NpcTactics;
import com.wolffsmod.npcs.tactics.NpcTacticState;
import com.wolffsmod.npcs.teams.BotSettings.ClassRole;
import com.wolffsmod.npcs.teams.NpcDuties;
import com.wolffsmod.npcs.teams.TeamsBots;
import noppes.npcs.entity.EntityNPCInterface;
import org.jetbrains.annotations.Nullable;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

/**
 * Moves an NPC that fights on horseback with Custom NPCs' own tactic. One with a melee weapon charges: it gallops at its
 * target, strikes in passing, rides on and wheels round for the next pass; where there is no way through it presses its
 * target instead. One with a ranged weapon skirmishes: it rides round its target at the distance it fights at while its
 * ranged attack throws or fires, and falls back from an enemy that comes close. It takes the place of the goals that move
 * the same NPC on foot.
 */
public final class NpcMountedGoal extends Goal
{
    /** Blocks from its target at which a charge commits to its line. */
    private static final double COMMIT = 9D;
    private static final int COMMIT_TICKS = 100;
    /** Ticks a rider without a way through presses its target. */
    private static final int PRESS_TICKS = 60;
    private static final int REPATH_TICKS = 8;
    /** Blocks added to the reach of a melee weapon from the saddle, to make up for the horse. */
    private static final double SADDLE_REACH = 0.5D;
    /** Share of a gallop a rider circles its target at. */
    private static final double CANTER = 0.85D;
    /** Turns off the straight way back, tried one after another. */
    private static final double[] WAYS_BACK = {0D, 0.7D, -0.7D, 1.4D, -1.4D};

    private final EntityNPCInterface npc;
    private long repathAt;
    private long attackAt;
    private long pressUntil;
    private long committedUntil;
    /** The direction of the charge the rider is committed to. */
    @Nullable
    private Vec3 way;
    private int side;
    private int wayBack;

    public NpcMountedGoal(EntityNPCInterface npc)
    {
        this.npc = npc;
        side = (npc.getId() & 1) == 0 ? 1 : -1;
        setFlags(EnumSet.of(Flag.MOVE));
    }

    /** @return whether the NPC fights on horseback, so that the goals that move it on foot stand back */
    public static boolean leads(EntityNPCInterface npc)
    {
        LivingEntity target = npc.getTarget();
        return NpcMounts.mounted(npc) && target != null && target.isAlive() && target.level() == npc.level() && TacticKind.of(npc) == TacticKind.STANDARD
            && NpcTuning.of(npc).tactic() == NpcTuning.Tactic.CUSTOM_NPCS && CustomNpcsPlatform.tacticalVariant(npc) == 0 && NpcCombatMovement.allowed(npc) && !NpcDuties.retreating(npc)
            && !TeamsBots.isCommander(npc) && (skirmishes(npc) || charges(npc));
    }

    private static boolean skirmishes(EntityNPCInterface npc)
    {
        return NpcInfantryRole.of(npc) != ClassRole.MELEE && NpcEquipment.ranged(npc);
    }

    /** An NPC that fires from its projectile slot alone is moved by Custom NPCs' ranged attack. */
    private static boolean charges(EntityNPCInterface npc)
    {
        return NpcMeleeRoleGoal.hasMelee(npc) && (NpcEquipment.ranged(npc) || !NpcEquipment.fightsAtRange(npc));
    }

    @Override
    public boolean canUse()
    {
        return leads(npc);
    }

    @Override
    public boolean requiresUpdateEveryTick()
    {
        return true;
    }

    @Override
    public void start()
    {
        repathAt = 0L;
        pressUntil = 0L;
        way = null;
    }

    @Override
    public void stop()
    {
        way = null;
        pace(1D);
        npc.getNavigation().stop();
    }

    @Override
    public void tick()
    {
        LivingEntity target = npc.getTarget();
        if (target == null)
            return;
        long now = npc.level().getGameTime();
        npc.getLookControl().setLookAt(target, 30F, 30F);
        if (skirmishes(npc))
            skirmish(target, now);
        else
            charge(target, now);
    }

    // --- Charge ---

    private void charge(LivingEntity target, long now)
    {
        pace(1D);
        if (!NpcEquipment.meleeWeapon(NpcEquipment.meleeWeapon(npc)) || NpcMeleeRoleGoal.committed(npc, target))
            NpcMeleeRoleGoal.selectMelee(npc);
        boolean inReach = npc.isInRange(target, NpcMeleeRoleGoal.reach(npc) + SADDLE_REACH);
        if (inReach && now >= attackAt && npc.getSensing().hasLineOfSight(target))
            attackAt = now + NpcMeleeRoleGoal.strike(npc, target);
        if (way != null)
            rideThrough(target, now, way);
        else if (now >= pressUntil && distance(target) <= COMMIT && npc.getSensing().hasLineOfSight(target))
        {
            way = MountedManoeuvre.direction(npc.position(), target.position());
            committedUntil = now + COMMIT_TICKS;
            repathAt = 0L;
            rideThrough(target, now, way);
        }
        else if (now < pressUntil && inReach)
            npc.getNavigation().stop();
        else
            closeIn(target, now);
    }

    private void rideThrough(LivingEntity target, long now, Vec3 direction)
    {
        if (now >= committedUntil || MountedManoeuvre.isThrough(npc.position(), target.position(), direction))
        {
            // Wheels round on the next tick, to pass on the other hand.
            way = null;
            side = -side;
            repathAt = 0L;
        }
        else if (now >= repathAt)
        {
            repathAt = now + REPATH_TICKS;
            // Riding on past a target it may go for ends nearby again, so only the target has to lie within its limits.
            if (!permits(target.position()) || !hasWay(MountedManoeuvre.through(target.position(), direction, side)))
            {
                way = null;
                side = -side;
                pressUntil = now + PRESS_TICKS;
                repathAt = 0L;
            }
        }
    }

    // --- Skirmish ---

    private void skirmish(LivingEntity target, long now)
    {
        way = null;
        Engagement engagement = NpcTactics.engagement(npc);
        double distance = distance(target);
        if (distance > engagement.far() || !npc.getSensing().hasLineOfSight(target))
        {
            pace(1D);
            closeIn(target, now);
            return;
        }
        boolean pressed = distance < engagement.near();
        pace(pressed ? 1D : CANTER);
        if (now < repathAt && !npc.getNavigation().isDone())
            return;
        repathAt = now + REPATH_TICKS;
        if (pressed)
        {
            if (!rideTo(MountedManoeuvre.away(npc.position(), target.position(), WAYS_BACK[wayBack])))
                wayBack = (wayBack + 1) % WAYS_BACK.length;
            return;
        }
        wayBack = 0;
        if (!rideTo(MountedManoeuvre.circle(npc.position(), target.position(), engagement.preferred(), side)))
            side = -side;
    }

    // --- Riding ---

    private void closeIn(LivingEntity target, long now)
    {
        if (!permits(target.position()))
            npc.getNavigation().stop();
        else if (now >= repathAt)
        {
            repathAt = now + REPATH_TICKS;
            npc.getNavigation().moveTo(target, 1D);
        }
    }

    /** @return whether the rider may go there and has a way */
    private boolean rideTo(Vec3 point)
    {
        return permits(point) && hasWay(point);
    }

    /** Sends the rider to a point; false when the path ends short of it. */
    private boolean hasWay(Vec3 point)
    {
        if (!npc.getNavigation().moveTo(point.x, point.y, point.z, 1D))
            return false;
        Path path = npc.getNavigation().getPath();
        return path != null && path.canReach();
    }

    private boolean permits(Vec3 point)
    {
        NpcCombatIntent assigned = NpcCombatAdvance.assigned(npc);
        return NpcCombatMovement.permits(npc, point) && (assigned == null || assigned.permits(npc.position(), point));
    }

    private double distance(LivingEntity target)
    {
        return Math.sqrt(target.position().subtract(npc.position()).horizontalDistanceSqr());
    }

    private void pace(double pace)
    {
        NpcTacticState.of(npc).getMount().setPace(pace);
    }
}
