package com.flansmodultimate.mixin;

import com.flansmodultimate.client.render.light.ShaderPackLights;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** Lets the programs of known shader packs draw coloured lights, by changing their text while Iris or Oculus reads it. */
// Mixin classes are never instantiated and must not declare a constructor.
@SuppressWarnings("java:S1118")
@Pseudo
@Mixin(targets = "net.irisshaders.iris.shaderpack.programs.ProgramSet", remap = false)
public abstract class IrisProgramSetMixin
{
    // The target belongs to another mod and may change: without it shader packs keep their white light as before.
    @ModifyExpressionValue(method = "readProgramSource*", at = @At(value = "INVOKE", target = "Ljava/util/function/Function;apply(Ljava/lang/Object;)Ljava/lang/Object;"), remap = false, require = 0)
    private static Object flansmodultimateAddLights(Object source, @Local(argsOnly = true) String program)
    {
        return source instanceof String text ? ShaderPackLights.patch(program, text) : source;
    }
}
