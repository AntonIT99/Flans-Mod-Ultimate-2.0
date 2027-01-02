package com.flansmodultimate.client.render.hud;

import com.flansmodultimate.config.EnumHudPosition;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.util.Mth;

/** Sizes and timing of the vehicle readouts. Plain numbers only. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class VehicleHudLayout
{
    /** Window height at which one font pixel takes one screen pixel at full size: two at 1080 lines and the usual setting of 0.75. */
    private static final float FULL_SIZE_HEIGHT = 405F;
    /** From here on the text only grows by whole screen pixels, which keeps all letters evenly thick. */
    private static final float WHOLE_PIXELS = 2F;
    private static final float WIDEST_ASPECT = 16F / 9F;

    /** Lines that differ in length by no more than this get the same background width. */
    private static final int BACKGROUND_STEP = 12;

    /** How long the key hints stay after getting in, and how long they take to fade. */
    private static final long HINT_MILLIS = 10_000L;
    private static final long HINT_FADE_MILLIS = 1_000L;

    /** Room the lines right of the hotbar take: the longest of them, one line, and from the lowest up to the highest. */
    private static final int SIDE_LINES_WIDTH = 98;
    private static final int SIDE_LINE_HEIGHT = 9;
    private static final int SIDE_LINES_HEIGHT = 77;
    private static final int SIDE_LINES_GAP = 6;
    private static final int SIDE_LINE_MARGIN = 3;

    private static final int TOAST_SLOT_HEIGHT = 32;
    static final int TOAST_WIDTH = 160;
    private static final float TOAST_EASE_MILLIS = 120F;

    /**
     * GUI pixels per font pixel. The text follows the resolution of the window and not Minecraft's GUI scale, so that it covers
     * the same small share of any screen, but it never gets smaller than the font can be drawn.
     *
     * @param setting
     *            the player's size setting
     */
    static float textScale(int windowWidth, int windowHeight, double guiScale, float setting)
    {
        float height = Math.min(windowHeight, windowWidth / WIDEST_ASPECT);
        float pixels = height * setting / FULL_SIZE_HEIGHT;
        float even = pixels < WHOLE_PIXELS ? Math.round(pixels * 2F) / 2F : Math.round(pixels);
        return (float) (Math.max(1F, even) / Math.max(1D, guiScale));
    }

    /** @return how visible the key hints are, from 1 down to 0 */
    static float hintAlpha(long millisAboard)
    {
        return Mth.clamp((HINT_MILLIS + HINT_FADE_MILLIS - millisAboard) / (float) HINT_FADE_MILLIS, 0F, 1F);
    }

    /**
     * How far down Minecraft's pop-ups reach over a block at the right edge.
     *
     * @param slots
     *            how many of the pop-up slots are taken, counted down to the lowest one
     * @param blockRight
     *            right edge of the block
     */
    static float toastBottom(int slots, int screenWidth, int screenHeight, float blockRight)
    {
        return slots <= 0 || blockRight <= screenWidth - TOAST_WIDTH ? 0F : Math.min(slots * (float) TOAST_SLOT_HEIGHT, screenHeight / 2F);
    }

    /** Moves a value towards its goal, however long the frame took. */
    static float ease(float value, float goal, long millis)
    {
        float next = goal + (value - goal) * (float) Math.exp(-Math.max(0L, millis) / TOAST_EASE_MILLIS);
        return Math.abs(next - goal) < 0.25F ? goal : next;
    }

    /**
     * How wide the background of each line is: no wider than its text needs, except next to a slightly longer line, where a small
     * step would only look untidy.
     *
     * @param widths
     *            width of each line
     */
    static int[] backgroundWidths(int[] widths)
    {
        int[] fitted = widths.clone();
        for (int i = 0; i < widths.length; i++)
        {
            for (int j = Math.max(0, i - 1); j <= Math.min(widths.length - 1, i + 1); j++)
            {
                if (widths[j] - widths[i] <= BACKGROUND_STEP)
                    fitted[i] = Math.max(fitted[i], widths[j]);
            }
        }
        return fitted;
    }

    /**
     * The row each of several lamps goes to.
     *
     * @param widths
     *            width of each lamp
     * @param gap
     *            space between two of them
     * @param limit
     *            width of a row; a lamp wider than that gets a row of its own
     */
    static int[] rows(int[] widths, int gap, int limit)
    {
        int[] rows = new int[widths.length];
        int row = 0;
        int used = 0;
        for (int i = 0; i < widths.length; i++)
        {
            if (used > 0 && used + gap + widths[i] > limit)
            {
                row++;
                used = 0;
            }
            used += (used > 0 ? gap : 0) + widths[i];
            rows[i] = row;
        }
        return rows;
    }

    /** Upper left corner of something of this size at a distance from a corner of the screen, which it never leaves. */
    static RadarLayout.Position corner(EnumHudPosition corner, float x, float y, float width, float height, int screenWidth, int screenHeight)
    {
        float left = corner.isLeft() ? x : screenWidth - x - width;
        float top = corner.isBottom() ? screenHeight - y - height : y;
        return new RadarLayout.Position(Math.max(0F, Math.min(left, screenWidth - width)), Math.max(0F, Math.min(top, screenHeight - height)));
    }

    /** @return where a side line starts: at its usual place, or further left when it would run off the screen */
    static int sideLineLeft(int usual, int width, int screenWidth)
    {
        return Math.max(0, Math.min(usual, screenWidth - SIDE_LINE_MARGIN - width));
    }

    /**
     * How far the lines right of the hotbar move up, to stay clear of the gauge where both are at the same place and there is room above it.
     *
     * @param gauge
     *            upper left corner of the gauge
     * @param linesLeft
     *            left edge of the lines
     * @param lowest
     *            upper edge of the lowest line, without moving up
     */
    static float sideLinesLift(RadarLayout.Position gauge, float gaugeSize, float linesLeft, float lowest)
    {
        boolean beside = linesLeft + SIDE_LINES_WIDTH > gauge.x() && linesLeft < gauge.x() + gaugeSize;
        boolean below = lowest + SIDE_LINE_HEIGHT > gauge.y() && lowest - SIDE_LINES_HEIGHT < gauge.y() + gaugeSize;
        boolean room = gauge.y() >= SIDE_LINES_HEIGHT + SIDE_LINE_HEIGHT + SIDE_LINES_GAP;
        return beside && below && room ? lowest + SIDE_LINE_HEIGHT + SIDE_LINES_GAP - gauge.y() : 0F;
    }
}
