package com.flansmodultimate.client.model;

import com.flansmodultimate.FlansMod;
import com.mojang.blaze3d.platform.NativeImage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.SpriteLoader;
import net.minecraft.client.renderer.texture.Stitcher;
import net.minecraft.client.renderer.texture.StitcherException;
import net.minecraft.client.resources.metadata.animation.AnimationMetadataSection;
import net.minecraft.client.resources.metadata.animation.FrameSize;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ItemIconAtlasFitTest
{
    private static final int UNLIMITED_TEXTURE = 32768;

    private final List<SpriteContents> created = new ArrayList<>();
    private final List<List<SpriteContents>> attempts = new ArrayList<>();

    @AfterEach
    void close()
    {
        attempts.stream().flatMap(List::stream).filter(sprite -> !created.contains(sprite)).distinct().forEach(SpriteContents::close);
        created.forEach(SpriteContents::close);
    }

    @Test
    void halvesBelowTheCurrentLimit()
    {
        assertEquals(256, ItemIconAtlasFit.nextLimit(0, 300));
        assertEquals(256, ItemIconAtlasFit.nextLimit(0, 512));
        assertEquals(128, ItemIconAtlasFit.nextLimit(256, 512));
        assertEquals(8, ItemIconAtlasFit.nextLimit(16, 512));
    }

    @Test
    void startsWithoutALimitWhenTheIconsCanFit()
    {
        List<ItemIconAtlasFit.IconSize> sizes = List.of(new ItemIconAtlasFit.IconSize(256, 256, true), new ItemIconAtlasFit.IconSize(256, 128, true));

        assertEquals(0, ItemIconAtlasFit.startingLimit(sizes, 256, 256L * 256 + 256 * 128));
    }

    @Test
    void startsAtTheLargestLimitWhoseIconsCoverFewEnoughPixels()
    {
        List<ItemIconAtlasFit.IconSize> sizes = List.of(new ItemIconAtlasFit.IconSize(256, 256, true), new ItemIconAtlasFit.IconSize(256, 128, true),
            new ItemIconAtlasFit.IconSize(64, 64, false));

        // At 128 px: 128x128 + 128x64 + the fixed 64x64.
        assertEquals(128, ItemIconAtlasFit.startingLimit(sizes, 256, 128L * 128 + 128 * 64 + 64 * 64));
        assertEquals(64, ItemIconAtlasFit.startingLimit(sizes, 256, 128L * 128 + 128 * 64 + 64 * 64 - 1));
    }

    @Test
    void keepsIconsThatFit()
    {
        List<SpriteContents> contents = List.of(icon("a", 256, 256), icon("b", 128, 128));

        ItemIconAtlasFit.stitch(contents, UNLIMITED_TEXTURE, Long.MAX_VALUE, Runnable::run, stitcher(Integer.MAX_VALUE));

        assertEquals(1, attempts.size());
        assertSame(contents, attempts.get(0));
    }

    @Test
    void halvesTheIconsUntilTheStitcherFindsRoom()
    {
        List<SpriteContents> contents = List.of(icon("a", 256, 256), icon("b", 256, 128), icon("c", 32, 32));

        ItemIconAtlasFit.stitch(contents, UNLIMITED_TEXTURE, Long.MAX_VALUE, Runnable::run, stitcher(64));

        List<SpriteContents> kept = attempts.get(attempts.size() - 1);
        assertEquals(3, attempts.size());
        assertEquals(List.of(64, 64, 32), kept.stream().map(SpriteContents::width).toList());
        assertEquals(List.of(64, 32, 32), kept.stream().map(SpriteContents::height).toList());
        assertSame(contents.get(2), kept.get(2));
    }

    @Test
    void scalesTheIconsUpFrontWhenTheyExceedTheVideoMemoryBudget()
    {
        List<SpriteContents> contents = List.of(icon("a", 256, 256), icon("b", 256, 256), icon("c", 256, 256), icon("d", 256, 256));

        ItemIconAtlasFit.stitch(contents, UNLIMITED_TEXTURE, 4L * 128 * 128 * 4, Runnable::run, stitcher(Integer.MAX_VALUE));

        assertEquals(1, attempts.size());
        assertTrue(attempts.get(0).stream().allMatch(sprite -> sprite.width() == 128 && sprite.height() == 128));
    }

    @Test
    void leavesSpritesOfOtherNamespacesAlone()
    {
        SpriteContents vanilla = sprite(ResourceLocation.fromNamespaceAndPath("minecraft", "item/big"), 256, 256);
        List<SpriteContents> contents = List.of(vanilla, icon("a", 256, 256));

        ItemIconAtlasFit.stitch(contents, UNLIMITED_TEXTURE, Long.MAX_VALUE, Runnable::run, stitcher(128, vanilla));

        List<SpriteContents> kept = attempts.get(attempts.size() - 1);
        assertSame(vanilla, kept.get(0));
        assertEquals(128, kept.get(1).width());
    }

    @Test
    void reportsTheStitchFailureOnceTheIconsCannotShrinkFurther()
    {
        List<SpriteContents> contents = List.of(icon("a", 64, 64));

        RuntimeException failure = assertThrows(RuntimeException.class, () -> ItemIconAtlasFit.stitch(contents, UNLIMITED_TEXTURE, Long.MAX_VALUE, Runnable::run, stitcher(8)));

        assertTrue(failure.getCause() instanceof StitcherException);
        assertEquals(List.of(64, 32, 16), attempts.stream().map(attempt -> attempt.get(0).width()).toList());
        assertFalse(ItemIconAtlasFit.isStitching());
    }

    @Test
    void passesOtherFailuresOn()
    {
        List<SpriteContents> contents = List.of(icon("a", 64, 64));
        IllegalStateException failure = new IllegalStateException("broken");

        assertSame(failure, assertThrows(IllegalStateException.class, () -> ItemIconAtlasFit.stitch(contents, UNLIMITED_TEXTURE, Long.MAX_VALUE, Runnable::run, attempt ->
        {
            throw failure;
        })));
    }

    /** A stitcher that finds no room while any sprite other than {@code ignored} is wider or taller than {@code largest}. */
    private Function<List<SpriteContents>, SpriteLoader.Preparations> stitcher(int largest, SpriteContents... ignored)
    {
        List<SpriteContents> fixed = List.of(ignored);
        return attempt ->
        {
            assertTrue(ItemIconAtlasFit.isStitching());
            attempts.add(attempt);
            for (SpriteContents sprite : attempt)
            {
                if (!fixed.contains(sprite) && Math.max(sprite.width(), sprite.height()) > largest)
                    throw new RuntimeException(new StitcherException(sprite, List.<Stitcher.Entry>copyOf(attempt)));
            }
            long pixels = attempt.stream().mapToLong(sprite -> (long) sprite.width() * sprite.height()).sum();
            int side = (int) Math.ceil(Math.sqrt(pixels));
            return new SpriteLoader.Preparations(side, side, 0, null, Map.of(), CompletableFuture.completedFuture(null));
        };
    }

    private SpriteContents icon(String name, int width, int height)
    {
        return sprite(ResourceLocation.fromNamespaceAndPath(FlansMod.FLANSMOD_ID, "item/" + name), width, height);
    }

    // The Forge overload only adds custom-loader metadata.
    @SuppressWarnings("deprecation")
    private SpriteContents sprite(ResourceLocation name, int width, int height)
    {
        SpriteContents sprite = new SpriteContents(name, new FrameSize(width, height), new NativeImage(width, height, false), AnimationMetadataSection.EMPTY);
        created.add(sprite);
        return sprite;
    }
}
