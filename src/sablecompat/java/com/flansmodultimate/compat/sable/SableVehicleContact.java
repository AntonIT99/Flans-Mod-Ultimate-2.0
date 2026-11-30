package com.flansmodultimate.compat.sable;

import com.flansmodultimate.common.entity.Driveable;
import com.flansmodultimate.common.driveables.physics.VehicleDeckContact.Strike;
import dev.ryanhcode.sable.companion.math.BoundingBox3d;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.mixinterface.entity.entity_sublevel_collision.EntityMovementExtension;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.Vec3;

public final class SableVehicleContact
{
    private SableVehicleContact() {}

    public static Strike clip(Driveable vehicle, Vec3 previous, Vec3 current, Vec3 motion)
    {
        var level = vehicle.level();
        var carrier = Sable.HELPER.getTrackingSubLevel(vehicle);
        Vec3 end = current.add(motion);
        if (carrier != null)
        {
            Vec3 root = vehicle.position();
            end = end.add(carrier.logicalPose().transformPosition(carrier.lastPose().transformPositionInverse(root)).subtract(root));
        }
        var bounds = new BoundingBox3d(previous.x, previous.y, previous.z, end.x, end.y, end.z);
        Strike nearest = null;
        for (var deck : Sable.HELPER.getAllIntersecting(level, bounds))
        {
            Vec3 from = deck.lastPose().transformPositionInverse(previous);
            Vec3 to = deck.logicalPose().transformPositionInverse(end);
            Vec3 path = to.subtract(from);
            if (path.lengthSqr() < 1E-10D)
                continue;
            var hit = BlockGetter.traverseBlocks(from, to, vehicle, (entity, pos) ->
            {
                if (Sable.HELPER.getContaining(level, pos) != deck)
                    return null;
                var shape = level.getBlockState(pos).getCollisionShape(level, pos, CollisionContext.of(entity));
                return shape.clip(from, to, pos);
            }, entity -> null);
            if (hit == null || hit.isInside())
                continue;
            double closing = -path.dot(Vec3.atLowerCornerOf(hit.getDirection().getNormal()));
            // Leave the probe just outside the face so the next sweep can still detect it.
            double fraction = Mth.clamp((from.distanceTo(hit.getLocation()) - 1.0E-4D) / path.length(), 0D, 1D);
            if (closing > 0D && (nearest == null || fraction < nearest.fraction()))
                nearest = new Strike(hit.getBlockPos(), deck.logicalPose().transformPosition(hit.getLocation()), fraction, closing);
        }
        return nearest;
    }

    public static Vec3 release(Driveable driveable, BlockPos support)
    {
        var deck = Sable.HELPER.getContaining(driveable.level(), support);
        if (deck == null || deck.isRemoved())
            return Vec3.ZERO;
        // Entity.move would otherwise carry the root a second time on the departure tick.
        if (Sable.HELPER.getTrackingSubLevel(driveable) == deck)
            ((EntityMovementExtension) driveable).sable$setTrackingSubLevel(null);
        Vec3 position = driveable.position();
        return deck.logicalPose().transformPosition(deck.lastPose().transformPositionInverse(position)).subtract(position);
    }

    public static void apply(Driveable vehicle, BlockPos support)
    {
        var deck = Sable.HELPER.getContaining(vehicle.level(), support);
        if (deck == null)
            return;
        // Sable carries the root during Entity.move, including when suspension holds the body above the wheels.
        ((EntityMovementExtension) vehicle).sable$setTrackingSubLevel(deck);
        float heading = vehicle.getEntityFacingYaw();
        Vec3 forward = Vec3.directionFromRotation(0F, heading);
        Vec3 rotated = deck.logicalPose().transformNormal(deck.lastPose().transformNormalInverse(forward));
        if (rotated.horizontalDistanceSqr() > 1.0E-8D)
        {
            float yawDelta = Mth.wrapDegrees((float) Math.toDegrees(Math.atan2(-rotated.x, rotated.z)) - heading);
            vehicle.setOrientation(vehicle.getYaw() + yawDelta, vehicle.getPitch(), vehicle.getRoll());
        }
    }
}
