package com.flansmodultimate.mixin;

import com.flansmodultimate.client.render.texture.PackTextures;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.SimpleTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;

/**
 * Hooks for {@link SimpleTexture}.
 * <ul>
 * <li>Content pack textures: loads armor and skins within the configured size limit, and large ones in the background.</li>
 * </ul>
 */
@Mixin(SimpleTexture.class)
public abstract class SimpleTextureMixin extends AbstractTexture
{
    @Shadow
    @Final
    protected ResourceLocation location;

    // The cast of this to its target class is how a mixin passes its target on, which the IDE cannot follow.
    @SuppressWarnings("DataFlowIssue")
    @Inject(method = "load", at = @At("HEAD"), cancellable = true)
    private void flansmodultimateLoadPackTexture(ResourceManager resourceManager, CallbackInfo ci)
    {
        if (PackTextures.load((SimpleTexture) (Object) this, location, resourceManager, () -> id == NOT_ASSIGNED))
            ci.cancel();
    }
}
