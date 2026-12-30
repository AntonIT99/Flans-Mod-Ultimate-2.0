package com.flansmodultimate.mixin;

import com.flansmodultimate.api.client.NameTagRanges;
import com.flansmodultimate.api.driveables.IFlanSeatOccupant;
import com.flansmodultimate.api.entity.FlansCorpses;
import com.flansmodultimate.api.entity.ILivingVisualEffects;
import com.flansmodultimate.client.model.SpeciesModels;
import com.flansmodultimate.common.driveables.physics.DriveableRiderRotation;
import com.flansmodultimate.common.species.Species;
import com.flansmodultimate.config.ModCommonConfig;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Quaternionf;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.layers.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

/** Controls living-entity name range, bodies hidden by armor or species, the size a species is drawn at, optional hurt/death effects and seated body alignment, including driveable pitch and roll. */
@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityNameTagRangeMixin
{
    // Mounted bodies

    @WrapOperation(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;getVehicle()Lnet/minecraft/world/entity/Entity;", ordinal = 2))
    private Entity flansmodultimateBodyRotationMount(LivingEntity rider, Operation<Entity> original)
    {
        // Only the living-mount clamp's instanceof check: the earlier sitting checks still see the real vehicle.
        return rider instanceof IFlanSeatOccupant occupant && occupant.flansmodultimateHasSeatBodyRotation() ? null : original.call(rider);
    }

    @SuppressWarnings("NameDoesntMatchTargetClass") // Callback names describe the rider and body heading independently of mapping parameter names.
    @Inject(method = "setupRotations", at = @At("RETURN"))
    private void flansmodultimateRotateRiderWithDriveable(LivingEntity rider, PoseStack pose, float ageInTicks, float bodyYaw, float partialTick, float scale, CallbackInfo callback)
    {
        Quaternionf tilt = DriveableRiderRotation.at(rider.getVehicle(), partialTick, bodyYaw);
        if (tilt != null)
            pose.mulPose(tilt);
    }

    // Bodies of species

    /** Scales the entity about its feet, right after its renderer has given it the size of its kind. */
    @Inject(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/LivingEntityRenderer;scale(Lnet/minecraft/world/entity/LivingEntity;Lcom/mojang/blaze3d/vertex/PoseStack;F)V", shift = At.Shift.AFTER))
    private void flansmodultimateSpeciesSize(LivingEntity entity, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffer, int light, CallbackInfo callback)
    {
        float scale = Species.of(entity).drawnScale();
        if (scale != 1F)
            pose.scale(scale, scale, scale);
    }

    @Unique
    @SuppressWarnings("ConstantConditions") // The mixin is the renderer it is applied to.
    private boolean flansmodultimateHidesBody(LivingEntity entity)
    {
        return SpeciesModels.hidesBody(entity, ((LivingEntityRenderer<?, ?>) (Object) this).getModel());
    }

    /** A worn armor or a model that is the body of a species is drawn in place of the entity's own, which then does not show at all. */
    @ModifyVariable(method = "getRenderType(Lnet/minecraft/world/entity/LivingEntity;ZZZ)Lnet/minecraft/client/renderer/RenderType;", at = @At("HEAD"), ordinal = 0, argsOnly = true)
    private boolean flansmodultimateVisibleBody(boolean visible, LivingEntity entity)
    {
        return visible && !flansmodultimateHidesBody(entity);
    }

    /** Spectators and team mates see invisible entities as a ghost, whose depth would cut holes into the armor drawn in the body's place. */
    @ModifyVariable(method = "getRenderType(Lnet/minecraft/world/entity/LivingEntity;ZZZ)Lnet/minecraft/client/renderer/RenderType;", at = @At("HEAD"), ordinal = 1, argsOnly = true)
    private boolean flansmodultimateGhostBody(boolean ghost, LivingEntity entity)
    {
        return ghost && !flansmodultimateHidesBody(entity);
    }

    /** What a mob wears by nature or has glowing belongs to the body that is not drawn. */
    @WrapOperation(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/layers/RenderLayer;render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/Entity;FFFFFF)V"))
    @SuppressWarnings("java:S107") // Takes the arguments of the call it wraps.
    private void flansmodultimateBodyLayer(RenderLayer<?, ?> layer, PoseStack pose, MultiBufferSource buffer, int light, Entity entity, float limbSwing, float limbSwingAmount, float partialTick,
        float ageInTicks, float headYaw, float headPitch, Operation<Void> original)
    {
        boolean ofBody = layer instanceof VillagerProfessionLayer || layer instanceof DrownedOuterLayer || layer instanceof SkeletonClothingLayer || layer instanceof EyesLayer;
        if (!ofBody || !flansmodultimateHidesBody((LivingEntity) entity))
            original.call(layer, pose, buffer, light, entity, limbSwing, limbSwingAmount, partialTick, ageInTicks, headYaw, headPitch);
    }

    // Presentation and name range

    @Inject(method = "getOverlayCoords", at = @At("HEAD"), cancellable = true)
    private static void flansmodultimateHurtOverlay(LivingEntity entity, float whiteOverlay, CallbackInfoReturnable<Integer> callback)
    {
        // A corpse kept after its death animation is drawn without the red tint.
        if (entity instanceof ILivingVisualEffects effects && !effects.flansmodultimateHurtFlash() || !FlansCorpses.hurtFlashing(entity))
            callback.setReturnValue(OverlayTexture.pack(OverlayTexture.u(whiteOverlay), OverlayTexture.v(false)));
    }

    @Inject(method = "getFlipDegrees", at = @At("HEAD"), cancellable = true)
    private void flansmodultimateDeathRotation(LivingEntity entity, CallbackInfoReturnable<Float> callback)
    {
        if (entity instanceof ILivingVisualEffects effects && !effects.flansmodultimateDeathRotation())
            callback.setReturnValue(0F);
    }

    @ModifyExpressionValue(method = "shouldShowName*", at = @At(value = "CONSTANT", args = "floatValue=64"))
    private float flansmodultimateNormalNameTagRange(float vanillaRange, LivingEntity entity)
    {
        return NameTagRanges.resolve(entity, ModCommonConfig.nameTagRenderRange(false));
    }

    @ModifyExpressionValue(method = "shouldShowName*", at = @At(value = "CONSTANT", args = "floatValue=32"))
    private float flansmodultimateSneakingNameTagRange(float vanillaRange, LivingEntity entity)
    {
        return NameTagRanges.resolve(entity, ModCommonConfig.nameTagRenderRange(true));
    }
}
