package com.flansmodultimate.common.driveables.physics;

import com.flansmodultimate.common.driveables.DriveablePart;
import com.flansmodultimate.common.driveables.DriveableRepairRules;
import com.flansmodultimate.common.driveables.EnumDriveablePart;

import java.util.EnumSet;
import java.util.Set;

/** How a damaged hull takes on water and how long a broken one lasts, after the Labjac Edition. One instance per hull, server side. */
public final class HullFlooding
{
    /** The compartments below the waterline. Water gets in through these alone, not through a turret or the deck. */
    private static final Set<EnumDriveablePart> COMPARTMENTS = EnumSet.of(EnumDriveablePart.BOW, EnumDriveablePart.MIDSECTION, EnumDriveablePart.STERN, EnumDriveablePart.STEERING, EnumDriveablePart.LEFT,
        EnumDriveablePart.RIGHT, EnumDriveablePart.PORT, EnumDriveablePart.STARBOARD);
    /** The sections an overkill hit tears at. */
    private static final Set<EnumDriveablePart> SPLASHED = EnumSet.of(EnumDriveablePart.BOW, EnumDriveablePart.STERN, EnumDriveablePart.LEFT, EnumDriveablePart.RIGHT);
    /** One inrush takes as much buoyancy as this many strokes of the pumps restore. */
    private static final float PUMP_STROKES_PER_INRUSH = 5F;
    private static final int FASTEST_INRUSH_TICKS = 40;
    private static final int SLOWEST_INRUSH_TICKS = 400;
    private static final int LOST_BOW_TICKS = 1800;
    private static final int LOST_HULL_TICKS = 1200;
    private static final float OVERKILL_RATIO = 2F;
    private static final float OVERKILL_SPLASH = 0.4F;

    private int inrushClock;
    private int lostTicks;

    /** @return the share of their health the hull compartments have left; 1 for a hull without any */
    public static float integrity(Iterable<DriveablePart> parts)
    {
        float health = 0F;
        float maximum = 0F;
        for (DriveablePart part : parts)
        {
            if (!COMPARTMENTS.contains(part.getType()) || part.getMaxHealth() <= 0F)
                continue;
            health += part.getHealth();
            maximum += part.getMaxHealth();
        }
        return maximum > 0F ? Math.max(0F, Math.min(1F, health / maximum)) : 1F;
    }

    /** @return ticks between two inrushes of water, or 0 for a sound hull */
    public static int inrushInterval(float integrity)
    {
        if (!Float.isFinite(integrity) || integrity >= 1F)
            return 0;
        float whole = Math.max(0F, integrity);
        return FASTEST_INRUSH_TICKS + Math.round((SLOWEST_INRUSH_TICKS - FASTEST_INRUSH_TICKS) * whole * whole * whole);
    }

    /** @return buoyancy one inrush costs a hull with that much of it */
    public static float inrushAmount(float maximumBuoyancy)
    {
        return PUMP_STROKES_PER_INRUSH * DriveableRepairRules.buoyancyAmount(maximumBuoyancy);
    }

    /** @return whether water comes in this tick */
    public boolean tickInrush(float integrity)
    {
        int interval = inrushInterval(integrity);
        if (interval == 0)
        {
            inrushClock = 0;
            return false;
        }
        if (++inrushClock < interval)
            return false;
        inrushClock = 0;
        return true;
    }

    /**
     * Counts how long a hull has been broken, so that one in water too shallow to sink in is lost as well. Repairs wind the
     * clock back.
     *
     * @return whether its time is over
     */
    public boolean tickLost(EpicShipPhysics.Damage damage)
    {
        if (!damage.hullLost())
        {
            lostTicks = Math.max(0, lostTicks - 1);
            return false;
        }
        boolean onlyBow = damage.bowLost() && !damage.sternLost() && !damage.portLost() && !damage.starboardLost() && !damage.midsectionLost();
        return ++lostTicks > (onlyBow ? LOST_BOW_TICKS : LOST_HULL_TICKS);
    }

    public void reset()
    {
        inrushClock = 0;
        lostTicks = 0;
    }

    /** @return the damage a hit far beyond what a part can take does to each hull section, or 0 for an ordinary one */
    public static float overkillSplash(float damage, float partMaximum)
    {
        return partMaximum > 1F && Float.isFinite(damage) && damage > OVERKILL_RATIO * partMaximum ? OVERKILL_SPLASH * damage : 0F;
    }

    /** @return the sections an overkill hit on the given part tears at besides it */
    public static Set<EnumDriveablePart> splashedSections(EnumDriveablePart hit)
    {
        Set<EnumDriveablePart> sections = EnumSet.copyOf(SPLASHED);
        sections.remove(hit);
        return sections;
    }
}
