package com.flansmodultimate.platform.entity;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.world.entity.LivingEntity;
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
        projectile.hasImpulse = true;
        projectile.hurtMarked = true;
    }
}
