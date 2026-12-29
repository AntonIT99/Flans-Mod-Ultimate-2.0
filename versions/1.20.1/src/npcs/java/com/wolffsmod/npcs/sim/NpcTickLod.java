package com.wolffsmod.npcs.sim;

import com.wolffsmod.npcs.NpcsCommonConfig;
import com.wolffsmod.npcs.combat.NpcMeleeRoleGoal;
import com.wolffsmod.npcs.tactics.NpcSafetyGoal;
import com.wolffsmod.npcs.tactics.NpcTacticState;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import noppes.npcs.entity.EntityNPCInterface;

import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;

/**
 * How often an NPC decides what to do. Near a player it decides every tick; farther out, where a tick of stale steering
 * cannot be told apart, it decides every second or every fourth tick instead, and the NPCs of a battle are spread over
 * those ticks so that no tick carries all of them. Goal and target decisions are what a battle of hundreds of soldiers
 * spends its tick time on.
 *
 * <p>
 * Only the decisions are spaced out: the senses, the goal and target selectors, the navigator and the movement controls.
 * Everything else still runs every tick, so a soldier keeps walking where it was steering, keeps falling, keeps taking
 * damage and keeps being drawn exactly as before. The equipped-weapon goal continues between decisions, so its shots,
 * charge, spin-up and reload retain their normal timing. Other goals run on decision ticks.
 * </p>
 *
 * <p>
 * An NPC in a seat, and one drawn as a vehicle, mecha, aircraft or AA gun, always decides every tick: there a stale tick
 * of steering drives a machine off its line. So does one with its enemy in striking distance: its blows are timed by its
 * decisions, and spaced out they would come at a fraction of their rate while guns keep theirs.
 * </p>
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class NpcTickLod
{
    /** @return whether the NPC works out its decisions this tick */
    public static boolean decides(Mob mob)
    {
        if (!(mob instanceof EntityNPCInterface npc) || mob.level().isClientSide || !NpcsCommonConfig.aiTickLod())
            return true;
        int period = period(npc);
        if (period <= 1)
            return true;
        // Vanilla starts new goals only on ticks where the server's tick count plus the id is even. Counting the same way,
        // an even period always decides on such a tick; counting the NPC's own ticks, one spawned on an odd server tick
        // would never start a goal. Spread by identity, so a formation does not decide in lockstep.
        MinecraftServer server = npc.getServer();
        int tick = server == null ? npc.tickCount : server.getTickCount();
        return Math.floorMod(tick + npc.getId(), period) == 0;
    }

    /** @return ticks between the NPC's decisions */
    private static int period(EntityNPCInterface npc)
    {
        if (npc.isPassenger() || TacticKind.of(npc) != TacticKind.STANDARD)
            return 1;
        if (NpcSafetyGoal.evasion(npc) != null || NpcTacticState.of(npc).getSafety().getUrgentUntil() > npc.level().getGameTime())
            return 1;
        if (NpcMeleeRoleGoal.inStrikingDistance(npc))
            return 1;
        double near = NpcsCommonConfig.aiTickLodNearDistance();
        double far = Math.max(near, NpcsCommonConfig.aiTickLodFarDistance());
        double nearest = nearestPlayerSquared(npc);
        if (nearest <= near * near)
            return 1;
        return nearest <= far * far ? NpcsCommonConfig.aiTickLodMidPeriod() : NpcsCommonConfig.aiTickLodFarPeriod();
    }

    /** @return squared blocks to the nearest player who is no spectator, or {@link Double#MAX_VALUE} while there is none */
    private static double nearestPlayerSquared(EntityNPCInterface npc)
    {
        double nearest = Double.MAX_VALUE;
        for (Player player : npc.level().players())
        {
            if (!player.isSpectator())
                nearest = Math.min(nearest, player.distanceToSqr(npc));
        }
        return nearest;
    }
}
