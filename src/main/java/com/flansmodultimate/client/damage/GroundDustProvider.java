package com.flansmodultimate.client.damage;

import com.flansmodultimate.client.particle.BlastPuffParticle;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Dust off the ground in the colour of the block it rises from, for the tracks and wheels of a content pack. Where
 * there is no ground close below, or only water, nothing appears.
 *
 * @param sprites
 *            unused, since the puffs share the sprites of {@link BlastPuffParticle}
 */
public record GroundDustProvider(SpriteSet sprites) implements ParticleProvider<SimpleParticleType>
{
    /** How far below the emitter the ground may lie, in blocks. */
    private static final double REACH = 1.5D;
    private static final double CLEARANCE = 0.1D;

    @Override
    @Nullable
    public Particle createParticle(@NotNull SimpleParticleType type, @NotNull ClientLevel level, double x, double y, double z, double vx, double vy, double vz)
    {
        double surface = surface(level, x, y, z);
        if (Double.isNaN(surface))
            return null;
        BlockPos ground = BlockPos.containing(x, surface - 0.01D, z);
        Vec3 drift = new Vec3((level.random.nextDouble() - 0.5D) * 0.06D, level.random.nextDouble() * 0.02D, (level.random.nextDouble() - 0.5D) * 0.06D);
        return BlastPuffParticle.create(level, x, Math.max(y, surface + CLEARANCE), z, vx + drift.x, vy + drift.y, vz + drift.z, DamageParticles.groundDust(level.getBlockState(ground), level, ground),
            0.2F + level.random.nextFloat() * 0.2F, 16 + level.random.nextInt(14));
    }

    /**
     * The height of the ground at a point. The search starts one block above it, because an emitter at the foot of a
     * track easily lies just below the surface.
     *
     * @return the top of the first solid block, or NaN when there is none in reach or water covers it
     */
    static double surface(BlockGetter level, double x, double y, double z)
    {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int blockY = BlockPos.containing(x, y + 1D, z).getY(); blockY + 1D >= y - REACH; blockY--)
        {
            pos.set(BlockPos.containing(x, blockY, z));
            BlockState state = level.getBlockState(pos);
            if (!state.getFluidState().isEmpty())
                return Double.NaN;
            VoxelShape shape = state.getCollisionShape(level, pos);
            if (shape.isEmpty())
                continue;
            double top = blockY + shape.max(Direction.Axis.Y);
            return top >= y - REACH ? top : Double.NaN;
        }
        return Double.NaN;
    }
}
