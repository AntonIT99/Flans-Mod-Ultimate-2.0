package com.flansmodultimate.common.abilities;

import com.flansmodultimate.common.guns.DeflectorShields;
import com.flansmodultimate.common.types.AbilityType;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.world.entity.LivingEntity;

/** Switches the deflector shield the caster wears off, and on again with the next use. Server side. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class AbilityShieldSwitch
{
    /** @return why it would do nothing, or null when there is a shield to switch */
    static String refusal(LivingEntity caster)
    {
        return DeflectorShields.wears(caster) ? null : "no_shield";
    }

    static void cast(LivingEntity caster, AbilityType type, int level)
    {
        boolean on = DeflectorShields.toggle(caster);
        AbilitySupport.play(caster, type, on ? type.getUseSound(level) : type.getEndSound(level));
    }
}
