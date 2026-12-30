package com.flansmodultimate.common.driveables.radar;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/** What a driveable's radar can see, after the Labjac Edition. Plain numbers only, so every rule can be tested without a world. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class RadarRules
{
    /** Range in blocks of a radar whose definition gives none. */
    public static final float DEFAULT_RANGE = 69F;
    /** The longest range a definition may ask for; nothing further away is loaded. */
    public static final float MAX_RANGE = 1024F;
    /** Shortest time between two sweeps, in ticks. Faster ones would only cost network traffic: the screen is too small to show it. */
    public static final int MIN_REFRESH_DELAY = 5;
    public static final int DEFAULT_REFRESH_DELAY = MIN_REFRESH_DELAY;
    public static final int MAX_REFRESH_DELAY = 1200;
    /** How far away a missile is picked up, whatever the range of the radar. */
    public static final double MISSILE_RANGE = 200D;
    /** The most contacts a screen shows; the nearest are kept. */
    public static final int MAX_CONTACTS = 64;

    /** The Labjac Edition counted from the bottom of the world, with the sea at this height. */
    private static final int LEGACY_SEA_LEVEL = 63;
    private static final int MIN_HEIGHT_AIRCRAFT = 40;
    private static final int MIN_HEIGHT_GROUND = 30;
    /** Blocks above a driveable's own position that still do not count as cover. */
    private static final double COVER_ALLOWANCE = 2D;

    public static float range(float authored)
    {
        return Float.isFinite(authored) && authored > 0F ? Math.min(authored, MAX_RANGE) : DEFAULT_RANGE;
    }

    public static int refreshDelay(int authored)
    {
        return Math.max(MIN_REFRESH_DELAY, Math.min(authored, MAX_REFRESH_DELAY));
    }

    /** @return whether a radar at this height is too deep to work, in a world with its sea at the given level */
    public static boolean isTooLow(double y, int seaLevel, boolean planeRadar)
    {
        return y < seaLevel - LEGACY_SEA_LEVEL + (planeRadar ? MIN_HEIGHT_AIRCRAFT : MIN_HEIGHT_GROUND);
    }

    /**
     * @param surface
     *            the height of the first free block above everything in this column
     * @return whether nothing but sky is above, so radar waves get in and out
     */
    public static boolean isUnderOpenSky(double y, int surface)
    {
        return surface <= y + COVER_ALLOWANCE;
    }

    /** A passive radar only hears those that emit themselves. A stealth design is never seen. */
    public static boolean isVisible(boolean radarVisible, boolean ownRadarActive, boolean targetRadarActive)
    {
        return radarVisible && (ownRadarActive || targetRadarActive);
    }

    /** Height plays no part: the screen looks straight down. */
    public static boolean isInRange(double dx, double dz, double range)
    {
        return dx * dx + dz * dz <= range * range;
    }
}
