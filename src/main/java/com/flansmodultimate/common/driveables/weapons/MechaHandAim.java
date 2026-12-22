package com.flansmodultimate.common.driveables.weapons;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** Where the gun in a mecha's hand fires from, and where it has to point to hit what its driver looks at. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class MechaHandAim
{
    /** How far the driver's sight is followed for a point to aim at, in blocks. Beyond it the guns fire along the view. */
    public static final double SIGHT_RANGE = 256D;
    /** Closer ahead of the muzzle than this, in blocks, a hand gun cannot be swung onto the point and keeps to the view. */
    static final double MIN_CONVERGENCE_DISTANCE = 2D;
    /** 1.7.10's muzzle of a held gun beyond the hand and above it, in blocks at scale one. */
    private static final double GUN_LENGTH = 1.2D;
    private static final double GUN_HEIGHT = 0.5D;

    /** The muzzle from the arm's origin with the arm level, in legacy model axes. The gun is drawn at the product of both scales. */
    public static Vec3 muzzleExtension(float armLength, float heldItemScale, float modelScale)
    {
        double scale = (double) heldItemScale * modelScale;
        return new Vec3(armLength + GUN_LENGTH * scale, GUN_HEIGHT * scale, 0D);
    }

    /** The arm stops at its limits, positive downwards, however far beyond them the driver looks. */
    public static float armPitch(float aimPitch, float upperLimit, float lowerLimit)
    {
        return Mth.clamp(aimPitch, -upperLimit, lowerLimit);
    }

    /**
     * Direction that takes a round from the hand to the point the driver looks at. The hands of a large mecha are many blocks
     * from its driver's eyes, so a round fired parallel to the view would miss the point by as much, or burst at its feet.
     */
    public static Vec3 converge(Vec3 muzzle, Vec3 sightPoint, Vec3 look)
    {
        Vec3 toPoint = sightPoint.subtract(muzzle);
        return toPoint.dot(look) < MIN_CONVERGENCE_DISTANCE ? look : toPoint.normalize();
    }
}
