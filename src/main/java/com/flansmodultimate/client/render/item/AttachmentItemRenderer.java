package com.flansmodultimate.client.render.item;

import com.flansmod.client.model.ModelAttachment;
import com.flansmod.client.tmt.ModelRendererTurbo;
import com.flansmodultimate.client.model.ModelCache;
import com.flansmodultimate.client.render.EnumRenderPass;
import com.flansmodultimate.common.item.AttachmentItem;
import com.flansmodultimate.common.types.AttachmentType;
import com.flansmodultimate.config.ModClientConfig;
import com.flansmodultimate.util.FlansLog;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.joml.Vector3f;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

import java.io.IOException;
import java.io.InputStream;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/** Draws a carried, dropped or framed attachment with its model. Attachments without a visible one keep their flat icon. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class AttachmentItemRenderer
{
    /** Turns the front of a held attachment towards the middle of the screen, which shows its side */
    private static final float FIRST_PERSON_TURN = 30F;
    private static final float FIRST_PERSON_RAISE = 10F;
    private static final float FIRST_PERSON_SCALE = 0.8F;
    /** Item frames show their item at half size, so small attachments are enlarged as far as the opening of the frame allows */
    private static final float FRAME_SCALE = 2.2F;
    private static final float FRAME_OPENING = 1.4F;
    /** Texture opacity, out of 255, below which the entity shaders draw nothing */
    private static final int VISIBLE_ALPHA = 26;

    private static final Map<ModelAttachment, HeldAttachmentShape> SHAPES = new ConcurrentHashMap<>();
    private static final Map<ResourceLocation, Boolean> VISIBLE_TEXTURES = new ConcurrentHashMap<>();

    public static void clear()
    {
        SHAPES.clear();
        VISIBLE_TEXTURES.clear();
    }

    public static void renderItem(ItemStack stack, ItemDisplayContext context, PoseStack poseStack, MultiBufferSource buffer, int packedLight, int packedOverlay)
    {
        if (stack.getItem() instanceof AttachmentItem item && item.useCustomRenderer(context) && ModelCache.getOrLoadTypeModel(item.getConfigType()) instanceof ModelAttachment model)
        {
            AttachmentType type = item.getConfigType();
            ResourceLocation texture = type.getPaintjob(stack).getTexture();
            HeldAttachmentShape shape = SHAPES.computeIfAbsent(model, HeldAttachmentShape::of);
            float size = shape.drawnSize(type.getModelScale());
            if (size > 0F && VISIBLE_TEXTURES.computeIfAbsent(texture, AttachmentItemRenderer::isVisible))
            {
                poseStack.pushPose();
                place(context, poseStack, size);
                renderShape(shape, size, type, model, texture, poseStack, buffer, packedLight, packedOverlay);
                poseStack.popPose();
                return;
            }
        }

        ICustomItemRenderer.renderItemFallback(stack, context, poseStack, buffer, packedLight, packedOverlay);
    }

    private static void renderShape(HeldAttachmentShape shape, float size, AttachmentType type, ModelAttachment model, ResourceLocation texture, PoseStack poseStack, MultiBufferSource buffer,
        int packedLight, int packedOverlay)
    {
        float scale = size / shape.length();
        poseStack.scale(scale, scale, scale);
        Vector3f center = shape.center();
        poseStack.translate(-center.x, -center.y, -center.z);

        int color = type.getColour();
        float red = (color >> 16 & 255) / 255F;
        float green = (color >> 8 & 255) / 255F;
        float blue = (color & 255) / 255F;
        boolean translucent = ModClientConfig.get().useTranslucentRendering(type);
        boolean cull = GunItemRenderer.useCulling(type, poseStack);
        for (EnumRenderPass renderPass : ModelCache.getRenderPasses(model))
        {
            VertexConsumer vertexConsumer = buffer.getBuffer(renderPass.getRenderType(texture, translucent, cull));
            for (ModelRendererTurbo part : shape.parts())
                part.render(poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, 1F, 1F, renderPass);
        }
    }

    /**
     * Moves from the item origin of the given context to the centre of the attachment. Models point along X, with Y up.
     *
     * @param size
     *            the longest side of the attachment, in blocks
     */
    static void place(ItemDisplayContext context, PoseStack poseStack, float size)
    {
        boolean leftHand = context == ItemDisplayContext.FIRST_PERSON_LEFT_HAND || context == ItemDisplayContext.THIRD_PERSON_LEFT_HAND;
        switch (context)
        {
            case FIRST_PERSON_LEFT_HAND, FIRST_PERSON_RIGHT_HAND -> {
                LegacyHeldItemFrames.beginHand(poseStack, leftHand);
                poseStack.translate(-0.08F, 0.18F, -0.1F);
                poseStack.mulPose(Axis.YP.rotationDegrees(90F + FIRST_PERSON_TURN));
                poseStack.mulPose(Axis.ZP.rotationDegrees(FIRST_PERSON_RAISE));
                poseStack.scale(FIRST_PERSON_SCALE, FIRST_PERSON_SCALE, FIRST_PERSON_SCALE);
                LegacyHeldItemFrames.endHand(poseStack, leftHand);
            }
            case THIRD_PERSON_LEFT_HAND, THIRD_PERSON_RIGHT_HAND -> {
                LegacyHeldItemFrames.beginHand(poseStack, leftHand);
                // Along the arm is Z here and ahead of the holder is Y; the rear end sits in the fist
                poseStack.translate(0F, 0.0625F + size / 4F, 0F);
                poseStack.mulPose(Axis.XP.rotationDegrees(90F));
                poseStack.mulPose(Axis.YP.rotationDegrees(90F));
                LegacyHeldItemFrames.endHand(poseStack, leftHand);
            }
            case FIXED -> {
                // Pointing the same way as framed guns
                poseStack.mulPose(Axis.YP.rotationDegrees(180F));
                float scale = Math.min(FRAME_SCALE, FRAME_OPENING / size);
                poseStack.scale(scale, scale, scale);
            }
            default -> {
                // Dropped attachments turn about their centre
            }
        }
    }

    /** Some packs hide the model of an attachment behind an empty texture, which would leave the hand empty. */
    private static boolean isVisible(ResourceLocation texture)
    {
        Optional<Resource> resource = Minecraft.getInstance().getResourceManager().getResource(texture);
        if (resource.isEmpty())
            return true;

        try (InputStream stream = resource.get().open(); NativeImage image = NativeImage.read(stream))
        {
            for (int y = 0; y < image.getHeight(); y++)
                for (int x = 0; x < image.getWidth(); x++)
                    if ((image.getPixelRGBA(x, y) >>> 24) >= VISIBLE_ALPHA)
                        return true;
            return false;
        }
        catch (IOException e)
        {
            FlansLog.log.warn("Could not read texture {}: {}", texture, e.getMessage());
            return true;
        }
    }
}
