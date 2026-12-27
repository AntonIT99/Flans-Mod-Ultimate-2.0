package com.flansmodultimate.platform.entity;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractHurtingProjectile;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;

/** Sending vanilla projectiles, and those of other mods built on them, somewhere else. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ProjectilePlatform
{
    /** Server side: gives the projectile a new velocity and a new owner, who gets the credit for what it hits. */
    public static void redirect(Projectile projectile, LivingEntity owner, Vec3 velocity)
    {
        projectile.setOwner(owner);
        projectile.setDeltaMovement(velocity);
        if (projectile instanceof AbstractHurtingProjectile hurting)
        {
            // These keep accelerating along a direction of their own.
            Vec3 power = velocity.normalize().scale(new Vec3(hurting.xPower, hurting.yPower, hurting.zPower).length());
            hurting.xPower = power.x;
            hurting.yPower = power.y;
            hurting.zPower = power.z;
        }
        projectile.hasImpulse = true;
        projectile.hurtMarked = true;
    }
}
