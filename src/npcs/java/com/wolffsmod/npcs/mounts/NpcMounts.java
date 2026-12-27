package com.wolffsmod.npcs.mounts;

import com.flansmodultimate.api.teams.ClassHorse;
import com.flansmodultimate.api.teams.FlansTeams;
import com.wolffsmod.npcs.presets.CloneEditor;
import com.wolffsmod.npcs.tactics.NpcTacticState;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import noppes.npcs.entity.EntityNPCInterface;
import org.jetbrains.annotations.Nullable;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.horse.AbstractHorse;

import java.util.Optional;

/**
 * NPCs on horseback: who rides, and the horse an NPC of a mounted class owns. A rider goes about on its horse as it would
 * on foot, unlike an NPC seated in a vehicle or at a gun, so whatever asks whether an NPC sits somewhere asks
 * {@link #seated} instead of whether it rides anything.
 *
 * <p>
 * An NPC gets its horse as it enters the world and with every respawn. It mounts again when it comes off beside its horse,
 * and gets another some time after losing it, once its fight is over; a bot has one horse a life, as a player has. Killed,
 * it leaves the horse behind; removed, it takes the horse with it. Server side, but for the questions who rides.
 * </p>
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class NpcMounts
{
    private static final int INTERVAL = 10;
    /** Ticks after losing its horse until an NPC gets another. */
    private static final int REPLACEMENT_TICKS = 60 * 20;
    /** Ticks an NPC waits for its next horse after a fight, or after there was no room for one. */
    private static final int RETRY_TICKS = 10 * 20;
    /** Ticks an NPC goes on foot after its horse could not carry it on. */
    private static final int AFOOT_TICKS = 30 * 20;
    private static final double MOUNT_REACH = 5D;
    /** Blocks from its post at which a rider counts as back: a horse does not stop to the inch. */
    private static final double POST_RADIUS = 1.5D;

    /** @return the horse the NPC controls, if it rides one; either side */
    @Nullable
    public static AbstractHorse horse(EntityNPCInterface npc)
    {
        return npc.getVehicle() instanceof AbstractHorse horse && horse.getFirstPassenger() == npc ? horse : null;
    }

    /** @return whether the NPC goes about on a horse of its own control; either side */
    public static boolean mounted(EntityNPCInterface npc)
    {
        return horse(npc) != null;
    }

    /** @return whether the NPC sits somewhere it cannot walk off from, such as a vehicle or a gun; either side */
    public static boolean seated(EntityNPCInterface npc)
    {
        return npc.isPassenger() && !mounted(npc);
    }

    /** @return whether an NPC rides the entity and controls it */
    public static boolean carriesNpc(Entity entity)
    {
        return entity instanceof AbstractHorse && entity.getFirstPassenger() instanceof EntityNPCInterface;
    }

    /** @return whether a rider is back at its post */
    public static boolean atPost(EntityNPCInterface npc)
    {
        double x = npc.getX() - npc.getStartXPos();
        double z = npc.getZ() - npc.getStartZPos();
        return x * x + z * z <= POST_RADIUS * POST_RADIUS;
    }

    /**
     * Gives the NPC a horse to ride from now on in place of the one it has. It sits on it with its next tick in the world.
     *
     * @param horse
     *            the horse, or null to leave the NPC on foot
     * @param single
     *            whether the NPC gets no other once it has lost it
     */
    public static void equip(EntityNPCInterface npc, @Nullable ClassHorse horse, boolean single)
    {
        FlansTeams.removeHorse(npc);
        NpcHorseSettings.write(npc, horse, single);
        state(npc).setDueAt(Long.MIN_VALUE);
        state(npc).setAfootUntil(Long.MIN_VALUE);
    }

    /** Called every tick of the NPC on the server, after its goals. */
    public static void tick(EntityNPCInterface npc)
    {
        AbstractHorse ridden = horse(npc);
        NpcMountState state = state(npc);
        long now = npc.level().getGameTime();
        if (ridden != null)
        {
            if (NpcRiding.tick(npc, ridden, state))
            {
                npc.stopRiding();
                state.setAfootUntil(now + AFOOT_TICKS);
            }
            return;
        }
        boolean first = state.getDueAt() == Long.MIN_VALUE;
        if (!first && (npc.tickCount + npc.getId()) % INTERVAL != 0 || !NpcHorseSettings.present(npc) || !free(npc))
            return;
        Optional<AbstractHorse> own = FlansTeams.findHorse(npc);
        if (own.isPresent())
        {
            state.setDueAt(now + REPLACEMENT_TICKS);
            if (now >= state.getAfootUntil())
                own.filter(horse -> !horse.isVehicle() && !horse.isInWater() && horse.distanceToSqr(npc) <= MOUNT_REACH * MOUNT_REACH).ifPresent(npc::startRiding);
            return;
        }
        replace(npc, state, now);
    }

    /** Gives an NPC that has no horse a new one, when it is time. */
    private static void replace(EntityNPCInterface npc, NpcMountState state, long now)
    {
        boolean given = NpcHorseSettings.given(npc);
        if (given && NpcHorseSettings.single(npc))
        {
            state.setDueAt(Long.MAX_VALUE);
            return;
        }
        if (state.getDueAt() == Long.MIN_VALUE)
            state.setDueAt(given ? now + REPLACEMENT_TICKS : now);
        // Only the horse it starts its life with comes in the middle of a fight.
        if (given && npc.getTarget() != null)
            state.setDueAt(Math.max(state.getDueAt(), now + RETRY_TICKS));
        if (now < state.getDueAt())
            return;
        boolean mounted = NpcHorseSettings.read(npc).filter(horse -> FlansTeams.giveHorse(npc, horse)).isPresent();
        state.setDueAt(now + (mounted ? REPLACEMENT_TICKS : RETRY_TICKS));
        if (mounted)
            NpcHorseSettings.given(npc, true);
    }

    private static boolean free(EntityNPCInterface npc)
    {
        return npc.isAlive() && !npc.isKilled() && !npc.isPassenger() && !npc.isInWater();
    }

    /** The NPC starts over, after its death or because its editor was closed, and gets a horse if it has none. */
    public static void onReset(EntityNPCInterface npc)
    {
        if (npc.level().isClientSide || CloneEditor.isClone(npc) || NpcHorseSettings.single(npc))
            return;
        NpcHorseSettings.given(npc, false);
        state(npc).setDueAt(Long.MIN_VALUE);
        state(npc).setAfootUntil(Long.MIN_VALUE);
    }

    /** A killed rider falls off, and its horse runs free. */
    public static void onDeath(EntityNPCInterface npc)
    {
        if (!npc.level().isClientSide && mounted(npc))
            npc.stopRiding();
    }

    /** The horse leaves with an NPC that is taken out of the world alive. */
    public static void onDelete(EntityNPCInterface npc)
    {
        if (!npc.level().isClientSide && NpcHorseSettings.present(npc) && npc.isAlive() && !npc.isKilled())
            FlansTeams.removeHorse(npc);
    }

    private static NpcMountState state(EntityNPCInterface npc)
    {
        return NpcTacticState.of(npc).getMount();
    }
}
