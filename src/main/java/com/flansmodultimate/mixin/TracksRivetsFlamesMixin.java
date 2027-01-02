package com.flansmodultimate.mixin;

import com.flansmodultimate.common.tracksrivets.TankFlames;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.server.level.ServerLevel;

/**
 * Makes the flamethrowers of Tracks &amp; Rivets burn driveables, which their fuel does not look for.
 * Applies only when that mod is installed in a release that has them, and is skipped when they change shape.
 */
// Mixin classes are never instantiated and must not declare a constructor.
@SuppressWarnings("java:S1118")
@Pseudo
@Mixin(targets = "tracksrivets.entity.Flames", remap = false)
public abstract class TracksRivetsFlamesMixin
{
    // The target belongs to another mod and may change: without it its flames pass driveables as before.
    @Inject(method = "step(Lnet/minecraft/server/level/ServerLevel;Ltracksrivets/entity/Flames$Gulp;D)Z", at = @At("RETURN"), cancellable = true, remap = false, require = 0)
    private static void flansmodultimateBurnDriveable(ServerLevel level, @Coerce Object fuel, double seconds, CallbackInfoReturnable<Boolean> callback)
    {
        if (TankFlames.strike(fuel, level, seconds))
            callback.setReturnValue(true);
    }
}
