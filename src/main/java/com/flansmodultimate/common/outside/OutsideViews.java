package com.flansmodultimate.common.outside;

import com.flansmodultimate.api.outside.OutsideLimits;
import com.flansmodultimate.common.entity.Driveable;
import com.flansmodultimate.common.entity.EntityDistancePolicy;
import com.flansmodultimate.common.entity.EntityPairingUpdate;
import com.flansmodultimate.common.entity.Seat;
import com.flansmodultimate.common.entity.Wheel;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Lets people in the rooms of a ship, which are in a dimension of their own, see the world around the ship: the driveables there with
 * their crews, shots, explosions, lightning, and whoever else is about.
 *
 * <p>
 * Everybody in the rooms has an {@link OutsideWatcher} among those who see the entities outside, so the game works out nothing twice and
 * sends them what it sends the players there. What is near is looked through once for the whole ship and only now and then. Without
 * anybody in such rooms this costs nothing. Server thread only.
 * </p>
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class OutsideViews
{
    /** Ticks between two looks around a ship. */
    private static final int CHOICE_INTERVAL = 10;
    /** Ticks a view lasts without being renewed. */
    private static final int LIFETIME = 40;
    /** Shots and the like that a ship shows at most at the same time. */
    private static final int MAX_EFFECTS = 96;
    private static final int MAX_LIGHTNING = 16;
    /** How far particles of the game show from ships, in blocks. */
    private static final double PARTICLE_RANGE = 96D;

    /** By the id of the ship. */
    private static final Map<UUID, View> VIEWS = new HashMap<>();

    private static final class View
    {
        private final ServerLevel level;
        private final Map<UUID, OutsideWatcher> watchers = new HashMap<>();
        private final Set<Entity> shown = Collections.newSetFromMap(new IdentityHashMap<>());
        private Entity ship;
        private OutsideLimits limits;
        private int age;
        private int ticks;
        private int effects;

        private View(Entity ship, ServerLevel level, OutsideLimits limits)
        {
            this.ship = ship;
            this.level = level;
            this.limits = limits;
            // Ships whose crews came aboard at the same time do not look around in the same tick.
            ticks = Math.floorMod(ship.getId(), CHOICE_INTERVAL);
        }

        private void renew(Entity ship, Collection<ServerPlayer> crew, OutsideLimits limits)
        {
            boolean first = watchers.isEmpty();
            this.ship = ship;
            this.limits = limits;
            age = 0;
            for (Iterator<OutsideWatcher> left = watchers.values().iterator(); left.hasNext();)
            {
                OutsideWatcher watcher = left.next();
                if (!crew.contains(watcher.getPlayer()))
                {
                    left.remove();
                    dismiss(watcher);
                }
            }
            for (ServerPlayer player : crew)
            {
                if (watchers.containsKey(player.getUUID()))
                    continue;
                OutsideWatcher watcher = new OutsideWatcher(player, level);
                watchers.put(player.getUUID(), watcher);
                shown.forEach(entity -> pairing(level).flansmodultimateWatch(entity, watcher));
            }
            if (first)
                choose();
        }

        private void dismiss(OutsideWatcher watcher)
        {
            shown.forEach(entity -> pairing(level).flansmodultimateUnwatch(entity, watcher));
            watcher.end();
        }

        private void close()
        {
            watchers.values().forEach(this::dismiss);
            watchers.clear();
            shown.clear();
        }

        /** @return whether it is over */
        private boolean tick()
        {
            if (++age > LIFETIME)
            {
                close();
                return true;
            }
            if (++ticks % CHOICE_INTERVAL == 0)
                choose();
            watchers.values().forEach(OutsideWatcher::flush);
            return false;
        }

        private void choose()
        {
            OutsideChoice<Entity> driveables = new OutsideChoice<>(limits.driveables(), shown::contains);
            OutsideChoice<Entity> others = new OutsideChoice<>(limits.others(), shown::contains);
            OutsideChoice<Entity> shots = new OutsideChoice<>(MAX_EFFECTS, shown::contains);
            OutsideChoice<Entity> lightning = new OutsideChoice<>(MAX_LIGHTNING, shown::contains);
            double reach = EntityDistancePolicy.largeHullReach(ship);
            for (Entity entity : level.getAllEntities())
            {
                OutsideKind kind = OutsideKind.of(entity);
                if (kind == OutsideKind.NONE || entity == ship || entity.isRemoved())
                    continue;
                double distance = entity.distanceToSqr(ship);
                switch (kind)
                {
                    case DRIVEABLE -> driveables.offer(entity, distance, reached(limits.driveableRange(), reach + EntityDistancePolicy.largeHullReach(entity)));
                    case OTHER -> others.offer(entity, distance, reached(limits.otherRange(), reach));
                    case LIGHTNING -> lightning.offer(entity, distance, reached(limits.shotRange(), reach));
                    default -> shots.offer(entity, distance, reached(limits.shotRange(), reach));
                }
            }
            Set<Entity> chosen = Collections.newSetFromMap(new IdentityHashMap<>());
            driveables.nearest().forEach(entity -> addWithCrew((Driveable) entity, chosen));
            for (Entity entity : others.nearest())
            {
                chosen.add(entity);
                entity.getIndirectPassengers().forEach(chosen::add);
            }
            List<Entity> flying = shots.nearest();
            chosen.addAll(flying);
            chosen.addAll(lightning.nearest());
            effects = flying.size();

            shown.removeIf(entity ->
            {
                if (chosen.contains(entity))
                    return false;
                watchers.values().forEach(watcher -> pairing(level).flansmodultimateUnwatch(entity, watcher));
                return true;
            });
            chosen.forEach(this::show);
        }

        private void show(Entity entity)
        {
            if (shown.contains(entity))
                return;
            boolean seen = false;
            for (OutsideWatcher watcher : watchers.values())
                seen |= pairing(level).flansmodultimateWatch(entity, watcher);
            if (seen)
                shown.add(entity);
        }

        /** Shows what has just come into the world at once if it would be gone before the next look around. */
        private void came(Entity entity)
        {
            boolean counted = !(entity instanceof LightningBolt);
            if (counted && effects >= MAX_EFFECTS || limits.shotRange() <= 0 || shown.contains(entity))
                return;
            double range = reached(limits.shotRange(), EntityDistancePolicy.largeHullReach(ship));
            if (entity.distanceToSqr(ship) > range * range)
                return;
            if (counted)
                effects++;
            show(entity);
        }

        /** A range of 0 switches something off, however large the ships are. */
        private static double reached(int range, double hulls)
        {
            return range <= 0 ? 0D : range + hulls;
        }

        private static void addWithCrew(Driveable driveable, Set<Entity> chosen)
        {
            chosen.add(driveable);
            driveable.getIndirectPassengers().forEach(chosen::add);
            for (Seat seat : driveable.getSeats())
            {
                if (seat == null || seat.isRemoved())
                    continue;
                chosen.add(seat);
                seat.getIndirectPassengers().forEach(chosen::add);
            }
            for (Wheel wheel : driveable.getWheels())
            {
                if (wheel != null && !wheel.isRemoved())
                    chosen.add(wheel);
            }
        }

        private static EntityPairingUpdate pairing(ServerLevel level)
        {
            return (EntityPairingUpdate) level.getChunkSource().chunkMap;
        }
    }

    /** Shows the crew what is around the ship. It has to be called again every few ticks, or the view ends. */
    public static void show(Entity ship, Collection<ServerPlayer> crew, OutsideLimits limits)
    {
        View view = VIEWS.get(ship.getUUID());
        if (view != null && (crew.isEmpty() || view.level != ship.level()))
        {
            VIEWS.remove(ship.getUUID());
            view.close();
            view = null;
        }
        if (crew.isEmpty() || !(ship.level() instanceof ServerLevel level))
            return;
        if (view == null)
        {
            view = new View(ship, level, limits);
            VIEWS.put(ship.getUUID(), view);
        }
        view.renew(ship, crew, limits);
    }

    /** At the end of every server tick. */
    public static void tick()
    {
        if (VIEWS.isEmpty())
            return;
        VIEWS.values().removeIf(View::tick);
        OutsideWatcher.forgetPacked();
    }

    /** When the server stops. */
    public static void clear()
    {
        VIEWS.clear();
        OutsideWatcher.forgetPacked();
    }

    // What the trackers report

    /** The entity has come into the world, or into another part of it. */
    public static void moved(Entity entity)
    {
        if (VIEWS.isEmpty())
            return;
        OutsideKind kind = OutsideKind.of(entity);
        if (kind == OutsideKind.EFFECT || kind == OutsideKind.LIGHTNING)
            in(entity.level().dimension(), view -> view.came(entity));
    }

    /** The entity has left the world, and its watchers know. */
    public static void left(Entity entity)
    {
        if (!VIEWS.isEmpty())
            VIEWS.values().forEach(view -> view.shown.remove(entity));
    }

    // What happens at a place

    /**
     * Passes on something the players around a place are sent, such as a sound or an explosion.
     *
     * @param nearest
     *            leaves out the ships closer than this
     */
    public static void send(ResourceKey<Level> dimension, Vec3 place, double nearest, double range, Packet<?> packet)
    {
        if (!VIEWS.isEmpty())
            around(dimension, place, nearest, range, watcher -> watcher.send(packet));
    }

    /** Does the same for what is still to be sent, which the action sends the player it is given. */
    public static void redirect(ResourceKey<Level> dimension, Vec3 place, double nearest, double range, Consumer<ServerPlayer> action)
    {
        if (!VIEWS.isEmpty())
            around(dimension, place, nearest, range, watcher -> watcher.redirect(() -> action.accept(watcher.getPlayer())));
    }

    /** Does the same for everything in the dimension, wherever it is. */
    public static void redirect(ResourceKey<Level> dimension, Consumer<ServerPlayer> action)
    {
        if (!VIEWS.isEmpty())
            in(dimension, view -> new ArrayList<>(view.watchers.values()).forEach(watcher -> watcher.redirect(() -> action.accept(watcher.getPlayer()))));
    }

    /** Shows particles to the players near them, as the level does, and to people in the rooms of ships. */
    // Mirrors the method of the level.
    @SuppressWarnings("java:S107")
    public static <T extends ParticleOptions> void showParticles(ServerLevel level, T particle, double x, double y, double z, int count, double spreadX, double spreadY, double spreadZ, double speed)
    {
        level.sendParticles(particle, x, y, z, count, spreadX, spreadY, spreadZ, speed);
        if (!VIEWS.isEmpty())
            send(level.dimension(), new Vec3(x, y, z), 0D, PARTICLE_RANGE,
                new ClientboundLevelParticlesPacket(particle, false, x, y, z, (float) spreadX, (float) spreadY, (float) spreadZ, (float) speed, count));
    }

    private static void around(ResourceKey<Level> dimension, Vec3 place, double nearest, double range, Consumer<OutsideWatcher> action)
    {
        in(dimension, view ->
        {
            double distance = view.ship.distanceToSqr(place);
            // To the crew of a large ship, what reaches its hull is near.
            double reach = range + EntityDistancePolicy.largeHullReach(view.ship);
            if (view.limits.effects() && distance >= nearest * nearest && distance < reach * reach)
                // The action may send something that changes who is watching.
                new ArrayList<>(view.watchers.values()).forEach(action);
        });
    }

    private static void in(@Nullable ResourceKey<Level> dimension, Consumer<View> action)
    {
        for (View view : VIEWS.values())
        {
            if (view.level.dimension() == dimension)
                action.accept(view);
        }
    }
}
