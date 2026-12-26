package com.flansmodultimate.common.types;

import com.flansmodultimate.common.guns.ImpactSparks;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.util.Mth;

import static com.flansmodultimate.util.TypeReaderUtils.readFloatValues;
import static com.flansmodultimate.util.TypeReaderUtils.readValue;

/**
 * Cosmetic effects of an energy blade, a powered sword or any other weapon with a blade: how it extends when switched
 * on, the light around it, the trail of its swings and the sparks of its hits. Everything is off by default. The glow,
 * the trail and the extending need the blade's ends from the weapon's model.
 */
public record BladeEffects(int toggleOnTicks, int toggleOffTicks, Glow glow, Trail trail, ImpactSparks sparks, int heldLight)
{
    public static final BladeEffects NONE = new BladeEffects(0, 0, Glow.NONE, Trail.NONE, ImpactSparks.DEFAULT, 0);

    private static final int MAX_TOGGLE_TICKS = 200;
    private static final int MAX_LIGHT = 15;

    public BladeEffects
    {
        toggleOnTicks = Mth.clamp(toggleOnTicks, 0, MAX_TOGGLE_TICKS);
        toggleOffTicks = Mth.clamp(toggleOffTicks, 0, MAX_TOGGLE_TICKS);
        heldLight = Mth.clamp(heldLight, 0, MAX_LIGHT);
    }

    /** Light around the blade. The size is its radius in model units; the flicker is the share of the light that comes and goes. */
    public record Glow(float red, float green, float blue, float size, float flicker)
    {
        public static final Glow NONE = new Glow(1F, 1F, 1F, 0F, 0F);
        private static final float MAX_SIZE = 64F;

        public Glow
        {
            red = Limits.finite(red, 1F);
            green = Limits.finite(green, 1F);
            blue = Limits.finite(blue, 1F);
            size = Limits.finite(size, MAX_SIZE);
            flicker = Limits.finite(flicker, 1F);
        }

        public boolean visible()
        {
            return size > 0F;
        }
    }

    /** Streak behind a swung blade, fading out over this many ticks. */
    public record Trail(float red, float green, float blue, float ticks)
    {
        public static final Trail NONE = new Trail(1F, 1F, 1F, 0F);
        private static final float MAX_TICKS = 40F;

        public Trail
        {
            red = Limits.finite(red, 1F);
            green = Limits.finite(green, 1F);
            blue = Limits.finite(blue, 1F);
            ticks = Limits.finite(ticks, MAX_TICKS);
        }

        public boolean visible()
        {
            return ticks > 0F;
        }
    }

    public static BladeEffects read(TypeFile file)
    {
        float[] glowColour = readColour("BladeGlowColor", new float[]{1F, 1F, 1F}, file);
        Glow glow = new Glow(glowColour[0], glowColour[1], glowColour[2], readValue("BladeGlowSize", NONE.glow.size, file), readValue("BladeFlicker", NONE.glow.flicker, file));
        float[] trailColour = readColour("BladeTrailColor", glowColour, file);
        Trail trail = new Trail(trailColour[0], trailColour[1], trailColour[2], readValue("BladeTrailTime", NONE.trail.ticks, file));
        return new BladeEffects(readValue("ToggleOnTime", NONE.toggleOnTicks, file), readValue("ToggleOffTime", NONE.toggleOffTicks, file), glow, trail, ImpactSparks.read(file, "MeleeSpark"),
            readValue("HeldLight", NONE.heldLight, file));
    }

    private static float[] readColour(String key, float[] fallback, TypeFile file)
    {
        return readFloatValues(key, file, 3).filter(values -> values.length >= 3).orElse(fallback);
    }

    @NoArgsConstructor(access = AccessLevel.PRIVATE)
    private static final class Limits
    {
        private static float finite(float value, float max)
        {
            return Float.isFinite(value) ? Mth.clamp(value, 0F, max) : 0F;
        }
    }
}
