package com.flansmodultimate.apocalyse.client.render;

import com.flansmodultimate.FlansMod;
import com.flansmodultimate.apocalyse.common.entity.TeleporterEntity;
import com.flansmodultimate.client.render.CustomRenderType;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import org.jetbrains.annotations.NotNull;
import org.joml.Quaternionf;

import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** Draws the 1.12.2 portal: four spheres that swirl through one another, each stretching along its own axes. */
public final class TeleporterRenderer extends EntityRenderer<TeleporterEntity>
{
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(FlansMod.APOCALYPSE_ID, "textures/entity/teleporter.png");
    /** Puts each sphere out of step with the others. */
    private static final int[] PHASES = {145, 167, 324, 541};
    private static final float DIAGONAL = Mth.SQRT_OF_TWO / 2F;

    private final TeleporterModel model = new TeleporterModel();

    public TeleporterRenderer(EntityRendererProvider.Context context)
    {
        super(context);
    }

    @Override
    public void render(@NotNull TeleporterEntity entity, float yaw, float partialTick, @NotNull PoseStack pose, @NotNull MultiBufferSource buffer, int light)
    {
        // Culled, so that a player who has just arrived can see out of the portal.
        VertexConsumer vertices = buffer.getBuffer(CustomRenderType.entityEmissiveAlpha(TEXTURE, true));
        float age = entity.tickCount + partialTick;
        for (int i = 0; i < PHASES.length; i++)
        {
            int opposite = PHASES[(i + 2) % PHASES.length];
            pose.pushPose();
            pose.translate(0F, 0.5F, 0F);
            pose.mulPose(new Quaternionf().rotationAxis(100F * Mth.DEG_TO_RAD * Mth.cos(age * 0.000121F * opposite), DIAGONAL, DIAGONAL, 0F));
            pose.mulPose(new Quaternionf().rotationAxis(100F * Mth.DEG_TO_RAD * Mth.sin(age * 0.000173F * opposite), DIAGONAL, 0F, DIAGONAL));
            pose.scale(stretch(Mth.sin(age * 0.1F + 1.7F * PHASES[i])), stretch(Mth.cos(age * 0.114F + 1.145F + 0.35F * PHASES[(i + 1) % PHASES.length])),
                stretch(Mth.cos(age * 0.121F + 0.7545F - 11F * PHASES[i])));
            model.render(pose, vertices, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
            pose.popPose();
        }
        super.render(entity, yaw, partialTick, pose, buffer, light);
    }

    private static float stretch(float wave)
    {
        return 1F + 0.4F * wave;
    }

    @Override
    public @NotNull ResourceLocation getTextureLocation(@NotNull TeleporterEntity entity)
    {
        return TEXTURE;
    }
}
