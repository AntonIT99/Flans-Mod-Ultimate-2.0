package com.flansmodultimate.client.model;

import com.flansmodultimate.FlansMod;
import com.flansmodultimate.client.render.texture.ImageShrinker;
import com.flansmodultimate.util.FlansLog;
import com.mojang.blaze3d.platform.NativeImage;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.lwjgl.opengl.ATIMeminfo;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GLCapabilities;
import org.lwjgl.opengl.NVXGPUMemoryInfo;

import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.SpriteLoader;
import net.minecraft.client.renderer.texture.StitcherException;
import net.minecraft.client.resources.metadata.animation.AnimationMetadataSection;
import net.minecraft.client.resources.metadata.animation.FrameSize;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Function;

/**
 * Fits the item icon atlas into what the graphics card can hold. Before stitching, the icons are checked against the
 * largest texture the card supports and, where the driver reports it, a share of its video memory; icons too large for
 * either are halved up front. Should the stitcher still find no room, the icons are halved again and stitched anew, so a
 * weaker card gets smaller icons instead of a crash. Only single-frame content-pack icons are scaled.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ItemIconAtlasFit
{
    /** Item icons are drawn at 16 GUI pixels, so they are never scaled below that. */
    static final int MIN_LIMIT = ItemIconAtlas.FALLBACK_ICON_SIZE;
    private static final int BYTES_PER_PIXEL = 4;
    /** Share of the dedicated video memory an NVIDIA driver reports that the icon atlas may take. */
    private static final int DEDICATED_MEMORY_SHARE = 4;
    /** Share of the free texture memory an AMD driver reports that the icon atlas may take. */
    private static final int FREE_MEMORY_SHARE = 2;
    private static final ThreadLocal<Boolean> STITCHING = ThreadLocal.withInitial(() -> Boolean.FALSE);

    /** Width, height and whether the icon may be scaled down. */
    record IconSize(int width, int height, boolean shrinkable)
    {}

    /** Whether this thread is inside the stitch this class runs, which then takes the vanilla path. */
    public static boolean isStitching()
    {
        return STITCHING.get();
    }

    /**
     * The video memory, in bytes, the icon atlas may take, or {@link Long#MAX_VALUE} when the driver does not say. Needs the
     * render thread's OpenGL context.
     */
    static long queryVideoMemoryBudget()
    {
        try
        {
            GLCapabilities capabilities = GL.getCapabilities();
            if (capabilities.GL_NVX_gpu_memory_info)
            {
                long kibibytes = GL11.glGetInteger(NVXGPUMemoryInfo.GL_GPU_MEMORY_INFO_DEDICATED_VIDMEM_NVX);
                if (kibibytes > 0)
                    return kibibytes * 1024L / DEDICATED_MEMORY_SHARE;
            }
            if (capabilities.GL_ATI_meminfo)
            {
                int[] free = new int[4];
                GL11.glGetIntegerv(ATIMeminfo.GL_TEXTURE_FREE_MEMORY_ATI, free);
                if (free[0] > 0)
                    return free[0] * 1024L / FREE_MEMORY_SHARE;
            }
        }
        catch (IllegalStateException e)
        {
            // No OpenGL context on this thread: leave the atlas to the texture size limit alone.
        }
        return Long.MAX_VALUE;
    }

    /**
     * Stitches {@code contents} with {@code stitcher}, halving the content-pack icons until they fit.
     *
     * @param maxTextureSize
     *            the largest texture side the graphics card supports
     * @param memoryBudget
     *            the bytes the atlas may take
     * @param executor
     *            runs the downscaling of the icons side by side
     */
    public static SpriteLoader.Preparations stitch(List<SpriteContents> contents, int maxTextureSize, long memoryBudget, Executor executor,
        Function<List<SpriteContents>, SpriteLoader.Preparations> stitcher)
    {
        long maxPixels = Math.min((long) maxTextureSize * maxTextureSize, memoryBudget / BYTES_PER_PIXEL);
        List<IconSize> sizes = contents.stream().map(content -> new IconSize(content.width(), content.height(), shrinkable(content))).toList();
        int largest = largestShrinkableSide(sizes);
        int limit = startingLimit(sizes, largest, maxPixels);
        RuntimeException failure = null;
        while (true)
        {
            List<SpriteContents> attempt = limit == 0 ? contents : shrink(contents, limit, executor);
            SpriteLoader.Preparations prepared = null;
            try
            {
                prepared = stitchGuarded(attempt, stitcher);
            }
            catch (RuntimeException e)
            {
                if (!(e.getCause() instanceof StitcherException))
                {
                    closeCopies(attempt, contents);
                    throw e;
                }
                failure = e;
            }
            int next = nextLimit(limit, largest);
            boolean last = next < MIN_LIMIT;
            if (prepared != null && ((long) prepared.width() * prepared.height() <= maxPixels || last))
            {
                closeReplaced(contents, attempt);
                if (limit != 0)
                {
                    FlansLog.log.warn("Content-pack item icons were scaled to at most {} px to fit the graphics card: {}x{} atlas, largest texture {} px{}. Lower itemIconSizeLimit to skip this.",
                        limit, prepared.width(), prepared.height(), maxTextureSize, memoryBudget == Long.MAX_VALUE ? "" : ", video memory budget " + memoryBudget / (1024L * 1024L) + " MiB");
                }
                return prepared;
            }
            closeCopies(attempt, contents);
            if (last)
                throw failure;
            limit = next;
        }
    }

    private static SpriteLoader.Preparations stitchGuarded(List<SpriteContents> attempt, Function<List<SpriteContents>, SpriteLoader.Preparations> stitcher)
    {
        STITCHING.set(Boolean.TRUE);
        try
        {
            return stitcher.apply(attempt);
        }
        finally
        {
            STITCHING.set(Boolean.FALSE);
        }
    }

    /** The first icon size limit to try: none when the icons can fit, otherwise the largest one whose icons cover few enough pixels. */
    static int startingLimit(List<IconSize> sizes, int largest, long maxPixels)
    {
        if (pixels(sizes, 0) <= maxPixels)
            return 0;
        int limit = nextLimit(0, largest);
        while (limit >= MIN_LIMIT && pixels(sizes, limit) > maxPixels)
            limit = nextLimit(limit, largest);
        return Math.max(limit, MIN_LIMIT);
    }

    /** The largest power of two below the current limit, or below the largest icon side when there is no limit yet. */
    static int nextLimit(int limit, int largest)
    {
        int current = limit == 0 ? largest : limit;
        return current <= 1 ? 0 : Integer.highestOneBit(current - 1);
    }

    /** The pixels the icons cover once scaled to {@code limit}; the stitcher needs at least this much room. */
    static long pixels(List<IconSize> sizes, int limit)
    {
        long pixels = 0;
        for (IconSize size : sizes)
        {
            if (size.shrinkable() && limit > 0 && Math.max(size.width(), size.height()) > limit)
                pixels += (long) scaled(size.width(), size, limit) * scaled(size.height(), size, limit);
            else
                pixels += (long) size.width() * size.height();
        }
        return pixels;
    }

    private static int largestShrinkableSide(List<IconSize> sizes)
    {
        return sizes.stream().filter(IconSize::shrinkable).mapToInt(size -> Math.max(size.width(), size.height())).max().orElse(0);
    }

    /** Scales a side the way {@link ItemIconSpriteSource} applies the configured limit. */
    private static int scaled(int side, IconSize size, int limit)
    {
        float scale = (float) limit / Math.max(size.width(), size.height());
        return Math.max(1, Math.round(side * scale));
    }

    /** Single-frame content-pack icons; animated and custom sprites keep their size. */
    private static boolean shrinkable(SpriteContents content)
    {
        NativeImage image = content.getOriginalImage();
        return content.getClass() == SpriteContents.class && FlansMod.FLANSMOD_ID.equals(content.name().getNamespace()) && image.getWidth() == content.width()
            && image.getHeight() == content.height();
    }

    private static List<SpriteContents> shrink(List<SpriteContents> contents, int limit, Executor executor)
    {
        List<CompletableFuture<SpriteContents>> scaled = new ArrayList<>(contents.size());
        for (SpriteContents content : contents)
        {
            if (shrinkable(content) && Math.max(content.width(), content.height()) > limit)
                scaled.add(CompletableFuture.supplyAsync(() -> shrink(content, limit), executor));
            else
                scaled.add(CompletableFuture.completedFuture(content));
        }
        return scaled.stream().map(CompletableFuture::join).toList();
    }

    // The Forge overload only adds custom-loader metadata, and shrinkable icons have none.
    @SuppressWarnings("deprecation")
    private static SpriteContents shrink(SpriteContents content, int limit)
    {
        IconSize size = new IconSize(content.width(), content.height(), true);
        int width = scaled(content.width(), size, limit);
        int height = scaled(content.height(), size, limit);
        NativeImage image = ImageShrinker.shrink(content.getOriginalImage(), width, height);
        return new SpriteContents(content.name(), new FrameSize(width, height), image, AnimationMetadataSection.EMPTY);
    }

    /** Frees the scaled copies of an attempt that was not kept. */
    private static void closeCopies(List<SpriteContents> attempt, List<SpriteContents> originals)
    {
        for (int i = 0; i < attempt.size(); i++)
        {
            if (attempt.get(i) != originals.get(i))
                attempt.get(i).close();
        }
    }

    /** Frees the originals a kept attempt replaced with scaled copies. */
    private static void closeReplaced(List<SpriteContents> originals, List<SpriteContents> kept)
    {
        for (int i = 0; i < originals.size(); i++)
        {
            if (kept.get(i) != originals.get(i))
                originals.get(i).close();
        }
    }
}
