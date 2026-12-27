package com.flansmodultimate.client.render.effects;

import com.mojang.blaze3d.platform.NativeImage;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import java.util.Random;

/**
 * Pictures of light for {@link GlowCanvas}, worked out once when they are first needed. Black adds nothing and the picture is opaque
 * throughout, as the shaders leave out what is nearly transparent. Render thread.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class GlowTextures
{
    private static final int GLOW_SIZE = 64;
    private static final int WISP_SIZE = 128;
    private static final int OCTAVES = 4;

    @Nullable
    private static ResourceLocation glow;
    @Nullable
    private static ResourceLocation wisps;

    private interface Shade
    {
        float at(int x, int y);
    }

    /** A round spot of light, bright in the middle and gone at the edge. */
    static ResourceLocation glow()
    {
        if (glow == null)
            glow = create("flansmodultimate_glow", GLOW_SIZE, (x, y) -> spot(distance(x, y)));
        return glow;
    }

    /** Thin streaks of light like drawn-out smoke, which repeat without a seam. */
    static ResourceLocation wisps()
    {
        if (wisps == null)
        {
            float[][] bend = noise(new Random(7L), 4, 3);
            float[][] fibres = noise(new Random(11L), 4, OCTAVES);
            wisps = create("flansmodultimate_wisps", WISP_SIZE, (x, y) ->
            {
                // Bending the noise by another one draws its spots out into fibres.
                int bent = Math.round((bend[x][y] - 0.5F) * WISP_SIZE * 0.6F);
                float value = fibres[(x + bent) & WISP_SIZE - 1][(y - bent) & WISP_SIZE - 1];
                float ridge = 1F - Math.min(1F, Math.abs(value - 0.5F) * 6F);
                return 0.18F * value + 0.82F * ridge * ridge;
            });
        }
        return wisps;
    }

    private static float distance(int x, int y)
    {
        float half = (GLOW_SIZE - 1) / 2F;
        return (float) Math.hypot(x - half, y - half) / half;
    }

    /** Strength of the light at a share of the radius from the middle. */
    static float spot(float distance)
    {
        float rest = Math.max(0F, 1F - distance);
        // A narrow core within a wide faint halo, both of which end at the edge.
        return Math.min(1F, 0.35F * rest * rest + 0.9F * (float) Math.exp(-distance * distance * 14F) * Math.min(1F, rest * 4F));
    }

    /** Smooth noise from 0 to 1 that repeats at the edges, coarse first and finer with every octave. */
    private static float[][] noise(Random random, int cells, int octaves)
    {
        float[][] result = new float[WISP_SIZE][WISP_SIZE];
        float total = 0F;
        float weight = 1F;
        for (int octave = 0; octave < octaves; octave++)
        {
            int count = cells << octave;
            float[][] grid = new float[count][count];
            for (float[] row : grid)
                for (int i = 0; i < count; i++)
                    row[i] = random.nextFloat();
            for (int x = 0; x < WISP_SIZE; x++)
                for (int y = 0; y < WISP_SIZE; y++)
                    result[x][y] += weight * sample(grid, (float) x * count / WISP_SIZE, (float) y * count / WISP_SIZE);
            total += weight;
            weight *= 0.5F;
        }
        for (float[] row : result)
            for (int i = 0; i < WISP_SIZE; i++)
                row[i] /= total;
        return result;
    }

    private static float sample(float[][] grid, float x, float y)
    {
        int count = grid.length;
        int left = Mth.floor(x);
        int top = Mth.floor(y);
        float along = (float) Mth.smoothstep(x - left);
        float down = (float) Mth.smoothstep(y - top);
        float upper = Mth.lerp(along, grid[left % count][top % count], grid[(left + 1) % count][top % count]);
        float lower = Mth.lerp(along, grid[left % count][(top + 1) % count], grid[(left + 1) % count][(top + 1) % count]);
        return Mth.lerp(down, upper, lower);
    }

    private static ResourceLocation create(String name, int size, Shade shade)
    {
        DynamicTexture texture = new DynamicTexture(size, size, false);
        NativeImage image = texture.getPixels();
        if (image != null)
            for (int x = 0; x < size; x++)
                for (int y = 0; y < size; y++)
                {
                    int value = Mth.clamp(Math.round(shade.at(x, y) * 255F), 0, 255);
                    image.setPixelRGBA(x, y, 0xFF000000 | value << 16 | value << 8 | value);
                }
        texture.upload();
        return Minecraft.getInstance().getTextureManager().register(name, texture);
    }
}
