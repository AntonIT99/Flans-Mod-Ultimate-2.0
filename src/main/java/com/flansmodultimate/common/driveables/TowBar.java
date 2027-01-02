package com.flansmodultimate.common.driveables;

import org.jetbrains.annotations.Nullable;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** The rules by which one vehicle pulls another: what it takes, and how a trailer follows the hook. */
public final class TowBar
{
    /** Blocks between hook and tow eye within which the crew brings them together, along the ground and in height. */
    public static final double REACH = 2.5D;
    public static final double REACH_HEIGHT = 1.5D;
    /** The fastest, in blocks a tick, that either may move while they are hitched. */
    public static final double MAX_HITCH_SPEED = 0.05D;
    /** Blocks between hook and eye above which the trailer holds the towing vehicle back, and at which the coupling tears. */
    public static final double TAUT = 0.35D;
    public static final double TEAR = 4D;
    /** Blocks a tick the trailer gains on the hook while it is drawn up to it. */
    public static final double CLOSING_SPEED = 0.2D;
    /** Degrees a trailer stands across the towing vehicle at most, and turns in a tick. */
    public static final double MAX_ANGLE = 70D;
    public static final float MAX_TURN = 8F;
    /** Share of that angle left after a tick in reverse: the trailer is kept in line, since a real one would fold up at once. */
    private static final double REVERSE_ANGLE_KEPT = 0.92D;
    private static final float MAX_PITCH = 25F;
    /** Blocks along the hull within which wheels belong to the same axle. */
    private static final double AXLE_LENGTH = 0.75D;

    public enum Fit
    {
        FITS,
        TOO_HEAVY,
        OUT_OF_REACH
    }

    private TowBar()
    {}

    /**
     * @param gap
     *            from the tow eye to the hook
     * @param capacityKg
     *            the most the hook takes, or 0 for no limit
     */
    public static Fit fit(Vec3 gap, double massKg, double capacityKg)
    {
        if (gap.horizontalDistance() > REACH || Math.abs(gap.y) > REACH_HEIGHT)
            return Fit.OUT_OF_REACH;
        return capacityKg > 0D && massKg > capacityKg ? Fit.TOO_HEAVY : Fit.FITS;
    }

    /** @return the middle of the axle a trailer rolls on, which is the one farthest from its tow eye, or null without wheels. All in the model's frame. */
    @Nullable
    public static Vec3 axle(List<Vec3> wheels, Vec3 eye)
    {
        Vec3 farthest = null;
        for (Vec3 wheel : wheels)
        {
            if (farthest == null || Math.abs(wheel.z - eye.z) > Math.abs(farthest.z - eye.z))
                farthest = wheel;
        }
        if (farthest == null)
            return null;
        Vec3 sum = Vec3.ZERO;
        int count = 0;
        for (Vec3 wheel : wheels)
        {
            if (isOnAxle(wheel, farthest))
            {
                sum = sum.add(wheel);
                ++count;
            }
        }
        return sum.scale(1D / count);
    }

    /** @return whether the wheel carries a trailer on this axle; the others are off the ground while it is towed */
    public static boolean isOnAxle(Vec3 wheel, Vec3 axle)
    {
        return Math.abs(wheel.z - axle.z) <= AXLE_LENGTH;
    }

    /**
     * Where a trailer's tow bar points after this tick, as a horizontal unit vector.
     *
     * @param bar
     *            from the axle to the hook going forward, and as it stands in reverse
     * @param straight
     *            where it points with the trailer right behind the towing vehicle
     */
    public static Vec3 direction(Vec3 bar, Vec3 straight, boolean reversing)
    {
        Vec3 line = new Vec3(straight.x, 0D, straight.z).normalize();
        double angle = Math.toDegrees(Math.atan2(line.x * bar.z - line.z * bar.x, line.x * bar.x + line.z * bar.z));
        if (reversing)
            angle *= REVERSE_ANGLE_KEPT;
        double radians = Math.toRadians(Mth.clamp(angle, -MAX_ANGLE, MAX_ANGLE));
        double cos = Math.cos(radians);
        double sin = Math.sin(radians);
        return new Vec3(line.x * cos - line.z * sin, 0D, line.x * sin + line.z * cos);
    }

    /** @return the yaw with which a bar of the model's frame points in this horizontal direction */
    public static float yaw(Vec3 bar, Vec3 direction)
    {
        double atZero = bearing(LegacyDriveableCoordinates.modelLocalToWorldDirection(bar, 0F, 0F, 0F));
        double atRight = bearing(LegacyDriveableCoordinates.modelLocalToWorldDirection(bar, 90F, 0F, 0F));
        double sense = Math.signum(Mth.wrapDegrees(atRight - atZero));
        return (float) Mth.wrapDegrees(sense * (bearing(direction) - atZero));
    }

    private static double bearing(Vec3 direction)
    {
        return Math.toDegrees(Math.atan2(direction.z, direction.x));
    }

    /** @return the pitch with which a bar of the model's frame rises this far from the axle to the hook */
    public static float pitch(Vec3 bar, double rise)
    {
        double length = bar.length();
        if (length < 1.0E-4D)
            return 0F;
        double level = Math.toDegrees(Math.asin(Mth.clamp(bar.y / length, -1D, 1D)));
        double wanted = Math.toDegrees(Math.asin(Mth.clamp(rise / length, -1D, 1D)));
        double sense = Math.signum(LegacyDriveableCoordinates.modelLocalToWorldDirection(bar, 0F, 1F, 0F).y - bar.y);
        return Mth.clamp((float) (sense * (wanted - level)), -MAX_PITCH, MAX_PITCH);
    }

    /** @return how far the trailer goes this tick to close the gap between its eye and the hook, which itself moved by {@code hookStep} */
    public static Vec3 step(Vec3 gap, Vec3 hookStep)
    {
        double length = gap.horizontalDistance();
        double most = hookStep.horizontalDistance() + CLOSING_SPEED;
        double share = length > most ? most / length : 1D;
        return new Vec3(gap.x * share, 0D, gap.z * share);
    }

    /** Takes the speed away from the towing vehicle with which it would pull off a trailer that does not follow. */
    public static Vec3 holdBack(Vec3 velocity, Vec3 gap)
    {
        double length = gap.horizontalDistance();
        if (length <= TAUT)
            return velocity;
        double away = (velocity.x * gap.x + velocity.z * gap.z) / length;
        return away <= 0D ? velocity : velocity.subtract(gap.x / length * away, 0D, gap.z / length * away);
    }
}
