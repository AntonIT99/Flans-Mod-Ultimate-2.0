package com.flansmodultimate.common.guns;

import com.flansmodultimate.common.entity.DeployedGun;
import com.flansmodultimate.common.types.GunType;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.Optional;

/**
 * Where a deployable gun may stand: on top of any block with something to rest on, be it open ground, a slab, a fence or a
 * layer of snow, with room for the gun and a free cell in front of its barrel. Players and NPCs share these rules.
 *
 * @param base
 *            the centre of the gun's foot, on the real surface of the block
 */
public record DeployedGunPlacement(Vec3 base, Direction facing)
{
    /** Kept clear of the neighbouring blocks, so a gun fits between two walls. */
    private static final double SIDE_CLEARANCE = 0.1D;
    private static final double GUN_HEIGHT = 0.9D;
    /** The barrel clears a carpet, a layer of snow or a low step in front of the gun. */
    private static final double BARREL_CLEARANCE = 0.25D;

    /** @return the placement on top of the support block, or empty when there is no surface or not enough room */
    public static Optional<DeployedGunPlacement> find(Level level, BlockPos support, Direction facing)
    {
        double height = surfaceHeight(level, support);
        if (facing.getAxis().isVertical() || height <= 0D)
            return Optional.empty();
        double top = support.getY() + height;
        DeployedGunPlacement placement = new DeployedGunPlacement(new Vec3(support.getX() + 0.5D, top, support.getZ() + 0.5D), facing);
        AABB gun = placement.gunBox();
        AABB barrel = new AABB(gun.minX, top + BARREL_CLEARANCE, gun.minZ, gun.maxX, gun.maxY, gun.maxZ).move(facing.getStepX(), 0D, facing.getStepZ());
        if (!isFree(level, support, gun) || !isFree(level, support, barrel) || !level.getEntitiesOfClass(DeployedGun.class, gun).isEmpty())
            return Optional.empty();
        return Optional.of(placement);
    }

    /**
     * @return whether a view line that meets this collision shape is aimed at the top of the block. The collision of fences and
     *         walls reaches above what they show, so a line to their visible top meets it from the side.
     */
    public static boolean isOnTop(Level level, BlockHitResult hit, Vec3 from, Vec3 to)
    {
        if (hit.getType() != HitResult.Type.BLOCK)
            return false;
        if (hit.getDirection() == Direction.UP)
            return true;
        BlockPos pos = hit.getBlockPos();
        BlockState state = level.getBlockState(pos);
        if (state.getCollisionShape(level, pos).max(Direction.Axis.Y) <= 1D)
            return false;
        BlockHitResult visible = state.getShape(level, pos).clip(from, to, pos);
        return visible != null && visible.getDirection() == Direction.UP;
    }

    /** @return how high a gun stands above the bottom of the block, or 0 without a surface; fences and walls collide half a block above what they show */
    public static double surfaceHeight(Level level, BlockPos support)
    {
        VoxelShape surface = level.getBlockState(support).getCollisionShape(level, support);
        return surface.isEmpty() ? 0D : Math.min(surface.max(Direction.Axis.Y), 1D);
    }

    public DeployedGun createGun(Level level, GunType type)
    {
        return new DeployedGun(level, base, facing, type);
    }

    public AABB gunBox()
    {
        double half = 0.5D - SIDE_CLEARANCE;
        return new AABB(base.x - half, base.y + 0.01D, base.z - half, base.x + half, base.y + GUN_HEIGHT, base.z + half);
    }

    /** Each block counts only within its own cell, so a fence below the space does not reach into it. */
    private static boolean isFree(Level level, BlockPos support, AABB space)
    {
        for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(space.minX, space.minY, space.minZ), BlockPos.containing(space.maxX, space.maxY, space.maxZ)))
        {
            if (pos.equals(support))
                continue;
            for (AABB box : level.getBlockState(pos).getCollisionShape(level, pos).toAabbs())
                if (box.move(pos).intersects(space))
                    return false;
        }
        return true;
    }
}
