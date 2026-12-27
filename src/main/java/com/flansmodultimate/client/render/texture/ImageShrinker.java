package com.flansmodultimate.client.render.texture;

import com.mojang.blaze3d.platform.NativeImage;

import java.util.stream.IntStream;

/** Scales images down by averaging their pixels. Safe on any thread. */
public final class ImageShrinker
{
    /** Images with at least this many pixels are scaled on several processor cores. */
    private static final long PARALLEL_PIXELS = 512L * 512L;

    private ImageShrinker()
    {}

    /** The power of two both sides are divided by so that neither is longer than {@code limit}; 1 when the limit is 0. */
    public static int divisor(int width, int height, int limit)
    {
        int divisor = 1;
        while (limit > 0 && Math.max(width, height) / divisor > limit)
            divisor *= 2;
        return divisor;
    }

    /** Box-filters the image, weighting colours by alpha so transparent pixels do not darken the edges. The source stays open. */
    public static NativeImage shrink(NativeImage source, int width, int height)
    {
        return shrink(source, width, height, false);
    }

    /**
     * Like {@link #shrink}, but empty pixels do not make their neighbours see-through. The parts of a skin border on empty
     * pixels, and a thin part of the model would otherwise let the world shine through.
     */
    public static NativeImage shrinkSkin(NativeImage source, int width, int height)
    {
        return shrink(source, width, height, true);
    }

    private static NativeImage shrink(NativeImage source, int width, int height, boolean keepOpaque)
    {
        NativeImage result = new NativeImage(width, height, false);
        try
        {
            IntStream rows = IntStream.range(0, height);
            if ((long) source.getWidth() * source.getHeight() >= PARALLEL_PIXELS)
                rows = rows.parallel();
            rows.forEach(y -> shrinkRow(source, result, y, keepOpaque));
            return result;
        }
        catch (RuntimeException e)
        {
            result.close();
            throw e;
        }
    }

    private static void shrinkRow(NativeImage source, NativeImage result, int y, boolean keepOpaque)
    {
        int width = result.getWidth();
        int height = result.getHeight();
        int sourceWidth = source.getWidth();
        int sourceHeight = source.getHeight();
        int y0 = (int) ((long) y * sourceHeight / height);
        int y1 = Math.max(y0 + 1, (int) ((y + 1L) * sourceHeight / height));
        for (int x = 0; x < width; x++)
        {
            int x0 = (int) ((long) x * sourceWidth / width);
            int x1 = Math.max(x0 + 1, (int) ((x + 1L) * sourceWidth / width));
            int first = source.getPixelRGBA(x0, y0);
            // Most of a skin is empty or one colour, which needs no averaging
            result.setPixelRGBA(x, y, isPlain(source, first, x0, x1, y0, y1) ? first : average(source, x0, x1, y0, y1, keepOpaque));
        }
    }

    private static boolean isPlain(NativeImage source, int color, int x0, int x1, int y0, int y1)
    {
        for (int y = y0; y < y1; y++)
        {
            for (int x = x0; x < x1; x++)
            {
                if (source.getPixelRGBA(x, y) != color)
                    return false;
            }
        }
        return true;
    }

    /** Pixels are packed ABGR, as {@link NativeImage#getPixelRGBA} returns them. */
    private static int average(NativeImage source, int x0, int x1, int y0, int y1, boolean keepOpaque)
    {
        long alpha = 0;
        long red = 0;
        long green = 0;
        long blue = 0;
        long plainRed = 0;
        long plainGreen = 0;
        long plainBlue = 0;
        int visible = 0;
        for (int y = y0; y < y1; y++)
        {
            for (int x = x0; x < x1; x++)
            {
                int pixel = source.getPixelRGBA(x, y);
                int a = pixel >>> 24;
                int r = pixel & 0xFF;
                int g = (pixel >> 8) & 0xFF;
                int b = (pixel >> 16) & 0xFF;
                alpha += a;
                visible += a == 0 ? 0 : 1;
                red += (long) r * a;
                green += (long) g * a;
                blue += (long) b * a;
                plainRed += r;
                plainGreen += g;
                plainBlue += b;
            }
        }
        int count = (x1 - x0) * (y1 - y0);
        int r;
        int g;
        int b;
        if (alpha == 0)
        {
            r = (int) (plainRed / count);
            g = (int) (plainGreen / count);
            b = (int) (plainBlue / count);
        }
        else
        {
            r = (int) (red / alpha);
            g = (int) (green / alpha);
            b = (int) (blue / alpha);
        }
        int covered = keepOpaque ? Math.max(1, visible) : count;
        int a = (int) ((alpha + covered / 2) / covered);
        return (a << 24) | (b << 16) | (g << 8) | r;
    }
}
