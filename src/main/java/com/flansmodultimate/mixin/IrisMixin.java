package com.flansmodultimate.mixin;

import com.flansmodultimate.client.render.light.ShaderPackLights;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tells when Iris or Oculus loads another shader pack, so that it is looked at anew for coloured lights. */
// Mixin classes are never instantiated and must not declare a constructor.
@SuppressWarnings("java:S1118")
@Pseudo
@Mixin(targets = "net.irisshaders.iris.Iris", remap = false)
public abstract class IrisMixin
{
    // The target belongs to another mod and may change: without it shader packs keep their white light as before.
    @Inject(method = "loadShaderpack", at = @At("HEAD"), remap = false, require = 0)
    private static void flansmodultimateStartPack(CallbackInfo callback)
    {
        ShaderPackLights.startPack();
    }
}
