package com.flansmodultimate.mixin;

import com.flansmodultimate.client.render.entity.LargeHullView;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import net.minecraft.client.renderer.GameRenderer;

/** Moves the far clip plane behind the hulls of warships in sight, which can end far beyond the loaded chunks. */
@Mixin(GameRenderer.class)
public abstract class GameRendererMixin
{
    @ModifyReturnValue(method = "getDepthFar", at = @At("RETURN"))
    private float flansmodultimateShowLargeHulls(float far)
    {
        return LargeHullView.farPlane(far);
    }
}
