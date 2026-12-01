package com.flansmodultimate.common.driveables.optics;

import org.apache.commons.lang3.StringUtils;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Where the Labjac fork draws a fire control's lased range inside the gunner's sight, and its optional label: offsets from
 * the centre of a 960 by 540 reference screen ({@code FCSRangePos}, {@code FCSLabelPos}), text scales, a colour and a label,
 * each of which a numbered sight may override ({@code FCSRangePosSight 1 ...}). Content data, read once.
 */
public final class FcsReadout
{
    /** The reference screen the offsets are authored against, as in the fork. */
    public static final float REFERENCE_WIDTH = 960F;
    public static final float REFERENCE_HEIGHT = 540F;

    private int color = 0x00FF00;
    private int[] rangePos = {0, 28};
    private int[] labelPos = {0, 16};
    private float rangeScale = 1F;
    private float labelScale = 1F;
    private String label = StringUtils.EMPTY;
    private final Map<Integer, Integer> colorBySight = new HashMap<>();
    private final Map<Integer, int[]> rangePosBySight = new HashMap<>();
    private final Map<Integer, int[]> labelPosBySight = new HashMap<>();
    private final Map<Integer, Float> rangeScaleBySight = new HashMap<>();
    private final Map<Integer, Float> labelScaleBySight = new HashMap<>();

    /**
     * Reads the readout from a definition's lines.
     *
     * @param lines
     *            the values of every line of a key, the key itself left out, or an empty list
     * @param warn
     *            told about a line that cannot be read
     */
    public static FcsReadout read(Function<String, List<String[]>> lines, Consumer<String> warn)
    {
        FcsReadout readout = new FcsReadout();
        for (String[] values : lines.apply("FCSColor"))
            readout.color = color(values, 0, readout.color, warn);
        for (String[] values : lines.apply("FCSRangePos"))
            readout.rangePos = position(values, 0, readout.rangePos, warn);
        for (String[] values : lines.apply("FCSLabelPos"))
            readout.labelPos = position(values, 0, readout.labelPos, warn);
        for (String[] values : lines.apply("FCSRangeScale"))
            readout.rangeScale = scale(values, 0, readout.rangeScale, warn);
        for (String[] values : lines.apply("FCSLabelScale"))
            readout.labelScale = scale(values, 0, readout.labelScale, warn);
        for (String[] values : lines.apply("FCSLabel"))
        {
            String text = String.join(" ", values).trim();
            readout.label = "NONE".equalsIgnoreCase(text) ? StringUtils.EMPTY : text;
        }
        for (String[] values : lines.apply("FCSColorSight"))
            sight(values, warn).ifPresent(sight -> readout.colorBySight.put(sight, color(values, 1, readout.color, warn)));
        for (String[] values : lines.apply("FCSRangePosSight"))
            sight(values, warn).ifPresent(sight -> readout.rangePosBySight.put(sight, position(values, 1, readout.rangePos, warn)));
        for (String[] values : lines.apply("FCSLabelPosSight"))
            sight(values, warn).ifPresent(sight -> readout.labelPosBySight.put(sight, position(values, 1, readout.labelPos, warn)));
        for (String[] values : lines.apply("FCSRangeScaleSight"))
            sight(values, warn).ifPresent(sight -> readout.rangeScaleBySight.put(sight, scale(values, 1, readout.rangeScale, warn)));
        for (String[] values : lines.apply("FCSLabelScaleSight"))
            sight(values, warn).ifPresent(sight -> readout.labelScaleBySight.put(sight, scale(values, 1, readout.labelScale, warn)));
        return readout;
    }

    /** @return the colour for a sight, counted from 0, as 0xRRGGBB */
    public int color(int sight)
    {
        return colorBySight.getOrDefault(sight, color);
    }

    /** @return the range's offset from the screen centre for a sight, in reference pixels */
    public int[] rangePos(int sight)
    {
        return rangePosBySight.getOrDefault(sight, rangePos);
    }

    /** @return the label's offset from the screen centre for a sight, in reference pixels */
    public int[] labelPos(int sight)
    {
        return labelPosBySight.getOrDefault(sight, labelPos);
    }

    public float rangeScale(int sight)
    {
        return rangeScaleBySight.getOrDefault(sight, rangeScale);
    }

    public float labelScale(int sight)
    {
        return labelScaleBySight.getOrDefault(sight, labelScale);
    }

    /** @return the label drawn above the range, blank for none */
    public String label()
    {
        return label;
    }

    /** @return how much larger than the reference screen this one is, as the fork scaled its offsets and text */
    public static float screenScale(int width, int height)
    {
        return Math.max(0.1F, Math.min(width / REFERENCE_WIDTH, height / REFERENCE_HEIGHT));
    }

    /** Sights are numbered from 1 in the definition and from 0 here. */
    private static Optional<Integer> sight(String[] values, Consumer<String> warn)
    {
        try
        {
            return Optional.of(Math.max(0, Integer.parseInt(values[0]) - 1));
        }
        catch (RuntimeException ex)
        {
            warn.accept("FCS sight settings start with the sight number");
            return Optional.empty();
        }
    }

    private static int color(String[] values, int start, int fallback, Consumer<String> warn)
    {
        try
        {
            if (values.length >= start + 3)
                return channel(values[start]) << 16 | channel(values[start + 1]) << 8 | channel(values[start + 2]);
            return Integer.decode(values[start]) & 0xFFFFFF;
        }
        catch (RuntimeException ex)
        {
            warn.accept("FCS colours are red green blue from 0 to 255, or one hexadecimal number");
            return fallback;
        }
    }

    private static int channel(String value)
    {
        return Math.max(0, Math.min(255, Integer.parseInt(value)));
    }

    private static int[] position(String[] values, int start, int[] fallback, Consumer<String> warn)
    {
        try
        {
            return new int[]{Integer.parseInt(values[start]), Integer.parseInt(values[start + 1])};
        }
        catch (RuntimeException ex)
        {
            warn.accept("FCS positions are two whole numbers of reference pixels from the screen centre");
            return fallback;
        }
    }

    private static float scale(String[] values, int start, float fallback, Consumer<String> warn)
    {
        try
        {
            float value = Float.parseFloat(values[start]);
            return Float.isFinite(value) && value > 0F ? value : fallback;
        }
        catch (RuntimeException ex)
        {
            warn.accept("FCS text scales are positive numbers");
            return fallback;
        }
    }
}
