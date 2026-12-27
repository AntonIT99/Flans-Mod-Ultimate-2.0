package com.wolffsmod.npcs.services;

import com.wolffsmod.npcs.sim.NpcSight;
import noppes.npcs.entity.EntityNPCInterface;
import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import java.util.*;

/** How far one NPC is with calling a squad to its fight. */
final class ReinforcementCall
{
    static final int INTERVAL = 20;
    /** Blocks behind the caller, away from its enemy, where a squad without a marked spot arrives. */
    private static final double NEAREST = 24D;
    private static final double FARTHEST = 40D;
    private static final int ATTEMPTS = 16;
    /** Seconds until the next try when there was no place out of sight. */
    private static final int RETRY = 10;

    private int fighting;

    void reset()
    {
        fighting = 0;
    }

    /** Runs once a second while the caller lives. */
    void tick(EntityNPCInterface npc, ServiceSettings settings, ServiceStore store, long now)
    {
        LivingEntity enemy = npc.getTarget();
        UUID caller = npc.getUUID();
        if (enemy == null || !enemy.isAlive() || settings.getOffers().isEmpty() || store.wait(caller, caller, now) > 0L || store.soldiersOf(caller) >= settings.get(ServiceValue.LIMIT))
        {
            fighting = 0;
            return;
        }
        ServerLevel level = (ServerLevel) npc.level();
        signal(level, npc);
        if (++fighting <= settings.get(ServiceValue.DELAY))
            return;
        fighting = 0;
        Vec3 spot = arrival(level, npc, enemy, settings.getSpots()).orElse(null);
        List<EntityNPCInterface> soldiers = spot == null ? List.of() : arrive(level, npc, settings, store, spot);
        if (soldiers.isEmpty())
        {
            store.startCooldown(caller, caller, now, RETRY);
            return;
        }
        RecruiterDesk.enlist(store, caller, true, settings.get(ServiceValue.STAY), now, soldiers);
        soldiers.forEach(soldier -> NpcServices.march(soldier, enemy, now));
        store.startCooldown(caller, caller, now, settings.get(ServiceValue.COOLDOWN));
    }

    /** Lets everybody near see and hear that the NPC is calling, so that it can be stopped. */
    private static void signal(ServerLevel level, EntityNPCInterface npc)
    {
        npc.swing(InteractionHand.OFF_HAND);
        level.sendParticles(ParticleTypes.NOTE, npc.getX(), npc.getY() + npc.getBbHeight() + 0.4D, npc.getZ(), 1, 0D, 0D, 0D, 1D);
        level.playSound(null, npc.getX(), npc.getY(), npc.getZ(), SoundEvents.NOTE_BLOCK_BIT.value(), SoundSource.HOSTILE, 1.5F, 1.4F);
    }

    /** One of the squads of the list, cut down to the soldiers the caller may still have. */
    private static List<EntityNPCInterface> arrive(ServerLevel level, EntityNPCInterface npc, ServiceSettings settings, ServiceStore store, Vec3 spot)
    {
        ServiceOffer offer = settings.getOffers().get(level.random.nextInt(settings.getOffers().size()));
        int room = settings.get(ServiceValue.LIMIT) - store.soldiersOf(npc.getUUID());
        return RecruiterDesk.muster(level, cut(RecruiterDesk.available(offer.content()), room), spot, npc.faction.id);
    }

    static List<SquadText.Member> cut(List<SquadText.Member> squad, int room)
    {
        List<SquadText.Member> fitting = new ArrayList<>();
        int left = room;
        for (SquadText.Member member : squad)
        {
            int count = Math.min(left, member.count());
            if (count > 0)
                fitting.add(new SquadText.Member(count, member.team(), member.playerClass()));
            left -= count;
        }
        return fitting;
    }

    /** The marked spot nearest to the caller, or else a place behind it that no player sees. */
    private static Optional<Vec3> arrival(ServerLevel level, EntityNPCInterface npc, LivingEntity enemy, List<ServiceSpot> spots)
    {
        if (!spots.isEmpty())
            return spots.stream().map(ServiceSpot::position).filter(spot -> level.isPositionEntityTicking(BlockPos.containing(spot))).min(Comparator.comparingDouble(npc::distanceToSqr));
        Vec3 away = npc.position().subtract(enemy.position());
        double heading = Math.atan2(away.z, away.x);
        for (int attempt = 0; attempt < ATTEMPTS; attempt++)
        {
            // The search widens from straight behind the caller to all round it.
            double angle = heading + (level.random.nextDouble() * 2D - 1D) * Math.PI * (attempt + 1) / ATTEMPTS;
            double distance = NEAREST + level.random.nextDouble() * (FARTHEST - NEAREST);
            Vec3 found = ground(level, npc.getX() + Math.cos(angle) * distance, npc.getZ() + Math.sin(angle) * distance);
            if (found != null && Math.abs(found.y - npc.getY()) <= NEAREST && hidden(level, found))
                return Optional.of(found);
        }
        return Optional.empty();
    }

    @Nullable
    private static Vec3 ground(ServerLevel level, double x, double z)
    {
        BlockPos column = BlockPos.containing(x, 0D, z);
        if (!level.isPositionEntityTicking(column))
            return null;
        BlockPos top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column);
        return level.getFluidState(top.below()).isEmpty() ? Vec3.atBottomCenterOf(top) : null;
    }

    private static boolean hidden(ServerLevel level, Vec3 spot)
    {
        Vec3 head = spot.add(0D, 1.6D, 0D);
        for (ServerPlayer player : level.players())
        {
            if (!player.isSpectator() && player.distanceToSqr(spot) < 128D * 128D && NpcSight.unobstructed(level, player.getEyePosition(), head, player))
                return false;
        }
        return true;
    }
}
