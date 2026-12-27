package com.flansmodultimate.mixin;

import com.flansmodultimate.common.tracksrivets.TankShellHits;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;

/**
 * Makes the shells and bullets of Tracks &amp; Rivets strike driveables, which their own flight does not look for.
 * Applies only when that mod is installed and is skipped when its flight step changes shape.
 */
// Mixin classes are never instantiated and must not declare a constructor.
@SuppressWarnings("java:S1118")
@Pseudo
@Mixin(targets = "tracksrivets.entity.ShellEntity", remap = false)
public abstract class TracksRivetsShellEntityMixin
{
    // The target belongs to another mod and may change: without it its shells fly on as before.
    @Inject(method = "step(Lnet/minecraft/server/level/ServerLevel;D)Z", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private void flansmodultimateStrikeDriveable(ServerLevel level, double seconds, CallbackInfoReturnable<Boolean> callback)
    {
        if (TankShellHits.strike((Entity) (Object) this, level, seconds))
            callback.setReturnValue(false);
    }
}
