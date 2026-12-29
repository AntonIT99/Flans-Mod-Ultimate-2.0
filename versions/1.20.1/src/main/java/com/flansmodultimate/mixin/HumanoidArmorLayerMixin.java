package com.flansmodultimate.mixin;

import com.flansmodultimate.api.equipment.IEquipmentPolicy;
import com.flansmodultimate.client.model.EquipmentAnimationSupport;
import com.flansmodultimate.common.item.CustomArmorItem;
import com.flansmodultimate.common.species.Species;
import com.mojang.blaze3d.vertex.PoseStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

@Mixin(HumanoidArmorLayer.class)
public abstract class HumanoidArmorLayerMixin<T extends LivingEntity, A extends HumanoidModel<T>>
{
    @Inject(method = "renderArmorPiece", at = @At("HEAD"), cancellable = true)
    private void flansmodultimateSkipCustomArmorRendering(PoseStack poseStack, MultiBufferSource pBuffer, T pLivingEntity, EquipmentSlot pSlot, int packedLight, A pModel, CallbackInfo ci)
    {
        ItemStack piece = pLivingEntity.getItemBySlot(pSlot);
        // A piece that does not fit the body of the wearer's species protects without being drawn.
        if (piece.getItem() instanceof CustomArmorItem || Species.hidesArmor(pLivingEntity, pSlot, piece))
        {
            ci.cancel();
        }
    }

    @Inject(method = "renderArmorPiece", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/HumanoidModel;copyPropertiesTo(Lnet/minecraft/client/model/HumanoidModel;)V", shift = At.Shift.AFTER))
    private void flansmodultimateRestingArmor(PoseStack poseStack, MultiBufferSource buffer, T entity, EquipmentSlot slot, int light, A model, CallbackInfo callback)
    {
        if (entity instanceof IEquipmentPolicy policy && !policy.flansArmorAnimations())
            EquipmentAnimationSupport.restArmor(model);
    }
}
