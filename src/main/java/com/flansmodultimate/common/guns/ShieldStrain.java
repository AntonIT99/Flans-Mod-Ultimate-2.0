package com.flansmodultimate.common.guns;

import com.flansmodultimate.common.types.DeflectorType;
import lombok.Getter;

/** What a deflector shield has turned away lately. It recovers after a pause, and breaks down when it took too much. */
final class ShieldStrain
{
    private float strain;
    private long quietUntil;
    /** Whether the shield is down until it has fully recovered */
    @Getter
    private boolean broken;

    /** @return whether this made the shield break down */
    boolean take(float damage, DeflectorType type, long time)
    {
        quietUntil = time + type.recoveryDelayTicks();
        if (type.getStrength() <= 0F || broken)
            return false;
        strain += Math.max(0F, damage);
        broken = strain >= type.getStrength();
        if (broken)
            strain = type.getStrength();
        return broken;
    }

    /** Called every tick. @return whether a broken shield is back */
    boolean recover(DeflectorType type, long time)
    {
        if (strain > 0F && time >= quietUntil)
            strain = Math.max(0F, strain - type.getStrength() / type.recoveryTicks());
        if (!broken || strain > 0F)
            return false;
        broken = false;
        return true;
    }

    boolean isRested()
    {
        return strain <= 0F && !broken;
    }
}
