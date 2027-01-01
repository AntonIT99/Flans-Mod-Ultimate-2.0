package com.flansmodultimate.client.render.light;

import com.mojang.blaze3d.platform.NativeImage;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;

import java.io.IOException;
import java.io.InputStream;
import java.util.*;

/**
 * The colour in which something with a texture shines. Bright and colourful pixels count most: a lamp shines like its
 * glass, not like its frame. Render thread.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class TextureColours
{
    /** About this many pixels are looked at along each side. Glow textures often have only a few lit ones, which must not be missed. */
    private static final int SAMPLES = 512;
    private static final Map<ResourceLocation, Optional<Vector3f>> files = new HashMap<>();

    /** An ABGR pixel. */
    @FunctionalInterface
    private interface Pixels
    {
        int at(int x, int y);
    }

    /** The colour of a texture file, or {@code null} if it cannot be read. */
    @Nullable
    static Vector3f of(ResourceLocation texture)
    {
        return files.computeIfAbsent(texture, TextureColours::read).orElse(null);
    }

    static Vector3f of(TextureAtlasSprite sprite)
    {
        return average(sprite.contents().width(), sprite.contents().height(), (x, y) -> sprite.getPixelRGBA(0, x, y));
    }

    /** Textures may have changed with the resource packs. */
    static void clear()
    {
        files.clear();
    }

    private static Optional<Vector3f> read(ResourceLocation texture)
    {
        try (InputStream stream = Minecraft.getInstance().getResourceManager().open(texture); NativeImage image = NativeImage.read(stream))
        {
            return Optional.of(average(image.getWidth(), image.getHeight(), image::getPixelRGBA));
        }
        catch (IOException | RuntimeException exception)
        {
            return Optional.empty();
        }
    }

    private static Vector3f average(int width, int height, Pixels pixels)
    {
        Vector3f sum = new Vector3f();
        int stepX = Math.max(1, width / SAMPLES);
        int stepY = Math.max(1, height / SAMPLES);
        for (int x = 0; x < width; x += stepX)
        {
            for (int y = 0; y < height; y += stepY)
            {
                int abgr = pixels.at(x, y);
                if (abgr >>> 24 < 128)
                    continue;
                Vector3f pixel = new Vector3f((abgr & 255) / 255F, (abgr >> 8 & 255) / 255F, (abgr >> 16 & 255) / 255F);
                sum.add(pixel.mul(weight(pixel)));
            }
        }
        return normalise(sum);
    }

    static float weight(Vector3f pixel)
    {
        float brightness = Math.max(pixel.x, Math.max(pixel.y, pixel.z));
        float saturation = saturation(pixel);
        return brightness * brightness * (0.05F + saturation * saturation);
    }

    /** From 0 for grey to 1 for a pure colour. */
    static float saturation(Vector3f colour)
    {
        float brightness = Math.max(colour.x, Math.max(colour.y, colour.z));
        return brightness <= 0F ? 0F : 1F - Math.min(colour.x, Math.min(colour.y, colour.z)) / brightness;
    }

    /** Scales the colour to full brightness; without any, the light is white. */
    static Vector3f normalise(Vector3f colour)
    {
        float brightness = Math.max(colour.x, Math.max(colour.y, colour.z));
        return brightness <= 0F ? new Vector3f(1F) : new Vector3f(colour).div(brightness);
    }
}
