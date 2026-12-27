package com.wolffsmod.npcs.services;

import com.flansmodultimate.api.content.IContentType;
import com.flansmodultimate.api.driveables.FlansDriveables;
import com.flansmodultimate.api.entity.FlansEntityTypes;
import noppes.npcs.entity.EntityNPCInterface;
import org.jetbrains.annotations.Nullable;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.*;

/** Repairs, refuels and rearms the player's vehicle where it is parked. The work takes effect at its end. */
final class WorkshopDesk implements ServiceDesk
{
    /** Blocks a vehicle may shift, as by sagging on its wheels, without counting as driven off. */
    private static final double MOVED = 2D;
    private static final int EFFECT_INTERVAL = 20;
    /** Each repair gives one part a twentieth of its hit points back, so this is more than any vehicle needs. */
    private static final int MOST_REPAIRS = 4096;
    private static final int WHOLE_PART = 1_000_000;

    /** Work under way on a vehicle. */
    private record Work(EntityNPCInterface npc, UUID player, Entity vehicle, Vec3 place, WorkshopTask task, @Nullable UUID payment, long until)
    {}

    private final Map<UUID, Work> works = new HashMap<>();

    @Override
    public ServiceMenu menu(Visit visit)
    {
        int range = visit.settings().get(ServiceValue.RANGE);
        Entity vehicle = vehicle(visit.npc(), visit.player(), range).orElse(null);
        List<ServiceMenu.Row> rows = new ArrayList<>();
        for (WorkshopTask task : WorkshopTask.values())
        {
            ServiceOffer offer = visit.settings().getOffers().get(task.ordinal());
            OptionalDouble missing = vehicle == null ? OptionalDouble.empty() : missing(vehicle, task);
            int count = WorkshopTask.price(offer.priceCount(), missing.orElse(0D));
            Component label = missing.isEmpty() ? Component.translatable(task.key())
                : Component.translatable("wolffsmodnpcs.service.workshop.state", Component.translatable(task.key()), (int) Math.floor((1D - missing.getAsDouble()) * 100D));
            Component price = ServicePayment.text(offer.priceItem(), count);
            boolean needed = missing.isPresent() && missing.getAsDouble() > 0D;
            boolean affordable = ServicePayment.affordable(visit.player(), offer.priceItem(), count);
            Component tooltip = tooltip(visit, vehicle, task, price, needed, affordable);
            rows.add(new ServiceMenu.Row(task.ordinal(), label, needed ? price : Component.empty(), tooltip, needed && affordable && !works.containsKey(vehicle.getUUID())));
        }
        Component hint = vehicle == null ? Component.translatable(MESSAGE + "no_vehicle", range) : Component.translatable("wolffsmodnpcs.service.workshop.vehicle", name(vehicle));
        return new ServiceMenu(Component.translatable(visit.settings().getKind().key()), hint, rows);
    }

    /** @return why the work cannot be ordered, or else what it does */
    private Component tooltip(Visit visit, @Nullable Entity vehicle, WorkshopTask task, Component price, boolean needed, boolean affordable)
    {
        if (vehicle == null)
            return Component.translatable(MESSAGE + "no_vehicle", visit.settings().get(ServiceValue.RANGE));
        if (works.containsKey(vehicle.getUUID()))
            return Component.translatable(MESSAGE + "work_going_on");
        if (!needed)
            return Component.translatable(MESSAGE + "nothing_to_do");
        if (!affordable)
            return Component.translatable(MESSAGE + "cannot_pay", price);
        return Component.translatable(task.key() + ".tip", visit.settings().get(ServiceValue.DELAY));
    }

    private static Component name(Entity vehicle)
    {
        return FlansEntityTypes.getDriveableType(vehicle).<Component>map(IContentType::getNameComponent).orElseGet(vehicle::getName);
    }

    /** The nearest vehicle that is the player's, or nobody's, and that no one else sits in. */
    private static Optional<Entity> vehicle(EntityNPCInterface npc, ServerPlayer player, double range)
    {
        AABB area = new AABB(npc.blockPosition()).inflate(range);
        return npc.level().getEntities((Entity) null, area, entity -> FlansEntityTypes.getDriveableType(entity).isPresent() && entity.isAlive() && !FlansEntityTypes.isWreck(entity)).stream()
            .filter(entity -> FlansEntityTypes.getOwner(entity).map(player.getUUID()::equals).orElse(true) && VehicleSeats.riders(entity).allMatch(rider -> rider == player || rider == player.getVehicle()))
            .min(Comparator.comparing((Entity entity) -> FlansEntityTypes.getOwner(entity).isEmpty()).thenComparingDouble(player::distanceToSqr));
    }

    /** @return the share of the work there is to do, or empty when the vehicle takes none of it */
    private static OptionalDouble missing(Entity vehicle, WorkshopTask task)
    {
        OptionalDouble share = switch (task)
        {
            case REPAIR -> FlansEntityTypes.getHealthShare(vehicle);
            case REFUEL -> FlansEntityTypes.getFuelShare(vehicle);
            case REARM -> FlansDriveables.getAmmunitionShare(vehicle);
        };
        // Rounding must not leave a hundredth of a percent to pay for.
        if (share.isEmpty())
            return share;
        return OptionalDouble.of(share.getAsDouble() > 0.999D ? 0D : 1D - Math.max(0D, share.getAsDouble()));
    }

    @Override
    public void choose(Visit visit, int action)
    {
        WorkshopTask task = WorkshopTask.values()[action];
        Entity vehicle = vehicle(visit.npc(), visit.player(), visit.settings().get(ServiceValue.RANGE)).orElse(null);
        if (vehicle == null)
            return;
        ServiceOffer offer = visit.settings().getOffers().get(action);
        int count = WorkshopTask.price(offer.priceCount(), missing(vehicle, task).orElse(0D));
        if (!ServicePayment.take(visit.player(), offer.priceItem(), count))
            return;
        UUID payment = visit.player().getAbilities().instabuild ? null : visit.store().hold(visit.player().getUUID(), offer.priceItem(), count);
        int seconds = visit.settings().get(ServiceValue.DELAY);
        works.put(vehicle.getUUID(), new Work(visit.npc(), visit.player().getUUID(), vehicle, vehicle.position(), task, payment, visit.now() + seconds * 20L));
        visit.say("work_started", Component.translatable(task.key()), seconds);
    }

    void tick(MinecraftServer server, ServiceStore store, long now)
    {
        for (Work work : List.copyOf(works.values()))
        {
            ServerPlayer player = server.getPlayerList().getPlayer(work.player());
            boolean gone = work.vehicle().isRemoved() || FlansEntityTypes.isWreck(work.vehicle()) || work.vehicle().position().distanceTo(work.place()) > MOVED;
            if (gone || !work.npc().isAlive() || work.npc().isKilled() || work.npc().isRemoved())
            {
                works.remove(work.vehicle().getUUID());
                store.refund(work.payment());
                NpcServices.say(work.npc(), player, gone ? "work_moved" : "work_stopped");
            }
            else if (now >= work.until())
            {
                works.remove(work.vehicle().getUUID());
                store.spend(work.payment());
                finish(work);
                NpcServices.say(work.npc(), player, "work_done", Component.translatable(work.task().key()));
            }
            else if (now % EFFECT_INTERVAL == 0L)
                effect(work);
        }
    }

    private static void finish(Work work)
    {
        switch (work.task())
        {
            case REPAIR ->
            {
                int repairs = 0;
                while (repairs < MOST_REPAIRS && FlansEntityTypes.repair(work.vehicle(), work.npc().getEyePosition(), WHOLE_PART))
                    repairs++;
            }
            case REFUEL -> FlansDriveables.refuel(work.vehicle());
            case REARM -> FlansDriveables.rearm(work.vehicle());
        }
    }

    private static void effect(Work work)
    {
        work.npc().swing(InteractionHand.MAIN_HAND);
        AABB box = work.vehicle().getBoundingBox();
        ((ServerLevel) work.vehicle().level()).sendParticles(work.task() == WorkshopTask.REPAIR ? ParticleTypes.CRIT : ParticleTypes.HAPPY_VILLAGER, box.getCenter().x, box.getCenter().y,
            box.getCenter().z, 8, box.getXsize() * 0.3D, box.getYsize() * 0.3D, box.getZsize() * 0.3D, 0D);
    }

    void clear()
    {
        works.clear();
    }
}
