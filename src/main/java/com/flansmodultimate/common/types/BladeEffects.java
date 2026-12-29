package com.flansmodultimate.common.types;

import com.flansmodultimate.common.guns.ImpactSparks;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.util.Mth;

import static com.flansmodultimate.util.TypeReaderUtils.readFloatValues;
import static com.flansmodultimate.util.TypeReaderUtils.readValue;

/**
 * Cosmetic effects of an energy blade, a powered sword or any other weapon with a blade: how it extends when switched
 * on, the light and the lightning around it, the trail of its swings and the sparks of its hits. Everything is off by
 * default. The glow, the lightning, the trail and the extending need the blade's ends from the weapon's model.
 */
public record BladeEffects(int toggleOnTicks, int toggleOffTicks, Glow glow, Lightning lightning, Trail trail, ImpactSparks sparks, int heldLight)
{
    public static final BladeEffects NONE = new BladeEffects(0, 0, Glow.NONE, Lightning.NONE, Trail.NONE, ImpactSparks.DEFAULT, 0);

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

    /** Whether anything is drawn around the held weapon. */
    public boolean visible()
    {
        return glow.visible() || lightning.visible() || trail.visible();
    }

    /** Arcs of lightning that writhe along the blade. The size is how far they reach from its middle, in model units. */
    public record Lightning(float red, float green, float blue, int arcs, float size)
    {
        public static final Lightning NONE = new Lightning(1F, 1F, 1F, 0, 1.5F);
        private static final int MAX_ARCS = 12;
        private static final float MAX_SIZE = 32F;

        public Lightning
        {
            red = Limits.finite(red, 1F);
            green = Limits.finite(green, 1F);
            blue = Limits.finite(blue, 1F);
            arcs = Mth.clamp(arcs, 0, MAX_ARCS);
            size = Limits.finite(size, MAX_SIZE);
        }

        public boolean visible()
        {
            return arcs > 0 && size > 0F;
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
        float[] lightningColour = readColour("BladeLightningColor", glowColour, file);
        Lightning lightning = new Lightning(lightningColour[0], lightningColour[1], lightningColour[2], readValue("BladeLightning", NONE.lightning.arcs, file),
            readValue("BladeLightningSize", NONE.lightning.size, file));
        float[] trailColour = readColour("BladeTrailColor", glowColour, file);
        Trail trail = new Trail(trailColour[0], trailColour[1], trailColour[2], readValue("BladeTrailTime", NONE.trail.ticks, file));
        return new BladeEffects(readValue("ToggleOnTime", NONE.toggleOnTicks, file), readValue("ToggleOffTime", NONE.toggleOffTicks, file), glow, lightning, trail, ImpactSparks.read(file, "MeleeSpark"),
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
