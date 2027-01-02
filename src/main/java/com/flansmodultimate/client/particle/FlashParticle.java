package com.flansmodultimate.client.particle;

import org.jetbrains.annotations.NotNull;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.core.particles.SimpleParticleType;

public class FlashParticle extends ParticleBase
{
    /** Ticks until the last frame, which then stays until the end. */
    private static final float LAST_FRAME_AGE = 5F;

    protected FlashParticle(ClientLevel level, double x, double y, double z, double vx, double vy, double vz, SpriteSet sprites)
    {
        super(level, x, y, z, vx, vy, vz, sprites);

        lifetime = 6;

        gravity = 0.0F;

        xd = vx;
        yd = vy;
        zd = vz;

        quadSize = 1.0F;

        rCol = 1.0F;
        gCol = 1.0F;
        bCol = 1.0F;
        alpha = 1.0F;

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
        quadSize = scaleMultiplier;
        alpha = 1.0F;

        setFrame(visualAge, LAST_FRAME_AGE);
    }

    /** The first frame belongs to the tick it appears in, so the animation runs ahead instead of holding it twice. */
    @Override
    protected float visualAge(float partialTick)
    {
        return age + partialTick;
    }

    @Override
    public Particle scale(float factor)
    {
        // The flash draws itself at scaleMultiplier every tick, so a requested size has to go
        // through applyScale rather than ParticleBase's bounding-box-only scale.
        return applyScale(factor);
    }

    @Override
    public int getLightColor(float partialTick)
    {
        return 0xF000F0;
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
            return new FlashParticle(level, x, y, z, vx, vy, vz, sprites);
        }
    }
}
