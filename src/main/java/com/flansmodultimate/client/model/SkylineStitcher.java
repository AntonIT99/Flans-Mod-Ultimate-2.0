package com.flansmodultimate.client.model;

import org.jetbrains.annotations.Nullable;

import net.minecraft.client.renderer.texture.Stitcher;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Bottom-left skyline packer used in place of the vanilla stitcher. Vanilla tries every open region of a slot tree for
 * each sprite, which costs about two seconds on the item icon atlas of a large pack set; the skyline only tracks the top
 * edge of what is placed. It keeps vanilla's contract: sprites are sorted the same way, padded to the mip level, and
 * the atlas is the smallest power-of-two size that fits, so a failure here leaves vanilla to stitch or report it.
 */
public final class SkylineStitcher
{
    private SkylineStitcher()
    {}

    /** Sprites placed at their atlas positions, in packing order. */
    public record Layout<T extends Stitcher.Entry>(int width, int height, List<Placement<T>> placements)
    {}

    public record Placement<T extends Stitcher.Entry>(T entry, int x, int y)
    {}

    /**
     * Packs the sprites into the smallest power-of-two atlas up to the limits, or returns {@code null} when there is
     * nothing to pack or nothing fits, so the caller keeps the vanilla stitcher.
     */
    @Nullable
    public static <T extends Stitcher.Entry> Layout<T> stitch(List<T> entries, int mipLevel, int maxWidth, int maxHeight)
    {
        if (entries.isEmpty())
            return null;

        List<Sized<T>> sprites = new ArrayList<>(entries.size());
        for (T entry : entries)
            sprites.add(new Sized<>(entry, padToMip(entry.width(), mipLevel), padToMip(entry.height(), mipLevel)));
        // Same order as the vanilla stitcher: tallest first, then widest, then by name for a deterministic layout.
        sprites.sort(Comparator.<Sized<T>>comparingInt(s -> -s.height).thenComparingInt(s -> -s.width).thenComparing(s -> s.entry.name()));

        int count = sprites.size();
        int[] widths = new int[count];
        int[] heights = new int[count];
        for (int i = 0; i < count; i++)
        {
            widths[i] = sprites.get(i).width;
            heights[i] = sprites.get(i).height;
        }

        int[] xs = new int[count];
        int[] ys = new int[count];
        int[] size = pack(widths, heights, maxWidth, maxHeight, xs, ys);
        if (size.length == 0)
            return null;

        List<Placement<T>> placements = new ArrayList<>(count);
        for (int i = 0; i < count; i++)
            placements.add(new Placement<>(sprites.get(i).entry, xs[i], ys[i]));
        return new Layout<>(size[0], size[1], placements);
    }

    /**
     * Packs rectangles, in the given order, into the smallest power-of-two atlas up to the limits, preferring square
     * and then wider shapes like vanilla. Writes positions into {@code xs} and {@code ys} and returns the atlas width
     * and height, or an empty array when nothing fits.
     */
    static int[] pack(int[] widths, int[] heights, int maxWidth, int maxHeight, int[] xs, int[] ys)
    {
        long area = 0;
        int widest = 1;
        int tallest = 1;
        for (int i = 0; i < widths.length; i++)
        {
            area += (long) widths[i] * heights[i];
            widest = Math.max(widest, widths[i]);
            tallest = Math.max(tallest, heights[i]);
        }

        int minWidthLog = ceilLog2(widest);
        int minHeightLog = ceilLog2(tallest);
        int maxWidthLog = floorLog2(maxWidth);
        int maxHeightLog = floorLog2(maxHeight);
        int areaLog = Math.max(ceilLog2(area), minWidthLog + minHeightLog);
        for (; areaLog <= maxWidthLog + maxHeightLog; areaLog++)
        {
            for (int widthLog : widthLogsByPreference(areaLog, minWidthLog, minHeightLog, maxWidthLog, maxHeightLog))
            {
                int width = 1 << widthLog;
                int height = 1 << (areaLog - widthLog);
                if (packInto(widths, heights, width, height, xs, ys))
                {
                    int[] size = new int[2];
                    size[0] = width;
                    size[1] = height;
                    return size;
                }
            }
        }
        return new int[0];
    }

    /** Width exponents for an atlas of {@code 2^areaLog} texels, squarest first, the wider of two equal shapes first. */
    private static List<Integer> widthLogsByPreference(int areaLog, int minWidthLog, int minHeightLog, int maxWidthLog, int maxHeightLog)
    {
        List<Integer> widthLogs = new ArrayList<>();
        for (int widthLog = Math.max(minWidthLog, areaLog - maxHeightLog); widthLog <= Math.min(maxWidthLog, areaLog - minHeightLog); widthLog++)
            widthLogs.add(widthLog);
        widthLogs.sort(Comparator.<Integer>comparingInt(widthLog -> Math.abs(2 * widthLog - areaLog)).thenComparing(Comparator.reverseOrder()));
        return widthLogs;
    }

    /**
     * Bottom-left skyline: each rectangle goes where its top edge ends lowest, leftmost on ties. The skyline is a list
     * of segments ordered by x that together span the atlas width.
     */
    private static boolean packInto(int[] widths, int[] heights, int atlasWidth, int atlasHeight, int[] xs, int[] ys)
    {
        int capacity = widths.length + 1;
        int[] segmentX = new int[capacity];
        int[] segmentY = new int[capacity];
        int[] segmentWidth = new int[capacity];
        segmentWidth[0] = atlasWidth;
        int segments = 1;

        for (int i = 0; i < widths.length; i++)
        {
            int width = widths[i];
            int height = heights[i];
            int best = -1;
            int bestY = 0;
            int bestTop = Integer.MAX_VALUE;
            for (int s = 0; s < segments && segmentX[s] + width <= atlasWidth; s++)
            {
                int y = 0;
                int remaining = width;
                // Stops early once this spot cannot beat the best one; the segments span the atlas width.
                for (int j = s; remaining > 0 && y + height < bestTop; j++)
                {
                    y = Math.max(y, segmentY[j]);
                    remaining -= segmentWidth[j];
                }
                int top = y + height;
                if (remaining <= 0 && top <= atlasHeight && top < bestTop)
                {
                    best = s;
                    bestY = y;
                    bestTop = top;
                }
            }
            if (best < 0)
                return false;

            int x = segmentX[best];
            xs[i] = x;
            ys[i] = bestY;
            segments = raise(segmentX, segmentY, segmentWidth, segments, best, x + width, bestTop);
        }
        return true;
    }

    /** Replaces the skyline from segment {@code first} up to {@code end} with one segment at height {@code top}. */
    private static int raise(int[] segmentX, int[] segmentY, int[] segmentWidth, int segments, int first, int end, int top)
    {
        int x = segmentX[first];
        int next = first;
        while (next < segments && segmentX[next] + segmentWidth[next] <= end)
            next++;
        if (next < segments && segmentX[next] < end)
        {
            segmentWidth[next] -= end - segmentX[next];
            segmentX[next] = end;
        }

        // Segments [first, next) collapse into the new one.
        int shift = 1 - (next - first);
        if (shift != 0)
        {
            System.arraycopy(segmentX, next, segmentX, next + shift, segments - next);
            System.arraycopy(segmentY, next, segmentY, next + shift, segments - next);
            System.arraycopy(segmentWidth, next, segmentWidth, next + shift, segments - next);
            segments += shift;
        }
        segmentX[first] = x;
        segmentY[first] = top;
        segmentWidth[first] = end - x;

        if (first + 1 < segments && segmentY[first + 1] == top)
            segments = mergeWithNext(segmentX, segmentY, segmentWidth, segments, first);
        if (first > 0 && segmentY[first - 1] == top)
            segments = mergeWithNext(segmentX, segmentY, segmentWidth, segments, first - 1);
        return segments;
    }

    private static int mergeWithNext(int[] segmentX, int[] segmentY, int[] segmentWidth, int segments, int index)
    {
        segmentWidth[index] += segmentWidth[index + 1];
        int tail = segments - index - 2;
        System.arraycopy(segmentX, index + 2, segmentX, index + 1, tail);
        System.arraycopy(segmentY, index + 2, segmentY, index + 1, tail);
        System.arraycopy(segmentWidth, index + 2, segmentWidth, index + 1, tail);
        return segments - 1;
    }

    /** Rounds a sprite dimension up to a multiple of {@code 2^mipLevel}, as the vanilla stitcher does. */
    static int padToMip(int dimension, int mipLevel)
    {
        int step = 1 << mipLevel;
        return (dimension + step - 1) & -step;
    }

    private static int ceilLog2(long value)
    {
        return value <= 1 ? 0 : 64 - Long.numberOfLeadingZeros(value - 1);
    }

    private static int floorLog2(int value)
    {
        return 31 - Integer.numberOfLeadingZeros(value);
    }

    private record Sized<T>(T entry, int width, int height)
    {}
}
