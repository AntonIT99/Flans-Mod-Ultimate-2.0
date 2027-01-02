package com.flansmodultimate.client.particle;

import org.jetbrains.annotations.NotNull;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.core.particles.SimpleParticleType;

public class SmokeBurstParticle extends ParticleBase
{
    /** Ticks until the last frame, which then stays until the end. */
    private static final float LAST_FRAME_AGE = 5F;

    protected SmokeBurstParticle(ClientLevel level, double x, double y, double z, double vx, double vy, double vz, SpriteSet sprites)
    {
        super(level, x, y, z, vx, vy, vz, sprites);
        lifetime = 6;
        gravity = 0.0F;
        quadSize = 5.0F;
        rCol = gCol = bCol = 1.0F;
        mirrorRandomly();
        setFrame(0F, LAST_FRAME_AGE);
    }

    @Override
    public void tick()
    {
        xo = x;
        yo = y;
        zo = z;

        if (age++ >= lifetime)
            remove();

        if (onGround)
            remove();

        updateVisuals(age);
    }

    @Override
    protected void updateVisuals(float visualAge)
    {
        setFrame(visualAge, LAST_FRAME_AGE);
    }

    /** The first frame belongs to the tick it appears in, so the animation runs ahead instead of holding it twice. */
    @Override
    protected float visualAge(float partialTick)
    {
        return age + partialTick;
    }

    @Override
    @NotNull
    public ParticleRenderType getRenderType()
    {
        return LegacyParticleRenderTypes.PREMULTIPLIED;
    }

    public record Provider(SpriteSet sprites) implements ParticleProvider<SimpleParticleType>
    {
        @Override
        public Particle createParticle(@NotNull SimpleParticleType type, @NotNull ClientLevel level, double x, double y, double z, double vx, double vy, double vz)
        {
            return new SmokeBurstParticle(level, x, y, z, vx, vy, vz, sprites);
        }
    }
}
