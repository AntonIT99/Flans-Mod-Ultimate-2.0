package com.flansmodultimate.common.abilities;

import org.jetbrains.annotations.Nullable;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** The ability a shell belongs to, which feels what the shell stops. Server side. */
public interface BarrierKeeper
{
    /** Takes a hit of this weight at the point. */
    void take(Vec3 at, float weight, @Nullable Entity attacker);

    /** Takes a blast at the point, which would do this much damage. */
    void takeBlast(Vec3 at, float amount, @Nullable Entity attacker);

    /** Takes a moment of lightning that ends at the point. */
    default void takeLightning(Vec3 at, LivingEntity attacker)
    {}

    /** Whether the shell keeps abilities that need a free way to their target from it. */
    default boolean wards()
    {
        return true;
    }

    /** Whether the shell stops blasts and lightning, and not only shots. */
    default boolean stopsBlasts()
    {
        return true;
    }
}
