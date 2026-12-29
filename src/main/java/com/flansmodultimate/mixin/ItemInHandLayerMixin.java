package com.flansmodultimate.mixin;

import com.flansmodultimate.api.client.equipment.FlansEquipmentRender;
import com.flansmodultimate.api.driveables.IEmplacement;
import com.flansmodultimate.client.model.ArmorHands;
import com.flansmodultimate.common.abilities.AbilitySaberThrow;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/**
 * Applies per-hand local placement to held 3D Flan items, including Custom NPCs' standard held-item layer, moves held items into the hands of
 * worn armour that has arms and joints of its own, and hides the hand items of non-player operators manning a deployed or AA gun as well as
 * a blade that was thrown.
 */
@Mixin(ItemInHandLayer.class)
public abstract class ItemInHandLayerMixin
{
    /** Where the wearer's model itself is drawn, before the pose moves to one of its hands. */
    @Unique
    private Matrix4f flansmodultimateModelPose;
    @Unique
    private Matrix3f flansmodultimateModelNormal;

    @SuppressWarnings("java:S107") // Mixin callbacks must match renderArmWithItem's signature.
    @Inject(method = "renderArmWithItem", at = @At("HEAD"), cancellable = true)
    private void flansmodultimateHideOperatorItems(LivingEntity holder, ItemStack stack, ItemDisplayContext context, HumanoidArm arm, PoseStack pose, MultiBufferSource buffers, int light,
        CallbackInfo callback)
    {
        // NPCs manning an emplacement fire the mounted weapon, so their own items would float through it.
        // A thrown blade is in the air and no longer in the hand.
        if (!(holder instanceof Player) && holder.getVehicle() instanceof IEmplacement || arm == holder.getMainArm() && AbilitySaberThrow.isAway(holder))
            callback.cancel();
        flansmodultimateModelPose = new Matrix4f(pose.last().pose());
        flansmodultimateModelNormal = new Matrix3f(pose.last().normal());
    }

    @SuppressWarnings({"java:S107", "DataFlowIssue"}) // Merged into the layer. The hook matches ItemInHandRenderer.renderItem's signature.
    @WrapOperation(method = "renderArmWithItem", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/ItemInHandRenderer;renderItem(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;ZLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V"))
    private void flansmodultimateHeldItemTransform(ItemInHandRenderer renderer, LivingEntity holder, ItemStack stack, ItemDisplayContext context, boolean left, PoseStack pose,
        MultiBufferSource buffers, int light, Operation<Void> original)
    {
        pose.pushPose();
        try
        {
            InteractionHand hand = left == (holder.getMainArm() == HumanoidArm.LEFT) ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
            if (((RenderLayer<?, ?>) (Object) this).getParentModel() instanceof HumanoidModel<?> model)
                ArmorHands.follow(pose, flansmodultimateModelPose, flansmodultimateModelNormal, model, holder, left ? HumanoidArm.LEFT : HumanoidArm.RIGHT);
            FlansEquipmentRender.applyHeldItemTransform(pose, holder, stack, hand, context);
            original.call(renderer, holder, stack, context, left, pose, buffers, light);
        }
        finally
        {
            pose.popPose();
        }
    }
}
