package com.flansmodultimate.common.entity;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.world.entity.Entity;

/** Looks for missiles in flight by what they are after. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class HomingMissiles
{
    private static final double RANGE = 192D;

    /** Whether a missile nearby is homing in on the target, as far as this side knows. */
    public static boolean isAnyAfter(Entity target)
    {
        return !target.level().getEntitiesOfClass(Bullet.class, target.getBoundingBox().inflate(RANGE), missile -> missile.lockedOnTo == target).isEmpty();
    }
}
