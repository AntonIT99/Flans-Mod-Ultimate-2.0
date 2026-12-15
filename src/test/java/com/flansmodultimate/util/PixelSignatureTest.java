package com.flansmodultimate.util;

import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.awt.image.IndexColorModel;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

import static org.junit.jupiter.api.Assertions.*;

class PixelSignatureTest
{
    private static final int SIZE = 4;

    /** A lossless re-encoding may store greyscale pixels in another PNG colour type; they are still the same texture. */
    @Test
    void theSamePixelsInAnotherPngColourTypeHaveOneSignature() throws IOException
    {
        BufferedImage grey = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_BYTE_GRAY);
        BufferedImage rgb = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_RGB);
        byte[] levels = new byte[256];
        for (int i = 0; i < levels.length; i++)
            levels[i] = (byte) i;
        BufferedImage indexed = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_BYTE_INDEXED, new IndexColorModel(8, 256, levels, levels, levels));
        for (int y = 0; y < SIZE; y++)
        {
            for (int x = 0; x < SIZE; x++)
            {
                int level = 40 + 50 * x + 3 * y;
                grey.getRaster().setSample(x, y, 0, level);
                rgb.getRaster().setPixel(x, y, new int[] {level, level, level});
                indexed.getRaster().setSample(x, y, 0, level);
            }
        }

        String signature = PixelSignature.of(roundTrip(rgb));
        assertEquals(signature, PixelSignature.of(roundTrip(grey)));
        assertEquals(signature, PixelSignature.of(roundTrip(indexed)));
    }

    @Test
    void aChangedPixelChangesTheSignature() throws IOException
    {
        BufferedImage image = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
        image.setRGB(1, 1, 0xFF336699);
        String before = PixelSignature.of(roundTrip(image));
        image.setRGB(1, 1, 0xFF336698);
        assertNotEquals(before, PixelSignature.of(roundTrip(image)));
    }

    @Test
    void theSizeIsPartOfTheSignature() throws IOException
    {
        BufferedImage wide = new BufferedImage(SIZE * 2, SIZE, BufferedImage.TYPE_INT_ARGB);
        BufferedImage tall = new BufferedImage(SIZE, SIZE * 2, BufferedImage.TYPE_INT_ARGB);
        assertNotEquals(PixelSignature.of(roundTrip(wide)), PixelSignature.of(roundTrip(tall)));
    }

    /** Encodes and decodes the image as PNG, so the test reads what a pack file would hold. */
    private static BufferedImage roundTrip(BufferedImage image) throws IOException
    {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        assertTrue(ImageIO.write(image, "png", output));
        return ImageIO.read(new ByteArrayInputStream(output.toByteArray()));
    }
}
