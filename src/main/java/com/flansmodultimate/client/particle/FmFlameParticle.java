package com.flansmodultimate.client.particle;

import com.flansmodultimate.FlansModParticles;

import org.jetbrains.annotations.NotNull;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.Mth;

public class FmFlameParticle extends ParticleBase
{
    private static final int NATURAL_LIFETIME = 6;

    protected FmFlameParticle(ClientLevel level, double x, double y, double z, double vx, double vy, double vz, SpriteSet sprites)
    {
        super(level, x, y, z, vx, vy, vz, sprites);
        
        lifetime = NATURAL_LIFETIME;
        
        gravity = 0.0F;

        xd = vx;
        yd = vy;
        zd = vz;
        
        quadSize = 0.6F;
        
        rCol = 1.0F;
        gCol = 1.0F;
        bCol = 1.0F;
        alpha = 1.0F;
        
        setSpriteFromAge(sprites);

        turnRandomly(0.05F);
        ParticleHelper.spawnSubParticle(FlansModParticles.fmSmokeParticle.get(), x, y, z);
    }

    @Override
    protected void updateVisuals(float visualAge)
    {
        float natural = naturalAge(visualAge, NATURAL_LIFETIME);
        float scale = 0.6F - natural * 0.1F;
        quadSize = scaleMultiplier * Math.max(scale, 0.0F);
        
        float gb = Mth.clamp(1.0F - natural * 0.2F, 0.0F, 1.0F);
        rCol = 1.0F;
        gCol = gb;
        bCol = gb;

        alpha = Mth.clamp(1.0F - natural * 0.1F, 0.0F, 1.0F);

        setFrame(natural, NATURAL_LIFETIME);
    }

    @Override
    public int getLightColor(float partialTick)
    {
        return 0xF000F0;
    }

    public record Provider(SpriteSet sprites) implements ParticleProvider<SimpleParticleType>
    {
        @Override
        public Particle createParticle(@NotNull SimpleParticleType type, @NotNull ClientLevel level, double x, double y, double z, double vx, double vy, double vz)
        {
            return new FmFlameParticle(level, x, y, z, vx, vy, vz, sprites);
        }
    }
}
