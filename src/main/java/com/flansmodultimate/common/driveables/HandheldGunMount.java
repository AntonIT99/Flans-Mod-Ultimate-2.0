package com.flansmodultimate.common.driveables;

import com.flansmod.common.vector.Vector3f;
import com.flansmodultimate.common.driveables.visual.DriveableVisual;
import com.flansmodultimate.common.driveables.visual.SeatVisual;
import com.flansmodultimate.common.types.VehicleType;
import lombok.Getter;
import lombok.Setter;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import net.minecraft.world.phys.Vec3;

/**
 * An open mount that carries the seat's gun as the weapon soldiers hold, drawn with the model and texture of its item, such
 * as the machine gun on the cupola of a tank. The weapon pitches about the fork it rests in, and the whole mount traverses
 * round an axis of its own, which on a cupola lies behind the fork.
 */
@Getter
public final class HandheldGunMount
{
    /** Drawn as large as in the hands of a soldier. */
    public static final float DEFAULT_SCALE = 0.88F;

    /** How far a gunner ducks at most to look along a weapon that points up, in blocks: further down is the roof below the mount. */
    private static final float MAX_DUCK = 0.25F;

    /** The fork, in blocks in the frame of the seat positions. */
    private final Vector3f pivot;
    /** The point of the weapon that rests in the fork, in pixels of the weapon's own model. */
    @Setter
    private Vector3f grip = new Vector3f();
    @Nullable
    private Vector3f axis;
    /** Size of the weapon on top of its own {@code ModelScale}. */
    private float scale = DEFAULT_SCALE;

    public HandheldGunMount(@NotNull Vector3f pivot)
    {
        this.pivot = pivot;
    }

    /** A point of the vertical axis the mount traverses round, in blocks: the fork itself unless the definition names another. */
    public Vector3f getAxis()
    {
        return axis == null ? pivot : axis;
    }

    public void setAxis(@Nullable Vector3f axis)
    {
        this.axis = axis;
    }

    public void setScale(float scale)
    {
        if (Float.isFinite(scale) && scale > 0F)
            this.scale = scale;
    }

    /**
     * Carries a point of the weapon from where it rests, facing forward, to where the aimed weapon holds it.
     *
     * @param pivot
     *            the fork in the frame of the point
     * @param axis
     *            the traverse axis in the frame of the point
     */
    public static Vec3 aim(@NotNull Vec3 point, @NotNull Vec3 pivot, @NotNull Vec3 axis, float yaw, float pitch)
    {
        return LegacyDriveableCoordinates.aimAroundPivot(LegacyDriveableCoordinates.aimAroundPivot(point, pivot, 0F, 0F, pitch), axis, 0F, yaw, 0F);
    }

    /**
     * Carries the gunner round the traverse axis with the weapon, so that the sights stay in front of the eyes.
     *
     * @param seat
     *            where the gunner stands while the weapon points to the centre of its traverse, in the frame of the axis
     * @param restYaw
     *            the centre of the traverse in degrees
     */
    public static Vec3 follow(@NotNull Vec3 seat, @NotNull Vec3 axis, float restYaw, float yaw)
    {
        return LegacyDriveableCoordinates.aimAroundPivot(seat, axis, restYaw, yaw, 0F);
    }

    /**
     * How far the head behind the weapon rises when it points down, or sinks when it points up, in blocks. The butt swings
     * the other way as the muzzle, so eyes that stayed in place would look into it.
     *
     * @param pitch
     *            aim of the seat in degrees, positive downwards
     */
    public float getHeadLift(@NotNull Vector3f seat, float pitch)
    {
        double behindFork = Math.hypot(pivot.x - seat.x, pivot.z - seat.z);
        return Math.max(-MAX_DUCK, (float) (behindFork * Math.sin(Math.toRadians(pitch))));
    }

    /** Whether the driveable draws this seat's gun as the handheld weapon. */
    public static boolean isMounted(@Nullable SeatInfo seat)
    {
        return seat != null && seat.getHandheldGun() != null && seat.getGunType() != null;
    }

    /** Whether any seat of the type carries a handheld weapon. */
    public static boolean isUsedBy(@Nullable VehicleType type)
    {
        return type != null && type.getSeats().stream().anyMatch(HandheldGunMount::isMounted);
    }

    /** Whether someone stands in the turret hatch behind a handheld weapon on the roof, which keeps the hatch open. */
    public static boolean isRoofGunManned(@NotNull DriveableVisual driveable)
    {
        if (driveable.getConfigType() == null)
            return false;
        for (SeatInfo seatInfo : driveable.getConfigType().getSeats())
        {
            if (seatInfo == null || seatInfo.getHandheldGun() == null || seatInfo.getPart() != EnumDriveablePart.TURRET)
                continue;
            SeatVisual seat = driveable.getSeat(seatInfo.getId());
            if (seat != null && seat.isOccupied())
                return true;
        }
        return false;
    }
}
