package com.flansmodultimate.common.entity;

import com.flansmodultimate.common.teams.TeamsManager;
import com.flansmodultimate.common.types.JetpackType;
import com.flansmodultimate.network.PacketHandler;
import com.flansmodultimate.network.client.PacketMobJetpack;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Jetpacks worn by anything but a player. The server moves these entities, so whatever steers one asks for thrust tick by
 * tick; the fuel, the softened fall and the exhaust follow the same rules as for players. Server thread.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class MobJetpacks
{
    /** Only entities that have used up fuel: one without an entry has a full tank. */
    private static final Map<LivingEntity, Flight> FLIGHTS = new WeakHashMap<>();

    /** @return how full the entity's tank is, from 0 to 1 */
    public static float getFuel(LivingEntity wearer)
    {
        Flight flight = FLIGHTS.get(wearer);
        return flight == null ? 1F : flight.getFuel();
    }

    /**
     * Thrusts for this tick toward the wanted velocity, in blocks per tick.
     *
     * @return whether the jetpack thrusts
     */
    public static boolean fly(LivingEntity wearer, Vec3 velocity)
    {
        if (wearer.level().isClientSide || wearer instanceof Player || !wearer.isAlive() || wearer.isPassenger() || wearer.isInWater() || wearer.isInLava())
            return false;
        JetpackType jetpack = JetpackSupport.getWorn(wearer);
        if (jetpack == null || getFuel(wearer) <= 0F || TeamsManager.getInstance().isFlagFlightRestricted(wearer))
            return false;
        Flight flight = FLIGHTS.computeIfAbsent(wearer, entity -> new Flight());
        flight.thrustedAt = wearer.level().getGameTime();
        if (!flight.isThrusting())
        {
            flight.setThrusting(true);
            PacketHandler.sendToTracking(new PacketMobJetpack(wearer.getId(), true), wearer);
        }
        wearer.setDeltaMovement(jetpack.steered(wearer.getDeltaMovement(), velocity));
        wearer.hasImpulse = true;
        return true;
    }

    /** Each tick of a living entity: burns or refills the fuel and ends a thrust nothing asked for any more. */
    public static void tick(LivingEntity wearer)
    {
        if (FLIGHTS.isEmpty() || wearer instanceof Player)
            return;
        Flight flight = FLIGHTS.get(wearer);
        if (flight == null)
            return;
        JetpackType jetpack = JetpackSupport.getWorn(wearer);
        if (flight.isThrusting() && (jetpack == null || flight.getFuel() <= 0F || !wearer.isAlive() || wearer.level().getGameTime() - flight.thrustedAt > 1L))
        {
            flight.setThrusting(false);
            PacketHandler.sendToTracking(new PacketMobJetpack(wearer.getId(), false), wearer);
        }
        wearer.fallDistance = flight.brakedFall(wearer.fallDistance, wearer.getY());
        if (jetpack != null)
            flight.tickFuel(jetpack, wearer.onGround() || wearer.isPassenger(), false);
        if (!flight.isThrusting() && flight.getFuel() >= 1F)
            FLIGHTS.remove(wearer);
    }

    /** Tells a player who just started seeing the entity that it is thrusting. */
    public static void sendTo(LivingEntity wearer, ServerPlayer tracker)
    {
        Flight flight = FLIGHTS.get(wearer);
        if (flight != null && flight.isThrusting())
            PacketHandler.sendTo(new PacketMobJetpack(wearer.getId(), true), tracker);
    }

    private static final class Flight extends JetpackState
    {
        /** Game time of the last tick something asked for thrust. */
        private long thrustedAt;
    }
}
