package com.flansmodultimate.common.driveables;

import com.flansmodultimate.util.FlansLog;
import org.jetbrains.annotations.Nullable;

import net.minecraft.world.phys.Vec3;

/**
 * Where one gets into an aircraft that has rooms inside, from the foot on the ground to where it meets the hull. In the
 * coordinates of its seats, in blocks: bow at positive X, Y up.
 */
public record AccessPoint(Vec3 foot, Vec3 top)
{
    private static final int NUMBERS = 6;

    /** From the numbers of a definition, which are in pixels like those of a seat. @return null if they are not six numbers, or foot and top are the same place */
    @Nullable
    public static AccessPoint read(String[] values, String owner)
    {
        double[] numbers = new double[NUMBERS];
        try
        {
            for (int i = 0; i < NUMBERS; i++)
                numbers[i] = Double.parseDouble(values[i]) / 16D;
        }
        catch (NumberFormatException e)
        {
            FlansLog.log.warn("Ignoring AccessPoint of {}: {}", owner, e.getMessage());
            return null;
        }
        AccessPoint point = new AccessPoint(new Vec3(numbers[0], numbers[1], numbers[2]), new Vec3(numbers[3], numbers[4], numbers[5]));
        if (point.foot.x != point.top.x || point.foot.z != point.top.z)
            return point;
        FlansLog.log.warn("Ignoring AccessPoint of {}: its foot has to lie in front of its top, where people come out", owner);
        return null;
    }
}
