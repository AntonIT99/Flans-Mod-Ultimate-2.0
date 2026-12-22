package com.wolffsmod.npcs.trade;

import lombok.Getter;

import net.minecraft.nbt.CompoundTag;

import java.util.Arrays;

/**
 * How much of each of a trader's offers is left to sell, and when it is filled up again. An offer with a limit of 0 is
 * unlimited, as every offer is until its limit is set. The stock is the trader's own, or its market's when it has one, so
 * that every trader of a market sells from the same stock. Server side; buyers see a copy their trade window is sent.
 */
public final class TraderStock
{
    /** Offers a Custom NPCs trader has. */
    public static final int OFFERS = 18;
    /** Highest limit of an offer; a trade window sends the stock as 16-bit values. */
    public static final int MAX_LIMIT = 9999;
    /** Longest restock interval, a week, in minutes. */
    public static final int MAX_RESTOCK_MINUTES = 10080;
    /** What a trade window shows for an offer without a limit, and for a trader that never restocks. */
    public static final int UNLIMITED = -1;
    static final long TICKS_PER_MINUTE = 1200L;

    private static final String LIMITS_TAG = "Limits";
    private static final String LEFT_TAG = "Left";
    private static final String RESTOCK_MINUTES_TAG = "RestockMinutes";
    private static final String LAST_RESTOCK_TAG = "LastRestock";

    private final int[] limits = new int[OFFERS];
    /** What is left of each limited offer; ignored for unlimited offers. */
    private final int[] left = new int[OFFERS];
    /** Minutes of game time between two restocks, or 0 for a stock that is never filled up again. */
    @Getter
    private int restockMinutes;
    /** Game time of the last restock. */
    private long lastRestock;

    /** @return the limit of the offer, or 0 for an unlimited one */
    public int limit(int offer)
    {
        return limits[offer];
    }

    /** Sets the limit of an offer and fills it up to that limit; 0 makes it unlimited. */
    public void setLimit(int offer, int limit)
    {
        int clamped = Math.max(0, Math.min(MAX_LIMIT, limit));
        if (clamped != limits[offer])
        {
            limits[offer] = clamped;
            left[offer] = clamped;
        }
    }

    public void setRestockMinutes(int minutes)
    {
        restockMinutes = Math.max(0, Math.min(MAX_RESTOCK_MINUTES, minutes));
    }

    /** @return whether any offer has a limit */
    public boolean limited()
    {
        return Arrays.stream(limits).anyMatch(limit -> limit > 0);
    }

    /** @return what is left of the offer, or {@link #UNLIMITED} */
    public int left(int offer)
    {
        return limits[offer] == 0 ? UNLIMITED : left[offer];
    }

    /** @return whether the offer can be sold once more */
    public boolean available(int offer)
    {
        return limits[offer] == 0 || left[offer] > 0;
    }

    /** Takes one sale of the offer from the stock; an unlimited offer is left as it is. */
    public void take(int offer)
    {
        if (limits[offer] > 0 && left[offer] > 0)
            left[offer]--;
    }

    /**
     * Fills every offer up to its limit once the restock interval has passed since the last restock. A stock that never
     * restocks, or a last restock in the future, as after a market file was copied from another world, starts counting now.
     *
     * @return whether the stock was filled up
     */
    public boolean restock(long now)
    {
        if (restockMinutes == 0 || lastRestock > now)
        {
            lastRestock = now;
            return false;
        }
        long interval = restockMinutes * TICKS_PER_MINUTE;
        if (now - lastRestock < interval)
            return false;
        // Counted from when it was due, so that a trader nobody visited does not drift later each time.
        lastRestock = now - (now - lastRestock) % interval;
        System.arraycopy(limits, 0, left, 0, OFFERS);
        return true;
    }

    /** @return whole minutes, rounded up, until the next restock, or {@link #UNLIMITED} when the stock is never filled up */
    public int minutesToRestock(long now)
    {
        if (restockMinutes == 0)
            return UNLIMITED;
        long remaining = Math.max(0L, lastRestock + restockMinutes * TICKS_PER_MINUTE - now);
        return (int) ((remaining + TICKS_PER_MINUTE - 1) / TICKS_PER_MINUTE);
    }

    public CompoundTag save()
    {
        CompoundTag tag = new CompoundTag();
        tag.putIntArray(LIMITS_TAG, limits);
        tag.putIntArray(LEFT_TAG, left);
        tag.putInt(RESTOCK_MINUTES_TAG, restockMinutes);
        tag.putLong(LAST_RESTOCK_TAG, lastRestock);
        return tag;
    }

    /** Loads a saved stock; an empty tag, as from a trader saved before stock existed, makes every offer unlimited. */
    public void load(CompoundTag tag)
    {
        int[] savedLimits = tag.getIntArray(LIMITS_TAG);
        int[] savedLeft = tag.getIntArray(LEFT_TAG);
        for (int offer = 0; offer < OFFERS; offer++)
        {
            limits[offer] = offer < savedLimits.length ? Math.max(0, Math.min(MAX_LIMIT, savedLimits[offer])) : 0;
            left[offer] = offer < savedLeft.length ? Math.max(0, Math.min(limits[offer], savedLeft[offer])) : limits[offer];
        }
        setRestockMinutes(tag.getInt(RESTOCK_MINUTES_TAG));
        lastRestock = tag.getLong(LAST_RESTOCK_TAG);
    }
}
