package com.flansmodultimate.client.abilities;

import com.flansmodultimate.client.particle.ParticleHelper;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Finds the ground below an effect and throws up what lies on it. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class AbilityGround
{
    /**
     * Looks for the top of the ground at a place.
     *
     * @return its height, or NaN where there is none between the two distances above and below
     */
    static double height(ClientLevel level, double x, double y, double z, int above, int below)
    {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(Mth.floor(x), Mth.floor(y) + above, Mth.floor(z));
        boolean open = false;
        for (int i = 0; i <= above + below; i++)
        {
            VoxelShape shape = level.getBlockState(pos).getCollisionShape(level, pos);
            // A ceiling is no ground: only what has room above it counts.
            if (shape.isEmpty())
                open = true;
            else if (open)
                return pos.getY() + shape.max(Direction.Axis.Y);
            pos.move(0, -1, 0);
        }
        return Double.NaN;
    }

    /** Throws a few crumbs of the ground at a place, and some of its dust, in a direction. */
    static void stir(ClientLevel level, Vec3 at, Vec3 velocity, int crumbs, boolean dust)
    {
        double ground = height(level, at.x, at.y, at.z, 1, 4);
        if (Double.isNaN(ground))
            return;
        BlockPos pos = BlockPos.containing(at.x, ground - 0.05D, at.z);
        BlockState state = level.getBlockState(pos);
        if (state.isAir())
            return;
        for (int i = 0; i < crumbs; i++)
            ParticleHelper.spawnSubParticle(new BlockParticleOption(ParticleTypes.BLOCK, state), at.x + spread(level, 0.6D), ground + 0.1D, at.z + spread(level, 0.6D), velocity.x + spread(level, 0.1D),
                velocity.y + level.random.nextDouble() * 0.25D, velocity.z + spread(level, 0.1D));
        if (dust)
            ParticleHelper.spawnSubParticle(ParticleTypes.POOF, at.x, ground + 0.15D, at.z, velocity.x * 0.5D, 0.04D + velocity.y * 0.2D, velocity.z * 0.5D);
    }

    private static double spread(ClientLevel level, double reach)
    {
        return (level.random.nextDouble() - 0.5D) * reach;
    }
}
