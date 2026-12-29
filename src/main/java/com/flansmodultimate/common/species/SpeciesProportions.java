package com.flansmodultimate.common.species;

import com.flansmodultimate.api.entity.HumanoidBody;
import com.flansmodultimate.api.entity.HumanoidBody.Part;
import com.flansmodultimate.common.types.TypeFile;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.BinaryOperator;

import static com.flansmodultimate.util.TypeReaderUtils.logError;
import static com.flansmodultimate.util.TypeReaderUtils.readValuesInLines;

/**
 * How the parts of a humanoid body differ from those of the player model. The model, the armor on it and the hit boxes all
 * follow them.
 */
public record SpeciesProportions(Part head, Part body, Part rightArm, Part leftArm, Part rightLeg, Part leftLeg)
{
    public static final SpeciesProportions STANDARD = new SpeciesProportions(Part.STANDARD, Part.STANDARD, Part.STANDARD, Part.STANDARD, Part.STANDARD, Part.STANDARD);

    private static final String SCALE_KEY = "PartScale";
    private static final String OFFSET_KEY = "PartOffset";
    /** The parts as definitions name them, in the order of the components. */
    private static final List<String> NAMES = List.of("head", "body", "rightarm", "leftarm", "rightleg", "leftleg");
    private static final int VALUES = 4;
    private static final float MAX_SCALE = 8F;
    private static final float MAX_OFFSET = 64F;

    private static final float BLOCKS_PER_PIXEL = HumanoidBody.PLAYER_SCALE / 16F;
    private static final float HEAD_HEIGHT = 8F;
    /** How far an arm of the player model reaches from its shoulder, in pixels. */
    private static final float ARM_LENGTH = 10F;

    /** Reads the {@code PartScale} and {@code PartOffset} lines of a definition. One that cannot be read is reported and left out. */
    public static SpeciesProportions read(TypeFile file)
    {
        Part[] parts = new Part[NAMES.size()];
        Arrays.fill(parts, Part.STANDARD);
        read(SCALE_KEY, file, parts, (part, scale) -> new Part(part.offsetX(), part.offsetY(), part.offsetZ(), scale.scaleX(), scale.scaleY(), scale.scaleZ()));
        read(OFFSET_KEY, file, parts, (part, offset) -> new Part(offset.offsetX(), offset.offsetY(), offset.offsetZ(), part.scaleX(), part.scaleY(), part.scaleZ()));
        SpeciesProportions proportions = new SpeciesProportions(parts[0], parts[1], parts[2], parts[3], parts[4], parts[5]);
        return proportions.isStandard() ? STANDARD : proportions;
    }

    private static void read(String key, TypeFile file, Part[] parts, BinaryOperator<Part> change)
    {
        boolean scale = key.equals(SCALE_KEY);
        for (String[] values : readValuesInLines(key, file).orElse(List.of()))
        {
            int part = values.length < VALUES ? -1 : NAMES.indexOf(values[0].toLowerCase(Locale.ROOT));
            float[] numbers = part < 0 ? new float[0] : numbers(values, scale);
            if (numbers.length == 0)
            {
                logError(key + " needs Head, Body, RightArm, LeftArm, RightLeg or LeftLeg, then x, y and z " + (scale ? "above 0 and up to " + MAX_SCALE : "of up to " + MAX_OFFSET + " pixels")
                    + "; ignoring '" + String.join(" ", values) + "'", file);
                continue;
            }
            Part read = scale ? new Part(0F, 0F, 0F, numbers[0], numbers[1], numbers[2]) : new Part(numbers[0], numbers[1], numbers[2], 1F, 1F, 1F);
            parts[part] = change.apply(parts[part], read);
        }
    }

    /** The three numbers behind the part, or an empty array when one of them cannot be used. */
    private static float[] numbers(String[] values, boolean scale)
    {
        float[] numbers = new float[VALUES - 1];
        for (int i = 0; i < numbers.length; i++)
        {
            try
            {
                numbers[i] = Float.parseFloat(values[i + 1]);
            }
            catch (NumberFormatException exception)
            {
                return new float[0];
            }
            // Written so that NaN fails as well.
            boolean usable = scale ? numbers[i] > 0F && numbers[i] <= MAX_SCALE : Math.abs(numbers[i]) <= MAX_OFFSET;
            if (!usable)
                return new float[0];
        }
        return numbers;
    }

    public boolean isStandard()
    {
        return equals(STANDARD);
    }

    /** The parts in the order head, body, right arm, left arm, right leg, left leg. */
    public List<Part> parts()
    {
        return List.of(head, body, rightArm, leftArm, rightLeg, leftLeg);
    }

    /** A body as drawn, with its parts changed the way this species has them. */
    public HumanoidBody applyTo(HumanoidBody shape)
    {
        if (isStandard())
            return shape;
        return new HumanoidBody(shape.scaleX(), shape.scaleY(), shape.scaleZ(), shape.offsetY(), join(shape.head(), head), join(shape.body(), body), join(shape.rightArm(), rightArm),
            join(shape.leftArm(), leftArm), join(shape.rightLeg(), rightLeg), join(shape.leftLeg(), leftLeg));
    }

    private static Part join(Part shape, Part change)
    {
        return new Part(shape.offsetX() + change.offsetX(), shape.offsetY() + change.offsetY(), shape.offsetZ() + change.offsetZ(), shape.scaleX() * change.scaleX(),
            shape.scaleY() * change.scaleY(), shape.scaleZ() * change.scaleZ());
    }

    /** How far above the feet the head of a body of a player's height reaches, in blocks. */
    float top()
    {
        return (SpeciesHitbox.FEET - head.offsetY() + HEAD_HEIGHT * head.scaleY()) * BLOCKS_PER_PIXEL;
    }

    /** How far from its middle a body of a player's height reaches, in blocks. */
    float reach()
    {
        float reach = Math.max(reach(head, 0F, 4F, 4F), reach(body, 0F, 4F, 2F));
        reach = Math.max(reach, Math.max(armReach(rightArm, -5F), armReach(leftArm, 5F)));
        reach = Math.max(reach, Math.max(reach(rightLeg, -1.9F, 2F, 2F), reach(leftLeg, 1.9F, 2F, 2F)));
        return reach * BLOCKS_PER_PIXEL;
    }

    private static float armReach(Part arm, float pivot)
    {
        float longer = Math.max(0F, arm.scaleY() - 1F) * ARM_LENGTH;
        return reach(arm, pivot, 3F, 2F) + longer;
    }

    private static float reach(Part part, float pivot, float width, float depth)
    {
        return Math.max(Math.abs(pivot + part.offsetX()) + width * part.scaleX(), Math.abs(part.offsetZ()) + depth * part.scaleZ());
    }
}
