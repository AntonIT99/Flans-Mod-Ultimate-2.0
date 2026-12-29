package com.flansmodultimate.client.render;

import com.flansmodultimate.client.model.ModelBase;
import com.flansmodultimate.client.model.ModelCache;
import com.flansmodultimate.common.types.InfoType;
import com.flansmodultimate.config.ModClientConfig;
import com.flansmodultimate.util.ClassLoaderUtils;
import com.flansmodultimate.util.TransformOp;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.wolffsmod.api.client.model.IModelBase;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;

import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.resources.ResourceLocation;

import java.util.List;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class LegacyTransformApplier
{
    public static void renderModel(IModelBase model, InfoType infoType, ResourceLocation texture, PoseStack poseStack, MultiBufferSource buffer, int packedLight, int packedOverlay, float red,
        float green, float blue, float alpha)
    {
        renderModel(model, infoType, texture, null, poseStack, buffer, packedLight, packedOverlay, red, green, blue, alpha);
    }

    /**
     * @param glowTexture
     *            skin with the pixels of the solid parts that keep their full brightness in the dark, if there are any
     */
    @SuppressWarnings("java:S107") // Everything a draw call depends on.
    public static void renderModel(IModelBase model, InfoType infoType, ResourceLocation texture, @Nullable ResourceLocation glowTexture, PoseStack poseStack, MultiBufferSource buffer, int packedLight,
        int packedOverlay, float red, float green, float blue, float alpha)
    {
        poseStack.pushPose();
        applyModelTransform(model, infoType, poseStack);

        boolean translucent = ModClientConfig.get().useTranslucentRendering(infoType);
        // A reflected pose, such as 1.7.10's third-person item placement, reverses face winding
        boolean cull = ModClientConfig.get().useCullingRendering(infoType) && poseStack.last().pose().determinant() > 0F;
        if (model instanceof ModelBase modelBase)
        {
            for (EnumRenderPass renderPass : ModelCache.getRenderPasses(model))
            {

                VertexConsumer vertexConsumer = buffer.getBuffer(renderPass.getRenderType(texture, translucent, cull));
                modelBase.renderToBuffer(poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, renderPass);
                // Right after the solid parts, so that see-through parts in front still cover the glow
                if (glowTexture != null && renderPass == EnumRenderPass.DEFAULT)
                    modelBase.renderToBuffer(poseStack, buffer.getBuffer(CustomRenderType.entityEmissiveAlphaNoDepthWrite(glowTexture, cull)), LightTexture.FULL_BRIGHT, packedOverlay, red, green, blue, alpha,
                        renderPass);
            }
        }
        else
        {
            VertexConsumer vertexConsumer = buffer.getBuffer(EnumRenderPass.DEFAULT.getRenderType(texture, translucent, cull));
            model.renderToBuffer(poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha);
        }

        poseStack.popPose();
    }

    /**
     * Apply constructor-time OpenGL transforms captured from a legacy model.
     * Animated renderers use this entry point before drawing selected model
     * parts instead of asking {@link #renderModel} to draw the entire model.
     */
    public static void applyModelTransform(IModelBase model, InfoType infoType, PoseStack poseStack)
    {
        applyForClass(poseStack, model.getClass());
        if (model instanceof ModelBase modelBase)
            modelBase.setScale(infoType.getModelScale());
    }

    private static void applyForClass(PoseStack poseStack, Class<?> legacyModelClass)
    {
        List<TransformOp> ops = ClassLoaderUtils.getTransforms(legacyModelClass);
        if (ops == null || ops.isEmpty())
            return;

        for (TransformOp op : ops)
        {
            switch (op.kind())
            {
                case TRANSLATE -> poseStack.translate(op.args()[0], op.args()[1], op.args()[2]);
                case SCALE -> PoseScaling.scale(poseStack, op.args()[0], op.args()[1], op.args()[2]);
                case ROTATE -> {
                    float angle = op.args()[0];
                    float x = op.args()[1];
                    float y = op.args()[2];
                    float z = op.args()[3];

                    if (x == 1 && y == 0 && z == 0)
                    {
                        poseStack.mulPose(com.mojang.math.Axis.XP.rotationDegrees(angle));
                    }
                    else if (x == 0 && y == 1 && z == 0)
                    {
                        poseStack.mulPose(com.mojang.math.Axis.YP.rotationDegrees(angle));
                    }
                    else if (x == 0 && y == 0 && z == 1)
                    {
                        poseStack.mulPose(com.mojang.math.Axis.ZP.rotationDegrees(angle));
                    }
                    else
                    {
                        float len = (float) Math.sqrt(x * x + y * y + z * z);
                        if (len != 0.0f)
                        {
                            float nx = x / len;
                            float ny = y / len;
                            float nz = z / len;
                            Quaternionf q = new Quaternionf().fromAxisAngleRad(nx, ny, nz, (float) Math.toRadians(angle));
                            poseStack.mulPose(q);
                        }
                    }
                }
            }
        }
    }
}
