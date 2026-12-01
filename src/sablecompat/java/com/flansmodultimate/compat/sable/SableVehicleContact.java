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

import java.util.Map;
import java.util.WeakHashMap;

public final class SableVehicleContact
{
    private static final double TICKS_PER_SECOND = 20D;
    /** Slowest descent onto a deck, in blocks per second, that counts as a landing rather than rolling contact. */
    private static final double TOUCHDOWN_SPEED = 1D;
    private static final Map<Driveable, DeckRest> RESTING = new WeakHashMap<>();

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
        double massUnitKg = SableTuning.massUnitKg();
        var deck = massUnitKg <= 0D ? null : hull(vehicle, support);
        RigidBodyHandle body = deck == null ? null : RigidBodyHandle.of(deck);
        if (body == null || !body.isValid())
            return;
        if (!RESTING.computeIfAbsent(vehicle, key -> new DeckRest()).presses(deck.latestLinearVelocity.lengthSquared(), deck.latestAngularVelocity.lengthSquared()))
            return;
        var gravity = DimensionPhysicsData.getGravity(level);
        Vec3 impulse = weightImpulse(vehicle.getImpulseMassKg() / massUnitKg, new Vec3(gravity.x, gravity.y, gravity.z));
        var pose = deck.logicalPose();
        body.applyImpulseAtPoint(pose.transformPositionInverse(vehicle.position()), pose.transformNormalInverse(impulse));
    }

    /** Hands the hull the momentum the vehicle lost against it. */
    public static void strike(Driveable vehicle, Strike strike)
    {
        double massUnitKg = SableTuning.massUnitKg();
        var deck = massUnitKg <= 0D ? null : hull(vehicle, strike.block());
        RigidBodyHandle body = deck == null ? null : RigidBodyHandle.of(deck);
        if (body == null || !body.isValid())
            return;
        Vec3 impulse = strikeImpulse(vehicle.getImpulseMassKg() / massUnitKg, deck.getMassTracker().getMass(), strike.closingSpeed(), strike.face());
        body.applyImpulseAtPoint(deck.logicalPose().transformPositionInverse(strike.worldPoint()), impulse);
    }

    /** A deck device changed the vehicle's velocity, in blocks per tick; the deck takes the opposite momentum. */
    public static void brace(Driveable vehicle, BlockPos support, Vec3 velocityChange)
    {
        double massUnitKg = SableTuning.massUnitKg();
        var deck = massUnitKg <= 0D ? null : hull(vehicle, support);
        RigidBodyHandle body = deck == null ? null : RigidBodyHandle.of(deck);
        if (body == null || !body.isValid())
            return;
        var pose = deck.logicalPose();
        Vec3 impulse = velocityChange.scale(-vehicle.getImpulseMassKg() / massUnitKg * TICKS_PER_SECOND);
        body.applyImpulseAtPoint(pose.transformPositionInverse(vehicle.position()), pose.transformNormalInverse(impulse));
    }

    /** Hands the deck the downward momentum of a vehicle that has just come to stand on it. */
    public static void touchdown(Driveable vehicle, BlockPos support, Vec3 velocity)
    {
        double massUnitKg = SableTuning.massUnitKg();
        var deck = massUnitKg <= 0D ? null : hull(vehicle, support);
        RigidBodyHandle body = deck == null ? null : RigidBodyHandle.of(deck);
        if (body == null || !body.isValid())
            return;
        var pose = deck.logicalPose();
        Vec3 local = pose.transformPositionInverse(vehicle.position());
        // Sable takes a point in plot coordinates and reports world velocity in blocks per second.
        double descent = velocity.y * TICKS_PER_SECOND - Sable.HELPER.getVelocity(vehicle.level(), deck, local).y;
        Vec3 impulse = touchdownImpulse(vehicle.getImpulseMassKg() / massUnitKg, deck.getMassTracker().getMass(), descent);
        if (impulse != Vec3.ZERO)
        {
            RESTING.remove(vehicle);
            body.applyImpulseAtPoint(local, pose.transformNormalInverse(impulse));
        }
    }

    @Nullable
    private static ServerSubLevel hull(Driveable vehicle, BlockPos block)
    {
        return Sable.HELPER.getContaining(vehicle.level(), block) instanceof ServerSubLevel deck && !deck.isRemoved() ? deck : null;
    }

    /** One server tick of weight, in world space. */
    static Vec3 weightImpulse(double vehicleMass, Vec3 gravity)
    {
        return gravity.scale(vehicleMass / TICKS_PER_SECOND);
    }

    /** As {@link #strikeImpulse}, straight down in world space, for a descent in blocks per second. */
    static Vec3 touchdownImpulse(double vehicleMass, double hullMass, double descent)
    {
        if (vehicleMass <= 0D || hullMass <= 0D || descent > -TOUCHDOWN_SPEED)
            return Vec3.ZERO;
        return new Vec3(0D, vehicleMass * hullMass / (vehicleMass + hullMass) * descent, 0D);
    }

    /**
     * A plastic collision along the struck face, in the hull's grid: the vehicle stops against the hull,
     * so the pair shares the closing momentum of their reduced mass.
     */
    static Vec3 strikeImpulse(double vehicleMass, double hullMass, double closingSpeed, Direction face)
    {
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
