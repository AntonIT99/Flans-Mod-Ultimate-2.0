package com.flansmodultimate.common.abilities;

import com.flansmodultimate.common.entity.Bullet;
import com.flansmodultimate.common.entity.Grenade;
import com.flansmodultimate.common.types.AbilityType;
import com.flansmodultimate.network.PacketHandler;
import com.flansmodultimate.network.client.abilities.PacketAbilityCast;
import com.flansmodultimate.platform.entity.ProjectilePlatform;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Time that runs slowly for whoever it is cast on, and from a level on not at all. High levels also stop what flies through the place,
 * send it back once time goes on, and hurl away those they held.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class AbilityStasis
{
    /** Blocks around the reach of a field in which fast projectiles are looked for. */
    private static final double PROJECTILE_SEARCH = 48D;
    /** Most projectiles one field stops. */
    private static final int MAX_STOPPED = 128;
    /** Ticks a projectile stays longer than its field, in case nobody lets it go. */
    private static final int SPARE_TICKS = 5;
    private static final double RETURN_SPREAD = 0.03D;
    /** Blocks per tick at which something slow is sent back. */
    private static final double RETURN_SPEED = 0.9D;

    private static final List<Field> fields = new ArrayList<>();

    private static final class Field
    {
        private final LivingEntity caster;
        private final Level world;
        private final AbilityType type;
        private final int level;
        private final Vec3 origin;
        private final Vec3 look;
        private final List<LivingEntity> held;
        private final Set<Entity> stopped = new HashSet<>();
        private int age;

        private Field(LivingEntity caster, AbilityType type, int level, Vec3 origin, Vec3 look, List<LivingEntity> held)
        {
            this.caster = caster;
            world = caster.level();
            this.type = type;
            this.level = level;
            this.origin = origin;
            this.look = look;
            this.held = held;
        }

        /** @return whether time goes on again */
        private boolean tick()
        {
            age++;
            held.removeIf(victim -> !victim.isAlive() || victim.level() != world || AbilityVictims.isFreed(victim));
            if (age > type.getDurationTicks(level) || caster.isRemoved() || caster.level() != world)
            {
                end();
                return true;
            }
            held.forEach(victim -> AbilityVictims.hold(victim, 0D));
            if (type.turnsGrenades(level))
                stopProjectiles(Math.min(type.getRange(level), age * AbilityPush.WAVE_SPEED));
            return false;
        }

        private void stopProjectiles(double front)
        {
            double search = (front + PROJECTILE_SEARCH) * 2D;
            for (Entity entity : world.getEntities(caster, AABB.ofSize(origin, search, search, search), entity -> !stopped.contains(entity) && AbilityPush.canTurn(entity, caster, type, level)))
            {
                if (stopped.size() >= MAX_STOPPED)
                    return;
                Vec3 at = AbilityPush.meetingPoint(entity.position(), motion(entity), origin, front);
                if (at == null || !AbilityTargets.isInCone(at, origin, look, type.getAngle(level)) || StoppedProjectiles.isStopped(entity)
                    || owner(entity) instanceof LivingEntity owner && AbilityTargets.isAlly(owner, caster))
                    continue;
                stopped.add(entity);
                StoppedProjectiles.stop(entity, at, type.getDurationTicks(level) - age + SPARE_TICKS);
                PacketHandler.sendToTracking(PacketAbilityCast.stopped(entity, type, level, at, motion(entity)), entity);
            }
        }

        private void end()
        {
            PacketHandler.sendToTracking(PacketAbilityCast.released(caster, type, level, origin), caster);
            AbilitySupport.play(caster, type, type.getThrowSound(level));
            for (LivingEntity victim : held)
            {
                AbilityVictims.release(victim);
                if (type.throwsAtEnd(level))
                    hurl(victim);
            }
            for (Entity projectile : stopped)
                if (projectile.isAlive() && projectile.level() == world)
                    sendBack(projectile);
        }

        private void hurl(LivingEntity victim)
        {
            Vec3 away = victim.getBoundingBox().getCenter().subtract(origin);
            Vec3 flat = new Vec3(away.x, 0D, away.z);
            double strength = type.getStrength(level) * AbilityTargets.give(victim);
            if (strength <= 0D)
                return;
            Vec3 velocity = (flat.lengthSqr() < 1.0E-4D ? new Vec3(look.x, 0D, look.z) : flat).normalize().scale(strength).add(0D, 0.2D + strength * 0.2D, 0D);
            victim.setDeltaMovement(velocity);
            victim.hasImpulse = true;
            victim.hurtMarked = true;
            victim.setOnGround(false);
            victim.setLastHurtByMob(caster);
            AbilityImpacts.watch(victim, caster, type, level, velocity);
        }

        private void sendBack(Entity projectile)
        {
            Vec3 before = StoppedProjectiles.release(projectile);
            if (before == null)
                return;
            Vec3 at = projectile.position();
            RandomSource random = caster.getRandom();
            Vec3 back = projectile instanceof Bullet bullet ? bullet.getVelocity().reverse() : before.reverse();
            // Straight at whoever sent it, who may have moved since.
            if (owner(projectile) instanceof LivingEntity owner && owner.isAlive() && owner.level() == world)
                back = owner.getBoundingBox().getCenter().subtract(at);
            Vec3 direction = back.normalize().add(random.nextGaussian() * RETURN_SPREAD, random.nextGaussian() * RETURN_SPREAD, random.nextGaussian() * RETURN_SPREAD).normalize();
            Vec3 velocity = direction.scale(Math.max(RETURN_SPEED, before.length()));
            PacketHandler.sendToTracking(PacketAbilityCast.freed(projectile, type, level, at, velocity), projectile);
            if (projectile instanceof Bullet bullet)
                bullet.turnBack(caster, at, direction);
            else if (projectile instanceof Grenade grenade)
                grenade.turnBack(caster, velocity.add(0D, 0.2D, 0D));
            else if (projectile instanceof Projectile other)
                ProjectilePlatform.redirect(other, caster, velocity);
        }

        private static Vec3 motion(Entity projectile)
        {
            return projectile instanceof Bullet bullet ? bullet.getVelocity() : projectile.getDeltaMovement();
        }

        @Nullable
        private static Entity owner(Entity projectile)
        {
            if (projectile instanceof Bullet bullet)
                return bullet.getFiredShot() == null ? null : bullet.getFiredShot().getAttacker().orElse(null);
            if (projectile instanceof Grenade grenade)
                return grenade.getOwner().orElse(null);
            return projectile instanceof Projectile other ? other.getOwner() : null;
        }
    }

    /** Server side: slows or stops everyone it reaches, and shows it to everyone who sees the caster. */
    static void cast(LivingEntity caster, AbilityType type, int level)
    {
        Vec3 look = AbilityTargets.look(caster);
        Vec3 origin = new Vec3(caster.getX(), caster.getY() + caster.getBbHeight() * 0.7D, caster.getZ());
        List<LivingEntity> held = new ArrayList<>();
        List<Entity> shown = new ArrayList<>();
        int ticks = type.getDurationTicks(level);
        for (LivingEntity target : findTargets(caster, type, level, origin, look))
        {
            target.setLastHurtByMob(caster);
            AbilityPoints.earn(caster, target, type, AbilityPoints.THROW_POINTS);
            if (type.freezes(level) && AbilityVictims.canHold(target))
            {
                held.add(target);
                AbilityVictims.hold(target, 0D);
                shown.add(target);
                continue;
            }
            // Whoever cannot be held, such as somebody just let go, is slowed all the same.
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, ticks, 1 + level), caster);
            target.addEffect(new MobEffectInstance(MobEffects.DIG_SLOWDOWN, ticks, level), caster);
            if (!type.freezes(level))
                shown.add(target);
        }
        PacketHandler.sendToTracking(PacketAbilityCast.cast(caster, type, level, origin, look, shown), caster);
        fields.add(new Field(caster, type, level, origin, look, held));
    }

    private static List<LivingEntity> findTargets(LivingEntity caster, AbilityType type, int level, Vec3 origin, Vec3 look)
    {
        float range = type.getRange(level);
        float angle = type.getAngle(level);
        List<LivingEntity> found = new ArrayList<>(caster.level().getEntitiesOfClass(LivingEntity.class, AABB.ofSize(origin, range * 2D, range * 2D, range * 2D),
            target -> AbilityTargets.nearestPoint(target.getBoundingBox(), origin).distanceTo(origin) <= range && AbilityTargets.canHarm(target, caster)
                && AbilityTargets.reaches(target, origin, look, angle) && AbilityTargets.isInSight(caster, origin, target) && !BarrierShells.isShielded(target, origin)));
        found.sort(Comparator.comparingDouble(target -> target.distanceTo(caster) + (angle >= 180F ? 0D : AbilityTargets.offLine(target, origin, look))));
        return found.subList(0, Math.min(found.size(), type.getTargets(level)));
    }

    static void tick()
    {
        fields.removeIf(Field::tick);
    }

    static void clear()
    {
        fields.clear();
    }
}
