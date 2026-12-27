package com.wolffsmod.npcs.mounts;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.world.phys.Vec3;

/**
 * Where a mounted fighter rides to, worked out from where it and its target are. Heights are left to the path. A side is 1
 * or -1, for either hand.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class MountedManoeuvre
{
    /** Blocks beyond its target a charge aims for, so that the horse passes it at a full gallop. */
    static final double RIDE_THROUGH = 14D;
    /** Blocks beyond its target at which a charge is over and the rider wheels round. */
    static final double RIDE_OUT = 10D;
    /** Blocks beside its target a charging horse passes, near enough to strike and far enough not to run into it. */
    static final double PASSING_SIDE = 1.5D;
    /** Blocks a rider circling its target covers from one point to the next. */
    static final double ARC = 10D;
    /** Blocks a rider falls back at a time. */
    static final double FALL_BACK = 14D;

    /** @return the level direction from one point to another, or any level one between points above each other */
    static Vec3 direction(Vec3 from, Vec3 to)
    {
        Vec3 level = to.subtract(from).multiply(1D, 0D, 1D);
        return level.lengthSqr() < 1.0E-6D ? new Vec3(1D, 0D, 0D) : level.normalize();
    }

    /**
     * @param way
     *            the direction of the charge
     * @return the point past the target a charge aims for
     */
    static Vec3 through(Vec3 target, Vec3 way, int side)
    {
        return target.add(way.scale(RIDE_THROUGH)).add(new Vec3(-way.z, 0D, way.x).scale(side * PASSING_SIDE));
    }

    /** @return whether a rider charging that way has left its target behind */
    static boolean isThrough(Vec3 rider, Vec3 target, Vec3 way)
    {
        return rider.subtract(target).dot(way) >= RIDE_OUT;
    }

    /** @return the next point on a circle round the target, which a rider off the circle comes back to on its way */
    static Vec3 circle(Vec3 rider, Vec3 target, double radius, int side)
    {
        return target.add(turned(direction(target, rider), side * Math.min(ARC / radius, Math.PI / 3D)).scale(radius));
    }

    /**
     * @param turn
     *            radians the way back leads off to the side
     */
    static Vec3 away(Vec3 rider, Vec3 target, double turn)
    {
        return rider.add(turned(direction(target, rider), turn).scale(FALL_BACK));
    }

    private static Vec3 turned(Vec3 way, double angle)
    {
        double cos = Math.cos(angle);
        double sin = Math.sin(angle);
        return new Vec3(way.x * cos - way.z * sin, 0D, way.x * sin + way.z * cos);
    }
}
