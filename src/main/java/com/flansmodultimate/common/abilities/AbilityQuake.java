package com.flansmodultimate.common.abilities;

import com.flansmodultimate.common.types.AbilityType;

import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;
import java.util.List;

/**
 * Makes the ground shake for as long as it is held. One shock after the other runs out from the caster, a little farther each time, and
 * trips, hurts and slows whoever stands on the ground; high levels throw them into the air. It leaves every block where it is.
 */
public final class AbilityQuake implements AbilityStream
{
    /** Ticks from one shock to the next; the clients draw them in the same beat. */
    public static final int SHOCK_TICKS = 20;
    /** Blocks a shock runs in a tick. */
    public static final float SHOCK_SPEED = 0.9F;
    /** Share of the range the first shock reaches, and the ticks after which they reach all of it. */
    private static final float FIRST_SHARE = 0.45F;
    private static final float GROWTH_TICKS = 40F;
    /** Blocks above the ground at which somebody still feels it, so that a hop does not save them. */
    private static final double FELT_ABOVE = 0.6D;
    /** Blocks above and below the caster it reaches at most. */
    private static final double HEIGHT = 4D;
    private static final int SLOW_TICKS = 30;
    /** Ticks for which the caster can lose their footing. */
    private static final int BALANCE_TICKS = 10;

    private final LivingEntity caster;
    private final AbilityType type;
    private final int level;
    private int unsteady;

    AbilityQuake(LivingEntity caster, AbilityType type, int level)
    {
        this.caster = caster;
        this.type = type;
        this.level = level;
    }

    /** @return blocks a shock that starts at this time runs. */
    public static float reach(float range, int age)
    {
        return range * Mth.clamp(FIRST_SHARE + (1F - FIRST_SHARE) * age / GROWTH_TICKS, FIRST_SHARE, 1F);
    }

    @Override
    public void tick(int age)
    {
        unsteady = AbilityLeap.hasFooting(caster) ? 0 : unsteady + 1;
        // Each shock strikes where it has got to, so whoever is farther away has a moment longer.
        int time = (age - 1) % SHOCK_TICKS;
        float reach = reach(type.getRange(level), age - 1 - time);
        float from = time * SHOCK_SPEED;
        if (from < reach)
            strike(from, Math.min(reach, from + SHOCK_SPEED));
    }

    @Override
    public List<AbilityLink> getLinks()
    {
        return List.of();
    }

    @Override
    public boolean isInterrupted()
    {
        return unsteady > BALANCE_TICKS;
    }

    /** Strikes those between two distances from the caster. */
    private void strike(float from, float to)
    {
        AABB area = caster.getBoundingBox().inflate(to, HEIGHT, to);
        List<LivingEntity> targets = caster.level().getEntitiesOfClass(LivingEntity.class, area, target ->
        {
            double distance = target.position().subtract(caster.position()).horizontalDistance();
            return distance >= from && distance < to && AbilityTargets.canHarm(target, caster) && stands(target);
        }).stream().sorted(Comparator.comparingDouble(caster::distanceToSqr)).limit(type.getTargets(level)).toList();
        RandomSource random = caster.getRandom();
        for (LivingEntity target : targets)
        {
            Vec3 away = target.position().subtract(caster.position()).multiply(1D, 0D, 1D);
            double give = AbilityTargets.give(target);
            double strength = type.getStrength(level) * give;
            // A shock knocks the feet away to any side, and only those of high levels throw outwards.
            Vec3 aside = new Vec3(random.nextGaussian(), 0D, random.nextGaussian()).scale(0.12D * give);
            Vec3 push = type.throwsAtEnd(level) && away.lengthSqr() > 1.0E-4D ? away.normalize().scale(strength * 0.5D).add(aside).add(0D, strength, 0D) : aside.add(0D, strength, 0D);
            AbilityDamage.strike(target, caster, type, type.getDamage(level) * SHOCK_TICKS / 20F, push);
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, SLOW_TICKS, Math.min(3, level)), caster);
        }
    }

    private static boolean stands(LivingEntity target)
    {
        return target.onGround() || !target.level().noCollision(target, target.getBoundingBox().move(0D, -FELT_ABOVE, 0D));
    }
}
