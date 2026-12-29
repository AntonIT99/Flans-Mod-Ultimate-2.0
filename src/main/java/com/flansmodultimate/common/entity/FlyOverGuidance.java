package com.flansmodultimate.common.entity;

import com.flansmodultimate.common.driveables.DriveablePart;
import com.flansmodultimate.common.driveables.EnumDriveablePart;
import com.flansmodultimate.common.guns.FlyOverTopAttack;
import com.flansmodultimate.common.guns.ShootingHelper;
import com.flansmodultimate.common.types.VehicleType;
import com.flansmodultimate.network.PacketHandler;
import com.flansmodultimate.network.client.effects.PacketFlyOverAttack;
import com.flansmodultimate.util.ModUtils;
import lombok.RequiredArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;
import java.util.OptionalDouble;

/**
 * Finds a vehicle for one missile's {@link FlyOverTopAttack} and flies the attack. The server decides and steers; clients
 * only know the vehicle under attack, and take the missile's motion from the server meanwhile.
 */
@RequiredArgsConstructor
final class FlyOverGuidance
{
    /** Ticks between two updates of the missile's motion to the clients. */
    private static final int SYNC_INTERVAL = 2;
    private static final double SEARCH_MARGIN = 8D;

    private final Bullet missile;
    private final FlyOverTopAttack attack;
    @Nullable
    private Driveable target;
    @Nullable
    private Vehicle rejected;
    private int rejectionTicks;

    boolean isEngaged()
    {
        return target != null;
    }

    boolean isAttacking(@Nullable Driveable driveable)
    {
        return driveable != null && driveable == target;
    }

    /** Sets or, with null, ends the attack without telling anyone. Either side. */
    void setTarget(@Nullable Driveable driveable)
    {
        target = driveable;
    }

    /**
     * Looks for a vehicle to attack, or steers the attack under way. Server side.
     *
     * @return the vehicle to strike now, with the missile in place above its roof, or null to fly on
     */
    @Nullable
    Vehicle tick(Level level)
    {
        if (rejectionTicks > 0 && --rejectionTicks == 0)
            rejected = null;
        if (!(target instanceof Vehicle vehicle))
        {
            if (missile.tickCount > 2 && (missile.tickCount & 1) == 0)
                acquire(level);
            return null;
        }
        if (!isAttackable(vehicle))
        {
            release();
            return null;
        }
        Vec3 roof = roof(vehicle);
        Vec3 position = missile.position();
        Vec3 velocity = missile.getDeltaMovement();
        if (FlyOverTopAttack.isCalledOff(roof.add(0D, attack.clearance(), 0D).subtract(position), velocity, missile.operatorLook()))
        {
            rejected = vehicle;
            rejectionTicks = FlyOverTopAttack.REJECTION_TICKS;
            release();
            return null;
        }
        Vec3 aim = attack.aim(roof, vehicle.getDeltaMovement(), position, velocity);
        velocity = attack.steer(velocity, aim.subtract(position));
        missile.setDeltaMovement(velocity);
        if (attack.strikes(aim.subtract(position), velocity))
        {
            missile.setPos(aim);
            return vehicle;
        }
        if (missile.tickCount % SYNC_INTERVAL == 0)
            sync();
        return null;
    }

    /** @return the ray of a strike from the missile's height down through the middle of the vehicle's roof: its start and its motion */
    Vec3[] strikeRay(Vehicle vehicle)
    {
        Vec3 roof = roof(vehicle);
        double length = Math.max(6D, attack.clearance() + 2D * radius(vehicle) + 2D);
        return new Vec3[] {new Vec3(roof.x, missile.getY(), roof.z), new Vec3(0D, -length, 0D)};
    }

    private void acquire(Level level)
    {
        Vec3 position = missile.position();
        Vec3 velocity = missile.getDeltaMovement();
        LivingEntity owner = missile.getOwner().orElse(null);
        AABB corridor = new AABB(position, position.add(velocity.normalize().scale(attack.acquireRange()))).inflate(Math.max(1D, attack.corridor()) + SEARCH_MARGIN);
        Vehicle nearest = null;
        double nearestDistance = Double.MAX_VALUE;
        for (Vehicle vehicle : ModUtils.queryEntities(level, missile, corridor, Vehicle.class, candidate -> candidate != rejected && isAttackable(candidate)))
        {
            Vec3 roof = roof(vehicle);
            OptionalDouble along = attack.passes(roof.subtract(position), velocity, radius(vehicle));
            if (along.isEmpty() || along.getAsDouble() >= nearestDistance || missile.isLaunchersMount(vehicle) || ShootingHelper.carriesFriend(vehicle.getSeats(), owner)
                || level.clip(new ClipContext(position, roof, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, missile)).getType() != HitResult.Type.MISS)
                continue;
            nearest = vehicle;
            nearestDistance = along.getAsDouble();
        }
        if (nearest == null)
            return;
        missile.engageFlyOver(nearest);
        sync();
    }

    private void release()
    {
        target = null;
        sync();
    }

    private void sync()
    {
        PacketHandler.sendToTracking(new PacketFlyOverAttack(missile.getId(), target == null ? PacketFlyOverAttack.NO_TARGET : target.getId(), missile.position(), missile.getDeltaMovement()), missile);
    }

    private static boolean isAttackable(Vehicle vehicle)
    {
        return vehicle.isAlive() && !vehicle.isWreck() && vehicle.isPartIntact(EnumDriveablePart.CORE);
    }

    private static double radius(Vehicle vehicle)
    {
        VehicleType type = vehicle.getVehicleType();
        return type == null ? 0D : type.getBulletDetectionRadius();
    }

    /** @return just above the middle of the turret's top, or of the highest part left on a vehicle without a turret */
    private static Vec3 roof(Vehicle vehicle)
    {
        DriveablePart turret = vehicle.getDriveableData() == null ? null : vehicle.getDriveableData().getPart(EnumDriveablePart.TURRET);
        Vec3 top;
        if (turret != null && turret.getBox() != null)
            top = top(vehicle, turret);
        else if (vehicle.getDriveableData() == null)
            top = vehicle.position().add(0D, vehicle.getBbHeight(), 0D);
        else
            top = vehicle.getDriveableData().getParts().values().stream().filter(part -> part.getBox() != null && !part.isDestroyed()).map(part -> top(vehicle, part))
                .max(Comparator.comparingDouble(Vec3::y)).orElseGet(() -> vehicle.position().add(0D, vehicle.getBbHeight(), 0D));
        return top.add(0D, 0.25D, 0D);
    }

    private static Vec3 top(Vehicle vehicle, DriveablePart part)
    {
        return vehicle.partPointToWorld(part, 0.5D, 1D, 0.5D);
    }
}
