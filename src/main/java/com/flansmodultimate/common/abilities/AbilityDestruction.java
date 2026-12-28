package com.flansmodultimate.common.abilities;

import com.flansmodultimate.common.FlanDamageSources;
import com.flansmodultimate.common.entity.Driveable;
import com.flansmodultimate.common.types.AbilityType;
import com.flansmodultimate.network.PacketHandler;
import com.flansmodultimate.network.client.abilities.PacketAbilityCast;
import com.flansmodultimate.network.client.effects.PacketPlaySound;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.apache.commons.lang3.StringUtils;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * An orb of dark energy. It flies along the line of sight until it meets something or has gone far enough, swells there while it pulls
 * in whoever is near, and bursts. It breaks no blocks. Server side; the clients know the flight and are told where it ends.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class AbilityDestruction
{
    /** Blocks the orb flies in a tick; the clients draw it at the same speed. */
    public static final double SPEED = 1.1D;
    /** Ticks it grows between the hands before it leaves them. */
    public static final int FORM_TICKS = 6;
    /** Blocks around the orb within which somebody stops it. */
    private static final double TOUCH = 0.7D;
    private static final double PULL = 0.16D;
    private static final double FAR_SHARE = 0.45D;
    /** Players are moved by their own clients, which are told less often. */
    private static final int PLAYER_TICKS = 3;
    /** A vehicle is worth many times the health of a creature. */
    private static final float VEHICLE_FACTOR = 4F;

    private static final List<Orb> orbs = new ArrayList<>();

    private static final class Orb
    {
        private final LivingEntity caster;
        private final Level world;
        private final AbilityType type;
        private final int level;
        private final Vec3 look;
        private Vec3 at;
        private double flown;
        private int age;
        /** Ticks since it stopped, or -1 while it flies */
        private int hung = -1;

        private Orb(LivingEntity caster, AbilityType type, int level, Vec3 at, Vec3 look)
        {
            this.caster = caster;
            world = caster.level();
            this.type = type;
            this.level = level;
            this.at = at;
            this.look = look;
        }

        /** @return whether it is gone */
        private boolean tick()
        {
            if (caster.isRemoved() || caster.level() != world)
                return true;
            if (++age <= FORM_TICKS)
                return false;
            if (hung < 0)
            {
                fly();
                return false;
            }
            if (++hung >= Math.max(1, type.getDurationTicks(level)))
            {
                burst();
                return true;
            }
            pull();
            return false;
        }

        private void fly()
        {
            double step = Math.min(SPEED, type.getRange(level) - flown);
            Vec3 next = at.add(look.scale(step));
            BlockHitResult wall = world.clip(new ClipContext(at, next, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, caster));
            boolean stops = wall.getType() != HitResult.Type.MISS;
            if (stops)
                next = wall.getLocation().subtract(look.scale(0.4D));
            Vec3 middle = at.add(next).scale(0.5D);
            stops |= !world.getEntitiesOfClass(LivingEntity.class, AABB.ofSize(middle, step + TOUCH * 2D, step + TOUCH * 2D, step + TOUCH * 2D), target -> AbilityTargets.canHarm(target, caster)).isEmpty();
            BarrierShells.Meeting meeting = BarrierShells.meet(world, at, next.subtract(at));
            stops |= meeting != null && meeting.shell().getCaster() != caster;
            at = next;
            flown += step;
            if (!stops && flown < type.getRange(level) - 0.01D)
                return;
            hung = 0;
            PacketHandler.sendToTracking(PacketAbilityCast.turned(caster, type, level, at, look), caster);
        }

        private List<LivingEntity> near()
        {
            double radius = type.getRadius(level);
            return world.getEntitiesOfClass(LivingEntity.class, AABB.ofSize(at, radius * 2D, radius * 2D, radius * 2D), target -> AbilityTargets.canHarm(target, caster) && distance(target) <= radius
                && AbilityTargets.isInSight(caster, at, target)).stream().sorted(Comparator.comparingDouble(this::distance)).limit(type.getTargets(level)).toList();
        }

        private double distance(LivingEntity target)
        {
            return AbilityTargets.nearestPoint(target.getBoundingBox(), at).distanceTo(at);
        }

        private void pull()
        {
            for (LivingEntity target : near())
            {
                double give = AbilityBoosts.isUnstoppable(target) ? 0D : AbilityTargets.give(target);
                boolean player = target instanceof ServerPlayer;
                if (give <= 0D || player && hung % PLAYER_TICKS != 0 || BarrierShells.isShielded(target, at))
                    continue;
                Vec3 way = at.subtract(target.getBoundingBox().getCenter());
                target.setDeltaMovement(target.getDeltaMovement().scale(0.8D).add(drag(way, type.getRadius(level)).scale(give * (player ? PLAYER_TICKS * 0.7D : 1D))));
                target.resetFallDistance();
                target.hasImpulse = true;
                target.hurtMarked |= player;
            }
        }

        private void burst()
        {
            PacketHandler.sendToTracking(PacketAbilityCast.released(caster, type, level, at), caster);
            String sound = type.getThrowSound(level);
            if (StringUtils.isNotBlank(sound))
                PacketPlaySound.sendSoundPacket(at, type.getSoundRange(), world.dimension(), sound, false, null);
            double radius = type.getRadius(level);
            for (LivingEntity target : near())
            {
                float share = (float) falloff(distance(target), radius);
                float damage = type.getDamage(level) * share;
                if (AbilityBarrier.stopsBlast(target, at, damage, caster))
                    continue;
                Vec3 away = target.getBoundingBox().getCenter().subtract(at).multiply(1D, 0D, 1D);
                double strength = type.getStrength(level) * share * AbilityTargets.give(target);
                Vec3 push = (away.lengthSqr() < 1.0E-4D ? look.multiply(1D, 0D, 1D) : away.normalize()).scale(strength).add(0D, strength * 0.45D, 0D);
                AbilityDamage.strike(target, caster, type, damage, push);
                AbilityImpacts.watch(target, caster, type, level, push);
            }
            for (Driveable vehicle : world.getEntitiesOfClass(Driveable.class, AABB.ofSize(at, radius * 2D, radius * 2D, radius * 2D), vehicle -> AbilityStorm.isEnemyVehicle(vehicle, caster)))
                vehicle.hurt(FlanDamageSources.createDamageSource(world, caster, caster, FlanDamageSources.ABILITY, type),
                    (float) (type.getDamage(level) * VEHICLE_FACTOR * falloff(AbilityTargets.nearestPoint(vehicle.getBoundingBox(), at).distanceTo(at), radius)));
        }
    }

    /** @return the share of the damage and the strength at this distance from where it bursts */
    static double falloff(double distance, double radius)
    {
        return Math.max(FAR_SHARE, 1D - (1D - FAR_SHARE) * distance / radius);
    }

    /** @return what a tick of the pull adds to the velocity: less from far away, and nothing where it would tear past the orb */
    static Vec3 drag(Vec3 way, double radius)
    {
        double distance = way.length();
        if (distance < 0.6D)
            return Vec3.ZERO;
        double strength = PULL * Math.max(0.35D, 1D - 0.6D * distance / radius);
        return way.scale(strength / distance).add(0D, 0.05D, 0D);
    }

    static void cast(LivingEntity caster, AbilityType type, int level)
    {
        Vec3 look = AbilityTargets.look(caster);
        Vec3 origin = caster.getEyePosition().add(look.scale(0.9D)).subtract(0D, 0.25D, 0D);
        PacketHandler.sendToTracking(PacketAbilityCast.cast(caster, type, level, origin, look, List.of()), caster);
        orbs.add(new Orb(caster, type, level, origin, look));
    }

    static void tick()
    {
        // The damage of one can make others cast while this runs.
        for (Orb orb : List.copyOf(orbs))
            if (orb.tick())
                orbs.remove(orb);
    }

    static void clear()
    {
        orbs.clear();
    }
}
