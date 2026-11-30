package com.flansmodultimate.common.guns;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.world.phys.Vec3;

/**
 * The Labjac fork's early infrared seekers ({@code earlyInfrared}): an early heat seeker only sees the hot exhaust of a
 * target flying away from it, so it locks on only from behind.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class InfraredSeeker
{
    /** How far apart, axis by axis, the seeker's heading and the target's may be for it to see the exhaust, as in the fork. */
    private static final double REAR_ASPECT_TOLERANCE = 0.5D;
    private static final double MOTIONLESS = 1.0E-6D;

    /**
     * @param seekerDirection
     *            where the seeker looks or flies
     * @param targetMotion
     *            how the target moves
     * @return whether the target flies on the seeker's heading, its exhaust towards the seeker; never for a target standing still
     */
    public static boolean seesExhaust(Vec3 seekerDirection, Vec3 targetMotion)
    {
        if (targetMotion.lengthSqr() < MOTIONLESS || seekerDirection.lengthSqr() < MOTIONLESS)
            return false;
        Vec3 seeker = seekerDirection.normalize();
        Vec3 target = targetMotion.normalize();
        return Math.abs(seeker.x - target.x) < REAR_ASPECT_TOLERANCE && Math.abs(seeker.y - target.y) < REAR_ASPECT_TOLERANCE && Math.abs(seeker.z - target.z) < REAR_ASPECT_TOLERANCE;
    }
}
