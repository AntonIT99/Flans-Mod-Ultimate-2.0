package com.flansmodultimate.client.distant;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * How the distant shapes the mod draws itself are fitted to the view: how large they are on screen, where an
 * aircraft beyond the vanilla chunks is put so that the far clip plane keeps it, and how much haze covers it.
 * Pure arithmetic.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class DistantContactOptics
{
    /**
     * How far along the view's depth an aircraft beyond the vanilla chunks is drawn. The far clip plane lies four
     * render distances away and the vanilla terrain ends within two, even towards the corners of its square and
     * straight up or down, so this is behind all of that terrain and in front of the plane.
     */
    static final double SKY_DEPTH_FRACTION = 0.75D;
    /** How much of an aircraft's colour the haze takes where the vanilla chunks end, and at the end of its range. */
    static final float HAZE_NEAR = 0.3F;
    static final float HAZE_FAR = 0.85F;

    /** Pixels a block one block away from the camera covers, from the projection's vertical scale. */
    static float pixelsPerBlock(float projectionScaleY, int viewportHeight)
    {
        float pixels = Math.abs(projectionScaleY) * viewportHeight * 0.5F;
        return Float.isFinite(pixels) ? pixels : 0F;
    }

    /** Pixels a length of {@code extent} blocks spans on screen, or infinitely many where that cannot be told. */
    static float spanPixels(double extent, double distance, float pixelsPerBlock)
    {
        // Written so that NaN leaves the shape as it is
        if (extent > 0D && distance > extent && pixelsPerBlock > 0F)
            return (float) (extent * pixelsPerBlock / distance);
        return Float.POSITIVE_INFINITY;
    }

    /**
     * Whether a shape is too thin on screen to be sure of a pixel, and so gets a dot of the least size.
     *
     * @param thickness
     *            the least of the shape's three extents, in blocks
     * @param minPixels
     *            the least size on screen in pixels; 0 for no dots
     */
    static boolean needsDot(double thickness, double distance, float pixelsPerBlock, float minPixels)
    {
        return minPixels > 0F && spanPixels(thickness, distance, pixelsPerBlock) < minPixels;
    }

    /**
     * Whether nothing of a shape reaches past its dot, so that the dot is all there is to draw of it.
     *
     * @param reach
     *            how far the shape reaches from its origin, in blocks
     */
    static boolean fitsInDot(double reach, double distance, float pixelsPerBlock, float minPixels)
    {
        return spanPixels(2D * reach, distance, pixelsPerBlock) <= minPixels;
    }

    /** Half the width in blocks of a dot that spans {@code pixels} on screen at the given distance. */
    static float dotHalfSize(float pixels, double distance, float pixelsPerBlock)
    {
        return (float) (pixels * 0.5D * distance / pixelsPerBlock);
    }

    /**
     * Scale about the camera that brings a shape within the far clip plane without changing where and how large it
     * is on screen; 1 for a shape that is near enough already.
     */
    static float depthScale(double distance, double depthFar)
    {
        double limit = depthFar * SKY_DEPTH_FRACTION;
        if (limit > 0D && distance > limit)
            return (float) (limit / distance);
        return 1F;
    }

    /**
     * How much of an aircraft's colour the haze takes, between none and all.
     *
     * @param edge
     *            distance at which the vanilla chunks end, in blocks
     * @param range
     *            distance up to which aircraft are drawn, in blocks
     */
    static float haze(double distance, double edge, double range)
    {
        if (range <= edge)
            return HAZE_FAR;
        double along = Math.min(1D, Math.max(0D, (distance - edge) / (range - edge)));
        return (float) (HAZE_NEAR + (HAZE_FAR - HAZE_NEAR) * along);
    }

    /**
     * Where between the fog's start and end a vertex must lie for the fog to take {@code fraction} of its colour.
     * The fog eases in and out between the two, which this undoes.
     */
    static float fogPosition(float fraction)
    {
        double clamped = Math.min(1D, Math.max(0D, fraction));
        return (float) (0.5D - Math.sin(Math.asin(1D - 2D * clamped) / 3D));
    }
}
