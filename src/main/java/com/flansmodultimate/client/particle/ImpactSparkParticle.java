package com.flansmodultimate.client.particle;

import com.flansmodultimate.common.guns.ImpactSparks;
import com.mojang.blaze3d.vertex.VertexConsumer;
import org.jetbrains.annotations.NotNull;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * One flying spark of an {@link ImpactSparks} burst. It draws nothing itself: every tick it leaves a short
 * {@link TracerBeamParticle} along the way it moved, which glows in its colour and fades behind it.
 */
public final class ImpactSparkParticle extends Particle
{
    private static final float STREAK_WIDTH = 0.012F;
    /** How far a fresh spark's colour is lifted towards white; it cools to its own colour. */
    private static final float HEAT = 0.25F;

    private final ImpactSparks sparks;

    private ImpactSparkParticle(ClientLevel level, Vec3 position, Vec3 velocity, ImpactSparks sparks)
    {
        super(level, position.x, position.y, position.z);
        this.sparks = sparks;
        setSize(0.02F, 0.02F);
        setParticleSpeed(velocity.x, velocity.y, velocity.z);
        lifetime = 4 + random.nextInt(5);
        gravity = 0.6F;
        friction = 0.86F;
    }

    public static void spawn(Vec3 position, Vec3 velocity, ImpactSparks sparks)
    {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null)
            mc.particleEngine.add(new ImpactSparkParticle(mc.level, position, velocity, sparks));
    }

    @Override
    public void tick()
    {
        super.tick();
        if (!isAlive())
            return;
        float life = 1F - (float) age / (lifetime + 1);
        float heat = HEAT * life;
        TracerBeamParticle.spawn(new Vec3(xo, yo, zo), new Vec3(x, y, z), Mth.lerp(heat, sparks.red(), 1F), Mth.lerp(heat, sparks.green(), 1F), Mth.lerp(heat, sparks.blue(), 1F), life,
            STREAK_WIDTH * sparks.size());
    }

    @Override
    public void render(@NotNull VertexConsumer buffer, @NotNull Camera camera, float partialTicks)
    {
        // The streaks left by tick() are the visible spark
    }

    @Override
    @NotNull
    public ParticleRenderType getRenderType()
    {
        return ParticleRenderType.NO_RENDER;
    }
}
