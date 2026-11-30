package com.flansmodultimate.client.distant;

import com.flansmodultimate.FlansModTextures;
import com.flansmodultimate.common.paintjob.Paintjob;
import com.flansmodultimate.common.types.DriveableType;
import com.flansmodultimate.util.FlansLog;
import com.mojang.blaze3d.platform.NativeImage;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.util.FastColor;

import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/** The colours of a driveable's skin for its distant shapes: its average, which is all a few boxes can show, and its pixels for a voxel shape. Render thread. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class DistantTextureColors
{
    /** Olive grey, for a skin that cannot be read. */
    private static final int FALLBACK = 0xFF5E6150;
    /** Remembered for a skin that cannot be read, so that it is not opened again; no average is transparent. */
    private static final int UNREADABLE = 0;
    /** Pixels sampled along each side of a skin. */
    private static final int SAMPLES_PER_SIDE = 64;
    /** Most pixels kept along each side of a skin for the colours of a voxel shape. */
    private static final int SKIN_PIXELS_PER_SIDE = 256;
    private static final Map<ResourceLocation, Integer> colors = new HashMap<>();
    private static final Map<ResourceLocation, Optional<Skin>> skins = new HashMap<>();

    /** Opaque average colour of the skin a driveable of this type and paintjob is drawn with. */
    public static int of(DriveableType type, int paintjobId)
    {
        Paintjob paintjob = type.getPaintjob(paintjobId);
        ResourceLocation texture = paintjob != null && paintjob.getTexture() != null ? paintjob.getTexture() : type.getTexture();
        return texture == null || FlansModTextures.FALLBACK_TEXTURE.equals(texture) ? FALLBACK : sample(texture, FALLBACK);
    }

    /**
     * Opaque average colour of the skin an entity standing in for a driveable of this type is drawn with: the type's own
     * skin when the entity has none or its skin cannot be read, as one downloaded at run time.
     */
    public static int of(DriveableType type, @Nullable ResourceLocation skin)
    {
        int own = of(type, 0);
        return skin == null ? own : sample(skin, own);
    }

    /**
     * The colours of a skin by texture coordinate, each multiplied by the type's own colour as the driveable renderer
     * multiplies them. A skin that cannot be read has the given colour everywhere.
     *
     * @param tint
     *            the type's colour as RGB
     */
    public static DistantVoxelShapes.SkinColors skin(ResourceLocation texture, int tint, int unreadable)
    {
        Skin skin = skins.computeIfAbsent(texture, DistantTextureColors::readSkin).orElse(null);
        int red = tint >> 16 & 0xFF;
        int green = tint >> 8 & 0xFF;
        int blue = tint & 0xFF;
        if (skin == null)
        {
            int flat = tinted(unreadable | 0xFF000000, red, green, blue);
            return (u, v) -> flat;
        }
        return (u, v) -> tinted(skin.at(u, v), red, green, blue);
    }

    private static int tinted(int argb, int red, int green, int blue)
    {
        return argb & 0xFF000000 | (argb >> 16 & 0xFF) * red / 255 << 16 | (argb >> 8 & 0xFF) * green / 255 << 8 | (argb & 0xFF) * blue / 255;
    }

    private static int sample(ResourceLocation texture, int unreadable)
    {
        int color = colors.computeIfAbsent(texture, DistantTextureColors::read);
        return color == UNREADABLE ? unreadable : color;
    }

    public static void clear()
    {
        colors.clear();
        skins.clear();
    }

    private static Optional<Skin> readSkin(ResourceLocation texture)
    {
        Optional<Resource> resource = Minecraft.getInstance().getResourceManager().getResource(texture);
        if (resource.isEmpty())
            return Optional.empty();

        try (InputStream stream = resource.get().open(); NativeImage image = NativeImage.read(stream))
        {
            int width = Math.min(image.getWidth(), SKIN_PIXELS_PER_SIDE);
            int height = Math.min(image.getHeight(), SKIN_PIXELS_PER_SIDE);
            if (width <= 0 || height <= 0)
                return Optional.empty();
            int[] argb = new int[width * height];
            for (int y = 0; y < height; y++)
            {
                for (int x = 0; x < width; x++)
                {
                    // Native images hold ABGR
                    int pixel = image.getPixelRGBA(x * image.getWidth() / width, y * image.getHeight() / height);
                    argb[y * width + x] = FastColor.ARGB32.color(FastColor.ABGR32.alpha(pixel), FastColor.ABGR32.red(pixel), FastColor.ABGR32.green(pixel), FastColor.ABGR32.blue(pixel));
                }
            }
            return Optional.of(new Skin(width, height, argb));
        }
        catch (Exception exception)
        {
            FlansLog.log.debug("Could not read {} for the colours of its distant shape", texture, exception);
            return Optional.empty();
        }
    }

    /** A skin scaled down to what a distant shape can show of it, as ARGB by row. */
    @SuppressWarnings("java:S6218") // Held, never compared: two skins are the same only when they are one
    private record Skin(int width, int height, int[] argb)
    {
        private int at(float u, float v)
        {
            int x = Math.floorMod((int) Math.floor(u * width), width);
            int y = Math.floorMod((int) Math.floor(v * height), height);
            return argb[y * width + x];
        }
    }

    private static int read(ResourceLocation texture)
    {
        Optional<Resource> resource = Minecraft.getInstance().getResourceManager().getResource(texture);
        if (resource.isEmpty())
            return UNREADABLE;

        try (InputStream stream = resource.get().open(); NativeImage image = NativeImage.read(stream))
        {
            long red = 0;
            long green = 0;
            long blue = 0;
            long count = 0;
            int stepX = Math.max(1, image.getWidth() / SAMPLES_PER_SIDE);
            int stepY = Math.max(1, image.getHeight() / SAMPLES_PER_SIDE);
            for (int y = 0; y < image.getHeight(); y += stepY)
            {
                for (int x = 0; x < image.getWidth(); x += stepX)
                {
                    // Native images hold ABGR; unused atlas space is transparent and must not grey the average
                    int pixel = image.getPixelRGBA(x, y);
                    if (FastColor.ABGR32.alpha(pixel) < 128)
                        continue;
                    red += FastColor.ABGR32.red(pixel);
                    green += FastColor.ABGR32.green(pixel);
                    blue += FastColor.ABGR32.blue(pixel);
                    count++;
                }
            }
            if (count == 0)
                return UNREADABLE;
            return 0xFF000000 | (int) (red / count) << 16 | (int) (green / count) << 8 | (int) (blue / count);
        }
        catch (Exception exception)
        {
            FlansLog.log.debug("Could not read {} for its distant colour", texture, exception);
            return UNREADABLE;
        }
    }
}
