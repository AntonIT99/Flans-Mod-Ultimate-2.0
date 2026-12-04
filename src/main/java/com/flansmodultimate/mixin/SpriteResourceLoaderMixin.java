package com.flansmodultimate.mixin;

import com.flansmodultimate.client.model.DirectTextureSprites;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import net.minecraft.client.renderer.texture.atlas.SpriteResourceLoader;
import net.minecraft.client.renderer.texture.atlas.SpriteSource;

import java.util.List;

/**
 * Hooks for {@link SpriteResourceLoader}.
 * <ul>
 * <li>Direct textures: ends every atlas definition with a filter that keeps Flan GUI, skin and armour textures out of
 * atlases, see {@link DirectTextureSprites}.</li>
 * </ul>
 */
@Mixin(SpriteResourceLoader.class)
public abstract class SpriteResourceLoaderMixin
{
    @ModifyArg(method = "load", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/texture/atlas/SpriteResourceLoader;<init>(Ljava/util/List;)V"))
    private static List<SpriteSource> flansmodultimateFilterDirectTextures(List<SpriteSource> sources)
    {
        return DirectTextureSprites.withFilter(sources);
    }
}
