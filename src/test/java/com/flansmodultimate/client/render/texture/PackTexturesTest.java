package com.flansmodultimate.client.render.texture;

import com.flansmodultimate.config.EnumTextureSizeLimit;
import com.mojang.blaze3d.platform.NativeImage;
import org.junit.jupiter.api.Test;

import net.minecraft.resources.ResourceLocation;

import java.nio.ByteBuffer;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PackTexturesTest
{
    private static final int RED = 0xFF0000FF;
    private static final int BLUE = 0xFFFF0000;

    @Test
    void picksTheAutomaticLimitFromVideoMemory()
    {
        // An 8 GB card reports 8188 MiB, and an unknown one must not be taken for a weak one
        assertEquals(0, EnumTextureSizeLimit.automaticPixels(24576));
        assertEquals(0, EnumTextureSizeLimit.automaticPixels(8188));
        assertEquals(2048, EnumTextureSizeLimit.automaticPixels(6144));
        assertEquals(2048, EnumTextureSizeLimit.automaticPixels(4096));
        assertEquals(1024, EnumTextureSizeLimit.automaticPixels(2048));
        assertEquals(2048, EnumTextureSizeLimit.automaticPixels(0));
    }

    @Test
    void halvesUntilTheLongerSideFits()
    {
        assertEquals(1, ImageShrinker.divisor(4096, 2048, 0));
        assertEquals(1, ImageShrinker.divisor(4096, 2048, 4096));
        assertEquals(2, ImageShrinker.divisor(4096, 2048, 2048));
        assertEquals(4, ImageShrinker.divisor(4096, 2048, 1024));
        assertEquals(4, ImageShrinker.divisor(3200, 6400, 2048));
        assertEquals(1, ImageShrinker.divisor(64, 32, 512));
    }

    @Test
    void halvesArmorDownToTheSmallestCopy()
    {
        assertEquals(4, PackTextures.smallerCopies(4096, 2048));
        assertEquals(1, PackTextures.smallerCopies(512, 256));
        // Plain pixel art stays as it is drawn
        assertEquals(0, PackTextures.smallerCopies(256, 128));
        assertEquals(0, PackTextures.smallerCopies(64, 32));
        assertEquals(0, PackTextures.smallerCopies(4096, 1));
        assertEquals(PackTextures.COPIES_OF_PATCH, PackTextures.smallerCopiesOfPatch(160, 168));
        assertEquals(3, PackTextures.smallerCopiesOfPatch(64, 9));
        assertEquals(0, PackTextures.smallerCopiesOfPatch(40, 1));
    }

    @Test
    void averagesEachCopyFromTheOneBefore()
    {
        NativeImage image = new NativeImage(4, 2, true);
        image.fillRect(0, 0, 2, 2, RED);
        image.setPixelRGBA(2, 0, BLUE);
        List<NativeImage> levels = PackTextures.withSmallerCopies(image, 1);
        try
        {
            assertEquals(2, levels.size());
            assertSame(image, levels.get(0));
            assertEquals(2, levels.get(1).getWidth());
            assertEquals(1, levels.get(1).getHeight());
            assertEquals(RED, levels.get(1).getPixelRGBA(0, 0));
            // Beside empty pixels a part keeps its colour and stays solid
            assertEquals(BLUE, levels.get(1).getPixelRGBA(1, 0));
        }
        finally
        {
            levels.forEach(NativeImage::close);
        }
    }

    @Test
    void onlyTakesArmorAndSkinsOfContentPacks()
    {
        assertTrue(PackTextures.isPackTexture(ResourceLocation.fromNamespaceAndPath("flansmod", "textures/armor/uniform_1.png")));
        assertTrue(PackTextures.isPackTexture(ResourceLocation.fromNamespaceAndPath("flansmod", "textures/skins/tiger.png")));
        assertFalse(PackTextures.isPackTexture(ResourceLocation.fromNamespaceAndPath("flansmod", "textures/gui/scope.png")));
        assertFalse(PackTextures.isPackTexture(ResourceLocation.fromNamespaceAndPath("minecraft", "textures/armor/uniform_1.png")));
    }

    @Test
    void tellsANormalMapFromASkinOfThatName()
    {
        ResourceLocation skin = ResourceLocation.fromNamespaceAndPath("flansmod", "textures/skins/tiger.png");
        ResourceLocation normals = ResourceLocation.fromNamespaceAndPath("flansmod", "textures/skins/tiger_n.png");

        assertTrue(PackTextures.isNormalMap(normals, Set.of(skin, normals)));
        assertFalse(PackTextures.isNormalMap(normals, Set.of(normals)));
        assertFalse(PackTextures.isNormalMap(skin, Set.of(skin, normals)));
    }

    @Test
    void readsTheSizeFromThePngHeader()
    {
        ByteBuffer header = ByteBuffer.allocate(24).putLong(0x89504E470D0A1A0AL).putInt(13).putInt(0x49484452).putInt(4096).putInt(2048);

        assertEquals(new PackTextures.Size(4096, 2048), PackTextures.pngSize(header.array()));
        assertNull(PackTextures.pngSize(new byte[24]));
        assertNull(PackTextures.pngSize(new byte[8]));
    }

    @Test
    void keepsAnImageWithinTheLimit()
    {
        try (NativeImage image = new NativeImage(8, 4, true))
        {
            assertSame(image, PackTextures.shrinkToLimit(image, 8));
            assertSame(image, PackTextures.shrinkToLimit(image, 0));
        }
    }

    @Test
    void averagesVisiblePixelsOnly()
    {
        NativeImage image = new NativeImage(4, 2, true);
        fill(image, 0, 0, 2, 2, RED);
        image.setPixelRGBA(2, 0, BLUE);

        try (NativeImage shrunk = PackTextures.shrinkToLimit(image, 2))
        {
            assertEquals(2, shrunk.getWidth());
            assertEquals(1, shrunk.getHeight());
            assertEquals(RED, shrunk.getPixelRGBA(0, 0));
            // The empty pixels around it make a part of a skin neither darker nor see-through
            assertEquals(BLUE, shrunk.getPixelRGBA(1, 0));
        }
    }

    @Test
    void keepsTheTranslucencyOfASkin()
    {
        NativeImage image = new NativeImage(2, 2, true);
        fill(image, 0, 0, 2, 1, 0x80FF0000);

        try (NativeImage shrunk = PackTextures.shrinkToLimit(image, 1))
        {
            assertEquals(0x80FF0000, shrunk.getPixelRGBA(0, 0));
        }
    }

    @Test
    void softensTheEdgesOfOtherPictures()
    {
        try (NativeImage image = new NativeImage(2, 2, true))
        {
            image.setPixelRGBA(0, 0, BLUE);
            try (NativeImage shrunk = ImageShrinker.shrink(image, 1, 1))
            {
                assertEquals(0x40FF0000, shrunk.getPixelRGBA(0, 0));
            }
        }
    }

    @Test
    void scalesLargeImagesOnSeveralCoresWithoutMixingRows()
    {
        NativeImage image = new NativeImage(2048, 1024, false);
        for (int y = 0; y < 1024; y += 4)
            fill(image, 0, y, 2048, y + 4, 0xFF000000 | y);

        try (NativeImage shrunk = PackTextures.shrinkToLimit(image, 512))
        {
            assertEquals(512, shrunk.getWidth());
            assertEquals(256, shrunk.getHeight());
            for (int y = 0; y < 256; y++)
            {
                assertEquals(0xFF000000 | y * 4, shrunk.getPixelRGBA(0, y));
                assertEquals(0xFF000000 | y * 4, shrunk.getPixelRGBA(511, y));
            }
        }
    }

    private static void fill(NativeImage image, int x0, int y0, int x1, int y1, int color)
    {
        for (int y = y0; y < y1; y++)
        {
            for (int x = x0; x < x1; x++)
                image.setPixelRGBA(x, y, color);
        }
    }
}
