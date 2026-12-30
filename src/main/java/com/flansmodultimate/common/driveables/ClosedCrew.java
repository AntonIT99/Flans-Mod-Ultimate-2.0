package com.flansmodultimate.common.driveables;

import com.flansmodultimate.common.driveables.armor.ArmorPlate;
import com.flansmodultimate.common.driveables.armor.EnumArmorFacing;
import com.flansmodultimate.common.driveables.armor.VehicleArmorSpec;
import com.flansmodultimate.common.entity.Seat;
import com.flansmodultimate.common.eras.EraCatalog;
import com.flansmodultimate.common.eras.ServiceDate;
import com.flansmodultimate.common.eras.ServicePeriod;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.world.entity.Entity;

/**
 * Whether the crew of a driveable sits behind closed hatches, which keep out what other planets do to people. The
 * {@code ClosedCrew} key says so; the methods here guess it for definitions without the key.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ClosedCrew
{
    /** Aircraft that entered service before this year mostly had open cockpits. */
    private static final int FIRST_YEAR_OF_CLOSED_COCKPITS = 1936;

    /** Whether this entity rides in a driveable with a closed crew. Both sides. */
    public static boolean shelters(Entity entity)
    {
        return entity.getVehicle() instanceof Seat seat && seat.getDriveable() != null && seat.getDriveable().getConfigType() != null
            && seat.getDriveable().getConfigType().isClosedCrew();
    }

    /** Armour above the crew closes a vehicle, unless hull or turret is stated to have none there, as on open tank destroyers. */
    public static boolean byArmor(VehicleArmorSpec armor)
    {
        ArmorPlate hull = armor.hull().get(EnumArmorFacing.TOP);
        ArmorPlate turret = armor.turret().get(EnumArmorFacing.TOP);
        if (hull == null && turret == null)
            return false;
        return (hull == null || hull.isArmoured()) && (turret == null || turret.isArmoured());
    }

    /** Aircraft are closed, except for those known to be from the time of open cockpits. */
    public static boolean byYear(@Nullable ServicePeriod period, EraCatalog eras)
    {
        return period == null || !period.introduction().isResolvable(eras)
            || period.introduction().first(eras) >= ServiceDate.monthIndex(FIRST_YEAR_OF_CLOSED_COCKPITS, 1);
    }
}
