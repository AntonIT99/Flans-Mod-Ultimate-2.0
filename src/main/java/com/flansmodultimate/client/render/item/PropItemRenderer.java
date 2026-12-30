package com.flansmodultimate.client.render.item;

import com.flansmod.client.model.ModelProp;
import com.flansmod.common.vector.Vector3f;
import com.flansmodultimate.client.model.ModelCache;
import com.flansmodultimate.client.render.blockentity.PropRenderer;
import com.flansmodultimate.common.item.PropItem;
import com.flansmodultimate.common.types.PackBlockType;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.wolffsmod.api.client.model.IModelBase;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/** Draws a prop with {@code HeldModel True} in the hand and on the ground, at the places and sizes that Minecraft gives its blocks. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class PropItemRenderer
{
    private static final float PIXEL = 1F / 16F;
    private static final float FIRST_PERSON_SCALE = 0.4F;
    private static final float THIRD_PERSON_SCALE = 0.375F;
    private static final float GROUND_SCALE = 0.25F;

    public static void renderItem(ItemStack stack, ItemDisplayContext context, PoseStack poseStack, MultiBufferSource buffer, int packedLight, int packedOverlay)
    {
        PackBlockType type = stack.getItem() instanceof PropItem item && item.useCustomRenderer(context) ? item.getConfigType() : null;
        IModelBase model = type == null ? null : ModelCache.getOrLoadTypeModel(type);
        if (model == null)
        {
            ICustomItemRenderer.renderItemFallback(stack, context, poseStack, buffer, packedLight, packedOverlay);
            return;
        }

        // Props of a type share one model, which may still have the pose of one in the world
        if (model instanceof ModelProp propModel)
        {
            propModel.animate(0F);
            propModel.open(0F);
        }

        poseStack.pushPose();
        applyDisplayTransform(type, context, poseStack);
        // The hand holds the middle of the hitbox; the model is placed from the middle of the block's floor
        float[] box = type.getHitbox();
        poseStack.translate(0.5F - (box[0] + box[3]) * 0.5F * PIXEL, -(box[1] + box[4]) * 0.5F * PIXEL, 0.5F - (box[2] + box[5]) * 0.5F * PIXEL);
        PropRenderer.renderPlaced(model, type, poseStack, buffer, packedLight, packedOverlay);
        poseStack.popPose();
    }

    private static void applyDisplayTransform(PackBlockType type, ItemDisplayContext context, PoseStack poseStack)
    {
        // The left hand mirrors the right one
        float side = context == ItemDisplayContext.FIRST_PERSON_LEFT_HAND || context == ItemDisplayContext.THIRD_PERSON_LEFT_HAND ? -1F : 1F;
        float scale = GROUND_SCALE;
        if (context.firstPerson())
        {
            poseStack.translate(0F, 2.5F * PIXEL, 0F);
            scale = FIRST_PERSON_SCALE;
        }
        else if (context == ItemDisplayContext.GROUND)
        {
            poseStack.translate(0F, 3F * PIXEL, 0F);
        }
        else
        {
            poseStack.translate(0F, 2.5F * PIXEL, 0F);
            // An item in the hand of a body lies along the forearm; this stands it up before the holder
            poseStack.mulPose(Axis.XP.rotationDegrees(90F));
            scale = THIRD_PERSON_SCALE;
        }

        if (context != ItemDisplayContext.GROUND)
        {
            Vector3f rotation = type.getHeldRotation();
            poseStack.mulPose(Axis.XP.rotationDegrees(rotation.x));
            poseStack.mulPose(Axis.YP.rotationDegrees(rotation.y * side));
            poseStack.mulPose(Axis.ZP.rotationDegrees(rotation.z * side));
        }
        scale *= type.getHeldScale();
        poseStack.scale(scale, scale, scale);
    }
}
