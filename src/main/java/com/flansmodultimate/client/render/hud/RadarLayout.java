package com.flansmodultimate.client.render.hud;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.util.Mth;

/** Where the radar screen goes and where a contact goes on it. Plain numbers only, in GUI pixels. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class RadarLayout
{
    static final int GAP = 4;

    private static final float SCREEN_HEIGHT_SHARE = 0.2F;
    private static final float MIN_SIZE = 48F;
    private static final float MAX_SIZE = 96F;
    /** The closest the screen zooms in, in blocks from its middle to its rim. */
    private static final float MIN_SHOWN_RANGE = 64F;
    /** The furthest contact stays this far from the rim, and has to come this close before the screen zooms in again. */
    private static final float ZOOM_OUT_SHARE = 0.95F;
    private static final float ZOOM_IN_SHARE = 0.4F;

    /** Below the boss bar and the banner of the round. */
    private static final int BESIDE_TOP = 34;

    /** Upper left corner of the radar screen. */
    record Position(float x, float y)
    {}

    /**
     * @param right
     *            screen direction, from -1 at the left rim to 1 at the right
     * @param up
     *            screen direction, from -1 at the lower rim to 1 at the upper
     * @param clamped
     *            whether the contact is further away than the range and shown at the rim
     */
    record Blip(float right, float up, boolean clamped)
    {}

    static float size(int screenHeight, float scale)
    {
        return Mth.clamp(screenHeight * SCREEN_HEIGHT_SHARE, MIN_SIZE, MAX_SIZE) * scale;
    }

    /**
     * Below the vehicle readout at the right edge, or to the left of it where that would reach into the kill feed.
     *
     * @param blockLeft
     *            left edge of the readout
     * @param blockBottom
     *            lower edge of the readout
     * @param right
     *            the right edge the readout keeps to
     * @param limit
     *            upper edge of what is drawn further down
     */
    static Position place(float blockLeft, float blockBottom, float right, float limit, float width, float height)
    {
        if (blockBottom + GAP + height <= limit)
            return new Position(Math.max(0F, right - width), blockBottom + GAP);
        return new Position(Math.max(0F, blockLeft - 2F * GAP - width), BESIDE_TOP);
    }

    /**
     * How many blocks the screen reaches, halved from the full range as often as all contacts still fit, so that a
     * radar that sees far does not squeeze everything near into its middle.
     *
     * @param range
     *            the full range of the radar
     * @param furthest
     *            distance to the furthest contact, or 0 without any
     * @param previous
     *            what was shown before, kept while the contacts still suit it, or 0
     */
    static float shownRange(float range, double furthest, float previous)
    {
        if (furthest <= 0D)
            return range;
        float shown = range;
        while (shown / 2F >= MIN_SHOWN_RANGE && furthest <= shown / 2F * ZOOM_OUT_SHARE)
            shown /= 2F;
        return previous == shown * 2F && furthest > previous * ZOOM_IN_SHARE ? previous : shown;
    }

    /** Turns an offset in blocks so that the direction the player looks in is up. */
    static Blip project(double dx, double dz, float viewYaw, float range)
    {
        float sin = Mth.sin(viewYaw * Mth.DEG_TO_RAD);
        float cos = Mth.cos(viewYaw * Mth.DEG_TO_RAD);
        float right = (float) (-dx * cos - dz * sin) / range;
        float up = (float) (-dx * sin + dz * cos) / range;
        float distance = Mth.sqrt(right * right + up * up);
        return distance > 1F ? new Blip(right / distance, up / distance, true) : new Blip(right, up, false);
    }
}
