package com.flansmodultimate.compat.sable;

import com.flansmodultimate.common.entity.Driveable;
import com.flansmodultimate.common.driveables.physics.VehicleDeckContact.Strike;
import dev.ryanhcode.sable.companion.math.BoundingBox3d;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.physics.config.dimension_physics.DimensionPhysicsData;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.mixinterface.entity.entity_sublevel_collision.EntityMovementExtension;

import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.Vec3;

public final class SableVehicleContact
{
    /** Kilograms in one unit of Sable mass, of which an ordinary block has one. */
    static final double KG_PER_MASS_UNIT = 1000D;
    private static final double TICKS_PER_SECOND = 20D;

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
                nearest = new Strike(hit.getBlockPos(), hit.getDirection(), deck.logicalPose().transformPosition(hit.getLocation()), fraction, closing);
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

    /** Presses the deck down where the vehicle stands; Sable carries the vehicle without weighing it. */
    public static void load(Driveable vehicle, BlockPos support)
    {
        var level = vehicle.level();
        var deck = hull(vehicle, support);
        RigidBodyHandle body = deck == null ? null : RigidBodyHandle.of(deck);
        if (body == null || !body.isValid())
            return;
        var gravity = DimensionPhysicsData.getGravity(level);
        Vec3 impulse = weightImpulse(vehicle.getImpulseMassKg(), new Vec3(gravity.x, gravity.y, gravity.z));
        var pose = deck.logicalPose();
        body.applyImpulseAtPoint(pose.transformPositionInverse(vehicle.position()), pose.transformNormalInverse(impulse));
    }

    /** Hands the hull the momentum the vehicle lost against it. */
    public static void strike(Driveable vehicle, Strike strike)
    {
        var deck = hull(vehicle, strike.block());
        RigidBodyHandle body = deck == null ? null : RigidBodyHandle.of(deck);
        if (body == null || !body.isValid())
            return;
        Vec3 impulse = strikeImpulse(vehicle.getImpulseMassKg(), deck.getMassTracker().getMass(), strike.closingSpeed(), strike.face());
        body.applyImpulseAtPoint(deck.logicalPose().transformPositionInverse(strike.worldPoint()), impulse);
    }

    @Nullable
    private static ServerSubLevel hull(Driveable vehicle, BlockPos block)
    {
        return Sable.HELPER.getContaining(vehicle.level(), block) instanceof ServerSubLevel deck && !deck.isRemoved() ? deck : null;
    }

    /** One server tick of weight, in world space. */
    static Vec3 weightImpulse(double vehicleKg, Vec3 gravity)
    {
        return gravity.scale(vehicleKg / KG_PER_MASS_UNIT / TICKS_PER_SECOND);
    }

    /**
     * A plastic collision along the struck face, in the hull's grid: the vehicle stops against the hull,
     * so the pair shares the closing momentum of their reduced mass.
     */
    static Vec3 strikeImpulse(double vehicleKg, double hullMass, double closingSpeed, Direction face)
    {
        double vehicleMass = vehicleKg / KG_PER_MASS_UNIT;
        if (vehicleMass <= 0D || hullMass <= 0D || closingSpeed <= 0D)
            return Vec3.ZERO;
        double reduced = vehicleMass * hullMass / (vehicleMass + hullMass);
        return Vec3.atLowerCornerOf(face.getNormal()).scale(-reduced * closingSpeed * TICKS_PER_SECOND);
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
