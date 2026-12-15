package com.flansmodultimate.client.model;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.Test;

import net.minecraft.client.renderer.texture.Stitcher;
import net.minecraft.resources.ResourceLocation;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/** The skyline layout must be one vanilla could have produced: every sprite once, in bounds, mip aligned, no overlap. */
class SkylineStitcherTest
{
    private static final int MAX_SIZE = 16384;

    @ParameterizedTest
    @ValueSource(ints = {0, 4})
    void packsAMixedAtlasValidlyAndNoLargerThanVanilla(int mipLevel)
    {
        List<Sprite> sprites = mixedSprites();

        SkylineStitcher.Layout<Sprite> layout = SkylineStitcher.stitch(sprites, mipLevel, MAX_SIZE, MAX_SIZE);

        assertNotNull(layout);
        assertPowerOfTwo(layout.width());
        assertPowerOfTwo(layout.height());
        assertValid(layout, sprites, mipLevel);

        Stitcher<Sprite> vanilla = new Stitcher<>(MAX_SIZE, MAX_SIZE, mipLevel);
        sprites.forEach(vanilla::registerSprite);
        vanilla.stitch();
        assertTrue((long) layout.width() * layout.height() <= (long) vanilla.getWidth() * vanilla.getHeight(),
            () -> "Skyline " + layout.width() + "x" + layout.height() + " is larger than vanilla " + vanilla.getWidth() + "x" + vanilla.getHeight());
    }

    @Test
    void prefersSquareThenWiderAtlases()
    {
        assertSize(32, 32, SkylineStitcher.stitch(sprites(4, 16, 16), 0, MAX_SIZE, MAX_SIZE));
        assertSize(32, 16, SkylineStitcher.stitch(sprites(2, 16, 16), 0, MAX_SIZE, MAX_SIZE));
        assertSize(16, 64, SkylineStitcher.stitch(sprites(1, 16, 64), 0, MAX_SIZE, MAX_SIZE));
    }

    @Test
    void leavesVanillaToReportSpritesThatDoNotFit()
    {
        assertNull(SkylineStitcher.stitch(sprites(1, 64, 64), 0, 32, 32));
        assertNull(SkylineStitcher.stitch(sprites(5, 16, 16), 0, 32, 32));
        assertNull(SkylineStitcher.stitch(List.of(), 0, MAX_SIZE, MAX_SIZE));
    }

    /** Block textures, large and odd-sized item icons and animation strips, roughly like a big pack set. */
    private static List<Sprite> mixedSprites()
    {
        Random random = new Random(42);
        List<Sprite> sprites = new ArrayList<>();
        int[] squares = {16, 16, 16, 16, 32, 32, 64, 128, 256, 512};
        for (int i = 0; i < 2500; i++)
        {
            int size = squares[random.nextInt(squares.length)];
            sprites.add(new Sprite(name(sprites.size()), size, size));
        }
        for (int i = 0; i < 300; i++)
            sprites.add(new Sprite(name(sprites.size()), 8 + random.nextInt(300), 8 + random.nextInt(300)));
        for (int i = 0; i < 40; i++)
            sprites.add(new Sprite(name(sprites.size()), 16, 16 * (2 + random.nextInt(30))));
        return sprites;
    }

    private static List<Sprite> sprites(int count, int width, int height)
    {
        List<Sprite> sprites = new ArrayList<>();
        for (int i = 0; i < count; i++)
            sprites.add(new Sprite(name(i), width, height));
        return sprites;
    }

    private static ResourceLocation name(int index)
    {
        return ResourceLocation.fromNamespaceAndPath("flansmod", "item/sprite_" + index);
    }

    private static void assertValid(SkylineStitcher.Layout<Sprite> layout, List<Sprite> sprites, int mipLevel)
    {
        Set<Sprite> placed = Collections.newSetFromMap(new IdentityHashMap<>());
        BitSet used = new BitSet(layout.width() * layout.height());
        int step = 1 << mipLevel;
        for (SkylineStitcher.Placement<Sprite> placement : layout.placements())
        {
            Sprite sprite = placement.entry();
            assertTrue(placed.add(sprite), () -> sprite.name() + " placed twice");
            int width = SkylineStitcher.padToMip(sprite.width(), mipLevel);
            int height = SkylineStitcher.padToMip(sprite.height(), mipLevel);
            assertEquals(0, placement.x() % step, () -> sprite.name() + " x is not mip aligned");
            assertEquals(0, placement.y() % step, () -> sprite.name() + " y is not mip aligned");
            assertTrue(placement.x() >= 0 && placement.y() >= 0 && placement.x() + width <= layout.width() && placement.y() + height <= layout.height(),
                () -> sprite.name() + " is out of bounds");
            for (int y = placement.y(); y < placement.y() + height; y++)
            {
                int row = y * layout.width();
                int overlap = used.get(row + placement.x(), row + placement.x() + width).nextSetBit(0);
                assertEquals(-1, overlap, () -> sprite.name() + " overlaps another sprite");
                used.set(row + placement.x(), row + placement.x() + width);
            }
        }
        assertEquals(sprites.size(), placed.size());
    }

    private static void assertSize(int width, int height, SkylineStitcher.Layout<Sprite> layout)
    {
        assertNotNull(layout);
        assertEquals(width + "x" + height, layout.width() + "x" + layout.height());
    }

    private static void assertPowerOfTwo(int value)
    {
        assertEquals(1, Integer.bitCount(value), () -> value + " is not a power of two");
    }

    private record Sprite(ResourceLocation name, int width, int height) implements Stitcher.Entry
    {}
}
