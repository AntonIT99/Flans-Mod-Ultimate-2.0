package com.flansmodultimate.client.particle;

import com.mojang.blaze3d.vertex.VertexConsumer;
import org.jetbrains.annotations.NotNull;

import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.*;
import net.minecraft.util.Mth;

public abstract class ParticleBase extends TextureSheetParticle
{
    /** Divisible by every usual number of frames, so that each of them gets its full time. */
    private static final int FRAME_STEPS = 5040;

    protected final SpriteSet sprites;
    protected float scaleMultiplier = 1F;
    /** Turn per tick, for particles without an upright side. */
    protected float spin;
    private boolean mirrored;

    // Mirrors the vanilla particle constructor shape: level, position and velocity.
    @SuppressWarnings("java:S107")
    protected ParticleBase(ClientLevel level, double x, double y, double z, double vx, double vy, double vz, SpriteSet sprites)
    {
        super(level, x, y, z, vx, vy, vz);
        this.sprites = sprites;
    }

    @Override
    @NotNull
    public ParticleRenderType getRenderType()
    {
        return LegacyParticleRenderTypes.TRANSLUCENT;
    }

    @Override
    public void tick()
    {
        xo = x;
        yo = y;
        zo = z;
        oRoll = roll;
        roll += spin;

        if (age++ >= lifetime)
            remove();

        move(xd, yd, zd);

        if (onGround)
            remove();

        // hook for subclasses to do per-tick visuals (scale, alpha, sprite)
        updateVisuals(age);
    }

    @Override
    public Particle scale(float factor)
    {
        // Most legacy layer-3 renderers used a hard-coded quad size and
        // ignored EntityFX.particleScale. multipleParticleScaleBy still
        // changed their collision box, however.
        setSize(0.2F * factor, 0.2F * factor);
        return this;
    }

    protected Particle applyScale(float factor)
    {
        scaleMultiplier *= factor;
        return super.scale(factor);
    }

    /**
     * Sets size, colour, opacity and sprite for an age in ticks. Called every tick and again before every frame with
     * the age in between, so that an effect of a few ticks does not visibly step.
     */
    protected abstract void updateVisuals(float visualAge);

    /** The age drawn this frame. Like the position, it runs from the last tick towards the current one. */
    protected float visualAge(float partialTick)
    {
        return Math.max(0F, age - 1F + partialTick);
    }

    @Override
    public void render(@NotNull VertexConsumer buffer, @NotNull Camera camera, float partialTick)
    {
        updateVisuals(visualAge(partialTick));
        super.render(buffer, camera, partialTick);
    }

    /**
     * The age this particle would have if it lived as long as it was designed to, so that one whose lifetime was changed
     * plays the same fade slower or faster instead of vanishing early.
     */
    protected float naturalAge(float visualAge, int naturalLifetime)
    {
        return visualAge * naturalLifetime / Math.max(1, lifetime);
    }

    /** Shows the sprite of an animation that is at {@code position} out of {@code end}, for any number of frames. */
    protected void setFrame(float position, float end)
    {
        setSprite(sprites.get(Math.round(Mth.clamp(position / end, 0F, 1F) * FRAME_STEPS), FRAME_STEPS));
    }

    /** Starts at a random angle, so that many copies of one sprite do not look alike. */
    protected void turnRandomly(float maxSpin)
    {
        roll = random.nextFloat() * Mth.TWO_PI;
        oRoll = roll;
        spin = (random.nextFloat() - 0.5F) * 2F * maxSpin;
    }

    /** Shows every other particle mirrored, for sprites that are shaded from above and must not turn. */
    protected void mirrorRandomly()
    {
        mirrored = random.nextBoolean();
    }

    @Override
    protected float getU0()
    {
        return mirrored ? super.getU1() : super.getU0();
    }

    @Override
    protected float getU1()
    {
        return mirrored ? super.getU0() : super.getU1();
    }
}
