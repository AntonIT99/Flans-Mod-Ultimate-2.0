package com.flansmodultimate.common.integration;

import com.flansmodultimate.FlansMod;
import com.flansmodultimate.api.FlansModApi;
import com.flansmodultimate.api.driveables.DriveControl;
import com.flansmodultimate.api.driveables.DriveableKind;
import com.flansmodultimate.api.driveables.FlansDriveables;
import com.flansmodultimate.api.driveables.IDriveableType;
import com.flansmodultimate.api.driveables.ISeat;
import com.flansmodultimate.api.entity.FlansEntityTypes;
import com.flansmodultimate.api.equipment.WeaponBallistics;
import com.flansmodultimate.common.driveables.LegacyDriveableCoordinates;
import com.flansmodultimate.common.entity.Driveable;
import com.flansmodultimate.common.types.DriveableType;
import com.flansmodultimate.platform.PlatformEnvironment;
import com.google.common.collect.MapMaker;
import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;

import dev.testbridge.api.VehicleProvider;

/**
 * Lets the mobs of an agent's squads and scenes crew driveables. They sit in the seats, drive with the keys and pull the
 * triggers a player would, so that fuel, ammunition, damage and traverse count for them too. Server thread.
 */
final class AgentVehicles implements VehicleProvider
{
    /** Before the short name, as in the item's id. */
    static final String PREFIX = FlansMod.FLANSMOD_ID + ":";
    /** Room for a driveable whose definition has no collision boxes. */
    private static final double DEFAULT_SIZE = 4D;
    /** Seats a definition is searched for, whose numbers may have gaps. */
    private static final int MAX_SEATS = 64;
    /** Blocks above the ground it is placed at, or its box touches the ground and it does not fit. */
    private static final double CLEARANCE = 0.1D;
    /**
     * Blocks from an enemy in its sights at which a driveable stops: one with weapons of its own, one with only a gunner's,
     * and from one it has no clear shot at. Two that drive at each other coast on, and end up a dozen blocks closer.
     */
    private static final double STANDOFF = 40D;
    private static final double GUNNER_STANDOFF = 24D;
    private static final double CLOSEST = 6D;
    /** Share of the standoff within which it backs off, or its barrel ends up beside or above the enemy. */
    private static final double TOO_CLOSE = 0.5D;
    /** Blocks from its goal at which it has arrived. The bridge counts a vehicle as there within seven. */
    private static final double ARRIVAL = 3D;
    private static final int STUCK_TICKS = 40;
    private static final int BACKING_TICKS = 30;
    /** Ticks of which a driveable ordered to go slower than usual spends that share at the throttle. */
    private static final int THROTTLE_CYCLE = 10;
    /** Cosine of how far off its aim a gun may point when it fires: three degrees. */
    private static final double ON_TARGET = Math.cos(Math.toRadians(3D));
    /** A seat gun tells nothing about its trigger, and a semi-automatic one fires once per press. */
    private static final int RELEASE_CYCLE = 20;

    /** What a seat has to remember from one tick to the next. */
    private static final class Memory
    {
        private int still;
        private int backing;
        private boolean primary;
        private boolean secondary;
    }

    private final Map<Entity, Memory> memories = new WeakHashMap<>();
    /** By identity, as entities of two worlds with the same number are equal. */
    private final Set<Entity> crews = Collections.newSetFromMap(new MapMaker().weakKeys().makeMap());

    @Override
    public boolean offers(String vehicle)
    {
        return type(vehicle).isPresent();
    }

    @Override
    public double size(String vehicle)
    {
        return type(vehicle).map(AgentVehicles::size).orElse(DEFAULT_SIZE);
    }

    static double size(IDriveableType type)
    {
        // The origin need not be the middle of the hull, and the bridge wants the room around it.
        return type.getBounds().or(type::getCoreBounds).map(AgentVehicles::reach).map(reach -> reach * 2D).orElse(DEFAULT_SIZE);
    }

    private static double reach(AABB box)
    {
        return Math.max(Math.max(Math.abs(box.minX), Math.abs(box.maxX)), Math.max(Math.abs(box.minZ), Math.abs(box.maxZ)));
    }

    static int authoredSeats(DriveableType type)
    {
        int seats = 0;
        for (int index = 0; index < MAX_SEATS; index++)
            if (type.getSeat(index) != null)
                seats++;
        return seats;
    }

    @Override
    public UUID spawn(String vehicle, Place place)
    {
        IDriveableType type = type(vehicle).orElseThrow(() -> new IllegalArgumentException("Flan's Mod has no vehicle " + vehicle));
        ServerLevel level = level(place.dimension());
        Vec3 position = standing(level, type, place).add(0D, CLEARANCE, 0D);
        Entity entity = FlansEntityTypes.spawnDriveable(level, type, position, (float) place.yaw(), 1F)
            .orElseThrow(() -> new IllegalStateException(type.getName() + " does not fit there, or the server's rules do not allow it"));
        // Its crew gets in now, not on the first tick, which is when it would make its seats.
        ((Driveable) entity).ensureProxyEntities();
        FlansDriveables.refuel(entity);
        FlansDriveables.rearm(entity);
        return entity.getUUID();
    }

    /** @return where the origin goes for the driveable to stand on, or float at, the given surface */
    private static Vec3 standing(ServerLevel level, IDriveableType type, Place place)
    {
        boolean afloat = !level.getFluidState(BlockPos.containing(place.x(), place.y() - 0.5D, place.z())).isEmpty();
        return new Vec3(place.x(), place.y() + (afloat ? type.getFloatingHeight() : type.getRestingHeight()), place.z());
    }

    @Override
    public int seats(UUID vehicle)
    {
        return find(vehicle) instanceof Driveable driveable ? seats(driveable).size() : 0;
    }

    @Override
    public boolean board(UUID rider, UUID vehicle, int seat)
    {
        if (!(find(rider) instanceof LivingEntity living) || !(find(vehicle) instanceof Driveable driveable) || driveable.isWreck())
            return false;
        List<com.flansmodultimate.common.entity.Seat> seats = seats(driveable);
        if (seat < 0 || seat >= seats.size())
            return false;
        com.flansmodultimate.common.entity.Seat wanted = seats.get(seat);
        if (living.getVehicle() == wanted)
            return true;
        Entity occupant = wanted.getRiddenByEntity();
        if (occupant != null && occupant.isAlive())
            return false;
        // The dead keep their seat until they are gone, and a driver has to be replaced sooner than that.
        if (occupant != null)
            occupant.stopRiding();
        return living.startRiding(wanted, true) && living.getVehicle() == wanted;
    }

    @Override
    public Optional<Seat> seatOf(UUID rider)
    {
        Entity mob = find(rider);
        if (mob == null || !(mob.getVehicle() instanceof com.flansmodultimate.common.entity.Seat seat))
            return Optional.empty();
        Driveable driveable = seat.getDriveable();
        if (driveable == null || driveable.isWreck())
            return Optional.empty();
        int index = seats(driveable).indexOf(seat);
        return index < 0 ? Optional.empty() : Optional.of(new Seat(driveable.getUUID(), index, isArmed(seat)));
    }

    /** @return the seats a mob can be told to take, the driver's first; a troop hold's are not among them */
    private static List<com.flansmodultimate.common.entity.Seat> seats(Driveable driveable)
    {
        List<com.flansmodultimate.common.entity.Seat> seats = new ArrayList<>();
        for (int index = 0; index < MAX_SEATS; index++)
        {
            com.flansmodultimate.common.entity.Seat seat = driveable.getSeat(index);
            if (seat == null || seat.isRemoved() || seat.isTroopHold())
                continue;
            if (seat.isDriverSeat())
                seats.add(0, seat);
            else
                seats.add(seat);
        }
        return seats;
    }

    private static boolean isArmed(ISeat seat)
    {
        return seat.getGunType().isPresent() || armed(seat);
    }

    /** Whether the driver's triggers fire anything. */
    private static boolean armed(ISeat seat)
    {
        return seat.getDriverWeaponOrigin(false).isPresent() || seat.getDriverWeaponOrigin(true).isPresent();
    }

    /** @return whether an agent has this mob man a driveable */
    boolean commands(Entity mob)
    {
        return crews.contains(mob);
    }

    @Override
    public void operate(UUID rider, Order order)
    {
        Entity mob = find(rider);
        if (mob == null || !(mob.getVehicle() instanceof ISeat seat) || !(seat.getDriveable() instanceof Driveable driveable))
            return;
        Optional<IDriveableType> type = seat.getDriveableType();
        if (type.isEmpty())
            return;
        crews.add(mob);
        Memory memory = memories.computeIfAbsent(mob.getVehicle(), key -> new Memory());
        Vec3 aim = vector(order.aim());
        Vec3 destination = vector(order.destination());
        if (seat.getDriveDirection().isPresent())
            drive(seat, driveable, type.get(), memory, order, destination, aim);
        if (aim != null)
            fight(seat, memory, aim, order.fire(), driveable.level().getGameTime());
        else
        {
            // Without an enemy, a mecha looks where it goes and a turret points ahead.
            boolean walking = type.get().getDriveableKind() == DriveableKind.MECHA && seat.getDriveDirection().isPresent();
            if (!walking)
                seat.setAutomatedAim(0F, 0F);
            else if (destination != null)
                seat.setAutomatedAim(seat.getAimYaw() + AgentDriving.off(seat.getDriveDirection().get(), destination.subtract(driveable.position())), 0F);
            pull(seat, memory, false, false);
        }
    }

    private static void drive(ISeat seat, Driveable driveable, IDriveableType type, Memory memory, Order order, @Nullable Vec3 destination, @Nullable Vec3 aim)
    {
        // Flying takes a pilot, which only the CustomNPCs addon has.
        if (type.getDriveableKind() == DriveableKind.PLANE)
            return;
        Vec3 heading = seat.getDriveDirection().orElseThrow();
        double speed = driveable.getDeltaMovement().dot(heading);
        if (destination == null)
        {
            memory.still = 0;
            memory.backing = 0;
            seat.setAutomatedDriving(type.getDriveableKind() == DriveableKind.MECHA ? Set.of() : AgentDriving.stop(speed));
            return;
        }
        Vec3 way = destination.subtract(driveable.position()).multiply(1D, 0D, 1D);
        double near = ARRIVAL;
        if (aim != null && Arrays.equals(order.destination(), order.aim()))
            near = !order.fire() ? CLOSEST : armed(seat) ? STANDOFF : GUNNER_STANDOFF;
        double remaining = way.length() - near;
        float off = AgentDriving.off(heading, way);
        boolean tracked = type.isTracked();
        if (type.getDriveableKind() == DriveableKind.MECHA)
        {
            seat.setAutomatedDriving(AgentDriving.walk(off, remaining));
            return;
        }
        if (memory.backing > 0)
        {
            memory.backing--;
            seat.setAutomatedDriving(AgentDriving.backAway(off, speed, tracked));
            return;
        }
        if (near >= GUNNER_STANDOFF && way.length() < near * TOO_CLOSE && !type.isShip())
        {
            memory.still = 0;
            seat.setAutomatedDriving(AgentDriving.backAway(off, speed, tracked));
            return;
        }
        Set<DriveControl> controls = AgentDriving.drive(new AgentDriving.Situation(off, remaining, speed, tracked, type.isShip()));
        // A gun fixed to the hull only bears once the hull does.
        if (remaining <= 0D && tracked && aim != null && seat.isDriverWeaponHullFixed(false))
            controls.addAll(AgentDriving.turn(off, speed, true));
        memory.still = controls.contains(DriveControl.FORWARD) && Math.abs(speed) < AgentDriving.STOPPED ? memory.still + 1 : 0;
        if (memory.still > STUCK_TICKS)
        {
            memory.still = 0;
            memory.backing = BACKING_TICKS;
        }
        if (driveable.level().getGameTime() % THROTTLE_CYCLE >= order.speed() * THROTTLE_CYCLE)
            controls.remove(DriveControl.FORWARD);
        seat.setAutomatedDriving(controls);
    }

    private static void fight(ISeat seat, Memory memory, Vec3 aim, boolean fire, long time)
    {
        if (seat.getGunType().isPresent())
        {
            seat.aimAt(aim);
            pull(seat, memory, fire && time % RELEASE_CYCLE != 0 && bears(seat.getGunOrigin(), seat.getGunDirection(), aim), false);
            return;
        }
        // The turret follows one of the two weapons, and the other fires as well whenever it happens to bear.
        boolean led = seat.getDriverWeaponOrigin(false).isEmpty();
        seat.getDriverWeaponOrigin(led).ifPresent(muzzle -> seat.aimDriverWeapon(led, landing(seat, led, muzzle, aim)));
        pull(seat, memory, fire && bears(seat, false, aim), fire && bears(seat, true, aim));
    }

    private static boolean bears(ISeat seat, boolean secondary, Vec3 aim)
    {
        Optional<Vec3> muzzle = seat.getDriverWeaponOrigin(secondary);
        // A bomb falls on whoever is below, not on whoever is aimed at.
        if (muzzle.isEmpty() || seat.getDriverWeaponBallistics(secondary).filter(WeaponBallistics::dropped).isPresent())
            return false;
        return bears(muzzle, seat.getDriverWeaponDirection(secondary), landing(seat, secondary, muzzle.get(), aim));
    }

    private static boolean bears(Optional<Vec3> muzzle, Optional<Vec3> direction, Vec3 aim)
    {
        return muzzle.isPresent() && direction.isPresent() && direction.get().dot(aim.subtract(muzzle.get()).normalize()) >= ON_TARGET;
    }

    private static Vec3 landing(ISeat seat, boolean secondary, Vec3 muzzle, Vec3 aim)
    {
        return seat.getDriverWeaponBallistics(secondary).map(ballistics -> AgentDriving.aimPoint(muzzle, aim, ballistics)).orElse(aim);
    }

    private static void pull(ISeat seat, Memory memory, boolean primary, boolean secondary)
    {
        memory.primary = primary && !(memory.primary && seat.getDriverTriggerState(false).needsRelease());
        memory.secondary = secondary && !(memory.secondary && seat.getDriverTriggerState(true).needsRelease());
        seat.setAutomatedTriggers(memory.primary, memory.secondary);
    }

    @Override
    public boolean pose(UUID vehicle, Place place)
    {
        if (!(find(vehicle) instanceof Driveable driveable) || driveable.getConfigType() == null)
            return false;
        boolean plane = driveable.getConfigType().getDriveableKind() == DriveableKind.PLANE;
        float pitch = (float) place.pitch();
        driveable.setPos(standing((ServerLevel) driveable.level(), driveable.getConfigType(), place));
        driveable.setOrientation(LegacyDriveableCoordinates.driveableYawFromRenderedForward((float) place.yaw(), plane), plane ? pitch : -pitch, 0F);
        // Or it falls on from where it has just been put.
        driveable.setDeltaMovement(Vec3.ZERO);
        return true;
    }

    private static Optional<IDriveableType> type(String vehicle)
    {
        return vehicle.startsWith(PREFIX) ? FlansModApi.getType(vehicle.substring(PREFIX.length())).filter(IDriveableType.class::isInstance).map(IDriveableType.class::cast) : Optional.empty();
    }

    private static ServerLevel level(String dimension)
    {
        for (ServerLevel level : server().getAllLevels())
            if (level.dimension().location().toString().equals(dimension))
                return level;
        throw new IllegalArgumentException("No such dimension: " + dimension);
    }

    @Nullable
    private static Entity find(UUID id)
    {
        for (ServerLevel level : server().getAllLevels())
        {
            Entity entity = level.getEntity(id);
            if (entity != null)
                return entity;
        }
        return null;
    }

    private static MinecraftServer server()
    {
        MinecraftServer server = PlatformEnvironment.currentServer();
        if (server == null)
            throw new IllegalStateException("No world is loaded");
        return server;
    }

    @Nullable
    private static Vec3 vector(double @Nullable [] position)
    {
        return position == null ? null : new Vec3(position[0], position[1], position[2]);
    }
}
