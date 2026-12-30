package com.flansmodultimate.common.types;

import com.flansmodultimate.common.guns.ImpactSparks;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.util.Mth;

import static com.flansmodultimate.util.TypeReaderUtils.readFloatValues;
import static com.flansmodultimate.util.TypeReaderUtils.readValue;

/**
 * Cosmetic effects of an energy blade, a powered sword or any other weapon with a blade: how it extends when switched
 * on, the light and the lightning around it, the trail of its swings and the sparks of its hits. Everything is off by
 * default. The glow, the lightning, the trail and the extending need the blade's ends from the weapon's model or its parts.
 * The tint colours a blade that a part makes, and the width makes it thinner or thicker than usual; a blade in the weapon's own model has both from there.
 */
public record BladeEffects(int toggleOnTicks, int toggleOffTicks, Glow glow, Lightning lightning, Trail trail, ImpactSparks sparks, int heldLight, Tint tint,
    float width)
{
    public static final BladeEffects NONE = new BladeEffects(0, 0, Glow.NONE, Lightning.NONE, Trail.NONE, ImpactSparks.DEFAULT, 0, Tint.NONE, 1F);

    private static final String KEY_FLICKER = "BladeFlicker";
    private static final String KEY_HELD_LIGHT = "HeldLight";
    private static final String KEY_LIGHTNING = "BladeLightning";
    private static final String KEY_LIGHTNING_SIZE = "BladeLightningSize";
    private static final String KEY_WIDTH = "BladeWidth";
    private static final int MAX_TOGGLE_TICKS = 200;
    private static final float COLOUR_BYTE = 255F;
    private static final int MAX_LIGHT = 15;
    private static final float MAX_WIDTH = 4F;
    private static final float[] WHITE = {1F, 1F, 1F};

    public BladeEffects
    {
        toggleOnTicks = Mth.clamp(toggleOnTicks, 0, MAX_TOGGLE_TICKS);
        toggleOffTicks = Mth.clamp(toggleOffTicks, 0, MAX_TOGGLE_TICKS);
        heldLight = Mth.clamp(heldLight, 0, MAX_LIGHT);
        width = Limits.finite(width, MAX_WIDTH);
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

    /** A colour in fractions from 0 to 1. */
    public record Colour(float red, float green, float blue)
    {
        public static final Colour WHITE = new Colour(1F, 1F, 1F);

        public Colour
        {
            red = Limits.finite(red, 1F);
            green = Limits.finite(green, 1F);
            blue = Limits.finite(blue, 1F);
        }

        private static Colour of(float[] values, float scale)
        {
            return new Colour(values[0] / scale, values[1] / scale, values[2] / scale);
        }

        /** The largest of the three parts, which tells how much light the colour gives. */
        public float brightness()
        {
            return Math.max(red, Math.max(green, blue));
        }

        /** Dark for a light colour and light for a dark one. */
        private Colour inverted()
        {
            return new Colour(1F - red, 1F - green, 1F - blue);
        }
    }

    /** Colours of a blade that a part makes: of the shell and of the core inside. */
    public record Tint(Colour shell, Colour core)
    {
        public static final Tint NONE = new Tint(Colour.WHITE, Colour.WHITE);
    }

    /**
     * What a part such as a crystal or a lens changes about the blade of the weapon it sits in. What it does not name, null here, stays as the weapon and the
     * parts before this one have it; the sizes of glow, trail and sparks always do.
     */
    public record Overlay(@Nullable Colour glow, @Nullable Colour lightning, @Nullable Colour trail, @Nullable Colour sparks, @Nullable Colour shell, @Nullable Colour core,
        @Nullable Float flicker, @Nullable Integer heldLight, @Nullable Integer arcs, @Nullable Float arcSize, @Nullable Float width, boolean invertedCore)
    {
        public static final Overlay NONE = new Overlay(null, null, null, null, null, null, null, null, null, null, null, false);

        /** Everything around the blade has the colour of its glow unless the part names another one. */
        static Overlay read(TypeFile file)
        {
            Colour glow = readColour("BladeGlowColor", 1F, null, file);
            return new Overlay(glow, readColour("BladeLightningColor", 1F, glow, file), readColour("BladeTrailColor", 1F, glow, file), readColour("MeleeSparkColor", 1F, glow, file),
                readColour("BladeColor", COLOUR_BYTE, null, file), readColour("BladeCoreColor", COLOUR_BYTE, null, file),
                readNumber(KEY_FLICKER, file), readCount(KEY_HELD_LIGHT, file), readCount(KEY_LIGHTNING, file), readNumber(KEY_LIGHTNING_SIZE, file), readNumber(KEY_WIDTH, file), readValue("InvertBladeCore", false, file));
        }

        @Nullable
        private static Float readNumber(String key, TypeFile file)
        {
            return file.hasConfigLine(key) ? readValue(key, 0F, file) : null;
        }

        @Nullable
        private static Integer readCount(String key, TypeFile file)
        {
            return file.hasConfigLine(key) ? readValue(key, 0, file) : null;
        }

        private static <T> T either(@Nullable T own, T other)
        {
            return own != null ? own : other;
        }

        public BladeEffects applyTo(BladeEffects weapon)
        {
            if (equals(NONE))
                return weapon;
            Colour newCore = either(core, weapon.tint.core);
            Glow oldGlow = weapon.glow;
            Colour newGlow = either(glow, new Colour(oldGlow.red, oldGlow.green, oldGlow.blue));
            Lightning oldArcs = weapon.lightning;
            Colour newArcs = either(lightning, new Colour(oldArcs.red, oldArcs.green, oldArcs.blue));
            Lightning bolts = new Lightning(newArcs.red, newArcs.green, newArcs.blue, either(arcs, oldArcs.arcs), either(arcSize, oldArcs.size));
            Trail streak = trail == null ? weapon.trail : new Trail(trail.red, trail.green, trail.blue, weapon.trail.ticks);
            ImpactSparks spray = sparks == null ? weapon.sparks : new ImpactSparks(weapon.sparks.count(), sparks.red, sparks.green, sparks.blue, weapon.sparks.size());
            return new BladeEffects(weapon.toggleOnTicks, weapon.toggleOffTicks, new Glow(newGlow.red, newGlow.green, newGlow.blue, oldGlow.size, either(flicker, oldGlow.flicker)), bolts,
                streak, spray, either(heldLight, weapon.heldLight), new Tint(either(shell, weapon.tint.shell), invertedCore ? newCore.inverted() : newCore), either(width, weapon.width));
        }

        private static Colour readTint(String key, TypeFile file)
        {
            Colour colour = readColour(key, COLOUR_BYTE, null, file);
            return colour == null ? Colour.WHITE : colour;
        }

        @Nullable
        private static Colour readColour(String key, float scale, @Nullable Colour fallback, TypeFile file)
        {
            return readFloatValues(key, file, 3).filter(values -> values.length >= 3).map(values -> Colour.of(values, scale)).orElse(fallback);
        }
    }

    public static BladeEffects read(TypeFile file)
    {
        float[] glowColour = readColour("BladeGlowColor", WHITE, file);
        Glow glow = new Glow(glowColour[0], glowColour[1], glowColour[2], readValue("BladeGlowSize", NONE.glow.size, file), readValue(KEY_FLICKER, NONE.glow.flicker, file));
        float[] lightningColour = readColour("BladeLightningColor", glowColour, file);
        Lightning lightning = new Lightning(lightningColour[0], lightningColour[1], lightningColour[2], readValue(KEY_LIGHTNING, NONE.lightning.arcs, file),
            readValue(KEY_LIGHTNING_SIZE, NONE.lightning.size, file));
        float[] trailColour = readColour("BladeTrailColor", glowColour, file);
        Trail trail = new Trail(trailColour[0], trailColour[1], trailColour[2], readValue("BladeTrailTime", NONE.trail.ticks, file));
        return new BladeEffects(readValue("ToggleOnTime", NONE.toggleOnTicks, file), readValue("ToggleOffTime", NONE.toggleOffTicks, file), glow, lightning, trail, ImpactSparks.read(file, "MeleeSpark"),
            readValue(KEY_HELD_LIGHT, NONE.heldLight, file), new Tint(Overlay.readTint("BladeColor", file), Overlay.readTint("BladeCoreColor", file)),
            readValue(KEY_WIDTH, NONE.width, file));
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
