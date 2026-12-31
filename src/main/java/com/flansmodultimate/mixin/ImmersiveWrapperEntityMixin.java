package com.flansmodultimate.mixin;

import com.flansmodultimate.common.immersivevehicles.ImmersiveBullets;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Lets a bullet of Immersive Vehicles strike a driveable at its hull instead of its bounding box, and hands its damage
 * to the armour of the part struck. Applies only when that mod is installed and is skipped when it changes shape.
 */
// Mixin classes are never instantiated and must not declare a constructor.
@SuppressWarnings("java:S1118")
@Pseudo
@Mixin(targets = {"mcinterface1201.WrapperEntity", "mcinterface1211.WrapperEntity"}, remap = false)
public abstract class ImmersiveWrapperEntityMixin
{
    // The target belongs to another mod and may change. Its result type is not on the compile path.
    @SuppressWarnings("rawtypes")
    @Inject(method = "getBounds", at = @At("RETURN"), remap = false, require = 0)
    private void flansmodultimateNarrowBounds(CallbackInfoReturnable callback)
    {
        ImmersiveBullets.narrowBounds(this, callback.getReturnValue());
    }

    @Inject(method = "attack", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private void flansmodultimateHoldBulletDamage(@Coerce Object damage, CallbackInfo callback)
    {
        if (ImmersiveBullets.hold(this, damage))
            callback.cancel();
    }
}
