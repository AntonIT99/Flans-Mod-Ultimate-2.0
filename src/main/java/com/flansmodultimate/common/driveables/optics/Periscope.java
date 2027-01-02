package com.flansmodultimate.common.driveables.optics;

import com.flansmod.common.vector.Vector3f;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Periscope of a diving vehicle: what its driver looks through instead of the ordinary sight while the hull is submerged.
 *
 * <p>
 * {@code Periscope <x> <y> <z> <depth>} gives the head while the mast is down, in model pixels like a seat, and the deepest
 * depth in blocks it can be used at. The mast rises just far enough to hold the head over the water.
 * </p>
 */
@Getter
@RequiredArgsConstructor(access = AccessLevel.PRIVATE)
public final class Periscope
{
    /** Blocks the head is held above the water surface. */
    public static final double HEAD_ABOVE_WATER = 0.75D;
    private static final int VALUES = 4;
    private static final String[] DEFAULT_ZOOMS = {"1.5", "6"};

    private final Vector3f position;
    private final float maxDepth;
    private final VehicleOptics optics;

    /**
     * @param lines
     *            the values of every line with a key, without the key
     * @param overlay
     *            what is drawn over the view when the periscope has no sight of its own
     * @return the periscope, or null when the definition has none
     */
    @Nullable
    public static Periscope read(Function<String, List<String[]>> lines, String overlay, Consumer<String> warn)
    {
        Periscope periscope = null;
        for (String[] values : lines.apply("Periscope"))
        {
            try
            {
                if (values.length < VALUES)
                    throw new IllegalArgumentException("expected <x> <y> <z> <depth>");
                float[] numbers = new float[VALUES];
                for (int i = 0; i < VALUES; i++)
                    numbers[i] = finite(values[i]);
                if (numbers[3] <= 0F)
                    throw new IllegalArgumentException("the depth must be greater than zero");
                VehicleOptics optics = new VehicleOptics();
                optics.hasScope = true;
                optics.hasCamera = true;
                optics.fallbackOverlay = overlay;
                optics.camera = new Vector3f(numbers[0] / 16F, numbers[1] / 16F, numbers[2] / 16F);
                optics.readZooms(DEFAULT_ZOOMS, 0);
                periscope = new Periscope(optics.camera, numbers[3], optics);
            }
            catch (IllegalArgumentException ex)
            {
                warn.accept("Invalid Periscope: " + ex.getMessage());
            }
        }
        if (periscope != null)
            periscope.readSights(lines, warn);
        return periscope;
    }

    /** @return the height the head is at: where it rests, or over the water when that is higher */
    public static double headHeight(double stowed, double surface)
    {
        return Double.isFinite(surface) ? Math.max(stowed, surface + HEAD_ABOVE_WATER) : stowed;
    }

    /** @return whether the mast reaches the surface from that depth */
    public boolean reaches(double depth)
    {
        return Double.isFinite(depth) && depth <= maxDepth;
    }

    private void readSights(Function<String, List<String[]>> lines, Consumer<String> warn)
    {
        for (String[] values : lines.apply("PeriscopeGunsight"))
            optics.readOverlays(values, 0);
        for (String[] values : lines.apply("PeriscopeZoom"))
        {
            try
            {
                if (values.length > 0)
                    optics.readZooms(values, 0);
            }
            catch (IllegalArgumentException ex)
            {
                warn.accept("Invalid PeriscopeZoom: " + ex.getMessage());
            }
        }
    }

    private static float finite(String value)
    {
        float parsed = Float.parseFloat(value);
        if (!Float.isFinite(parsed))
            throw new IllegalArgumentException("Non-finite value " + value);
        return parsed;
    }
}
