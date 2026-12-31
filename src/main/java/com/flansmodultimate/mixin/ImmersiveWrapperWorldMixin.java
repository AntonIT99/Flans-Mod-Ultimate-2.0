package com.flansmodultimate.mixin;

import com.flansmodultimate.common.immersivevehicles.ImmersiveBullets;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

/**
 * Makes the bullets of Immersive Vehicles meet driveables, where that mod looks for living entities only.
 * Applies only when that mod is installed and is skipped when its search changes shape.
 */
// Mixin classes are never instantiated and must not declare a constructor.
@SuppressWarnings("java:S1118")
@Pseudo
@Mixin(targets = {"mcinterface1201.WrapperWorld", "mcinterface1211.WrapperWorld"}, remap = false)
public abstract class ImmersiveWrapperWorldMixin
{
    // The target belongs to another mod and may change: without it its bullets fly through driveables as before.
    @Inject(method = "attackEntities", at = @At("RETURN"), remap = false, require = 0)
    private void flansmodultimateAddDriveables(@Coerce Object damage, @Coerce Object motion, boolean generateList, CallbackInfoReturnable<List<Object>> callback)
    {
        // Only a bullet moves and asks for a list; the rest are propellers, wheels and the like.
        if (generateList && motion != null && callback.getReturnValue() != null)
            ImmersiveBullets.addDriveables(this, damage, motion, callback.getReturnValue());
    }
}
