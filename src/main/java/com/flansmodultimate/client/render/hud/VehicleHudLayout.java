package com.flansmodultimate.client.render.hud;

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

    /** How long the key hints stay after getting in, and how long they take to fade. */
    private static final long HINT_MILLIS = 10_000L;
    private static final long HINT_FADE_MILLIS = 1_000L;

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
}
