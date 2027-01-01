package com.flansmodultimate.common.driveables;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * Rules for aircraft that carry ground vehicles: on a clamp ({@code VehicleClamp}) the vehicle hangs by the top of its hull below the
 * aircraft, in a bay ({@code VehicleBay}) it stands inside the hold. Nothing here needs a world.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class VehicleClamps
{
    /** Heaviest vehicle an aircraft takes that authors no limit, in kilograms. */
    public static final int DEFAULT_WEIGHT_LIMIT = 80000;
    /** How far beside a clamp the top of a vehicle may be, in blocks. */
    public static final double CLAMP_REACH = 6D;
    /** How far below a clamp the top of a vehicle may be, in blocks. */
    public static final double CLAMP_DEPTH = 18D;
    /** How far above a clamp the top of a vehicle may be, in blocks. */
    public static final double CLAMP_RISE = 1.5D;
    /** How far from a bay a vehicle may stand, in blocks. */
    public static final double BAY_REACH = 9D;
    /** Fastest a vehicle may move past the aircraft that takes it, in blocks per tick. */
    public static final double MAX_RELATIVE_SPEED = 0.15D;
    /** How far an aircraft has to fly after it set something down before its key picks up again, in blocks. */
    public static final double LEAVE_DISTANCE = 16D;
    /** Speed with which a vehicle is pulled up to a clamp, in blocks per tick. */
    public static final double HOIST_SPEED = 0.25D;
    /** Distance at which the clamp closes, in blocks. */
    public static final double CLOSE_DISTANCE = 0.35D;
    /** Ticks after which a hoist that got stuck is given up. */
    public static final int HOIST_TICKS = 160;
    /** Height up to which a vehicle is let down on cables instead of dropped, in blocks. */
    public static final double LOWER_HEIGHT = 16D;
    /** Speed with which it is let down, in blocks per tick. */
    public static final double LOWER_SPEED = 0.25D;
    /** Speed lost against terrain in a tick that tears the vehicle off its clamp, in blocks per tick. */
    public static final double TEAR_SPEED = 0.5D;

    /** What the key does. */
    public enum Order
    {
        LOAD,
        RELEASE,
        NONE
    }

    /** What an aircraft can do with a vehicle. */
    public enum Fit
    {
        FITS,
        TOO_HEAVY,
        TOO_LARGE,
        NO_SPOT
    }

    /** Yaw, pitch and roll of a driveable in degrees. */
    public record Attitude(float yaw, float pitch, float roll)
    {
    }

    /** Whether a seat is a spot for a ground vehicle. */
    public static boolean isSpot(@Nullable SeatInfo seat)
    {
        return seat != null && (seat.isVehicleClamp() || seat.isVehicleBay());
    }

    /**
     * @param size
     *            length, height and width of the vehicle in blocks
     * @param baySize
     *            the same of the room in a bay, or null without a limit
     */
    public static Fit fit(@Nullable SeatInfo seat, double weightLimit, @Nullable Vec3 baySize, double mass, Vec3 size)
    {
        if (!isSpot(seat))
            return Fit.NO_SPOT;
        if (mass > weightLimit)
            return Fit.TOO_HEAVY;
        boolean large = baySize != null && (size.x > baySize.x || size.y > baySize.y || size.z > baySize.z);
        return seat.isVehicleBay() && large ? Fit.TOO_LARGE : Fit.FITS;
    }

    /**
     * Whether a vehicle is near enough to be taken.
     *
     * @param offset
     *            from the spot to the point of the vehicle that goes there
     */
    public static boolean reaches(SeatInfo seat, Vec3 offset)
    {
        if (seat.isVehicleBay())
            return offset.lengthSqr() <= BAY_REACH * BAY_REACH;
        return offset.horizontalDistance() <= CLAMP_REACH && offset.y <= CLAMP_RISE && offset.y >= -CLAMP_DEPTH;
    }

    /**
     * What the key does: it loads as long as there is something to load and room for it. Once it has set something down it empties the
     * aircraft first, so that it does not take up again what it just put there.
     */
    public static Order order(int loaded, boolean loadable, boolean unloading)
    {
        if (loaded > 0 && (unloading || !loadable))
            return Order.RELEASE;
        return loadable ? Order.LOAD : Order.NONE;
    }

    /**
     * The attitude of a ground vehicle that looks where its carrier looks. The models of aircraft look the other way than those of ground
     * vehicles, which also turns the sense of their pitch and roll around.
     */
    public static Attitude follow(Attitude carrier, boolean carrierIsPlane)
    {
        return carrierIsPlane ? new Attitude(Mth.wrapDegrees(carrier.yaw() + 180F), -carrier.pitch(), -carrier.roll()) : carrier;
    }

    /** @return the velocity of a vehicle pulled up to a place that itself moves */
    public static Vec3 hoist(Vec3 way, Vec3 carrierVelocity)
    {
        double distance = way.length();
        return distance <= HOIST_SPEED ? way.add(carrierVelocity) : way.scale(HOIST_SPEED / distance).add(carrierVelocity);
    }

    /** Whether terrain holds a hanging vehicle back so hard that it comes off. */
    public static boolean tearsOff(Vec3 wanted, Vec3 left)
    {
        return wanted.subtract(left).length() > TEAR_SPEED;
    }
}
