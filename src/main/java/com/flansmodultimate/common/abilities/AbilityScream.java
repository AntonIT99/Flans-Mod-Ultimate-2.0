package com.flansmodultimate.common.abilities;

import com.flansmodultimate.common.types.AbilityType;
import com.flansmodultimate.network.PacketHandler;
import com.flansmodultimate.network.client.abilities.PacketAbilityCast;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * A scream full of rage. Its wave hurts whoever it reaches, throws them back a little and leaves them dazed; from a level on it also
 * breaks off what they hold, and at high levels it goes all around. Walls stop it. Server side.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class AbilityScream
{
    /** Blocks the wave runs in a tick; the clients draw it at the same speed. */
    public static final float WAVE_SPEED = 1.6F;
    /** Share of the damage and the strength that is left at the far end. */
    private static final double FAR_SHARE = 0.6D;

    private static final List<Wave> waves = new ArrayList<>();

    private static final class Wave
    {
        private final LivingEntity caster;
        private final Level world;
        private final AbilityType type;
        private final int level;
        private final Vec3 origin;
        private final List<LivingEntity> targets;
        private int age;

        private Wave(LivingEntity caster, AbilityType type, int level, Vec3 origin, List<LivingEntity> targets)
        {
            this.caster = caster;
            world = caster.level();
            this.type = type;
            this.level = level;
            this.origin = origin;
            this.targets = targets;
        }

        /** @return whether it has reached everybody */
        private boolean tick()
        {
            if (caster.isRemoved() || caster.level() != world)
                return true;
            float front = ++age * WAVE_SPEED;
            for (LivingEntity target : List.copyOf(targets))
            {
                double distance = AbilityTargets.nearestPoint(target.getBoundingBox(), origin).distanceTo(origin);
                if (distance > front && front < type.getRange(level))
                    continue;
                targets.remove(target);
                if (target.isAlive() && target.level() == world)
                    strike(target, distance);
            }
            return targets.isEmpty();
        }

        private void strike(LivingEntity target, double distance)
        {
            double share = Math.max(FAR_SHARE, 1D - (1D - FAR_SHARE) * distance / type.getRange(level));
            Vec3 away = target.position().subtract(caster.position()).multiply(1D, 0D, 1D);
            double strength = type.getStrength(level) * share * AbilityTargets.give(target);
            Vec3 push = away.lengthSqr() < 1.0E-4D ? Vec3.ZERO : away.normalize().scale(strength).add(0D, strength * 0.35D, 0D);
            if (type.breaksHeld(level))
                silence(target);
            AbilityDamage.strike(target, caster, type, type.getDamage(level) * (float) share, push);
            int ticks = type.getDurationTicks(level);
            if (ticks <= 0 || !target.isAlive())
                return;
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, ticks, Math.min(4, level)), caster);
            target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, ticks, level / 3), caster);
            if (target instanceof Player)
                target.addEffect(new MobEffectInstance(MobEffects.CONFUSION, ticks + 40, 0), caster);
        }

        /** Breaks off what the target holds and costs it some of its energy. */
        private void silence(LivingEntity target)
        {
            AbilityHolds.stop(target);
            target.stopUsingItem();
            AbilityEnergy energy = type.getEnergyLoss(level) > 0F ? AbilityLight.energy(target) : null;
            if (energy == null)
                return;
            energy.spend(Math.min(type.getEnergyLoss(level), energy.getEnergy()));
            if (target instanceof ServerPlayer player)
                AbilitySupport.sendEnergy(player);
        }
    }

    static void cast(LivingEntity caster, AbilityType type, int level)
    {
        Vec3 look = AbilityTargets.look(caster);
        Vec3 origin = caster.getEyePosition();
        float range = type.getRange(level);
        float angle = type.getAngle(level);
        List<LivingEntity> found = caster.level().getEntitiesOfClass(LivingEntity.class, AABB.ofSize(origin, range * 2D, range * 2D, range * 2D),
            target -> AbilityTargets.nearestPoint(target.getBoundingBox(), origin).distanceTo(origin) <= range && AbilityTargets.canHarm(target, caster)
                && AbilityTargets.reaches(target, origin, look, angle) && AbilityTargets.isInSight(caster, origin, target) && !BarrierShells.isShielded(target, origin))
            .stream().sorted(Comparator.comparingDouble(caster::distanceToSqr)).limit(type.getTargets(level)).toList();
        PacketHandler.sendToTracking(PacketAbilityCast.cast(caster, type, level, origin, look, List.copyOf(found)), caster);
        waves.add(new Wave(caster, type, level, origin, new ArrayList<>(found)));
    }

    static void tick()
    {
        // Damage can make others scream while this runs.
        for (Wave wave : List.copyOf(waves))
            if (wave.tick())
                waves.remove(wave);
    }

    static void clear()
    {
        waves.clear();
    }
}
