package com.flansmodultimate.mixin;

import com.flansmodultimate.client.model.ItemIconAtlas;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.client.resources.model.ModelManager;

/**
 * Hooks for {@link ModelManager}.
 * <ul>
 * <li>Item icon atlas: bakes Flan item models against it. NeoForge's {@code RegisterMaterialAtlasesEvent} adds the atlas itself.</li>
 * </ul>
 */
@Mixin(ModelManager.class)
public abstract class ModelManagerMixin
{
    @ModifyArg(method = "loadModels",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/resources/model/ModelBakery;bakeModels(Lnet/minecraft/client/resources/model/ModelBakery$TextureGetter;)V"))
    private ModelBakery.TextureGetter flansmodultimateBakeItemIcons(ModelBakery.TextureGetter sprites)
    {
        return ItemIconAtlas.iconSpriteGetter(sprites);
    }
}
