package com.flansmodultimate.common.driveables;

import com.flansmodultimate.common.driveables.collision.DriveableSearch;
import com.flansmodultimate.common.entity.Driveable;
import com.flansmodultimate.common.entity.Seat;
import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Finds the point a player looks at, so that guns far apart on one hull can all aim at it. It lies as far away as the ground,
 * the water or the nearest driveable in sight. A driveable need not be hit by the look: one a little beside it gives the
 * range as well, since a moving target is led. Server side, one per shooter.
 */
public final class Rangefinder
{
    /** Guns never converge nearer than this, in blocks, where they would turn towards each other. */
    static final double MIN_RANGE = 32D;
    /** How far beyond the hull it looks, in blocks. */
    public static final double MAX_RANGE = 512D;
    /** How far beside the look, in degrees, a driveable still gives the range. */
    private static final double LEAD_ANGLE = 10D;
    private static final double MIN_COSINE = Math.cos(Math.toRadians(LEAD_ANGLE));
    /** Ticks between two searches for a driveable. In between, the range to the one found is kept up to date. */
    private static final int SEARCH_INTERVAL = 4;

    @Nullable
    private Driveable target;
    private long searchedAt = Long.MIN_VALUE;

    /** The point someone aboard the shooter looks at from an eye position along a direction of length one. */
    public Vec3 aimedPoint(Driveable shooter, Vec3 eye, Vec3 look)
    {
        // The eye may be at the stern of a ship whose guns reach as far beyond the bow.
        double reach = MAX_RANGE + 2D * shooter.getConfigType().getHullReach();
        Level level = shooter.level();
        long now = level.getGameTime();
        if (target == null || now - searchedAt >= SEARCH_INTERVAL || now < searchedAt)
        {
            target = findTarget(shooter, eye, look, reach);
            searchedAt = now;
        }
        double targetRange = target == null || !target.isAlive() ? Double.POSITIVE_INFINITY : rangeTo(target, eye, look, reach);
        return eye.add(look.scale(range(terrainRange(shooter, eye, look, reach), targetRange, reach)));
    }

    /** The range guns converge at: the nearer of ground and target, within the limits. */
    static double range(double terrain, double target, double reach)
    {
        return Mth.clamp(Math.min(terrain, target), MIN_RANGE, reach);
    }

    /** How well a point lies in the line of sight: the cosine of its angle to the look, or -1 for one too far off or too far away. */
    static double alignment(Vec3 offset, Vec3 look, double reach)
    {
        double distance = offset.length();
        if (distance < 1.0E-6D || distance > reach)
            return -1D;
        double cosine = offset.dot(look) / distance;
        return cosine < MIN_COSINE ? -1D : cosine;
    }

    @Nullable
    private static Driveable findTarget(Driveable shooter, Vec3 eye, Vec3 look, double reach)
    {
        AABB sight = new AABB(eye, eye.add(look.scale(reach))).inflate(reach * Math.tan(Math.toRadians(LEAD_ANGLE)));
        Driveable best = null;
        double bestAlignment = -1D;
        for (Driveable candidate : DriveableSearch.reaching(shooter.level(), shooter, sight))
        {
            if (candidate.isWreck() || isAboard(candidate, shooter) || isAboard(shooter, candidate))
                continue;
            double alignment = candidate.hasLargeHull() && hullRange(candidate, eye, look, reach) < reach ? 1D : alignment(centre(candidate).subtract(eye), look, reach);
            if (alignment > bestAlignment)
            {
                best = candidate;
                bestAlignment = alignment;
            }
        }
        return best;
    }

    private static double rangeTo(Driveable target, Vec3 eye, Vec3 look, double reach)
    {
        double hull = target.hasLargeHull() ? hullRange(target, eye, look, reach) : Double.POSITIVE_INFINITY;
        return Double.isFinite(hull) ? hull : centre(target).distanceTo(eye);
    }

    /** How far away the look meets the hull itself, or infinity. The centre of a large one says little about that. */
    private static double hullRange(Driveable target, Vec3 eye, Vec3 look, double reach)
    {
        return target.attackFromBullet(eye, look.scale(reach)).stream().mapToDouble(hit -> hit.getIntersectTime() * reach).min().orElse(Double.POSITIVE_INFINITY);
    }

    private static Vec3 centre(Driveable driveable)
    {
        return driveable.getBoundingBox().getCenter();
    }

    /** Whether a driveable is carried by another one, such as a fighter in a hangar. */
    private static boolean isAboard(Entity carried, Driveable carrier)
    {
        return carried.getVehicle() instanceof Seat seat && seat.getDriveable() == carrier;
    }

    private static double terrainRange(Driveable shooter, Vec3 eye, Vec3 look, double reach)
    {
        HitResult hit = new LoadedTerrain(shooter.level()).clip(new ClipContext(eye, eye.add(look.scale(reach)), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, shooter));
        return hit.getType() == HitResult.Type.MISS ? Double.POSITIVE_INFINITY : hit.getLocation().distanceTo(eye);
    }

    /** The blocks of a level, with air where no chunk is loaded. Asking the level itself would load every chunk in sight. */
    private static final class LoadedTerrain implements BlockGetter
    {
        private final Level level;
        private int chunkX = Integer.MIN_VALUE;
        private int chunkZ = Integer.MIN_VALUE;
        @Nullable
        private LevelChunk chunk;

        private LoadedTerrain(Level level)
        {
            this.level = level;
        }

        @Nullable
        private LevelChunk chunkAt(BlockPos pos)
        {
            int x = pos.getX() >> 4;
            int z = pos.getZ() >> 4;
            if (x != chunkX || z != chunkZ)
            {
                chunk = level.getChunkSource().getChunkNow(x, z);
                chunkX = x;
                chunkZ = z;
            }
            return chunk;
        }

        @Nullable
        @Override
        public BlockEntity getBlockEntity(BlockPos pos)
        {
            LevelChunk at = isOutsideBuildHeight(pos) ? null : chunkAt(pos);
            return at == null ? null : at.getBlockEntity(pos);
        }

        @Override
        public BlockState getBlockState(BlockPos pos)
        {
            LevelChunk at = isOutsideBuildHeight(pos) ? null : chunkAt(pos);
            return at == null ? Blocks.AIR.defaultBlockState() : at.getBlockState(pos);
        }

        @Override
        public FluidState getFluidState(BlockPos pos)
        {
            LevelChunk at = isOutsideBuildHeight(pos) ? null : chunkAt(pos);
            return at == null ? Fluids.EMPTY.defaultFluidState() : at.getFluidState(pos);
        }

        @Override
        public int getHeight()
        {
            return level.getHeight();
        }

        @Override
        public int getMinBuildHeight()
        {
            return level.getMinBuildHeight();
        }
    }
}
