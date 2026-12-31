package com.flansmodultimate.mixin;

import com.flansmodultimate.common.immersivevehicles.ImmersiveBlast;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Makes the explosive bullets of Immersive Vehicles damage driveables, where that mod hurts living entities and its own
 * vehicles only. Applies only when that mod is installed and is skipped when its explosion changes shape.
 */
// Mixin classes are never instantiated and must not declare a constructor.
@SuppressWarnings("java:S1118")
@Pseudo
@Mixin(targets = "minecrafttransportsimulator.baseclasses.Explosion", remap = false)
public abstract class ImmersiveExplosionMixin
{
    // The target belongs to another mod and may change: without it its explosions spare driveables as before.
    @Inject(method = "doEntityDamage", at = @At("HEAD"), remap = false, require = 0)
    private void flansmodultimateBlastDriveables(CallbackInfo callback)
    {
        ImmersiveBlast.detonate(this);
    }
}
