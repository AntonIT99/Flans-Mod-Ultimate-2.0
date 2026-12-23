package com.flansmodultimate.mixin;

import com.flansmodultimate.client.model.DirectTextureSprites;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import net.minecraft.client.renderer.texture.atlas.SpriteSource;
import net.minecraft.client.renderer.texture.atlas.SpriteSourceList;

import java.util.List;

/**
 * Hooks for {@link SpriteSourceList}, which holds the sprite sources of one atlas. Minecraft 1.21 turned
 * {@code SpriteResourceLoader} into an interface and moved that list here, so this is where 1.20.1 hooks
 * {@code SpriteResourceLoader} itself.
 * <ul>
 * <li>Direct textures: ends every atlas definition with a filter that keeps Flan GUI, skin and armour textures out of
 * atlases, see {@link DirectTextureSprites}.</li>
 * </ul>
 */
@Mixin(SpriteSourceList.class)
public abstract class SpriteSourceListMixin
{
    @ModifyArg(method = "load", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/texture/atlas/SpriteSourceList;<init>(Ljava/util/List;)V"))
    private static List<SpriteSource> flansmodultimateFilterDirectTextures(List<SpriteSource> sources)
    {
        return DirectTextureSprites.withFilter(sources);
    }
}
