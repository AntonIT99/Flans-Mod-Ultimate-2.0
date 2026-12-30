package com.flansmodultimate.client.render.effects;

import com.flansmodultimate.client.render.CustomRenderType;
import com.flansmodultimate.client.render.EnumRenderPass;
import com.flansmodultimate.client.render.WhiteTexture;
import com.flansmodultimate.common.guns.parts.BladeShape;
import com.flansmodultimate.common.guns.parts.WeaponAssembly;
import com.flansmodultimate.common.types.BladeEffects;
import com.flansmodultimate.platform.render.ShaderPlatform;
import com.flansmodultimate.platform.render.VertexPlatform;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/**
 * Draws the blades that the parts of a weapon make: a see-through shell around a core, both in the colours of the blade's tint. A core too dark to give
 * light is drawn as a solid body, since a glowing one would come out white with a shader pack.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class PartBladeRenderer
{
    /** Corners around a round blade */
    private static final int SEGMENTS = 8;
    private static final float SHELL_ALPHA = 165F / 255F;
    private static final float MODEL_UNIT = 1F / 16F;
    /** A blade shorter than this has a tip that is shorter in proportion. In model units, like all sizes below. */
    private static final float FULL_TIP_LENGTH = 4F;
    private static final float DARK_CORE = 0.25F;

    /** Half width and half depth of a flat blade, how much shorter it is than the whole blade, and how far its lower edge stays behind */
    private static final float[] FLAT_SHELL = {1.02F, 0.24F, 0F, 2.6F};
    private static final float[] FLAT_CORE = {0.78F, 0.13F, 0.7F, 2.2F};
    /** Radii of a round blade at its start, where it begins to narrow and at its end, and how far the last two are from the tip */
    private static final float[] ROUND_SHELL = {0.66F, 0.6F, 0.22F, 1F, 0.2F};
    private static final float[] ROUND_CORE = {0.38F, 0.36F, 0.13F, 1.1F, 0.5F};

    /** Draws one blade in the space of the weapon's model. */
    public static void render(WeaponAssembly.Blade blade, BladeEffects effects, float extension, boolean cull, PoseStack poseStack, MultiBufferSource buffers, int packedLight)
    {
        render(blade, effects.tint(), blade.width() * effects.width(), extension, cull, WhiteTexture.get(), poseStack, buffers, packedLight);
    }

    @SuppressWarnings("java:S107") // Matches the other render helpers, which pass the render state explicitly
    static void render(WeaponAssembly.Blade blade, BladeEffects.Tint tint, float width, float extension, boolean cull, ResourceLocation white, PoseStack poseStack, MultiBufferSource buffers,
        int packedLight)
    {
        poseStack.pushPose();
        BladeEffectRenderer.applyExtension(blade.base(), blade.tip(), extension, poseStack);
        VertexPlatform.mulPose(poseStack, blade.placement());
        poseStack.scale(MODEL_UNIT, MODEL_UNIT, MODEL_UNIT);
        if (width <= 0F)
        {
            poseStack.popPose();
            return;
        }
        // Lengths along the blade are divided by the width again, so that the tip keeps its proportions
        poseStack.scale(width, width, width);
        float length = blade.length() / width;
        boolean flat = blade.shape() == BladeShape.FLAT;
        // The shell writes no depth and comes first, so that the core behind it is drawn over it and keeps its full colour.
        if (!ShaderPlatform.isRenderingShadowPass())
        {
            Pen shell = new Pen(buffers.getBuffer(EnumRenderPass.GLOW_ALPHA_NO_DEPTH_WRITE.getRenderType(white, false, cull)), poseStack.last(), tint.shell(), SHELL_ALPHA,
                LightTexture.FULL_BRIGHT);
            draw(shell, flat, flat ? FLAT_SHELL : ROUND_SHELL, length);
        }
        boolean dark = tint.core().brightness() < DARK_CORE;
        // Shader mods draw everything opaque first, which would put the shell over the core. So the dark core counts as see-through as well, though it is not.
        RenderType coreType = dark ? CustomRenderType.entityTranslucentUnsorted(white, cull) : EnumRenderPass.GLOW_ALPHA.getRenderType(white, false, cull);
        Pen core = new Pen(buffers.getBuffer(coreType), poseStack.last(), tint.core(), 1F, dark ? packedLight : LightTexture.FULL_BRIGHT);
        draw(core, flat, flat ? FLAT_CORE : ROUND_CORE, length);
        poseStack.popPose();
    }

    private static void draw(Pen pen, boolean flat, float[] shape, float length)
    {
        float tipScale = Math.min(1F, length / FULL_TIP_LENGTH);
        if (flat)
            drawFlat(pen, shape[0], shape[1], length - shape[2] * tipScale, shape[3] * tipScale);
        else
            drawRound(pen, new float[]{0F, shape[0], shape[1], shape[2], 0F}, new float[]{0F, 0F, length - shape[3] * tipScale, length - shape[4] * tipScale, length - shape[4] * tipScale});
    }

    /** A body around the upright axis, given by its radius at each of these heights. */
    private static void drawRound(Pen pen, float[] radii, float[] heights)
    {
        for (int ring = 0; ring + 1 < radii.length; ring++)
        {
            float rise = heights[ring + 1] - heights[ring];
            float narrowing = radii[ring] - radii[ring + 1];
            float slope = Mth.sqrt(rise * rise + narrowing * narrowing);
            if (slope <= 0F)
                continue;
            float outward = rise / slope;
            float upward = narrowing / slope;
            for (int i = 0; i < SEGMENTS; i++)
            {
                float angle = Mth.TWO_PI * i / SEGMENTS;
                float nextAngle = Mth.TWO_PI * (i + 1) / SEGMENTS;
                ringVertex(pen, nextAngle, radii[ring], heights[ring], outward, upward);
                ringVertex(pen, angle, radii[ring], heights[ring], outward, upward);
                ringVertex(pen, angle, radii[ring + 1], heights[ring + 1], outward, upward);
                ringVertex(pen, nextAngle, radii[ring + 1], heights[ring + 1], outward, upward);
            }
        }
    }

    private static void ringVertex(Pen pen, float angle, float radius, float height, float outward, float upward)
    {
        float x = Mth.cos(angle);
        float z = Mth.sin(angle);
        pen.vertex(x * radius, height, z * radius, x * outward, upward, z * outward);
    }

    /** A flat box whose top slants down towards negative x. */
    private static void drawFlat(Pen pen, float x, float z, float top, float drop)
    {
        float low = top - drop;
        float slope = Mth.sqrt(drop * drop + 4F * x * x);
        float topX = -drop / slope;
        float topY = 2F * x / slope;
        pen.vertex(-x, 0F, -z, 0F, -1F, 0F);
        pen.vertex(x, 0F, -z, 0F, -1F, 0F);
        pen.vertex(x, 0F, z, 0F, -1F, 0F);
        pen.vertex(-x, 0F, z, 0F, -1F, 0F);

        pen.vertex(-x, low, z, topX, topY, 0F);
        pen.vertex(x, top, z, topX, topY, 0F);
        pen.vertex(x, top, -z, topX, topY, 0F);
        pen.vertex(-x, low, -z, topX, topY, 0F);

        pen.vertex(-x, 0F, z, 0F, 0F, 1F);
        pen.vertex(x, 0F, z, 0F, 0F, 1F);
        pen.vertex(x, top, z, 0F, 0F, 1F);
        pen.vertex(-x, low, z, 0F, 0F, 1F);

        pen.vertex(x, 0F, -z, 0F, 0F, -1F);
        pen.vertex(-x, 0F, -z, 0F, 0F, -1F);
        pen.vertex(-x, low, -z, 0F, 0F, -1F);
        pen.vertex(x, top, -z, 0F, 0F, -1F);

        pen.vertex(x, 0F, z, 1F, 0F, 0F);
        pen.vertex(x, 0F, -z, 1F, 0F, 0F);
        pen.vertex(x, top, -z, 1F, 0F, 0F);
        pen.vertex(x, top, z, 1F, 0F, 0F);

        pen.vertex(-x, 0F, -z, -1F, 0F, 0F);
        pen.vertex(-x, 0F, z, -1F, 0F, 0F);
        pen.vertex(-x, low, z, -1F, 0F, 0F);
        pen.vertex(-x, low, -z, -1F, 0F, 0F);
    }

    /** Everything the vertices of one body share */
    private record Pen(VertexConsumer consumer, PoseStack.Pose pose, BladeEffects.Colour colour, float alpha, int light)
    {
        private void vertex(float x, float y, float z, float normalX, float normalY, float normalZ)
        {
            VertexPlatform.vertex(consumer, pose, x, y, z, colour.red(), colour.green(), colour.blue(), alpha, 0.5F, 0.5F, OverlayTexture.NO_OVERLAY, light, normalX, normalY, normalZ);
        }
    }
}
