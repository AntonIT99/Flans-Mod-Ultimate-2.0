package com.wolffsmod.npcs.services;

import com.flansmodultimate.api.content.IContentType;
import com.flansmodultimate.api.driveables.FlansDriveables;
import com.flansmodultimate.api.entity.FlansEntityTypes;
import com.wolffsmod.npcs.drivers.NpcDrivers;
import noppes.npcs.entity.EntityNPCInterface;
import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.*;

/** Drives a player to a destination: waits for them to get in, drives there, lets them out and goes back to its spot. */
final class ChauffeurDesk implements ServiceDesk
{
    /** Ticks the driver waits for its passenger to get in, or back in on the way. */
    private static final int BOARDING = 60 * 20;
    private static final int LEFT_BEHIND = 15 * 20;
    /** Ticks between two refills of the vehicle on the way. */
    private static final int REFUEL_INTERVAL = 20;
    /** Ticks without getting any nearer after which a trip counts as stuck. */
    private static final int STUCK = 60 * 20;
    /** Ticks within which the driver has to be at the wheel. */
    private static final int TAKING_THE_WHEEL = 40;
    /** Blocks nearer that count as getting somewhere. */
    private static final double NEARER = 2D;
    /** Blocks beyond the place where the driver stops by itself that still count as there. */
    private static final double THERE = 3D;
    /** Speed under which the vehicle stands, so that nobody is let out of a moving one. */
    private static final double STANDING = 0.05D;
    /** Blocks within which a player sees the vehicle go, so that it drives back rather than being taken back. */
    private static final double SEEN = 64D;
    /** Blocks from its post beyond which a driver without a trip has been left somewhere. */
    private static final double ASTRAY = 48D;

    private enum Phase
    {
        GETTING_IN, WAITING, DRIVING, RETURNING
    }

    /** One ride, from getting in until the vehicle stands on its spot again. */
    private static final class Trip
    {
        private final EntityNPCInterface npc;
        private final UUID player;
        private final Entity vehicle;
        private final Vec3 destination;
        private final Vec3 home;
        private final Component name;
        @Nullable
        private final UUID payment;
        private Phase phase = Phase.GETTING_IN;
        private long since;
        private double nearest = Double.MAX_VALUE;
        private long missingSince = -1L;

        @SuppressWarnings("java:S107") // One call site, and a holder for the arguments would only repeat this class.
        private Trip(EntityNPCInterface npc, UUID player, Entity vehicle, Vec3 destination, Vec3 home, Component name, @Nullable UUID payment, long now)
        {
            this.npc = npc;
            this.player = player;
            this.vehicle = vehicle;
            this.destination = destination;
            this.home = home;
            this.name = name;
            this.payment = payment;
            since = now;
        }

        private void enter(Phase next, long now)
        {
            phase = next;
            since = now;
            nearest = Double.MAX_VALUE;
            missingSince = -1L;
        }
    }

    private final Map<UUID, Trip> trips = new HashMap<>();

    @Override
    public ServiceMenu menu(Visit visit)
    {
        IContentType type = vehicle(visit.settings()).orElse(null);
        boolean ready = type != null && !visit.settings().getSpots().isEmpty() && !trips.containsKey(visit.npc().getUUID());
        List<ServiceMenu.Row> rows = new ArrayList<>();
        List<ServiceOffer> offers = visit.settings().getOffers();
        for (int index = 0; index < offers.size(); index++)
        {
            ServiceOffer offer = offers.get(index);
            ServiceSpot spot = offer.spot();
            Component name = spot == null ? Component.translatable(MESSAGE + "no_destination") : Component.literal(BlockPos.containing(spot.position()).toShortString());
            Component tooltip = spot == null ? name : Component.translatable("wolffsmodnpcs.service.chauffeur.ride.tip", (int) Math.sqrt(visit.npc().distanceToSqr(spot.position())));
            rows.add(visit.row(index, offer, name, tooltip, ready && spot != null));
        }
        Component hint = visit.hint();
        if (type == null)
            hint = Component.translatable(MESSAGE + "missing_vehicle", visit.settings().getVehicle());
        else if (visit.settings().getSpots().isEmpty())
            hint = Component.translatable(MESSAGE + "no_spot");
        else if (trips.containsKey(visit.npc().getUUID()))
            hint = Component.translatable(MESSAGE + "on_trip");
        return new ServiceMenu(Component.translatable(visit.settings().getKind().key()), hint, rows);
    }

    static Optional<IContentType> vehicle(ServiceSettings settings)
    {
        return MotorPoolDesk.vehicle(settings.getVehicle()).filter(type -> ServiceSettings.offersVehicle(ServiceKind.CHAUFFEUR, type));
    }

    @Override
    public void choose(Visit visit, int action)
    {
        ServiceOffer offer = visit.settings().getOffers().get(action);
        ServiceSpot home = visit.settings().getSpots().get(0);
        IContentType type = vehicle(visit.settings()).orElse(null);
        if (type == null || offer.spot() == null)
            return;
        Entity vehicle = fetch(visit, type, home).orElse(null);
        if (vehicle == null)
        {
            visit.say("spots_taken");
            return;
        }
        if (!ServicePayment.take(visit.player(), offer.priceItem(), offer.priceCount()))
            return;
        UUID payment = visit.player().getAbilities().instabuild ? null : visit.store().hold(visit.player().getUUID(), offer.priceItem(), offer.priceCount());
        Component name = Component.literal(offer.label().isEmpty() ? BlockPos.containing(offer.spot().position()).toShortString() : offer.label());
        trips.put(visit.npc().getUUID(), new Trip(visit.npc(), visit.player().getUUID(), vehicle, offer.spot().position(), home.position(), name, payment, visit.now()));
        visit.startCooldown();
    }

    /** The driver's own vehicle where it still stands near the spot, or else a new one on it. */
    private static Optional<Entity> fetch(Visit visit, IContentType type, ServiceSpot home)
    {
        ServiceStore store = visit.store();
        Entity own = MotorPoolDesk.own(store, visit.npc()).orElse(null);
        boolean usable = own != null && own.position().distanceTo(home.position()) <= ASTRAY && !MotorPoolDesk.manned(own)
            && FlansEntityTypes.getDriveableType(own).filter(found -> found.getShortName().equals(type.getShortName())).isPresent();
        if (usable)
        {
            FlansDriveables.refuel(own);
            return Optional.of(own);
        }
        store.loanOf(visit.npc().getUUID()).ifPresent(store::expire);
        Optional<Entity> parked = MotorPoolDesk.park(visit.level(), type, List.of(home));
        parked.ifPresent(vehicle -> store.lend(vehicle.getUUID(), visit.npc().getUUID(), visit.npc().getUUID(), visit.level().dimension().location(), vehicle.blockPosition(), 0, visit.now()));
        return parked;
    }

    /** @return where the driver is bound for, or null while it waits or has no trip */
    @Nullable
    Vec3 destination(EntityNPCInterface npc)
    {
        Trip trip = trips.get(npc.getUUID());
        if (trip == null || trip.phase == Phase.GETTING_IN || trip.phase == Phase.WAITING)
            return null;
        return trip.phase == Phase.DRIVING ? trip.destination : trip.home;
    }

    boolean onTrip(EntityNPCInterface npc)
    {
        return !trips.isEmpty() && trips.containsKey(npc.getUUID());
    }

    void tick(MinecraftServer server, ServiceStore store, long now)
    {
        for (Trip trip : List.copyOf(trips.values()))
            tick(server, store, trip, now);
    }

    private void tick(MinecraftServer server, ServiceStore store, Trip trip, long now)
    {
        ServerPlayer player = server.getPlayerList().getPlayer(trip.player);
        boolean broken = trip.vehicle.isRemoved() || FlansEntityTypes.isWreck(trip.vehicle) || !trip.npc.isAlive() || trip.npc.isKilled() || trip.npc.isRemoved();
        if (!broken && trip.phase == Phase.GETTING_IN)
        {
            getIn(store, trip, player, now);
            return;
        }
        if (broken || !VehicleSeats.aboard(trip.npc, trip.vehicle))
        {
            fail(store, trip, player);
            return;
        }
        // Its job is to drive: it neither stops to fight nor runs dry on the way.
        if (trip.npc.getTarget() != null)
            trip.npc.setTarget(null);
        if (now % REFUEL_INTERVAL == 0)
            FlansDriveables.refuel(trip.vehicle);
        switch (trip.phase)
        {
            case GETTING_IN, WAITING -> await(store, trip, player, now);
            case DRIVING -> drive(store, trip, player, now);
            case RETURNING -> comeBack(trip, now);
        }
    }

    /** A vehicle that was only just put out has its seats a tick later. */
    private void getIn(ServiceStore store, Trip trip, @Nullable ServerPlayer player, long now)
    {
        if (NpcDrivers.takeWheel(trip.npc, trip.vehicle))
        {
            trip.enter(Phase.WAITING, now);
            NpcServices.say(trip.npc, player, "get_in", trip.name);
        }
        else if (now - trip.since > TAKING_THE_WHEEL)
        {
            store.refund(trip.payment);
            NpcServices.say(trip.npc, player, "cannot_drive");
            end(trip);
        }
    }

    private void await(ServiceStore store, Trip trip, @Nullable ServerPlayer player, long now)
    {
        if (player != null && VehicleSeats.aboard(player, trip.vehicle))
        {
            trip.enter(Phase.DRIVING, now);
            NpcServices.say(trip.npc, player, "on_the_way", trip.name);
        }
        else if (now - trip.since > BOARDING)
        {
            store.refund(trip.payment);
            NpcServices.say(trip.npc, player, "never_got_in");
            end(trip);
        }
    }

    private void drive(ServiceStore store, Trip trip, @Nullable ServerPlayer player, long now)
    {
        double distance = horizontal(trip.vehicle.position(), trip.destination);
        if (distance <= stopping(trip.vehicle) && trip.vehicle.getDeltaMovement().horizontalDistance() < STANDING)
        {
            store.spend(trip.payment);
            if (player != null && VehicleSeats.aboard(player, trip.vehicle))
                player.stopRiding();
            NpcServices.say(trip.npc, player, "arrived", trip.name);
            trip.enter(Phase.RETURNING, now);
            return;
        }
        if (player != null && VehicleSeats.aboard(player, trip.vehicle))
            trip.missingSince = -1L;
        else if (trip.missingSince < 0L)
            trip.missingSince = now;
        else if (now - trip.missingSince > LEFT_BEHIND)
        {
            // Getting out on the way ends the ride where the passenger wanted it to end.
            store.spend(trip.payment);
            NpcServices.say(trip.npc, player, "got_out");
            trip.enter(Phase.RETURNING, now);
            return;
        }
        if (stuck(trip, distance, now))
        {
            store.refund(trip.payment);
            NpcServices.say(trip.npc, player, "stuck");
            trip.enter(Phase.RETURNING, now);
        }
    }

    private void comeBack(Trip trip, long now)
    {
        double distance = horizontal(trip.vehicle.position(), trip.home);
        boolean arrived = distance <= stopping(trip.vehicle) && trip.vehicle.getDeltaMovement().horizontalDistance() < STANDING;
        boolean seen = trip.vehicle.level().hasNearbyAlivePlayer(trip.vehicle.getX(), trip.vehicle.getY(), trip.vehicle.getZ(), SEEN);
        if (arrived)
            end(trip);
        // With nobody left to watch, its chunks are about to be unloaded, which would leave the driver out there.
        else if ((!seen || stuck(trip, distance, now)) && !carriesPassenger(trip))
        {
            end(trip);
            MotorPoolDesk.remove(trip.vehicle);
            goHome(trip.npc);
        }
    }

    private static boolean carriesPassenger(Trip trip)
    {
        return VehicleSeats.riders(trip.vehicle).anyMatch(rider -> rider != trip.npc);
    }

    private static boolean stuck(Trip trip, double distance, long now)
    {
        if (distance < trip.nearest - NEARER)
        {
            trip.nearest = distance;
            trip.since = now;
        }
        return now - trip.since > STUCK;
    }

    /** Blocks from its goal at which a driver of this vehicle comes to a stop, with some to spare. */
    static double stopping(Entity vehicle)
    {
        return Math.max(6D, vehicle.getBbWidth() * 0.5D + 4D) + THERE;
    }

    private static double horizontal(Vec3 from, Vec3 to)
    {
        return Math.hypot(from.x - to.x, from.z - to.z);
    }

    private void fail(ServiceStore store, Trip trip, @Nullable ServerPlayer player)
    {
        if (trip.phase != Phase.RETURNING)
        {
            store.refund(trip.payment);
            NpcServices.say(trip.npc, player, "trip_failed");
        }
        end(trip);
    }

    private void end(Trip trip)
    {
        trips.remove(trip.npc.getUUID());
        if (VehicleSeats.aboard(trip.npc, trip.vehicle))
            NpcDrivers.disembark(trip.npc);
    }

    /** Brings a driver back that was left somewhere, as by a server stopped during its trip. */
    void recover(EntityNPCInterface npc)
    {
        if (onTrip(npc) || !npc.isAlive() || npc.isKilled())
            return;
        Entity mount = npc.getVehicle();
        if (mount != null && MotorPoolDesk.own(ServiceStore.get(((ServerLevel) npc.level()).getServer()), npc).filter(vehicle -> VehicleSeats.aboard(npc, vehicle)).isPresent())
            NpcDrivers.disembark(npc);
        BlockPos post = npc.ais.startPos();
        if (!npc.isPassenger() && !npc.isAttacking() && npc.ais.getMovingType() == 0 && npc.distanceToSqr(Vec3.atBottomCenterOf(post)) > ASTRAY * ASTRAY)
            goHome(npc);
    }

    private static void goHome(EntityNPCInterface npc)
    {
        BlockPos post = npc.ais.startPos();
        npc.stopRiding();
        npc.level().getChunk(post);
        npc.getNavigation().stop();
        npc.teleportTo(post.getX() + 0.5D, post.getY(), post.getZ() + 0.5D);
    }

    void clear()
    {
        trips.clear();
    }
}
