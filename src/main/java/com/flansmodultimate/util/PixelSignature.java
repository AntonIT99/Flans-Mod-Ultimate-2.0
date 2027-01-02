package com.flansmodultimate.util;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.awt.image.BufferedImage;
import java.awt.image.ColorModel;
import java.awt.image.IndexColorModel;
import java.awt.image.WritableRaster;
import java.nio.ByteBuffer;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * Identifies an image by its size and its samples as 8-bit RGBA, the way Minecraft's stb_image loader
 * reads them.
 * <p>
 * {@link BufferedImage#getRGB} converts greyscale images through their colour space, so the same pixels
 * stored once as greyscale and once as RGB would get different signatures. Reading the raster instead
 * keeps the signature independent of how a PNG encoder chose to store the pixels.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class PixelSignature
{
    /** The hexadecimal SHA-256 of the image's width, height and RGBA samples, row by row. */
    public static String of(BufferedImage image)
    {
        WritableRaster raster = image.getRaster();
        ColorModel model = image.getColorModel();
        int bands = raster.getNumBands();
        int bits = model.getComponentSize(0);
        MessageDigest digest = sha256();
        digest.update(ByteBuffer.allocate(8).putInt(image.getWidth()).putInt(image.getHeight()).array());
        IndexColorModel indexed = model instanceof IndexColorModel palette ? palette : null;
        int width = image.getWidth();
        int[] samples = new int[width * bands];
        ByteBuffer row = ByteBuffer.allocate(width * Integer.BYTES);
        for (int y = 0; y < image.getHeight(); y++)
        {
            row.clear();
            // Whole rows: reading pixel by pixel took most of the time of comparing textures.
            raster.getPixels(0, y, width, 1, samples);
            for (int offset = 0; offset < samples.length; offset += bands)
                row.putInt(indexed != null ? indexed.getRGB(samples[offset]) : argb(samples, offset, bands, bits));
            digest.update(row.array());
        }
        return HexFormat.of().formatHex(digest.digest());
    }

    private static int argb(int[] samples, int offset, int bands, int bits)
    {
        int red = to8Bit(samples[offset], bits);
        int green = bands >= 3 ? to8Bit(samples[offset + 1], bits) : red;
        int blue = bands >= 3 ? to8Bit(samples[offset + 2], bits) : red;
        int alpha = 255;
        if (bands == 2)
            alpha = to8Bit(samples[offset + 1], bits);
        else if (bands == 4)
            alpha = to8Bit(samples[offset + 3], bits);
        return alpha << 24 | red << 16 | green << 8 | blue;
    }

    private static int to8Bit(int value, int bits)
    {
        if (bits == 16)
            return value >> 8;
        return bits < 8 ? value * 255 / ((1 << bits) - 1) : value;
    }

    private static MessageDigest sha256()
    {
        try
        {
            return MessageDigest.getInstance("SHA-256");
        }
        catch (NoSuchAlgorithmException e)
        {
            throw new IllegalStateException(e);
        }
    }
}
