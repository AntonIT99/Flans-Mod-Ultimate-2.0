package com.flansmodultimate.mixin;

import com.flansmodultimate.client.model.SpeciesModels;
import com.flansmodultimate.client.render.layer.*;
import com.mojang.blaze3d.vertex.PoseStack;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.*;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.player.*;
import net.minecraft.resources.*;
import net.minecraft.world.entity.HumanoidArm;

/**
 * Hooks into the player renderer: a team player class can replace the skin of the players wearing it, and the arm shown in
 * first person has the parts of the player's species.
 */
@Mixin(PlayerRenderer.class)
@SuppressWarnings("DataFlowIssue") // Mixin merges this class into the target, so the self-cast is valid.
public abstract class PlayerRendererMixin
{
    @Inject(method = "getTextureLocation(Lnet/minecraft/client/player/AbstractClientPlayer;)Lnet/minecraft/resources/ResourceLocation;", at = @At("HEAD"), cancellable = true)
    private void flansmodultimateOverridePlayerSkin(AbstractClientPlayer player, CallbackInfoReturnable<ResourceLocation> callback)
    {
        ResourceLocation skin = PlayerSkinOverrides.getSkin(player, (PlayerRenderer) (Object) this);
        if (skin != null)
            callback.setReturnValue(skin);
    }

    @Inject(method = "renderHand", at = @At("TAIL"))
    private void flansmodultimateSpeciesArm(PoseStack poseStack, MultiBufferSource buffer, int light, AbstractClientPlayer player, ModelPart arm, ModelPart sleeve, CallbackInfo callback)
    {
        HumanoidArm side = arm == ((PlayerRenderer) (Object) this).getModel().leftArm ? HumanoidArm.LEFT : HumanoidArm.RIGHT;
        SpeciesModels.renderArm(player, side, arm, poseStack, buffer, light);
    }
}
