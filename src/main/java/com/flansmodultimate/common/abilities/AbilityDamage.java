package com.flansmodultimate.common.abilities;

import com.flansmodultimate.common.FlanDamageSources;
import com.flansmodultimate.common.types.AbilityType;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** Damage of an ability that comes in quick succession, which neither waits for other hits nor holds them back. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class AbilityDamage
{
    /**
     * Hurts the target and gives the caster the points for it. In place of the usual knockback the target is moved by the push.
     *
     * @return the health it cost
     */
    static float strike(LivingEntity target, LivingEntity caster, AbilityType type, float amount, Vec3 push)
    {
        int invulnerable = target.invulnerableTime;
        Vec3 motion = target.getDeltaMovement();
        boolean marked = target.hurtMarked;
        float before = health(target);
        target.invulnerableTime = 0;
        boolean hurt = target.hurt(FlanDamageSources.createDamageSource(target.level(), caster, caster, FlanDamageSources.ABILITY, type), amount);
        target.invulnerableTime = invulnerable;
        target.setDeltaMovement(motion);
        target.hurtMarked = marked;
        if (!hurt)
            return 0F;
        if (push.lengthSqr() > 0D)
        {
            target.setDeltaMovement(motion.add(push));
            target.hasImpulse = true;
            target.hurtMarked = true;
        }
        float taken = Math.max(0F, before - health(target));
        AbilityPoints.earn(caster, target, type, taken);
        return taken;
    }

    static float health(LivingEntity entity)
    {
        return Math.max(0F, entity.getHealth()) + entity.getAbsorptionAmount();
    }
}
