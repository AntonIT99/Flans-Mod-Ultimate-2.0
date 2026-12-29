package com.flansmodultimate.mixin;

import com.flansmodultimate.common.species.Species;
import com.mojang.blaze3d.vertex.PoseStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.CustomHeadLayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;

/** Leaves out a block or skull worn on the head of a species whose head no helmet fits. */
@Mixin(CustomHeadLayer.class)
public abstract class CustomHeadLayerMixin
{
    // The handler mirrors the parameters of the injected method.
    @SuppressWarnings("java:S107")
    @Inject(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/LivingEntity;FFFFFF)V", at = @At("HEAD"), cancellable = true)
    private void flansmodultimateHideUnfittingHead(PoseStack poseStack, MultiBufferSource buffer, int light, LivingEntity entity, float limbSwing, float limbSwingAmount, float partialTicks,
        float ageInTicks, float netHeadYaw, float headPitch, CallbackInfo callback)
    {
        if (Species.hidesArmor(entity, EquipmentSlot.HEAD, entity.getItemBySlot(EquipmentSlot.HEAD)))
            callback.cancel();
    }
}
