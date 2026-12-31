package com.flansmodultimate.mixin;

import com.flansmodultimate.common.immersivevehicles.ImmersiveArmor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Collection;

/** Lets a Flan round pass through penetrated armor before IV handles the remaining hits. */
@SuppressWarnings("java:S1118") // Mixin classes cannot declare constructors.
@Pseudo
@Mixin(targets = "minecrafttransportsimulator.entities.components.AEntityF_Multipart", remap = false)
public abstract class AEntityFMultipartMixin
{
    @Inject(method = "attackProjectile", at = @At("HEAD"), remap = false, require = 0)
    private void flansmodultimatePenetrate(@Coerce Object damage, @Coerce Object bullet, Collection<?> hits, CallbackInfoReturnable<?> callback)
    {
        if (bullet == null)
            ImmersiveArmor.penetrate(this, damage, hits);
    }
}
