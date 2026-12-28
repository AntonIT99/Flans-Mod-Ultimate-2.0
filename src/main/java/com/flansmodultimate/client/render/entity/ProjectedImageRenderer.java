package com.flansmodultimate.client.render.entity;

import com.flansmodultimate.client.abilities.ImageFigure;
import com.flansmodultimate.common.entity.ProjectedImage;
import com.mojang.blaze3d.vertex.PoseStack;
import org.jetbrains.annotations.NotNull;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;

/** Draws an image as the one it shows, with the renderer they have themselves. */
public class ProjectedImageRenderer extends EntityRenderer<ProjectedImage>
{
    private static final ResourceLocation EMPTY = ResourceLocation.withDefaultNamespace("textures/misc/white.png");

    public ProjectedImageRenderer(EntityRendererProvider.Context context)
    {
        super(context);
    }

    @Override
    public void render(@NotNull ProjectedImage image, float yaw, float partialTick, @NotNull PoseStack poseStack, @NotNull MultiBufferSource buffers, int light)
    {
        ImageFigure.render(image, partialTick, poseStack, buffers, light);
    }

    @Override
    @NotNull
    public ResourceLocation getTextureLocation(@NotNull ProjectedImage image)
    {
        return EMPTY;
    }
}
