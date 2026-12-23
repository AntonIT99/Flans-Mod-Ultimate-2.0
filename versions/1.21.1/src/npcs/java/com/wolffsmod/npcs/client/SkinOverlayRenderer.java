package com.wolffsmod.npcs.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.wolffsmod.npcs.model.SkinOverlay;
import com.wolffsmod.npcs.model.SkinOverlays;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import noppes.npcs.entity.EntityNPCInterface;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;

/** Draws an NPC's overlay layers on its model, after Custom NPCs' own overlay. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class SkinOverlayRenderer
{
    private static final float PIXEL = 1F / 16F;

    public static <T extends EntityNPCInterface> void render(PoseStack pose, MultiBufferSource buffers, int light, T npc, EntityModel<T> model, float ageInTicks)
    {
        if (npc.display == null)
            return;
        for (SkinOverlay layer : SkinOverlays.of(npc.display).layers())
        {
            ResourceLocation texture = layer.textureLocation();
            if (texture == null || layer.getOpacity() == 0)
                continue;
            VertexConsumer buffer = buffers.getBuffer(layer.isGlowing() ? RenderType.eyes(texture) : RenderType.entityTranslucent(texture));
            float seconds = ageInTicks / 20F;
            float scaleU = 100F / layer.getTextureScaleX();
            float scaleV = 100F / layer.getTextureScaleY();
            float offsetU = SkinOverlay.scrolled(layer.getScrollX(), seconds);
            float offsetV = SkinOverlay.scrolled(layer.getScrollY(), seconds);
            if (scaleU != 1F || scaleV != 1F || offsetU != 0F || offsetV != 0F)
                buffer = new UvTransform(buffer, scaleU, scaleV, offsetU, offsetV);
            float opacity = layer.getOpacity() / 100F;
            // A glowing layer is added to what is below it, which ignores alpha, so its opacity dims its colour instead.
            float brightness = layer.isGlowing() ? opacity : 1F;
            int color = layer.getColor();
            pose.pushPose();
            pose.translate(layer.getOffsetX() * PIXEL, layer.getOffsetY() * PIXEL, layer.getOffsetZ() * PIXEL);
            float size = layer.getSize() / 100F;
            pose.scale(size, size, size);
            model.renderToBuffer(pose, buffer, light, LivingEntityRenderer.getOverlayCoords(npc, 0F), FastColor.ARGB32.colorFromFloat(layer.isGlowing() ? 1F : opacity,
                (color >> 16 & 0xFF) / 255F * brightness, (color >> 8 & 0xFF) / 255F * brightness, (color & 0xFF) / 255F * brightness));
            pose.popPose();
        }
    }

    /** Scales and moves the texture coordinates of the vertices it passes on, which repeats or scrolls the texture. */
    private record UvTransform(VertexConsumer delegate, float scaleU, float scaleV, float offsetU, float offsetV) implements VertexConsumer
    {
        @Override
        public VertexConsumer addVertex(float x, float y, float z)
        {
            delegate.addVertex(x, y, z);
            return this;
        }

        @Override
        public VertexConsumer setColor(int red, int green, int blue, int alpha)
        {
            delegate.setColor(red, green, blue, alpha);
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v)
        {
            delegate.setUv(u * scaleU + offsetU, v * scaleV + offsetV);
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v)
        {
            delegate.setUv1(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v)
        {
            delegate.setUv2(u, v);
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z)
        {
            delegate.setNormal(x, y, z);
            return this;
        }

        // Buffers take whole vertices this way, past the methods above.
        @Override
        @SuppressWarnings("java:S107") // Minecraft's signature.
        public void addVertex(float x, float y, float z, int color, float u, float v, int overlay, int light, float normalX, float normalY, float normalZ)
        {
            delegate.addVertex(x, y, z, color, u * scaleU + offsetU, v * scaleV + offsetV, overlay, light, normalX, normalY, normalZ);
        }
    }
}
