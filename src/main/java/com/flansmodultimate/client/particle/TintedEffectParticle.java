package com.flansmodultimate.client.particle;

import org.jetbrains.annotations.NotNull;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.*;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.Mth;

/**
 * Small ambient effects drawn from white sprites, so that a content pack can name their colour
 * ({@code flansmod.glint_3060ff}). {@link ParticleHelper} applies it after creation; without one they keep the
 * colour of their style.
 */
public final class TintedEffectParticle extends ParticleBase
{
    /** Ticks an arc keeps its shape before it jumps to another one. */
    private static final int ARC_JUMP_TICKS = 2;

    private final Style style;
    private final float baseSize;

    // Mirrors the vanilla particle constructor shape: level, position and velocity.
    @SuppressWarnings("java:S107")
    private TintedEffectParticle(ClientLevel level, double x, double y, double z, double vx, double vy, double vz, SpriteSet sprites, Style style)
    {
        super(level, x, y, z, vx, vy, vz, sprites);
        this.style = style;
        // Set here because the constructor above adds a random throw, which would tear an emitter's column apart
        xd = vx;
        yd = vy;
        zd = vz;
        // They appear inside or against the block that gives them off
        hasPhysics = false;
        gravity = 0F;
        baseSize = Mth.lerp(random.nextFloat(), style.minSize, style.maxSize);
        lifetime = style.minLifetime + random.nextInt(style.maxLifetime - style.minLifetime + 1);
        setColor(((style.colour >> 16) & 0xFF) / 255F, ((style.colour >> 8) & 0xFF) / 255F, (style.colour & 0xFF) / 255F);
        if (style != Style.GLINT)
            turnRandomly(style.spin);
        else
            spin = (random.nextFloat() - 0.5F) * style.spin;
        pickSprite(sprites);
        updateVisuals(0F);
    }

    @Override
    public void tick()
    {
        xd *= style.drag;
        yd *= style.drag;
        zd *= style.drag;
        super.tick();
        if (style == Style.ARC && age % ARC_JUMP_TICKS == 0)
        {
            turnRandomly(0F);
            pickSprite(sprites);
        }
    }

    @Override
    protected void updateVisuals(float visualAge)
    {
        float progress = Mth.clamp(visualAge / Math.max(1, lifetime), 0F, 1F);
        float swell = Mth.sin(progress * Mth.PI);
        switch (style)
        {
            case GLINT ->
            {
                quadSize = scaleMultiplier * baseSize * swell;
                alpha = Math.min(1F, swell * 1.5F);
            }
            case MIST ->
            {
                quadSize = scaleMultiplier * baseSize * (0.7F + 0.6F * progress);
                alpha = 0.6F * swell;
            }
            case ARC ->
            {
                quadSize = scaleMultiplier * baseSize;
                alpha = 1F - 0.6F * progress;
            }
        }
    }

    @Override
    protected int getLightColor(float partialTick)
    {
        return style == Style.MIST ? super.getLightColor(partialTick) : LightTexture.FULL_BRIGHT;
    }

    public enum Style
    {
        /** A sparkle that flares up and dies, for crystals and polished or enchanted things. */
        GLINT(0xFFFFFF, 0.07F, 0.15F, 12, 22, 0.95F, 0.06F),
        /** A soft wisp that spreads and thins out: cold vapour, damp air or a dark aura. */
        MIST(0xEEF3F8, 0.16F, 0.3F, 34, 56, 0.94F, 0.02F),
        /** A short electric discharge that jumps between shapes. */
        ARC(0xA8C4FF, 0.16F, 0.3F, 4, 8, 0.8F, 0F);

        private final int colour;
        private final float minSize;
        private final float maxSize;
        private final int minLifetime;
        private final int maxLifetime;
        private final float drag;
        private final float spin;

        Style(int colour, float minSize, float maxSize, int minLifetime, int maxLifetime, float drag, float spin)
        {
            this.colour = colour;
            this.minSize = minSize;
            this.maxSize = maxSize;
            this.minLifetime = minLifetime;
            this.maxLifetime = maxLifetime;
            this.drag = drag;
            this.spin = spin;
        }
    }

    public record Provider(SpriteSet sprites, Style style) implements ParticleProvider<SimpleParticleType>
    {
        @Override
        public Particle createParticle(@NotNull SimpleParticleType type, @NotNull ClientLevel level, double x, double y, double z, double vx, double vy, double vz)
        {
            return new TintedEffectParticle(level, x, y, z, vx, vy, vz, sprites, style);
        }
    }
}
