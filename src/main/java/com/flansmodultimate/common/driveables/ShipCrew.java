package com.flansmodultimate.common.driveables;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.util.Collection;

/**
 * The Labjac fork's ship crews: the men a {@code SetupCrewedPart} holds, who fall when it is hit and whose losses slow the
 * reload, damage control and pumping. Crew shares run from 0 to 1.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ShipCrew
{
    /** The slowest a short-handed crew reloads, as a multiple of the authored time; the fork's formula has no practical limit. */
    public static final float MAX_RELOAD_FACTOR = 10F;

    /** The crew count each step of {@link #REPLACEMENT_TICKS} begins above. */
    private static final int[] CREW_STEPS = {1000, 900, 800, 700, 600, 500, 400, 300, 200, 100, 0};
    private static final int[] REPLACEMENT_TICKS = {3, 6, 8, 12, 20, 30, 46, 56, 72, 90, 110};

    /** Men aboard, without those of destroyed parts. */
    public static int living(Collection<DriveablePart> parts)
    {
        float living = 0F;
        for (DriveablePart part : parts)
        {
            if (!part.isDestroyed())
                living += part.getCrew();
        }
        return (int) Math.ceil(living);
    }

    /** Men the machine carries when fully crewed; 0 for one that defines no crew. */
    public static int complement(Collection<DriveablePart> parts)
    {
        int complement = 0;
        for (DriveablePart part : parts)
            complement += part.getMaxCrew();
        return complement;
    }

    /** The share of the crew that is left; full without a crew to lose. */
    public static float share(float living, int complement)
    {
        return complement <= 0 ? 1F : fraction(living / complement);
    }

    /** What a crew does to the reload and shot delay of the driver's weapons; a full one is a tenth faster than authored. */
    public static float reloadFactor(float share, int complement)
    {
        if (complement <= 0)
            return 1F;
        float left = fraction(share);
        return Math.min(MAX_RELOAD_FACTOR, 0.9F / (left * left + 0.1F / complement));
    }

    /** Ticks between two damage control pulses on a part, from the crew of that part and of the whole ship. */
    public static int repairInterval(float localShare, float totalShare)
    {
        return 566 - Math.round(137F * fraction(localShare) + 409F * fraction(totalShare));
    }

    /** Ticks between two pulses of the pumps that restore buoyancy. */
    public static int pumpInterval(float totalShare)
    {
        return 400 - Math.round(380F * fraction(totalShare));
    }

    /** Ticks until one lost man of a part is replaced; larger crews recover faster, so the whole takes a similar time. */
    public static int replacementTicks(int maximum)
    {
        for (int step = 0; step < CREW_STEPS.length; step++)
        {
            if (maximum > CREW_STEPS[step])
                return REPLACEMENT_TICKS[step];
        }
        return REPLACEMENT_TICKS[REPLACEMENT_TICKS.length - 1];
    }

    private static float fraction(float value)
    {
        return Float.isFinite(value) ? Math.max(0F, Math.min(1F, value)) : 0F;
    }
}
