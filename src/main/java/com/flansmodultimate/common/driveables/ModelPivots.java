package com.flansmodultimate.common.driveables;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.NotNull;

import net.minecraft.world.phys.Vec3;

/** Checks the points clients read off a driveable's model for the guns turning round them. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ModelPivots
{
    /** Farthest a point of a model may lie from its middle on any axis, in blocks; above the half length of a battleship. */
    private static final double MAX_DISTANCE = 192D;

    /**
     * Whether a pivot, in blocks, can be a point on a driveable's model. The end turrets of a full-size
     * warship stand far from the middle of its model, about 80 blocks on the heavy cruiser Prinz Eugen.
     */
    public static boolean isPlausible(@NotNull Vec3 pivot)
    {
        return isPlausible(pivot.x) && isPlausible(pivot.y) && isPlausible(pivot.z);
    }

    private static boolean isPlausible(double coordinate)
    {
        // Also false for NaN.
        return Math.abs(coordinate) <= MAX_DISTANCE;
    }
}
