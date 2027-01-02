package com.flansmodultimate.client.particle;

import com.flansmodultimate.common.physics.ModPhysics;

import org.jetbrains.annotations.NotNull;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.core.particles.SimpleParticleType;

public class FmMuzzleFlashParticle extends ParticleBase
{
    protected FmMuzzleFlashParticle(ClientLevel level, double x, double y, double z, double vx, double vy, double vz, SpriteSet sprites)
    {
        super(level, x, y, z, vx, vy, vz, sprites);
        
        lifetime = (int)(lifetime * 0.25D);

        gravity = 0.0F;

        xd = vx;
        yd = vy;
        zd = vz;

        rCol = 1.0F;
        gCol = 1.0F;
        bCol = 1.0F;
        alpha = 1.0F;
        
        mirrorRandomly();
        updateVisuals(0F);
    }

    @Override
    public void tick()
    {
        xo = x;
        yo = y;
        zo = z;
        
        xd += random.nextGaussian() * 0.005D;
        yd += random.nextGaussian() * 0.005D;
        zd += random.nextGaussian() * 0.005D;
        
        move(xd, yd, zd);
        
        xd *= ModPhysics.dragRetention(0.5D, level);
        yd *= ModPhysics.dragRetention(0.1D, level);
        zd *= ModPhysics.dragRetention(0.5D, level);

        if (onGround || age++ >= lifetime)
        {
            remove();
        }

        updateVisuals(age);
    }

    @Override
    protected void updateVisuals(float visualAge)
    {
        alpha = 1.0F;
        
        setFrame(frameAt(visualAge / Math.max(1, lifetime)), 3F);
    }

    /** The place in the four stages of the flash: the first two last three tenths of its life, the third two tenths. */
    private static float frameAt(float progress)
    {
        if (progress < 0.6F)
            return progress / 0.3F;
        return Math.min(3F, 2F + (progress - 0.6F) / 0.2F);
    }

    @Override
    protected float visualAge(float partialTick)
    {
        return age + partialTick;
    }

    @Override
    @NotNull
    public Particle scale(float factor)
    {
        // ClientProxy applied multipleParticleScaleBy once in the muzzle-flash
        // branch and once again in its common tail. particleScale was therefore
        // multiplied twice, while setSize was assigned the same value twice.
        quadSize *= factor * factor;
        setSize(0.2F * factor, 0.2F * factor);
        return this;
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
            return new FmMuzzleFlashParticle(level, x, y, z, vx, vy, vz, sprites);
        }
    }
}
