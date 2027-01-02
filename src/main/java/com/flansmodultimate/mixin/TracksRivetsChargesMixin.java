package com.flansmodultimate.mixin;

import com.flansmodultimate.common.tracksrivets.TankShellBlast;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * Tells how much explosive a mine, grenade or mortar bomb of Tracks &amp; Rivets holds before it bursts, for the damage to driveables.
 * Applies only when that mod is installed in a release that has them, and is skipped when they change shape.
 */
// Mixin classes are never instantiated and must not declare a constructor.
@SuppressWarnings("java:S1118")
@Pseudo
@Mixin(targets = "tracksrivets.entity.Charges", remap = false)
public abstract class TracksRivetsChargesMixin
{
    // The target belongs to another mod and may change: without it the strength of the burst rates the explosive.
    @Inject(method = "go(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/phys/Vec3;Ltracksrivets/core/Charge;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/entity/Entity;)V",
        at = @At("HEAD"), remap = false, require = 0)
    private static void flansmodultimateAnnounceCharge(ServerLevel level, Vec3 at, @Coerce Object charge, Entity itself, Entity owner, CallbackInfo callback)
    {
        TankShellBlast.announce(charge);
    }
}
