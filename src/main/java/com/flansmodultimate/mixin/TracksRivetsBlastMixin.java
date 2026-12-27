package com.flansmodultimate.mixin;

import com.flansmodultimate.common.tracksrivets.TankShellBlast;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * Makes the high-explosive bursts of Tracks &amp; Rivets damage driveables, where that mod hurts living entities only.
 * Applies only when that mod is installed and is skipped when its blast changes shape.
 */
// Mixin classes are never instantiated and must not declare a constructor.
@SuppressWarnings("java:S1118")
@Pseudo
@Mixin(targets = "tracksrivets.block.Blast", remap = false)
public abstract class TracksRivetsBlastMixin
{
    // The target belongs to another mod and may change: without it its bursts spare driveables as before.
    @Inject(method = "splinters(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/entity/Entity;D)V",
        at = @At("HEAD"), remap = false, require = 0)
    private static void flansmodultimateBlastDriveables(ServerLevel level, Vec3 at, Entity direct, Entity owner, double strength, CallbackInfo callback)
    {
        TankShellBlast.detonate(level, at, direct, owner, strength);
    }
}
