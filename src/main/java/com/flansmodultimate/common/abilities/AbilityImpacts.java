package com.flansmodultimate.common.abilities;

import com.flansmodultimate.common.FlanDamageSources;
import com.flansmodultimate.common.driveables.DriveablePart;
import com.flansmodultimate.common.driveables.EnumDriveablePart;
import com.flansmodultimate.common.entity.Driveable;
import com.flansmodultimate.common.types.AbilityType;
import com.flansmodultimate.network.PacketHandler;
import com.flansmodultimate.network.client.abilities.PacketAbilityCast;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Watches those an ability threw until they come to rest, and hurts them when a wall stops them. A player's own client moves
 * them, so this goes by where they are from tick to tick and not by the speed the server believes in.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class AbilityImpacts
{
    /** Longest time to watch a target for, which covers the flight and a slow connection. */
    private static final int WATCH_TICKS = 40;
    /** Ticks a target may take to start moving. */
    private static final int START_TICKS = 12;
    /** Blocks per tick below which a wall does no harm. */
    private static final double HARMLESS_SPEED = 0.45D;
    /** Share of its health a vehicle loses for every block per tick beyond that, and the most it loses. */
    private static final double VEHICLE_SHARE = 0.3D;
    private static final double MOST_VEHICLE_SHARE = 0.6D;
    private static final double MOVING_SPEED = 0.12D;
    /** Reach of the look ahead for a wall. */
    private static final double WALL_REACH = 0.3D;
    /** What a target steps up without being stopped by it. */
    private static final double STEP_HEIGHT = 0.65D;

    private static final List<Flight> flights = new ArrayList<>();

    private static final class Flight
    {
        private final LivingEntity target;
        private final LivingEntity caster;
        private final AbilityType type;
        private final int level;
        private Vec3 direction;
        private Vec3 last;
        private double speed;
        private boolean moving;
        private int age;

        private Flight(LivingEntity target, LivingEntity caster, AbilityType type, int level, Vec3 velocity)
        {
            this.target = target;
            this.caster = caster;
            this.type = type;
            this.level = level;
            Vec3 flat = new Vec3(velocity.x, 0D, velocity.z);
            direction = flat.normalize();
            speed = flat.length();
            last = target.position();
        }

        /** @return whether there is nothing left to watch */
        private boolean tick()
        {
            if (++age > WATCH_TICKS || !target.isAlive() || target.isRemoved() || target.level() != caster.level() || target.isPassenger())
                return true;
            Vec3 position = target.position();
            Vec3 moved = new Vec3(position.x - last.x, 0D, position.z - last.z);
            last = position;
            double distance = moved.length();
            // A jump of this size is a teleport and says nothing about a wall.
            if (distance > 8D)
                return true;
            if (distance < speed * 0.6D && meetsWall())
            {
                strike();
                return true;
            }
            if (distance > MOVING_SPEED)
            {
                moving = true;
                speed = distance;
                direction = moved.normalize();
                return false;
            }
            return moving ? target.onGround() : age > START_TICKS;
        }

        private boolean meetsWall()
        {
            if (direction.lengthSqr() < 1.0E-4D)
                return false;
            AABB box = target.getBoundingBox();
            double feet = Math.min(STEP_HEIGHT, box.getYsize() * 0.5D);
            AABB body = new AABB(box.minX, box.minY + feet, box.minZ, box.maxX, box.maxY - 0.05D, box.maxZ).move(direction.scale(WALL_REACH));
            return target.level().getBlockCollisions(target, body).iterator().hasNext();
        }

        private void strike()
        {
            float damage = impactDamage(speed, type.getImpactDamage(level));
            if (damage <= 0F)
                return;
            float before = AbilityDamage.health(target);
            if (target.hurt(FlanDamageSources.createDamageSource(target.level(), caster, caster, FlanDamageSources.ABILITY_IMPACT, type), damage))
                AbilityPoints.earn(caster, target, type, before - AbilityDamage.health(target));
            PacketHandler.sendToTracking(PacketAbilityCast.impact(target, type, level, direction.scale(speed)), target);
        }
    }

    /** Damage of meeting a wall at this speed in blocks per tick. */
    static float impactDamage(double speed, float damagePerSpeed)
    {
        return speed <= HARMLESS_SPEED ? 0F : (float) (speed - HARMLESS_SPEED) * damagePerSpeed;
    }

    /** A thrown vehicle struck something at this velocity, which costs it a share of its health. Server side. */
    static void strike(Driveable vehicle, LivingEntity caster, AbilityType type, int level, Vec3 velocity)
    {
        double speed = velocity.length();
        PacketHandler.sendToTracking(PacketAbilityCast.impact(vehicle, type, level, velocity), vehicle);
        DriveablePart core = vehicle.getDriveableData() == null ? null : vehicle.getDriveableData().getPart(EnumDriveablePart.CORE);
        if (core != null && type.getImpactDamage(level) > 0F && speed > HARMLESS_SPEED)
            vehicle.damagePart(EnumDriveablePart.CORE, core.getMaxHealth() * vehicleShare(speed), FlanDamageSources.createDamageSource(vehicle.level(), caster, caster, FlanDamageSources.ABILITY_IMPACT, type));
    }

    /** @return the share of its health a vehicle loses that strikes something at this speed */
    static float vehicleShare(double speed)
    {
        return (float) Math.min(MOST_VEHICLE_SHARE, Math.max(0D, speed - HARMLESS_SPEED) * VEHICLE_SHARE);
    }

    /** Server side: starts watching a target thrown with this velocity. A target thrown again starts over. */
    static void watch(LivingEntity target, LivingEntity caster, AbilityType type, int level, Vec3 velocity)
    {
        if (type.getImpactDamage(level) <= 0F || velocity.horizontalDistance() <= HARMLESS_SPEED || target instanceof Player player && player.getAbilities().invulnerable)
            return;
        flights.removeIf(flight -> flight.target == target);
        flights.add(new Flight(target, caster, type, level, velocity));
    }

    static void tick()
    {
        // Damage can throw others, whose flights are added while this runs.
        for (Flight flight : List.copyOf(flights))
            if (flight.tick())
                flights.remove(flight);
    }

    static void clear()
    {
        flights.clear();
    }
}
