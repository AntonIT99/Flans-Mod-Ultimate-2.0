package com.flansmodultimate.platform.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Matrix4fStack;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;

/** Version boundary for particle options whose shape changed and for drawing particles. Client-only. */
public final class ParticlePlatform
{
    private ParticlePlatform()
    {}

    /**
     * The legacy {@code mobSpell}/{@code mobSpellAmbient} particle, coloured by the spawn velocity as in 1.20.1,
     * whose providers read the colour from the velocity. The ambient variant is drawn at 15% opacity.
     * Each channel is converted like the 1.20.1 float vertex colour, {@code (int)(v * 255)} truncated to a byte.
     */
    // Part of the cross-version platform signature; other loader versions use the parameter.
    @SuppressWarnings("java:S1172")
    public static ParticleOptions entityEffect(boolean ambient, double vx, double vy, double vz)
    {
        int argb = channel(ambient ? 0.15F : 1F) << 24 | channel((float) vx) << 16 | channel((float) vy) << 8 | channel((float) vz);
        return ColorParticleOption.create(ParticleTypes.ENTITY_EFFECT, argb);
    }

    private static int channel(float value)
    {
        return (int) (value * 255F) & 0xFF;
    }

    /** Draws all particles of the particle engine, turned and placed by the pose. */
    public static void render(PoseStack pose, LightTexture lightmap, Camera camera, float partialTick, Frustum frustum)
    {
        Matrix4fStack modelView = RenderSystem.getModelViewStack();
        modelView.pushMatrix();
        modelView.mul(pose.last().pose());
        RenderSystem.applyModelViewMatrix();
        try
        {
            Minecraft.getInstance().particleEngine.render(lightmap, camera, partialTick, frustum, type -> true);
        }
        finally
        {
            modelView.popMatrix();
            RenderSystem.applyModelViewMatrix();
        }
    }
}
