package com.flansmodultimate.common.species;

import com.flansmodultimate.api.entity.HumanoidBody;
import com.flansmodultimate.common.raytracing.EnumHitboxType;
import com.flansmodultimate.common.types.TypeFile;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static com.flansmodultimate.util.TypeReaderUtils.logError;
import static com.flansmodultimate.util.TypeReaderUtils.readValuesInLines;

/**
 * One box of a body with a shape of its own, in the pixels of its model: X towards the left hand, Y down with the feet at
 * {@value #FEET}, Z towards the back. A head box turns with the head, every other one with the body.
 */
public record SpeciesHitbox(EnumHitboxType part, float x, float y, float z, float width, float height, float depth)
{
    public static final String KEY = "BodyHitbox";
    /** Where the feet are in the pixels of a model. */
    public static final float FEET = 24F;
    private static final float BLOCKS_PER_PIXEL = HumanoidBody.PLAYER_SCALE / 16F;
    private static final int VALUES = 7;

    /** The box of a body that is larger or smaller as a whole; the feet stay on the ground. */
    public SpeciesHitbox resize(float factor)
    {
        return new SpeciesHitbox(part, x * factor, FEET - (FEET - y) * factor, z * factor, width * factor, height * factor, depth * factor);
    }

    /** How far above the feet the box reaches, in blocks. */
    public float top()
    {
        return (FEET - y) * BLOCKS_PER_PIXEL;
    }

    /** How far from the middle of the body the box reaches, in blocks. */
    public float reach()
    {
        double sideways = Math.max(Math.abs(x), Math.abs(x + width));
        double lengthways = Math.max(Math.abs(z), Math.abs(z + depth));
        return (float) Math.hypot(sideways, lengthways) * BLOCKS_PER_PIXEL;
    }

    /** Reads every {@code BodyHitbox <part> <x> <y> <z> <width> <height> <depth>} line; one that cannot be read is reported and left out. */
    public static List<SpeciesHitbox> read(TypeFile file)
    {
        List<SpeciesHitbox> boxes = new ArrayList<>();
        for (String[] values : readValuesInLines(KEY, file).orElse(List.of()))
        {
            SpeciesHitbox box = parse(values);
            if (box == null)
                logError(KEY + " needs Head, Body, Legs, LeftArm or RightArm, then x, y, z and a positive width, height and depth; ignoring '" + String.join(" ", values) + "'", file);
            else
                boxes.add(box);
        }
        return List.copyOf(boxes);
    }

    @Nullable
    static SpeciesHitbox parse(String[] values)
    {
        if (values.length < VALUES)
            return null;
        EnumHitboxType part = part(values[0]);
        if (part == null)
            return null;
        float[] numbers = new float[VALUES - 1];
        try
        {
            for (int i = 0; i < numbers.length; i++)
                numbers[i] = Float.parseFloat(values[i + 1]);
        }
        catch (NumberFormatException exception)
        {
            return null;
        }
        for (float number : numbers)
            if (!Float.isFinite(number))
                return null;
        if (numbers[3] <= 0F || numbers[4] <= 0F || numbers[5] <= 0F)
            return null;
        return new SpeciesHitbox(part, numbers[0], numbers[1], numbers[2], numbers[3], numbers[4], numbers[5]);
    }

    @Nullable
    private static EnumHitboxType part(String name)
    {
        return switch (name.toLowerCase(Locale.ROOT))
        {
            case "head" -> EnumHitboxType.HEAD;
            case "body" -> EnumHitboxType.BODY;
            case "legs" -> EnumHitboxType.LEGS;
            case "leftarm" -> EnumHitboxType.LEFTARM;
            case "rightarm" -> EnumHitboxType.RIGHTARM;
            default -> null;
        };
    }
}
