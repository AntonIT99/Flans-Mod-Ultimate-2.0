package com.flansmodultimate.client.model;

import com.flansmodultimate.api.client.equipment.ModelLimbs;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/** Draws a held item at the hand of a model whose own renderer has no held-item layer that follows its arms. */
public final class ModelHeldItems
{
    private ModelHeldItems()
    {}

    public static void render(ModelLimbs limbs, PoseStack pose, MultiBufferSource buffers, int light, LivingEntity holder, HumanoidArm arm)
    {
        boolean left = arm == HumanoidArm.LEFT;
        InteractionHand hand = left == (holder.getMainArm() == HumanoidArm.LEFT) ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
        ItemStack stack = holder.getItemInHand(hand);
        if (stack.isEmpty())
            return;
        ItemDisplayContext context = left ? ItemDisplayContext.THIRD_PERSON_LEFT_HAND : ItemDisplayContext.THIRD_PERSON_RIGHT_HAND;
        pose.pushPose();
        try
        {
            limbs.translateToHand(pose, arm);
            HeldItemTransforms.apply(pose, holder, stack, hand, context);
            Minecraft.getInstance().getEntityRenderDispatcher().getItemInHandRenderer().renderItem(holder, stack, context, left, pose, buffers, light);
        }
        finally
        {
            pose.popPose();
        }
    }
}
