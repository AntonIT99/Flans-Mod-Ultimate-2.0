package com.flansmodultimate.common.driveables.damage;

import com.flansmodultimate.common.driveables.EnumDriveablePart;
import lombok.Getter;
import org.jetbrains.annotations.Nullable;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

/**
 * A fire a hit has started in the ammunition aboard. It smoulders first, which gives the crew time to put it out or to get
 * out, and then burns the part down. Server side.
 */
public final class AmmoFire
{
    /** Ticks a crew that is not a player takes to reach for an extinguisher. */
    public static final int CREW_REACTION_TICKS = 40;
    private static final int TICKS_PER_SECOND = 20;
    private static final String NBT_PART = "ammo_fire";
    private static final String NBT_WARNING = "ammo_fire_warning";
    private static final String NBT_EXTINGUISHERS_USED = "extinguishers_used";

    /** The part whose ammunition is alight, or null. */
    @Getter
    @Nullable
    private EnumDriveablePart part;
    /** Ticks it goes on smouldering before it burns. */
    private int warning;
    private int smouldered;
    private int extinguishersUsed;

    /** Sets the ammunition behind a part alight, unless some is burning already. */
    public void light(EnumDriveablePart burning, int warningTicks)
    {
        if (part != null)
            return;
        part = burning;
        warning = Math.max(0, warningTicks);
        smouldered = 0;
    }

    /** @return the part that burns down, or null while nothing is alight or the fire only smoulders */
    @Nullable
    public EnumDriveablePart burning()
    {
        return smoulders() ? null : part;
    }

    public boolean smoulders()
    {
        return part != null && warning > 0;
    }

    /** @return the seconds left before a smouldering fire burns, rounded up, or 0 when none smoulders */
    public int secondsLeft()
    {
        return smoulders() ? (warning + TICKS_PER_SECOND - 1) / TICKS_PER_SECOND : 0;
    }

    /** @return whether a full second of the warning begins with this tick */
    public boolean warnsNow()
    {
        return smoulders() && warning % TICKS_PER_SECOND == 0;
    }

    /** @return whether a crew that is not a player has had the time to react; it takes half the warning at most */
    public boolean crewReacts()
    {
        return smoulders() && (smouldered >= CREW_REACTION_TICKS || smouldered >= warning);
    }

    public void tick()
    {
        if (!smoulders())
            return;
        --warning;
        ++smouldered;
    }

    /** @return the extinguishers left of those a vehicle carries */
    public int extinguishersLeft(int carried)
    {
        return Math.max(0, carried - extinguishersUsed);
    }

    /** Puts a smouldering fire out with one of the extinguishers carried. @return whether it is out */
    public boolean extinguish(int carried)
    {
        if (!smoulders() || extinguishersLeft(carried) <= 0)
            return false;
        ++extinguishersUsed;
        out();
        return true;
    }

    /** The fire is out, as there is nothing left to burn. */
    public void out()
    {
        part = null;
        warning = 0;
        smouldered = 0;
    }

    /** Puts the fire out and refills the extinguishers, as a full repair does. */
    public void restore()
    {
        out();
        extinguishersUsed = 0;
    }

    public void save(CompoundTag tag)
    {
        if (part != null)
        {
            tag.putString(NBT_PART, part.getShortName());
            tag.putInt(NBT_WARNING, warning);
        }
        if (extinguishersUsed > 0)
            tag.putInt(NBT_EXTINGUISHERS_USED, extinguishersUsed);
    }

    /** Takes over a saved fire; one saved without a warning burns. */
    public void load(CompoundTag tag)
    {
        out();
        part = tag.contains(NBT_PART, Tag.TAG_STRING) ? EnumDriveablePart.getPart(tag.getString(NBT_PART)) : null;
        if (part != null)
            warning = Math.max(0, tag.getInt(NBT_WARNING));
        extinguishersUsed = Math.max(0, tag.getInt(NBT_EXTINGUISHERS_USED));
    }
}
