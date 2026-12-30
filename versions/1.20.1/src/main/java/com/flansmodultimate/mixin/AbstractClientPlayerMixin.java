package com.flansmodultimate.mixin;

import com.flansmodultimate.client.model.SpeciesModels;
import com.flansmodultimate.client.render.layer.PlayerSkinOverrides;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.mojang.blaze3d.systems.RenderSystem;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;

/**
 * Gives a player the skin of their species, wherever it is asked for: on the body, in first person and in previews. The
 * species also decides whether the player is drawn with the wide or the slim model.
 */
@Mixin(AbstractClientPlayer.class)
public abstract class AbstractClientPlayerMixin
{
    @Unique
    private static final String FLANSMODULTIMATE_WIDE = "default";
    @Unique
    private static final String FLANSMODULTIMATE_SLIM = "slim";

    @ModifyReturnValue(method = "getSkinTextureLocation", at = @At("RETURN"))
    private ResourceLocation flansmodultimateSpeciesSkin(ResourceLocation own)
    {
        ResourceLocation skin = flansmodultimateSpeciesSheet();
        return skin == null ? own : skin;
    }

    @ModifyReturnValue(method = "getModelName", at = @At("RETURN"))
    @SuppressWarnings("DataFlowIssue") // Merged into the target, so the self-cast is valid.
    private String flansmodultimateSpeciesArms(String own)
    {
        if (flansmodultimateSpeciesSheet() == null)
            return own;
        return SpeciesModels.hasSlimArms((AbstractClientPlayer) (Object) this) ? FLANSMODULTIMATE_SLIM : FLANSMODULTIMATE_WIDE;
    }

    /** The skin of the species, or null when there is none or another mod draws players with a model of its own. */
    @Unique
    @Nullable
    @SuppressWarnings("DataFlowIssue") // Merged into the target, so the self-cast is valid.
    private ResourceLocation flansmodultimateSpeciesSheet()
    {
        if (!RenderSystem.isOnRenderThread())
            return null;
        ResourceLocation skin = SpeciesModels.getSkin((AbstractClientPlayer) (Object) this);
        if (skin == null || !PlayerSkinOverrides.usesStandardPlayerModel(Minecraft.getInstance().getEntityRenderDispatcher().getSkinMap().get(FLANSMODULTIMATE_WIDE)))
            return null;
        return skin;
    }
}
