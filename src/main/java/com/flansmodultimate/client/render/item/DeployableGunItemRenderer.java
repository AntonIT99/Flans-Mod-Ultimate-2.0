package com.flansmodultimate.client.render.item;

import com.flansmod.client.model.ModelMG;
import com.flansmodultimate.client.model.ModelCache;
import com.flansmodultimate.client.render.EnumRenderPass;
import com.flansmodultimate.common.types.GunType;
import com.flansmodultimate.config.ModClientConfig;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.joml.Vector3f;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.item.ItemDisplayContext;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Draws a carried, dropped or framed deployable gun with the model it has when it is set up, without ammunition. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class DeployableGunItemRenderer
{
    private static final float FIRST_PERSON_SCALE = 0.6F;
    /** Turns the muzzle of a held gun towards the middle of the screen, which shows its side */
    private static final float FIRST_PERSON_TURN = 8F;
    /** Item frames show their item at half size, so guns are fitted to the opening of the frame */
    private static final float FRAME_OPENING = 1.4F;

    private static final Map<ModelMG, HeldDeployableShape> SHAPES = new ConcurrentHashMap<>();

    public static void clear()
    {
        SHAPES.clear();
    }

    /** @return whether the gun was drawn; without a model for the gun on its mount it keeps its flat icon */
    static boolean renderItem(GunType type, ItemDisplayContext context, PoseStack poseStack, MultiBufferSource buffer, int packedLight, int packedOverlay)
    {
        if (!type.isDeployable() || StringUtils.isBlank(type.getDeployableModelClassName()))
            return false;
        ModelMG model = ModelCache.getOrLoadDeployableGunModel(type);
        if (model == null)
            return false;
        HeldDeployableShape shape = SHAPES.computeIfAbsent(model, HeldDeployableShape::of);
        float size = shape.drawnSize(type.getModelScale());
        if (size <= 0F)
            return false;

        poseStack.pushPose();
        place(context, poseStack, size);
        float scale = size / shape.length();
        poseStack.scale(scale, scale, scale);
        poseStack.mulPose(Axis.YP.rotationDegrees(shape.yaw()));
        Vector3f origin = isHeld(context) ? shape.grip() : shape.center();
        poseStack.translate(-origin.x, -origin.y, -origin.z);
        renderModel(type, model, poseStack, buffer, packedLight, packedOverlay);
        poseStack.popPose();
        return true;
    }

    private static void renderModel(GunType type, ModelMG model, PoseStack poseStack, MultiBufferSource buffer, int packedLight, int packedOverlay)
    {
        int color = type.getColour();
        float red = (color >> 16 & 255) / 255F;
        float green = (color >> 8 & 255) / 255F;
        float blue = (color & 255) / 255F;
        boolean translucent = ModClientConfig.get().useTranslucentRendering(type);
        boolean cull = GunItemRenderer.useCulling(type, poseStack);
        for (EnumRenderPass renderPass : ModelCache.getRenderPasses(model))
            model.renderUnloaded(poseStack, buffer.getBuffer(renderPass.getRenderType(type.getDeployableTexture(), translucent, cull)), packedLight, packedOverlay, red, green, blue, renderPass);
    }

    private static boolean isHeld(ItemDisplayContext context)
    {
        return context.firstPerson() || context == ItemDisplayContext.THIRD_PERSON_LEFT_HAND || context == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND;
    }

    /**
     * Moves from the item origin of the given context to the grip of a held gun, or to the centre of any other. The models
     * point down negative Z, with Y up, which is also ahead and up for a raised arm.
     *
     * @param size
     *            the longest side of the gun, in blocks
     */
    static void place(ItemDisplayContext context, PoseStack poseStack, float size)
    {
        boolean leftHand = context == ItemDisplayContext.FIRST_PERSON_LEFT_HAND || context == ItemDisplayContext.THIRD_PERSON_LEFT_HAND;
        switch (context)
        {
            case FIRST_PERSON_LEFT_HAND, FIRST_PERSON_RIGHT_HAND -> {
                LegacyHeldItemFrames.beginHand(poseStack, leftHand);
                poseStack.translate(0F, 0.15F, 0F);
                poseStack.mulPose(Axis.YP.rotationDegrees(FIRST_PERSON_TURN));
                poseStack.scale(FIRST_PERSON_SCALE, FIRST_PERSON_SCALE, FIRST_PERSON_SCALE);
                endHand(poseStack, leftHand);
            }
            case THIRD_PERSON_LEFT_HAND, THIRD_PERSON_RIGHT_HAND -> {
                LegacyHeldItemFrames.beginHand(poseStack, leftHand);
                poseStack.translate(0F, -0.0625F, 0F);
                endHand(poseStack, leftHand);
            }
            case FIXED -> {
                // Pointing the same way as framed guns
                poseStack.mulPose(Axis.YP.rotationDegrees(90F));
                float scale = FRAME_OPENING / size;
                poseStack.scale(scale, scale, scale);
            }
            default -> {
                // Dropped guns turn about their centre
            }
        }
    }

    /** The side axis of these models is X, so mirroring the left hand a second time gives the gun back its own handedness. */
    private static void endHand(PoseStack poseStack, boolean leftHand)
    {
        LegacyHeldItemFrames.beginHand(poseStack, leftHand);
    }
}
