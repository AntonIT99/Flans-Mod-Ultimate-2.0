package com.flansmodultimate.common.guns.parts;

import com.flansmodultimate.common.types.TypeFile;

import net.minecraft.util.Mth;

import static com.flansmodultimate.util.TypeReaderUtils.readValue;

/**
 * What the server has to know of the shape of a weapon part. Heights are in model units along the axis of the weapon. A part in the middle counts them
 * from the grip and names its two ends; the parts at its ends count from there outwards.
 *
 * @param jointTop
 *            height of the upper end, or NaN when the part does not name it
 * @param jointBottom
 *            height of the lower end, or NaN when the part does not name it
 * @param jointAngle
 *            degrees by which the upper end leans over
 * @param bladeStart
 *            height at which the blade leaves the part
 * @param bladeLength
 *            length of the blade, 0 for a part that makes none
 */
public record PartShape(float jointTop, float jointBottom, float jointAngle, float bladeStart, BladeShape bladeShape, float bladeLength)
{
    public static final PartShape NONE = new PartShape(Float.NaN, Float.NaN, 0F, 0F, BladeShape.ROUND, 0F);

    private static final float MAX_HEIGHT = 128F;
    private static final float MAX_ANGLE = 90F;

    public PartShape
    {
        jointTop = Float.isNaN(jointTop) ? Float.NaN : limit(jointTop, -MAX_HEIGHT, MAX_HEIGHT);
        jointBottom = Float.isNaN(jointBottom) ? Float.NaN : limit(jointBottom, -MAX_HEIGHT, MAX_HEIGHT);
        jointAngle = limit(jointAngle, -MAX_ANGLE, MAX_ANGLE);
        bladeStart = limit(bladeStart, -MAX_HEIGHT, MAX_HEIGHT);
        bladeLength = limit(bladeLength, 0F, MAX_HEIGHT);
    }

    public static PartShape read(TypeFile file)
    {
        return new PartShape(readValue("JointTop", NONE.jointTop, file), readValue("JointBottom", NONE.jointBottom, file), readValue("JointAngle", NONE.jointAngle, file),
            readValue("BladeStart", NONE.bladeStart, file), BladeShape.read(file), readValue("BladeLength", NONE.bladeLength, file));
    }

    private static float limit(float value, float min, float max)
    {
        return Float.isFinite(value) ? Mth.clamp(value, min, max) : 0F;
    }

    boolean hasJoints()
    {
        return !Float.isNaN(jointTop) || !Float.isNaN(jointBottom);
    }

    /** Height of the upper end, 0 when it is not named. */
    float top()
    {
        return Float.isNaN(jointTop) ? 0F : jointTop;
    }

    /** Height of the lower end, 0 when it is not named. */
    float bottom()
    {
        return Float.isNaN(jointBottom) ? 0F : jointBottom;
    }
}
