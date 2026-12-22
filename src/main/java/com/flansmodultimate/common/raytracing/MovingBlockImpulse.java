package com.flansmodultimate.common.raytracing;

import com.flansmodultimate.common.guns.FiredShot;
import lombok.Setter;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Hands the momentum of gunfire to an optional moving-block physics provider. Momentum is in kg m/s, in world space. */
public final class MovingBlockImpulse
{
    @FunctionalInterface
    public interface Impact
    {
        void strike(Level level, BlockPos block, Vec3 worldPoint, Vec3 momentum);
    }

    @FunctionalInterface
    public interface Recoil
    {
        void kick(Entity shooter, Vec3 muzzle, Vec3 momentum);
    }

    private static final double TICKS_PER_SECOND = 20D;
    private static final double GRAMS_PER_KG = 1000D;

    @Setter
    private static Impact impact = (level, block, worldPoint, momentum) -> {};

    @Setter
    private static Recoil recoil = (shooter, muzzle, momentum) -> {};

    private MovingBlockImpulse() {}

    /** A round stopped by, or slowed in, a block that may belong to a moving structure. */
    public static void impact(Level level, BlockPos block, Vec3 worldPoint, FiredShot shot, Vec3 direction, double absorbed)
    {
        Vec3 momentum = momentum(shot.getProjectileMass(), shot.getMuzzleVelocity(), direction).scale(Mth.clamp(absorbed, 0D, 1D));
        if (momentum.lengthSqr() > 0D)
            impact.strike(level, block, worldPoint, momentum);
    }

    /** The weapon pushes back on whatever carries the shooter. */
    public static void recoil(Entity shooter, Vec3 muzzle, FiredShot shot, Vec3 direction, int rounds)
    {
        Vec3 momentum = momentum(shot.getProjectileMass(), shot.getMuzzleVelocity(), direction).scale(-rounds);
        if (momentum.lengthSqr() > 0D)
            recoil.kick(shooter, muzzle, momentum);
    }

    static Vec3 momentum(float massGrams, float blocksPerTick, Vec3 direction)
    {
        if (massGrams <= 0F || blocksPerTick <= 0F || direction.lengthSqr() < 1.0E-12D)
            return Vec3.ZERO;
        return direction.normalize().scale(massGrams / GRAMS_PER_KG * blocksPerTick * TICKS_PER_SECOND);
    }
}
