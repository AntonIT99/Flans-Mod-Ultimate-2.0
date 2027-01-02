package com.flansmodultimate.platform.client;

import com.flansmodultimate.platform.render.ShaderPlatform;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.culling.Frustum;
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
     */
    // Part of the cross-version platform signature; other loader versions use the parameter.
    @SuppressWarnings("java:S1172")
    public static ParticleOptions entityEffect(boolean ambient, double vx, double vy, double vz)
    {
        return ambient ? ParticleTypes.AMBIENT_ENTITY_EFFECT : ParticleTypes.ENTITY_EFFECT;
    }

    /** Draws all particles of the particle engine, turned and placed by the pose. */
    public static void render(PoseStack pose, LightTexture lightmap, Camera camera, float partialTick, Frustum frustum)
    {
        Minecraft minecraft = Minecraft.getInstance();
        ShaderPlatform.drawAllParticles(minecraft.particleEngine);
        minecraft.particleEngine.render(pose, minecraft.renderBuffers().bufferSource(), lightmap, camera, partialTick, frustum);
    }
}
