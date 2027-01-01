package com.flansmodultimate.common.types;

import org.jetbrains.annotations.Nullable;

import net.minecraft.util.Mth;

import static com.flansmodultimate.util.TypeReaderUtils.*;

/** Colour in which something lights up its surroundings, as fractions from 0 to 1. Purely cosmetic. */
public record LightColour(float red, float green, float blue)
{
    /** Keeps the light as white as Minecraft's own. */
    public static final LightColour NONE = new LightColour(0F, 0F, 0F);

    private static final String KEY = "LightColor";
    private static final String BRITISH_KEY = "LightColour";

    public LightColour
    {
        red = unit(red);
        green = unit(green);
        blue = unit(blue);
    }

    /** Reads {@code LightColor <r> <g> <b>} or {@code LightColor None}; {@code null} if the definition leaves the colour open. */
    @Nullable
    static LightColour read(TypeFile file)
    {
        String key = file.hasConfigLine(KEY) ? KEY : BRITISH_KEY;
        if ("None".equalsIgnoreCase(readValues(key, "", file).trim()))
            return NONE;
        return readFloatValues(key, file, 3).map(values -> new LightColour(values[0], values[1], values[2])).orElse(null);
    }

    public boolean visible()
    {
        return red > 0F || green > 0F || blue > 0F;
    }

    private static float unit(float value)
    {
        return Float.isFinite(value) ? Mth.clamp(value, 0F, 1F) : 0F;
    }
}
