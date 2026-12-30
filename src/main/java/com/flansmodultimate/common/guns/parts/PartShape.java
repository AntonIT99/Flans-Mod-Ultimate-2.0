package com.flansmodultimate.common.guns.parts;

import com.flansmodultimate.common.types.TypeFile;
import com.flansmodultimate.util.ResourceUtils;

import net.minecraft.util.Mth;

import static com.flansmodultimate.util.TypeReaderUtils.readFloatValues;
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
 * @param jointBottomAngle
 *            degrees by which the lower end leans over
 * @param bladeStart
 *            height at which the blade leaves the part
 * @param bladeLength
 *            length of the blade, 0 for a part that makes none
 * @param bladeIcon
 *            ends the names of the icon layers that show the blade, empty for a usual one
 */
public record PartShape(float jointTop, float jointBottom, float jointAngle, float jointBottomAngle, float bladeStart, BladeShape bladeShape, float bladeLength, SideBlades sideBlades,
    String bladeIcon)
{
    public static final PartShape NONE = new PartShape(Float.NaN, Float.NaN, 0F, 0F, 0F, BladeShape.ROUND, 0F, SideBlades.NONE, "");

    private static final float MAX_HEIGHT = 128F;
    private static final float MAX_ANGLE = 90F;

    /**
     * Two thin blades that leave the part to the front and the back, such as those of a crossguard: {@code SideBlades <height> <length> [<distance>]}.
     *
     * @param length
     *            length of each, 0 for a part that makes none
     * @param distance
     *            how far from the axis of the weapon they begin
     */
    public record SideBlades(float height, float length, float distance)
    {
        public static final SideBlades NONE = new SideBlades(0F, 0F, 0F);

        public SideBlades
        {
            height = limit(height, -MAX_HEIGHT, MAX_HEIGHT);
            length = limit(length, 0F, MAX_HEIGHT);
            distance = limit(distance, 0F, MAX_HEIGHT);
        }

        private static SideBlades read(TypeFile file)
        {
            return readFloatValues("SideBlades", file, 2).map(values -> new SideBlades(values[0], values[1], values.length > 2 ? values[2] : 0F)).orElse(NONE);
        }
    }

    public PartShape
    {
        jointTop = Float.isNaN(jointTop) ? Float.NaN : limit(jointTop, -MAX_HEIGHT, MAX_HEIGHT);
        jointBottom = Float.isNaN(jointBottom) ? Float.NaN : limit(jointBottom, -MAX_HEIGHT, MAX_HEIGHT);
        jointAngle = limit(jointAngle, -MAX_ANGLE, MAX_ANGLE);
        jointBottomAngle = limit(jointBottomAngle, -MAX_ANGLE, MAX_ANGLE);
        bladeStart = limit(bladeStart, -MAX_HEIGHT, MAX_HEIGHT);
        bladeLength = limit(bladeLength, 0F, MAX_HEIGHT);
    }

    public static PartShape read(TypeFile file)
    {
        BladeShape shape = BladeShape.read(file);
        return new PartShape(readValue("JointTop", NONE.jointTop, file), readValue("JointBottom", NONE.jointBottom, file), readValue("JointAngle", NONE.jointAngle, file),
            readValue("JointBottomAngle", NONE.jointBottomAngle, file), readValue("BladeStart", NONE.bladeStart, file), shape, readValue("BladeLength", NONE.bladeLength, file), SideBlades.read(file),
            ResourceUtils.sanitize(readValue("BladeIcon", shape == BladeShape.ROUND ? "" : shape.name(), file)));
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
