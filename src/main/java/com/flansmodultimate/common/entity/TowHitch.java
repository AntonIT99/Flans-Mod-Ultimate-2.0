package com.flansmodultimate.common.entity;

import com.flansmodultimate.api.driveables.DriveableUse;
import com.flansmodultimate.common.driveables.TowBar;
import com.flansmodultimate.common.driveables.TowBar.Fit;
import com.flansmodultimate.common.driveables.VehicleClamps.Attitude;
import com.flansmodultimate.common.types.VehicleType;
import org.jetbrains.annotations.Nullable;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/**
 * Couples a gun or trailer to the hook of a vehicle and draws it along, after the rules of {@link TowBar}. Every vehicle has one, for the
 * trailer it pulls and for the vehicle that pulls it. The trailer follows on both sides, so that it does not lag behind a driver whose
 * client moves the towing vehicle ahead of the server.
 */
final class TowHitch
{
    private static final String NBT_TRAILER = "tow_trailer";
    private static final int CHECK_INTERVAL = 20;
    /** Ticks the trailer holds the towing vehicle back before its driver is told why. */
    private static final int CAUGHT_TICKS = 40;
    /** Blocks around the hook searched for vehicles, which have their tow eye up to this far from their middle. */
    private static final double SEARCH_RANGE = 10D;
    /** Steps of the hook, in blocks a tick, below which it counts as standing. */
    private static final double STANDING_STEP = 1.0E-4D;

    /** The nearest trailer, and whether the hook takes it. */
    private record Search(@Nullable Vehicle vehicle, Fit fit, double distanceSqr)
    {
        /** One that fits comes before a nearer one that does not. */
        boolean isBetterThan(Search other)
        {
            return (fit == Fit.FITS) == (other.fit == Fit.FITS) ? distanceSqr < other.distanceSqr : fit == Fit.FITS;
        }
    }

    private final Vehicle vehicle;
    /** The trailer it pulls, kept while that is unloaded. Server side. */
    @Nullable
    private UUID trailerId;
    /** Where the hook was when it last pulled this vehicle. */
    @Nullable
    private Vec3 lastHook;
    private int caughtTicks;
    private boolean hintShown;

    TowHitch(Vehicle vehicle)
    {
        this.vehicle = vehicle;
    }

    void save(CompoundTag tag)
    {
        if (trailerId != null)
            tag.putUUID(NBT_TRAILER, trailerId);
    }

    void load(CompoundTag tag)
    {
        trailerId = tag.hasUUID(NBT_TRAILER) ? tag.getUUID(NBT_TRAILER) : null;
    }

    // The key

    /** Hitches the nearest trailer, or lets go of the one it pulls or of the vehicle that pulls it. */
    void toggle(Player player)
    {
        Vehicle tractor = vehicle.getTractor();
        if (tractor != null)
        {
            tractor.getTowHitch().release();
            tell(player, "released", vehicle.getDisplayName());
            return;
        }
        Vehicle trailer = vehicle.getTrailer();
        if (trailer != null)
        {
            release();
            tell(player, "released", trailer.getDisplayName());
            return;
        }
        VehicleType type = vehicle.getVehicleType();
        if (type == null || type.getTowHook() == null)
            return;
        Search search = search(player);
        if (search.vehicle() == null || search.fit() == Fit.OUT_OF_REACH)
            tell(player, "nothing_near");
        else if (search.fit() == Fit.TOO_HEAVY)
            tell(player, "too_heavy", search.vehicle().getDisplayName(), Math.round(search.vehicle().getImpulseMassKg()), Math.round(type.getTowCapacityKg()));
        else if (!isStanding(vehicle) || !isStanding(search.vehicle()))
            tell(player, "stop");
        else
        {
            couple(search.vehicle());
            sound(SoundEvents.CHAIN_PLACE);
            tell(player, "hitched", search.vehicle().getDisplayName());
        }
    }

    private static void tell(@Nullable Entity driver, String message, Object... args)
    {
        if (driver instanceof Player player)
            player.displayClientMessage(text(message, args), true);
    }

    private static MutableComponent text(String message, Object... args)
    {
        return Component.translatable("message.flansmodultimate.tow." + message, args);
    }

    private void sound(SoundEvent sound)
    {
        Vec3 hook = vehicle.towHookPosition();
        vehicle.level().playSound(null, hook.x, hook.y, hook.z, sound, SoundSource.NEUTRAL, 1.5F, 0.7F);
    }

    private static boolean isStanding(Vehicle candidate)
    {
        return candidate.getDeltaMovement().horizontalDistance() <= TowBar.MAX_HITCH_SPEED;
    }

    private Search search(Player player)
    {
        VehicleType type = vehicle.getVehicleType();
        Search best = new Search(null, Fit.OUT_OF_REACH, Double.MAX_VALUE);
        if (type == null)
            return best;
        Vec3 hook = vehicle.towHookPosition();
        for (Vehicle candidate : vehicle.level().getEntitiesOfClass(Vehicle.class, new AABB(hook, hook).inflate(SEARCH_RANGE), other -> mayTake(player, other)))
        {
            Vec3 gap = hook.subtract(candidate.towEyePosition());
            Search found = new Search(candidate, TowBar.fit(gap, candidate.getImpulseMassKg(), type.getTowCapacityKg()), gap.lengthSqr());
            if (found.fit() != Fit.OUT_OF_REACH && found.isBetterThan(best))
                best = found;
        }
        return best;
    }

    private boolean mayTake(Player player, Vehicle candidate)
    {
        // A vehicle with a trailer of its own stays where it is, which also keeps two from pulling each other.
        return candidate != vehicle && canBeTowed(candidate) && !candidate.isTowed() && candidate.getTrailer() == null && candidate.canPlayerUse(player, DriveableUse.DRIVE);
    }

    private static boolean canBeTowed(Vehicle candidate)
    {
        VehicleType type = candidate.getVehicleType();
        return type != null && type.getTowEye() != null && !type.getWheelPositions().isEmpty() && isFree(candidate);
    }

    private static boolean isFree(Vehicle candidate)
    {
        return candidate.isAlive() && !candidate.isWreck() && !candidate.isPassenger() && !candidate.isHeld() && !candidate.isCarried();
    }

    // The coupling

    private void couple(Vehicle trailer)
    {
        trailerId = trailer.getUUID();
        caughtTicks = 0;
        vehicle.setTrailerEntity(trailer);
        trailer.getTowHitch().lastHook = null;
        trailer.hitchTo(vehicle);
    }

    /** Lets go of the trailer. Server side. */
    void release()
    {
        Vehicle trailer = vehicle.getTrailer();
        trailerId = null;
        vehicle.setTrailerEntity(null);
        if (trailer == null)
            return;
        trailer.hitchTo(null);
        sound(SoundEvents.CHAIN_BREAK);
    }

    /** Keeps the coupling in order, and tells the driver once what the key would take. Server side. */
    void tick()
    {
        if (vehicle.hasTractor() && (vehicle.getTractor() == null || vehicle.getTractor().getTrailer() != vehicle))
            vehicle.hitchTo(null);
        if (vehicle.hasTrailer())
            check(vehicle.getTrailer());
        else if (vehicle.tickCount % CHECK_INTERVAL == 0)
        {
            restore();
            if (vehicle.getControllingEntity() instanceof Player driver)
                hint(driver);
        }
    }

    private void check(@Nullable Vehicle trailer)
    {
        if (trailer == null)
        {
            // Unloaded: it is hitched again once it is back.
            vehicle.setTrailerEntity(null);
            return;
        }
        Vec3 gap = vehicle.towHookPosition().subtract(trailer.towEyePosition());
        if (!isFree(vehicle) || !canBeTowed(trailer) || gap.length() > TowBar.TEAR)
        {
            release();
            tell(vehicle.getControllingEntity(), "torn_off", trailer.getDisplayName());
            return;
        }
        boolean caught = gap.horizontalDistance() > TowBar.TAUT && Math.abs(vehicle.getThrottle()) > 0.1F;
        caughtTicks = caught ? caughtTicks + 1 : 0;
        if (caughtTicks > 0 && caughtTicks % CAUGHT_TICKS == 0)
            tell(vehicle.getControllingEntity(), "caught", trailer.getDisplayName());
    }

    private void restore()
    {
        if (trailerId == null || !(vehicle.level() instanceof ServerLevel level) || !(level.getEntity(trailerId) instanceof Vehicle trailer))
            return;
        if (isFree(vehicle) && canBeTowed(trailer) && !trailer.isTowed() && vehicle.towHookPosition().distanceTo(trailer.towEyePosition()) <= TowBar.TEAR)
            couple(trailer);
        else
            trailerId = null;
    }

    private void hint(Player driver)
    {
        VehicleType type = vehicle.getVehicleType();
        boolean near = type != null && type.getTowHook() != null && isStanding(vehicle) && search(driver).fit() == Fit.FITS;
        if (near && !hintShown)
            tell(driver, "hint", Component.keybind("key.flansmodultimate.vehicle.hitch"));
        hintShown = near;
    }

    /** What is left of the vehicle's speed when its trailer does not follow. Both sides. */
    Vec3 holdBack(Vec3 velocity)
    {
        Vehicle trailer = vehicle.getTrailer();
        return trailer == null ? velocity : TowBar.holdBack(velocity, vehicle.towHookPosition().subtract(trailer.towEyePosition()));
    }

    /** Brings this trailer up behind the vehicle that pulls it, which has moved already. Once a tick, on both sides. */
    void follow(Vehicle tractor)
    {
        VehicleType type = vehicle.getVehicleType();
        Vec3 eye = vehicle.towEyeLocal();
        Vec3 axle = vehicle.towAxleLocal();
        if (type == null || eye == null || axle == null)
            return;
        Vec3 hook = tractor.towHookPosition();
        Vec3 hookStep = lastHook == null ? Vec3.ZERO : hook.subtract(lastHook);
        lastHook = hook;
        Vec3 straight = tractor.position().subtract(hook);
        boolean reversing = hookStep.x * straight.x + hookStep.z * straight.z < -STANDING_STEP * straight.horizontalDistance();
        Vec3 axlePosition = vehicle.modelLocalToWorld(axle);
        Vec3 bar = (reversing ? vehicle.towEyePosition() : hook).subtract(axlePosition);
        Vec3 localBar = eye.subtract(axle);
        float yaw = Mth.approachDegrees(vehicle.getYaw(), TowBar.yaw(localBar, TowBar.direction(bar, straight, reversing)), TowBar.MAX_TURN);
        float pitch = Mth.lerp(0.5F, vehicle.getPitch(), TowBar.pitch(localBar, hook.y - axlePosition.y));
        // It leans as the towing vehicle does, the other way round if it is pulled tail first.
        float roll = type.isCanRoll() ? Mth.lerp(0.3F, vehicle.getRoll(), tractor.getRoll() * Mth.cos((yaw - tractor.getYaw()) * Mth.DEG_TO_RAD)) : 0F;
        vehicle.setCarriedOrientation(new Attitude(yaw, pitch, roll));
        vehicle.roll(TowBar.step(hook.subtract(vehicle.towEyePosition()), hookStep));
    }
}
