package com.wolffsmod.npcs.services;

import com.flansmodultimate.api.FlansModApi;
import com.flansmodultimate.api.content.IContentType;
import com.flansmodultimate.api.driveables.FlansDriveables;
import com.flansmodultimate.api.driveables.IDriveableType;
import com.flansmodultimate.api.entity.FlansEntityTypes;
import com.wolffsmod.npcs.services.ServiceStore.Loan;
import noppes.npcs.entity.EntityNPCInterface;
import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.AABB;

import java.util.*;

/** Lends vehicles: one per player, taken back by the keeper or removed once it was left alone for long enough. */
final class MotorPoolDesk implements ServiceDesk
{
    private static final int RETURN = 1000;
    /** Blocks from the keeper within which a vehicle is handed back. */
    private static final double RETURN_RANGE = 32D;
    /** Blocks within which a player counts as looking after a lent vehicle. */
    private static final double ATTENDED = 32D;
    /** Blocks round a parking spot in which another vehicle takes it up. */
    private static final double PARKED = 2D;

    @Override
    public ServiceMenu menu(Visit visit)
    {
        List<ServiceMenu.Row> rows = new ArrayList<>();
        Loan loan = visit.store().loanOf(visit.player().getUUID()).orElse(null);
        if (loan != null)
            rows.add(new ServiceMenu.Row(RETURN, Component.translatable("wolffsmodnpcs.service.motor_pool.return"), Component.empty(),
                Component.translatable("wolffsmodnpcs.service.motor_pool.return.tip", (int) RETURN_RANGE), returnable(visit, loan)));
        List<ServiceOffer> offers = visit.settings().getOffers();
        for (int index = 0; index < offers.size(); index++)
        {
            ServiceOffer offer = offers.get(index);
            IContentType type = vehicle(offer.content()).orElse(null);
            Component name = type == null ? Component.literal(offer.content()) : type.getNameComponent();
            Component tooltip = tooltip(visit, offer, type, loan);
            rows.add(visit.row(index, offer, name, tooltip, type != null && loan == null));
        }
        return new ServiceMenu(Component.translatable(visit.settings().getKind().key()), visit.hint(), rows);
    }

    private static Component tooltip(Visit visit, ServiceOffer offer, @Nullable IContentType type, @Nullable Loan loan)
    {
        if (type == null)
            return Component.translatable(MESSAGE + "missing_vehicle", offer.content());
        if (loan != null)
            return Component.translatable(MESSAGE + "has_vehicle");
        return Component.translatable("wolffsmodnpcs.service.motor_pool.take.tip", visit.settings().get(ServiceValue.REMOVAL));
    }

    static Optional<IContentType> vehicle(String shortName)
    {
        return FlansModApi.getType(shortName).filter(IDriveableType.class::isInstance);
    }

    private static boolean returnable(Visit visit, Loan loan)
    {
        Entity vehicle = visit.level().getEntity(loan.getVehicle());
        return vehicle != null && vehicle.distanceTo(visit.npc()) <= RETURN_RANGE + reach(vehicle) && !manned(vehicle);
    }

    private static double reach(Entity vehicle)
    {
        return vehicle.getBbWidth() * 0.5D;
    }

    /** Whether anybody sits in the vehicle. */
    static boolean manned(Entity vehicle)
    {
        return VehicleSeats.riders(vehicle).findAny().isPresent();
    }

    @Override
    public void choose(Visit visit, int action)
    {
        Loan loan = visit.store().loanOf(visit.player().getUUID()).orElse(null);
        if (action == RETURN)
        {
            if (loan == null)
                return;
            if (!returnable(visit, loan))
            {
                visit.say("return_too_far", (int) RETURN_RANGE);
                return;
            }
            remove(visit.level().getEntity(loan.getVehicle()));
            visit.store().endLoan(loan.getVehicle());
            visit.say("returned");
            return;
        }
        if (loan != null)
        {
            visit.say("has_vehicle");
            return;
        }
        ServiceOffer offer = visit.settings().getOffers().get(action);
        IContentType type = vehicle(offer.content()).orElse(null);
        if (type == null)
        {
            visit.say("missing_vehicle", offer.content());
            return;
        }
        Entity vehicle = park(visit.level(), type, visit.settings().getSpots()).orElse(null);
        if (vehicle == null)
        {
            visit.say(visit.settings().getSpots().isEmpty() ? "no_spot" : "spots_taken");
            return;
        }
        if (!ServicePayment.take(visit.player(), offer.priceItem(), offer.priceCount()))
        {
            remove(vehicle);
            return;
        }
        visit.store().lend(vehicle.getUUID(), visit.player().getUUID(), visit.npc().getUUID(), visit.level().dimension().location(), vehicle.blockPosition(), visit.settings().get(ServiceValue.REMOVAL) * 60 * 20,
            visit.now());
        visit.startCooldown();
        visit.say("lent", type.getNameComponent(), vehicle.getBlockX(), vehicle.getBlockY(), vehicle.getBlockZ());
    }

    /** Puts a fuelled and armed vehicle on the first spot that is free. */
    static Optional<Entity> park(ServerLevel level, IContentType type, List<ServiceSpot> spots)
    {
        for (ServiceSpot spot : spots)
        {
            // A spot out of sight is loaded for this, as the vehicle has to stand somewhere.
            level.getChunk(BlockPos.containing(spot.position()));
            if (taken(level, type, spot))
                continue;
            Optional<Entity> vehicle = FlansEntityTypes.spawnDriveable(level, type, spot.position(), spot.yaw(), 1F);
            if (vehicle.isPresent())
            {
                FlansDriveables.refuel(vehicle.get());
                FlansDriveables.rearm(vehicle.get());
                return vehicle;
            }
        }
        return Optional.empty();
    }

    private static boolean taken(ServerLevel level, IContentType type, ServiceSpot spot)
    {
        double half = FlansEntityTypes.getHullFootprint(type).map(hull -> Math.max(hull.width(), hull.length()) * 0.5D).orElse(PARKED);
        AABB area = AABB.ofSize(spot.position(), half * 2D, 6D, half * 2D);
        return !level.getEntities((Entity) null, area, entity -> FlansEntityTypes.getDriveableType(entity).isPresent() && entity.isAlive()).isEmpty();
    }

    /** Takes a vehicle out of the world without a trace of what is in it. */
    static void remove(Entity vehicle)
    {
        List<Entity> riders = VehicleSeats.riders(vehicle).toList();
        riders.forEach(Entity::stopRiding);
        vehicle.discard();
    }

    /** Removes lent vehicles nobody looks after, and lets the borrowers of those that are gone have another. */
    static void watch(MinecraftServer server, ServiceStore store, long now)
    {
        for (Loan loan : store.loans())
        {
            ServerLevel level = server.getLevel(ResourceKey.create(Registries.DIMENSION, loan.getDimension()));
            if (level == null)
            {
                store.endLoan(loan.getVehicle());
                continue;
            }
            Entity vehicle = level.getEntity(loan.getVehicle());
            if (vehicle != null)
                watch(server, store, loan, vehicle, now);
            else if (level.areEntitiesLoaded(new ChunkPos(loan.getPosition()).toLong()) && level.isPositionEntityTicking(loan.getPosition()))
                store.miss(loan, now);
            else if (!loan.isMissing() && abandoned(loan, now))
                expire(server, store, loan);
        }
    }

    private static void watch(MinecraftServer server, ServiceStore store, Loan loan, Entity vehicle, long now)
    {
        if (FlansEntityTypes.isWreck(vehicle))
        {
            store.endLoan(loan.getVehicle());
            return;
        }
        boolean used = manned(vehicle) || vehicle.level().hasNearbyAlivePlayer(vehicle.getX(), vehicle.getY(), vehicle.getZ(), ATTENDED + reach(vehicle));
        store.seen(loan, vehicle.blockPosition(), used, now);
        if (loan.isExpired())
        {
            if (!manned(vehicle))
            {
                remove(vehicle);
                store.endLoan(loan.getVehicle());
            }
            return;
        }
        if (abandoned(loan, now))
            expire(server, store, loan);
    }

    private static boolean abandoned(Loan loan, long now)
    {
        return !loan.isExpired() && loan.getPatience() > 0 && now - loan.getLastUsed() >= loan.getPatience();
    }

    private static void expire(MinecraftServer server, ServiceStore store, Loan loan)
    {
        store.expire(loan);
        ServerPlayer borrower = server.getPlayerList().getPlayer(loan.getBorrower());
        if (borrower != null)
            borrower.displayClientMessage(Component.translatable(MESSAGE + "loan_over"), false);
    }

    /** @return the vehicle the NPC put out for itself, when it is loaded and still runs */
    static Optional<Entity> own(ServiceStore store, EntityNPCInterface npc)
    {
        return store.loanOf(npc.getUUID()).map(loan -> ((ServerLevel) npc.level()).getEntity(loan.getVehicle())).filter(vehicle -> vehicle.isAlive() && !FlansEntityTypes.isWreck(vehicle));
    }
}
