package com.flansmodultimate.common.abilities;

import com.flansmodultimate.common.entity.AAGun;
import com.flansmodultimate.common.entity.Bullet;
import com.flansmodultimate.common.entity.Driveable;
import com.flansmodultimate.common.entity.Grenade;
import com.flansmodultimate.common.entity.Seat;
import com.flansmodultimate.common.types.AbilityType;
import com.flansmodultimate.network.PacketHandler;
import com.flansmodultimate.network.client.abilities.PacketAbilityCast;
import com.flansmodultimate.platform.entity.ProjectilePlatform;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * A shove that runs outwards from the caster: along their line of sight as a cone, or in all directions once the angle reaches
 * 180 degrees. It throws each target when it gets there, and for as long as it lasts turns back what flies at the caster. A pull is
 * the same wave that throws the other way.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class AbilityPush
{
    /** Blocks the front of the wave runs in a tick; the clients draw it at the same speed. */
    public static final float WAVE_SPEED = 2F;
    /** Shortest time projectiles are turned back for. */
    private static final int TURNING_TICKS = 10;
    /** How much of the strength is left at the far end of the range. */
    private static final double FAR_STRENGTH = 0.5D;
    /** Items and other light things thrown along without counting as targets. */
    private static final int MAX_LOOSE_THINGS = 48;
    /** Farthest a projectile is looked for, as fast rounds cross many blocks in a tick. */
    private static final double PROJECTILE_SEARCH = 48D;
    private static final double TURNING_SPREAD = 0.04D;

    /** Blocks around a caster in which a threat is looked for, the ticks it may still take, and how close it would have to come. */
    private static final double THREAT_SEARCH = 24D;
    private static final double THREAT_TICKS = 8D;
    private static final double THREAT_RADIUS = 2.5D;

    private static final List<Wave> waves = new ArrayList<>();

    /** A thing the wave throws once it has run this far. */
    private record Target(Entity entity, double distance)
    {}

    private static final class Wave
    {
        private final LivingEntity caster;
        private final Level world;
        private final AbilityType type;
        private final int level;
        private final Vec3 origin;
        private final Vec3 look;
        private final List<Target> targets;
        private final Set<Entity> turned = new HashSet<>();
        private int age;

        private Wave(LivingEntity caster, AbilityType type, int level, Vec3 origin, Vec3 look, List<Target> targets)
        {
            this.caster = caster;
            world = caster.level();
            this.type = type;
            this.level = level;
            this.origin = origin;
            this.look = look;
            this.targets = targets;
        }

        /** @return whether the wave has run out */
        private boolean tick()
        {
            if (caster.isRemoved() || caster.level() != world)
                return true;
            age++;
            float range = type.getRange(level);
            double front = Math.min(range, age * WAVE_SPEED);
            targets.removeIf(target ->
            {
                if (target.distance > front)
                    return false;
                if (target.entity.isAlive() && target.entity.level() == world)
                    shove(target.entity);
                return true;
            });
            if (type.turnsGrenades(level))
                turnProjectiles(front);
            return age * WAVE_SPEED >= range && targets.isEmpty() && (age >= TURNING_TICKS || !type.turnsGrenades(level));
        }

        private void shove(Entity entity)
        {
            Vec3 velocity = velocity(entity);
            if (velocity.lengthSqr() < 1.0E-4D)
                return;
            entity.stopRiding();
            entity.setDeltaMovement(entity.getDeltaMovement().scale(0.25D).add(velocity));
            entity.hasImpulse = true;
            // Also tells the client of a thrown player, which moves them.
            entity.hurtMarked = true;
            entity.setOnGround(false);
            if (!(entity instanceof LivingEntity living))
                return;
            living.setLastHurtByMob(caster);
            if (caster instanceof Player player)
                living.setLastHurtByPlayer(player);
            AbilityPoints.earn(caster, living, type, AbilityPoints.THROW_POINTS);
            AbilityImpacts.watch(living, caster, type, level, velocity);
        }

        private Vec3 velocity(Entity entity)
        {
            if (type.getBehaviour() == AbilityBehaviour.PULL)
                return AbilityPull.velocity(entity.getBoundingBox().getCenter(), origin, type.getStrength(level)).scale(AbilityTargets.give(entity));
            Vec3 away = entity.getBoundingBox().getCenter().subtract(origin);
            double distance = away.length();
            Vec3 outwards = distance < 1.0E-3D ? look : away.scale(1D / distance);
            // A cone throws along the line of sight as much as away from the caster, so that a target is not flung aside.
            Vec3 direction = isAllAround() ? outwards : outwards.add(look).normalize();
            double strength = type.getStrength(level) * falloff(distance, type.getRange(level)) * AbilityTargets.give(entity);
            double lift = strength * 0.12D + 0.22D * Math.min(1D, strength);
            double up = Mth.clamp(direction.y * strength * 0.6D + lift, lift, 1.1D);
            Vec3 flat = new Vec3(direction.x, 0D, direction.z);
            // Straight up or down there is no direction left to throw along.
            Vec3 along = flat.lengthSqr() < 1.0E-4D ? Vec3.ZERO : flat.normalize().scale(strength * Math.max(0.5D, flat.length()));
            return new Vec3(along.x, up, along.z);
        }

        private boolean isAllAround()
        {
            return type.getAngle(level) >= 180F;
        }

        private void turnProjectiles(double front)
        {
            double search = front + PROJECTILE_SEARCH;
            for (Entity entity : world.getEntities(caster, AABB.ofSize(origin, search * 2D, search * 2D, search * 2D), entity -> !turned.contains(entity) && canTurn(entity, caster, type, level)))
            {
                Vec3 from = entity.position();
                Vec3 motion = entity instanceof Bullet bullet ? bullet.getVelocity() : entity.getDeltaMovement();
                // What flies away or lies still is not coming for the caster; grenades on the ground are thrown all the same.
                if (motion.dot(origin.subtract(from)) <= 0D && !(entity instanceof Grenade grenade && from.distanceTo(origin) <= front && !isOwn(grenade, caster)))
                    continue;
                Vec3 meeting = meetingPoint(from, motion, origin, front);
                if (meeting == null || !AbilityTargets.isInCone(meeting, origin, look, type.getAngle(level) + 10F))
                    continue;
                turned.add(entity);
                turn(entity, meeting, motion);
            }
        }

        private void turn(Entity entity, Vec3 at, Vec3 motion)
        {
            RandomSource random = caster.getRandom();
            Vec3 back = motion.lengthSqr() < 0.04D ? at.subtract(origin).normalize() : motion.normalize().reverse();
            Vec3 direction = back.add(random.nextGaussian() * TURNING_SPREAD, random.nextGaussian() * TURNING_SPREAD, random.nextGaussian() * TURNING_SPREAD).normalize();
            double speed = Math.max(motion.length(), type.getStrength(level) * 0.7D);
            if (entity instanceof Bullet bullet)
                bullet.turnBack(caster, at, direction);
            else if (entity instanceof Grenade grenade)
                grenade.turnBack(caster, direction.scale(speed).add(0D, 0.2D, 0D));
            else if (entity instanceof Projectile projectile)
                ProjectilePlatform.redirect(projectile, caster, direction.scale(speed));
            PacketHandler.sendToTracking(PacketAbilityCast.turned(caster, type, level, at, direction), caster);
        }
    }

    /** Server side: starts the wave and shows it to everyone who sees the caster. */
    static void cast(LivingEntity caster, AbilityType type, int level)
    {
        Vec3 look = AbilityTargets.look(caster);
        Vec3 origin = new Vec3(caster.getX(), caster.getY() + caster.getBbHeight() * 0.7D, caster.getZ());
        Wave wave = new Wave(caster, type, level, origin, look, findTargets(caster, type, level, origin, look));
        PacketHandler.sendToTracking(PacketAbilityCast.cast(caster, type, level, origin, look, wave.targets.stream().map(Target::entity).filter(LivingEntity.class::isInstance).toList()), caster);
        waves.add(wave);
    }

    static boolean canTurn(Entity entity, LivingEntity caster, AbilityType type, int level)
    {
        if (entity instanceof Grenade grenade)
            return type.turnsGrenades(level) && !isOwn(grenade, caster) && grenade.canBeTurned();
        if (!type.turnsProjectiles(level))
            return false;
        if (entity instanceof Bullet bullet)
            return bullet.getConfigType().isDeflectable() && bullet.getFiredShot() != null && bullet.getFiredShot().getAttacker().orElse(null) != caster;
        return entity instanceof Projectile projectile && !(entity instanceof FishingHook) && projectile.getOwner() != caster;
    }

    private static boolean isOwn(Grenade grenade, LivingEntity caster)
    {
        return grenade.getOwner().orElse(null) == caster;
    }

    /** @return a thing in the air that is about to hit the caster and that this push would turn back, or null */
    @Nullable
    static Entity findThreat(LivingEntity caster, AbilityType type, int level)
    {
        if (type.getBehaviour() != AbilityBehaviour.PUSH || !type.turnsGrenades(level))
            return null;
        Vec3 centre = caster.getBoundingBox().getCenter();
        for (Entity entity : caster.level().getEntities(caster, caster.getBoundingBox().inflate(THREAT_SEARCH), entity -> canTurn(entity, caster, type, level)))
        {
            Vec3 motion = entity instanceof Bullet bullet ? bullet.getVelocity() : entity.getDeltaMovement();
            if (meetingPoint(entity.position(), motion.scale(THREAT_TICKS), centre, THREAT_RADIUS) != null)
                return entity;
        }
        return null;
    }

    private static List<Target> findTargets(LivingEntity caster, AbilityType type, int level, Vec3 origin, Vec3 look)
    {
        float range = type.getRange(level);
        float angle = type.getAngle(level);
        Set<Entity> seen = new HashSet<>();
        List<Target> living = new ArrayList<>();
        List<Target> loose = new ArrayList<>();
        Entity own = caster.getRootVehicle();
        for (Entity found : caster.level().getEntities(caster, AABB.ofSize(origin, range * 2D, range * 2D, range * 2D), AbilityPush::isMovable))
        {
            Entity entity = found.getRootVehicle();
            // Whoever sits in a vehicle of this mod is held by their seat, and the vehicle is too heavy.
            if (entity == own || entity instanceof Driveable || entity instanceof AAGun || entity instanceof Seat || !isMovable(entity) || !seen.add(entity))
                continue;
            Vec3 nearest = AbilityTargets.nearestPoint(entity.getBoundingBox(), origin);
            double distance = nearest.distanceTo(origin);
            if (distance <= range && AbilityTargets.reaches(entity, origin, look, angle) && !isSpared(found, caster) && !isSpared(entity, caster) && AbilityTargets.isInSight(caster, origin, entity)
                && !(found instanceof LivingEntity guarded && BarrierShells.isShielded(guarded, origin)))
                (entity instanceof LivingEntity ? living : loose).add(new Target(entity, distance));
        }
        // Whoever stands closest to the line of sight goes first, then whoever is closest.
        living.sort(Comparator.comparingDouble(target -> target.distance + (angle >= 180F ? 0D : AbilityTargets.offLine(target.entity, origin, look))));
        loose.sort(Comparator.comparingDouble(Target::distance));
        List<Target> result = new ArrayList<>(living.subList(0, Math.min(living.size(), type.getTargets(level))));
        result.addAll(loose.subList(0, Math.min(loose.size(), MAX_LOOSE_THINGS)));
        return result;
    }

    private static boolean isMovable(Entity entity)
    {
        if (entity.isSpectator() || !entity.isAlive() || entity instanceof ArmorStand)
            return false;
        return entity instanceof LivingEntity || entity instanceof ItemEntity || entity instanceof Boat || entity instanceof AbstractMinecart || entity instanceof PrimedTnt
            || entity instanceof FallingBlockEntity;
    }

    private static boolean isSpared(Entity entity, LivingEntity caster)
    {
        return entity instanceof LivingEntity target && AbilityTargets.isSpared(target, caster);
    }

    /** The share of the strength that is left at this distance. */
    static double falloff(double distance, double range)
    {
        return 1D - (1D - FAR_STRENGTH) * Mth.clamp(distance / Math.max(range, 1.0E-3D), 0D, 1D);
    }

    /** @return the first point of the way from here along the motion that lies within the radius of the centre, or null */
    @Nullable
    static Vec3 meetingPoint(Vec3 from, Vec3 motion, Vec3 centre, double radius)
    {
        Vec3 offset = from.subtract(centre);
        double c = offset.lengthSqr() - radius * radius;
        if (c <= 0D)
            return from;
        double a = motion.lengthSqr();
        double b = offset.dot(motion);
        double root = b * b - a * c;
        if (a < 1.0E-8D || root < 0D)
            return null;
        double time = (-b - Math.sqrt(root)) / a;
        return time < 0D || time > 1D ? null : from.add(motion.scale(time));
    }

    static void tick()
    {
        waves.removeIf(Wave::tick);
    }

    static void clear()
    {
        waves.clear();
    }
}
