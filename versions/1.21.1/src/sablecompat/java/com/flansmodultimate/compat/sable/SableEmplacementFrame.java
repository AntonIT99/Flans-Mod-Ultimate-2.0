package com.flansmodultimate.compat.sable;

import com.flansmodultimate.common.entity.geometry.EmplacementFrame;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.companion.math.Pose3dc;

import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.vehicle.DismountHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public record SableEmplacementFrame(Pose3dc pose, java.util.UUID deckId) implements EmplacementFrame
{
    private static final int[] EXIT_FLOOR_OFFSETS = {0, -1, 1};

    public SableEmplacementFrame(Pose3dc pose)
    {
        this(pose, null);
    }

    public static Vec3 releaseVelocity(LivingEntity thrower, Vec3 point)
    {
        var deck = Sable.HELPER.getTrackingSubLevel(thrower);
        if (deck == null || deck.isRemoved())
            return Vec3.ZERO;
        // Sable takes a point in plot coordinates and reports world velocity in blocks per second.
        return Sable.HELPER.getVelocity(thrower.level(), deck, deck.logicalPose().transformPositionInverse(point)).scale(1D / 20D);
    }

    public static EmplacementFrame at(Level level, BlockPos pos)
    {
        var structure = Sable.HELPER.getContaining(level, pos);
        return structure == null ? TERRAIN : new SableEmplacementFrame(structure.logicalPose(), structure.getUniqueId());
    }

    @Override
    @Nullable
    public Vec3 deckExit(LivingEntity passenger, Vec3 column, BlockPos support)
    {
        Vec3 local = localPosition(column);
        BlockPos floor = BlockPos.containing(local.x, support.getY(), local.z);
        for (int offset : EXIT_FLOOR_OFFSETS)
        {
            Vec3 exit = exitAboveFloor(passenger, floor.offset(0, offset, 0));
            if (exit != null)
                return exit;
        }
        return null;
    }

    @Nullable
    private Vec3 exitAboveFloor(LivingEntity passenger, BlockPos floor)
    {
        Level level = passenger.level();
        if (level.getBlockState(floor).getCollisionShape(level, floor).isEmpty())
            return null;
        Vec3 feet = DismountHelper.findSafeDismountLocation(passenger.getType(), level, floor.above(), true);
        if (feet == null)
            return null;
        Vec3 world = worldPosition(feet);
        return level.noCollision(passenger, passenger.getDimensions(Pose.STANDING).makeBoundingBox(world).deflate(1.0E-5D)) ? world : null;
    }

    @Override
    public Vec3 worldPosition(Vec3 local) { return pose.transformPosition(local); }

    @Override
    public Vec3 localPosition(Vec3 world) { return pose.transformPositionInverse(world); }

    @Override
    public Vec3 worldDirection(Vec3 local) { return pose.transformNormal(local).normalize(); }

    @Override
    public Vec3 localDirection(Vec3 world) { return pose.transformNormalInverse(world).normalize(); }
}
