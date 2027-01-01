package com.flansmodultimate.common.entity;

import com.flansmodultimate.api.driveables.DriveableUse;
import com.flansmodultimate.common.driveables.SeatInfo;
import com.flansmodultimate.common.driveables.VehicleClamps;
import com.flansmodultimate.common.driveables.VehicleClamps.Attitude;
import com.flansmodultimate.common.driveables.VehicleClamps.Fit;
import com.flansmodultimate.common.types.DriveableType;
import org.jetbrains.annotations.Nullable;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Takes ground vehicles onto the clamps and into the bays of an aircraft, holds them there and sets them down again, after the rules of
 * {@link VehicleClamps}. The vehicle rides the seat of its spot, with its own crew in its own seats.
 */
final class CargoHoist
{
    private static final int HINT_INTERVAL = 20;
    /** Share of its hull with which a hanging vehicle meets terrain. */
    private static final double HULL_SHARE = 0.8D;

    /** What is near, and why the nearest of it stays there. */
    private record Search(@Nullable Vehicle vehicle, @Nullable Seat spot, Fit fit, double distanceSqr)
    {
        /** One that fits comes before a nearer one that does not. */
        boolean isBetterThan(Search other)
        {
            return (fit == Fit.FITS) == (other.fit == Fit.FITS) ? distanceSqr < other.distanceSqr : fit == Fit.FITS;
        }
    }

    private final Plane carrier;
    /** The vehicle on its way up, and the spot it goes to. */
    @Nullable
    private Vehicle hoisted;
    @Nullable
    private Seat hoistSpot;
    private int hoistTicks;
    /** Where it set down the last vehicle, as long as it is still there. */
    @Nullable
    private Vec3 unloadedAt;
    private boolean hintShown;

    CargoHoist(Plane carrier)
    {
        this.carrier = carrier;
    }

    /** @return the aircraft or machine that carries a vehicle on a clamp or in a bay, or null */
    @Nullable
    static Driveable carrierOf(@Nullable Entity cargo)
    {
        return cargo instanceof Vehicle && cargo.getVehicle() instanceof Seat seat && seat.isVehicleSpot() ? seat.getDriveable() : null;
    }

    private boolean hasSpots()
    {
        DriveableType type = carrier.getConfigType();
        return type != null && type.countVehicleSpots() > 0;
    }

    private List<Vehicle> cargo()
    {
        List<Vehicle> cargo = new ArrayList<>();
        for (Seat seat : carrier.getSeats())
        {
            if (seat != null && seat.isVehicleSpot() && seat.getFirstPassenger() instanceof Vehicle vehicle)
                cargo.add(vehicle);
        }
        return cargo;
    }

    // The key

    /** @return whether the aircraft carries vehicles at all, so that the key is used up */
    boolean toggle(Player player)
    {
        if (!hasSpots())
            return false;
        if (hoisted != null)
        {
            giveUp();
            tell(player, "stopped");
            return true;
        }
        List<Vehicle> cargo = cargo();
        Search search = search(player);
        switch (VehicleClamps.order(cargo.size(), search.fit() == Fit.FITS, unloadedAt != null))
        {
            case RELEASE ->
            {
                // The last one in is the first one out.
                Vehicle last = cargo.get(cargo.size() - 1);
                release(last, true);
                tell(player, "released", last.getDisplayName());
            }
            case LOAD -> take(player, search);
            case NONE -> refuse(player, search);
        }
        return true;
    }

    private void take(Player player, Search search)
    {
        Vehicle vehicle = search.vehicle();
        Seat spot = search.spot();
        if (vehicle == null || spot == null || spot.getSeatInfo() == null)
            return;
        unloadedAt = null;
        if (spot.getSeatInfo().isVehicleBay())
        {
            close(vehicle, spot);
            return;
        }
        hoisted = vehicle;
        hoistSpot = spot;
        hoistTicks = 0;
        carrier.level().playSound(null, spot.getX(), spot.getY(), spot.getZ(), SoundEvents.CHAIN_PLACE, SoundSource.NEUTRAL, 2F, 0.6F);
        tell(player, "hoisting", vehicle.getDisplayName());
    }

    private void refuse(Player player, Search search)
    {
        Vehicle vehicle = search.vehicle();
        DriveableType type = carrier.getConfigType();
        if (vehicle == null || type == null || search.fit() == Fit.NO_SPOT)
            tell(player, "nothing_near");
        else if (search.fit() == Fit.TOO_HEAVY)
            tell(player, "too_heavy", vehicle.getDisplayName(), Math.round(mass(vehicle)), type.getVehicleWeightLimit());
        else
            tell(player, "too_large", vehicle.getDisplayName());
    }

    private static void tell(@Nullable Entity pilot, String message, Object... args)
    {
        if (pilot instanceof Player player)
            player.displayClientMessage(text(message, args), true);
    }

    private static MutableComponent text(String message, Object... args)
    {
        return Component.translatable("message.flansmodultimate.cargo." + message, args);
    }

    // What is near

    private Search search(Player player)
    {
        DriveableType type = carrier.getConfigType();
        Search best = new Search(null, null, Fit.NO_SPOT, Double.MAX_VALUE);
        if (type == null)
            return best;
        for (Seat seat : carrier.getSeats())
        {
            if (!isFreeSpot(seat))
                continue;
            SeatInfo info = seat.getSeatInfo();
            Vec3 place = carrier.getSeatWorldPosition(seat.getSeatIndex());
            AABB reach = new AABB(place, place).inflate(VehicleClamps.BAY_REACH, VehicleClamps.CLAMP_DEPTH + VehicleClamps.BAY_REACH, VehicleClamps.BAY_REACH);
            for (Vehicle vehicle : carrier.level().getEntitiesOfClass(Vehicle.class, reach, candidate -> mayTake(player, candidate)))
            {
                Vec3 offset = vehicle.position().add(vehicle.cargoAnchor(info)).subtract(place);
                if (!VehicleClamps.reaches(info, offset))
                    continue;
                Fit fit = VehicleClamps.fit(info, type.getVehicleWeightLimit(), type.getVehicleBaySize(), mass(vehicle), vehicle.hullSize());
                Search found = new Search(vehicle, seat, fit, offset.lengthSqr());
                if (found.isBetterThan(best))
                    best = found;
            }
        }
        return best;
    }

    private static boolean isFreeSpot(@Nullable Seat seat)
    {
        return seat != null && seat.isAlive() && seat.isVehicleSpot() && seat.getPassengers().isEmpty();
    }

    private boolean mayTake(Player player, Vehicle vehicle)
    {
        return canBeTaken(vehicle) && vehicle.getDeltaMovement().subtract(carrier.getDeltaMovement()).length() <= VehicleClamps.MAX_RELATIVE_SPEED
            && vehicle.canPlayerUse(player, DriveableUse.DRIVE);
    }

    private static boolean canBeTaken(Vehicle vehicle)
    {
        return vehicle.isAlive() && !vehicle.isWreck() && !vehicle.isPassenger() && !vehicle.isHeld() && !vehicle.isCarried() && vehicle.getConfigType() != null && !vehicle.getConfigType().isEpicShip();
    }

    /** What the vehicle weighs with its attachments. */
    private static double mass(Vehicle vehicle)
    {
        return vehicle.getImpulseMassKg();
    }

    // Every tick

    /** Goes on with a hoist, and tells the pilot once what the key would take. Server side. */
    void tick()
    {
        if (!hasSpots())
            return;
        if (unloadedAt != null && (cargo().isEmpty() || unloadedAt.distanceTo(carrier.position()) > VehicleClamps.LEAVE_DISTANCE))
            unloadedAt = null;
        if (hoisted != null)
            hoist(hoisted, hoistSpot);
        else if (carrier.tickCount % HINT_INTERVAL == 0 && carrier.getControllingEntity() instanceof Player pilot)
            hint(pilot);
    }

    private void hint(Player pilot)
    {
        boolean near = unloadedAt == null && search(pilot).fit() == Fit.FITS;
        if (near && !hintShown)
            tell(pilot, "hint", Component.keybind("key.flansmodultimate.plane.dock"));
        hintShown = near;
    }

    private void hoist(Vehicle vehicle, @Nullable Seat spot)
    {
        if (spot == null || !spot.isAlive() || !spot.getPassengers().isEmpty() || !vehicle.isAlive() || vehicle.isWreck() || vehicle.isPassenger() || vehicle.isHeld() || carrier.isWreck())
        {
            giveUp();
            return;
        }
        Attitude attitude = attitudeOf(carrier);
        Vec3 place = carrier.getSeatWorldPosition(spot.getSeatIndex()).subtract(vehicle.cargoAnchor(spot.getSeatInfo(), attitude));
        Vec3 way = place.subtract(vehicle.position());
        if (way.length() <= VehicleClamps.CLOSE_DISTANCE)
        {
            forget();
            close(vehicle, spot);
        }
        else if (++hoistTicks > VehicleClamps.HOIST_TICKS || !VehicleClamps.reaches(spot.getSeatInfo(), way.scale(-1D)))
        {
            giveUp();
            tell(carrier.getControllingEntity(), "stopped");
        }
        else
            vehicle.getCarry().hoist(VehicleClamps.hoist(way, carrier.getDeltaMovement()), attitude);
    }

    private void close(Vehicle vehicle, Seat spot)
    {
        vehicle.getCarry().stop();
        if (!vehicle.startRiding(spot, true))
            return;
        carrier.level().playSound(null, spot.getX(), spot.getY(), spot.getZ(), SoundEvents.IRON_DOOR_CLOSE, SoundSource.NEUTRAL, 2F, 0.5F);
        tell(carrier.getControllingEntity(), "loaded", vehicle.getDisplayName());
    }

    /** Lets go of a vehicle on its way up. */
    private void giveUp()
    {
        Vehicle vehicle = hoisted;
        forget();
        if (vehicle != null && vehicle.isAlive() && !vehicle.isPassenger())
            vehicle.getCarry().lower();
    }

    private void forget()
    {
        hoisted = null;
        hoistSpot = null;
        hoistTicks = 0;
    }

    // Down again

    /**
     * @param gently
     *            whether it is let down on cables where the ground is near
     */
    private void release(Vehicle vehicle, boolean gently)
    {
        Vec3 velocity = carrier.getDeltaMovement();
        boolean bay = vehicle.getVehicle() instanceof Seat seat && seat.getSeatInfo() != null && seat.getSeatInfo().isVehicleBay();
        vehicle.stopRiding();
        if (bay)
            putBehind(vehicle);
        vehicle.setDeltaMovement(velocity);
        unloadedAt = carrier.position();
        if (gently && isNearGround(vehicle))
            vehicle.getCarry().lower();
        carrier.level().playSound(null, vehicle.getX(), vehicle.getY(), vehicle.getZ(), SoundEvents.IRON_DOOR_OPEN, SoundSource.NEUTRAL, 2F, 0.5F);
    }

    /** Out of a bay a vehicle goes by the ramp at the tail. In narrow terrain it comes out where it stands. */
    private void putBehind(Vehicle vehicle)
    {
        DriveableType type = carrier.getConfigType();
        double length = type == null ? 0D : type.getBounds().map(box -> Math.max(box.getXsize(), box.getZsize())).orElse(0D);
        Vec3 back = Vec3.directionFromRotation(0F, carrier.getEntityFacingYaw()).scale(-(length + vehicle.hullSize().x) / 2D - 1D);
        Vec3 place = new Vec3(carrier.getX() + back.x, Math.max(vehicle.getY(), carrier.getY()) + 0.25D, carrier.getZ() + back.z);
        AABB box = vehicle.getBoundingBox().move(place.subtract(vehicle.position()));
        if (carrier.level().noCollision(vehicle, box))
            vehicle.setPos(place);
    }

    private static boolean isNearGround(Vehicle vehicle)
    {
        return !vehicle.level().noCollision(vehicle, vehicle.getBoundingBox().expandTowards(0D, -VehicleClamps.LOWER_HEIGHT, 0D));
    }

    /** The aircraft is destroyed: what it carried falls, and does not die with its crew. */
    void dropAll()
    {
        giveUp();
        cargo().forEach(vehicle -> release(vehicle, false));
    }

    // While it hangs there

    private static Attitude attitudeOf(Driveable driveable)
    {
        return VehicleClamps.follow(new Attitude(driveable.getYaw(), driveable.getPitch(), driveable.getRoll()), driveable instanceof Plane);
    }

    /** Puts a carried vehicle to its spot, on both sides. */
    static void hold(Vehicle vehicle, Seat spot, Entity.MoveFunction move)
    {
        Driveable carrier = spot.getDriveable();
        if (carrier == null)
            return;
        Attitude attitude = attitudeOf(carrier);
        vehicle.setCarriedOrientation(attitude);
        Vec3 place = carrier.getSeatWorldPosition(spot.getSeatIndex()).subtract(vehicle.cargoAnchor(spot.getSeatInfo(), attitude));
        move.accept(vehicle, place.x, place.y, place.z);
    }

    /**
     * What is left of the movement of the aircraft once the vehicles below it have met the terrain. The pilot's own game calculates the
     * same. One that is torn off stays behind.
     */
    Vec3 clip(Vec3 velocity)
    {
        if (!hasSpots())
            return velocity;
        Vec3 left = velocity;
        for (Vehicle vehicle : cargo())
        {
            if (!(vehicle.getVehicle() instanceof Seat seat) || seat.getSeatInfo() == null || !seat.getSeatInfo().isVehicleClamp())
                continue;
            Vec3 size = vehicle.hullSize();
            double half = Math.min(size.x, size.z) * HULL_SHARE / 2D;
            Vec3 at = carrier.getSeatWorldPosition(seat.getSeatIndex()).subtract(vehicle.cargoAnchor(seat.getSeatInfo(), attitudeOf(carrier)));
            AABB box = new AABB(at.x - half, at.y, at.z - half, at.x + half, at.y + size.y * HULL_SHARE, at.z + half);
            Vec3 clipped = Entity.collideBoundingBox(vehicle, left, box, carrier.level(), List.of());
            if (!VehicleClamps.tearsOff(left, clipped))
                left = clipped;
            else if (!carrier.level().isClientSide)
            {
                release(vehicle, false);
                tell(carrier.getControllingEntity(), "torn_off", vehicle.getDisplayName());
            }
        }
        return left;
    }
}
