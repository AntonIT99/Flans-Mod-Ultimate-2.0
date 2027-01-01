package com.flansmodultimate.client.render.light;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import net.minecraft.util.Mth;

/**
 * Light of one colour around a line, such as a blade, or in a cone from its start. Positions are relative to the camera,
 * with the axes of the world.
 *
 * @param radius
 *            distance in blocks at which the light has faded to nothing
 * @param direction
 *            where the cone points, or zero for light to all sides
 * @param innerCos
 *            cosine of the angle up to which the cone has its full strength
 * @param outerCos
 *            cosine of the angle at which the cone ends
 * @param tint
 *            how far white light that is already there takes on the colour, from 0 to 1
 */
public record ColouredLight(Vector3f from, Vector3f to, float red, float green, float blue, float radius, float strength, Vector3f direction, float innerCos, float outerCos, float tint)
{
    private static final float MIN_W = 0.05F;

    public static ColouredLight around(Vector3f from, Vector3f to, float red, float green, float blue, float radius, float strength)
    {
        return new ColouredLight(from, to, red, green, blue, radius, strength, new Vector3f(), -1F, -1F, 0F);
    }

    /** Light of a block, which Minecraft has already spread in white. */
    public static ColouredLight block(Vector3f position, float red, float green, float blue, float radius, float strength, float tint)
    {
        return new ColouredLight(position, position, red, green, blue, radius, strength, new Vector3f(), -1F, -1F, tint);
    }

    public static ColouredLight cone(Vector3f from, Vector3f direction, float red, float green, float blue, float radius, float strength, float innerDegrees, float outerDegrees)
    {
        return new ColouredLight(from, from, red, green, blue, radius, strength, new Vector3f(direction).normalize(), Mth.cos(innerDegrees * Mth.DEG_TO_RAD), Mth.cos(outerDegrees * Mth.DEG_TO_RAD),
            0F);
    }

    float distanceSquared()
    {
        return Math.min(from.lengthSquared(), to.lengthSquared());
    }

    /**
     * The part of the screen the light can reach, as x, y, width and height in pixels from the lower left corner. Null if it
     * reaches none; the whole screen if the camera is close enough to be inside.
     */
    // Null is the documented answer for a light out of view.
    @SuppressWarnings("java:S1168")
    public int[] screenBounds(Matrix4f viewProjection, int width, int height)
    {
        float minX = 1F;
        float minY = 1F;
        float maxX = -1F;
        float maxY = -1F;
        int behind = 0;
        for (int corner = 0; corner < 8; corner++)
        {
            float x = (corner & 1) == 0 ? Math.min(from.x, to.x) - radius : Math.max(from.x, to.x) + radius;
            float y = (corner & 2) == 0 ? Math.min(from.y, to.y) - radius : Math.max(from.y, to.y) + radius;
            float z = (corner & 4) == 0 ? Math.min(from.z, to.z) - radius : Math.max(from.z, to.z) + radius;
            Vector4f clip = viewProjection.transform(new Vector4f(x, y, z, 1F));
            if (clip.w < MIN_W)
            {
                behind++;
                continue;
            }
            minX = Math.min(minX, clip.x / clip.w);
            minY = Math.min(minY, clip.y / clip.w);
            maxX = Math.max(maxX, clip.x / clip.w);
            maxY = Math.max(maxY, clip.y / clip.w);
        }
        if (behind == 8)
            return null;
        if (behind > 0)
            return new int[]{0, 0, width, height};
        int left = Mth.clamp(Mth.floor((minX + 1F) * 0.5F * width), 0, width);
        int bottom = Mth.clamp(Mth.floor((minY + 1F) * 0.5F * height), 0, height);
        int right = Mth.clamp(Mth.ceil((maxX + 1F) * 0.5F * width), 0, width);
        int top = Mth.clamp(Mth.ceil((maxY + 1F) * 0.5F * height), 0, height);
        return right <= left || top <= bottom ? null : new int[]{left, bottom, right - left, top - bottom};
    }
}