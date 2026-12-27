package com.flansmodultimate.common.abilities;

import net.minecraft.world.entity.LivingEntity;

/** The attention some held abilities need, which a wound breaks. Server side. */
final class AbilityFocus
{
    private final LivingEntity caster;
    private float lastHealth;
    private boolean broken;

    AbilityFocus(LivingEntity caster)
    {
        this.caster = caster;
        lastHealth = AbilityDamage.health(caster);
    }

    /** Once per tick. @return whether a wound broke it */
    boolean isLost()
    {
        float health = AbilityDamage.health(caster);
        // Extra health that runs out by itself is no wound.
        if (caster.hurtTime > 0 && health < lastHealth - 0.01F)
            broken = true;
        lastHealth = health;
        return broken;
    }

    /** Takes note of the caster's health after they were healed or paid with it. */
    void adjust()
    {
        lastHealth = AbilityDamage.health(caster);
    }

    boolean isBroken()
    {
        return broken;
    }
}
