package com.wolffsmod.npcs.mixin;

import com.wolffsmod.npcs.client.RagdollSkins;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import net.minecraft.resources.ResourceLocation;

/**
 * Gives Ragdollified the skins of dead NPCs in the layout of the model it draws them on. Applies only when that mod is
 * installed.
 */
// Mixin classes are never instantiated and must not declare a constructor.
@SuppressWarnings("java:S1118")
@Pseudo
@Mixin(targets = "com.raiiiden.ragdollified.client.ClientMobTextureCache", remap = false)
public abstract class RagdollTextureCacheMixin
{
    // The target belongs to another mod and may change: without it old skins look scrambled on the bodies, as before.
    @ModifyVariable(method = "cacheTexture", at = @At("HEAD"), argsOnly = true, remap = false, require = 0)
    private static ResourceLocation wolffsmodnpcsModernSkin(ResourceLocation texture, int entityId)
    {
        return RagdollSkins.of(entityId, texture);
    }
}
