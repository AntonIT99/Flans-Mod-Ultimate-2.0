package com.flansmodultimate.common.driveables;

import com.flansmodultimate.common.entity.Driveable;
import com.flansmodultimate.common.entity.Mecha;
import com.flansmodultimate.common.entity.Seat;
import lombok.Getter;
import org.jetbrains.annotations.Nullable;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/**
 * The Labjac fork's central gun control, for a driveable whose definition sets {@code centralControl}. Every gun seat nobody sits
 * in turns to where the player at the controls looks, at its own speed and within its own limits, and fires while that player
 * holds the key, as soon as it bears. The guns aim at the point the player looks at ({@link Rangefinder}), each from where it stands. A seat with an occupant is left to its occupant, unless its definition shares the gun
 * ({@code SharedGun}): then the occupant aims and both fire. A shared gun needs no {@code centralControl}. One per driveable,
 * server side and transient.
 */
public final class CentralGunControl
{
    /** How far off the driver's look, in degrees of yaw and of pitch, a gun still fires, as in the fork. */
    public static final float BEARING_TOLERANCE = 8F;

    /** What the driver's keys ask for. */
    public enum Order
    {
        NONE,
        /** Fire the empty guns for as long as the key is held. */
        FIRE,
        /** Lock the passenger seats, or open them again. */
        TOGGLE_LOCK
    }

    @Nullable
    private UUID firedBy;
    private final Rangefinder rangefinder = new Rangefinder();
    /**
     * -- GETTER --
     * The point the player at the controls looks at, where the guns converge; null while nobody is there to look.
     */
    @Getter @Nullable
    private Vec3 aimedPoint;

    /** The player at the controls presses or releases the fire key. */
    public void setTrigger(Player driver, boolean held)
    {
        if (held)
            firedBy = driver.getUUID();
        else if (driver.getUUID().equals(firedBy))
            firedBy = null;
    }

    /** Lets go of the trigger once whoever pressed it has left the controls, so it does not fire again when they return. Every tick. */
    public void tick(@Nullable LivingEntity operator)
    {
        if (firedBy != null && !isTriggerHeld(operator))
            firedBy = null;
    }

    /** Finds the point the player at the controls looks at. Called every tick, before the guns turn. */
    public void findAimedPoint(Driveable driveable)
    {
        Seat driverSeat = driveable.hasDriverFiredSeatGuns() ? driveable.getDriverSeat() : null;
        aimedPoint = null;
        if (driverSeat != null && driveable.getOperator() instanceof Player driver)
        {
            Vec3 eye = driver.getVehicle() == driverSeat ? driver.getEyePosition() : driverSeat.position();
            aimedPoint = rangefinder.aimedPoint(driveable, eye, driverSeat.getLookDirection());
        }
    }

    /** Whether the one at the controls holds the fire key. */
    public boolean isTriggerHeld(@Nullable LivingEntity operator)
    {
        return firedBy != null && operator != null && firedBy.equals(operator.getUUID());
    }

    /** Turns an empty gun seat after the driver's look. Called every tick. @return whether its gun fires */
    public boolean operate(Driveable driveable, Seat gunSeat)
    {
        if (!driveable.hasCentralGunControl() && !isShared(driveable, gunSeat) || gunSeat.isDriverSeat() || !(driveable.getOperator() instanceof Player driver))
            return false;
        Seat driverSeat = driveable.getDriverSeat();
        return driverSeat != null && gunSeat.followAim(driverSeat, aimedPoint) && isTriggerHeld(driver);
    }

    /** @return whether the driver holds the trigger of a shared gun, which fires wherever its gunner points it */
    public boolean firesShared(Driveable driveable, Seat gunSeat)
    {
        return isShared(driveable, gunSeat) && driveable.getOperator() instanceof Player driver && isTriggerHeld(driver);
    }

    /** Whether the driver shares the gun of a passenger seat. */
    public static boolean isShared(Driveable driveable, Seat gunSeat)
    {
        SeatInfo info = gunSeat.getSeatInfo();
        return info != null && info.isSharedGun() && !gunSeat.isDriverSeat() && !(driveable instanceof Mecha);
    }

    /** Whether a gun points close enough to where it should to fire. */
    public static boolean bears(float yaw, float pitch, float wantedYaw, float wantedPitch)
    {
        return Math.abs(Mth.wrapDegrees(yaw - wantedYaw)) <= BEARING_TOLERANCE && Math.abs(pitch - wantedPitch) <= BEARING_TOLERANCE;
    }

    /**
     * The yaw a gun of limited traverse turns to next on its way to a wanted yaw. The short way may lead through the arc the gun
     * cannot enter, where it would stick at the edge, so such a gun goes round through the middle of its traverse instead.
     */
    public static float nextYaw(SeatInfo info, float yaw, float wantedYaw)
    {
        float wanted = info.clampYaw(wantedYaw);
        if ((info.getMaxYaw() - info.getMinYaw()) * 0.5F >= 180F)
            return wanted;
        float centre = info.getYawCentre();
        float turn = Mth.wrapDegrees(wanted - centre) - Mth.wrapDegrees(yaw - centre);
        return Math.abs(turn) < 180F ? wanted : centre;
    }
}
