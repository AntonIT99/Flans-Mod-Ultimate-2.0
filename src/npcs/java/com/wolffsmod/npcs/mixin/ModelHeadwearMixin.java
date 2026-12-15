package com.wolffsmod.npcs.mixin;

import noppes.npcs.client.model.ModelHeadwear;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import net.minecraft.resources.ResourceLocation;

/** Skips the placeholder texture lookup before the NPC's skin is supplied at render time. */
@Mixin(value = ModelHeadwear.class, remap = false)
public abstract class ModelHeadwearMixin
{
    @ModifyArg(method = "<init>", at = @At(value = "INVOKE",
        target = "Lnoppes/npcs/shared/client/model/Model2DRenderer;<init>(IIIIIILnet/minecraft/resources/ResourceLocation;)V"), index = 6)
    private static ResourceLocation wolffsmodnpcsSkipEmptyHeadwearTexture(ResourceLocation texture)
    {
        return texture != null && texture.getPath().isEmpty() ? null : texture;
    }
}
