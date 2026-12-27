package com.flansmodultimate.common.abilities;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** The way a pull throws its targets, which {@link AbilityPush} otherwise treats like those of a push. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class AbilityPull
{
    /** Blocks in front of the caster at which a target comes to rest. */
    static final double ARRIVAL_DISTANCE = 2D;
    /** Blocks a thrown target gets for each block per tick it is thrown with, flying low. */
    private static final double BLOCKS_PER_SPEED = 6.3D;
    private static final double LIFT = 0.28D;
    private static final double MAX_LIFT = 1.1D;

    /**
     * @param strength
     *            the most it can throw with, in blocks per tick
     * @return what takes something from there to just in front of the caster and no farther; nothing for what is there already
     */
    static Vec3 velocity(Vec3 from, Vec3 caster, double strength)
    {
        Vec3 way = caster.subtract(from);
        Vec3 flat = new Vec3(way.x, 0D, way.z);
        double distance = flat.length();
        double speed = Mth.clamp((distance - ARRIVAL_DISTANCE) / BLOCKS_PER_SPEED, 0D, strength);
        // What hangs over the caster or lies below them still has to come up or down.
        double rise = way.y * 0.12D;
        if (speed <= 0D && Math.abs(way.y) < ARRIVAL_DISTANCE)
            return Vec3.ZERO;
        Vec3 along = distance < 1.0E-3D ? Vec3.ZERO : flat.scale(speed / distance);
        return new Vec3(along.x, Mth.clamp(LIFT * Math.min(1D, strength) + rise, -MAX_LIFT, MAX_LIFT), along.z);
    }
}
