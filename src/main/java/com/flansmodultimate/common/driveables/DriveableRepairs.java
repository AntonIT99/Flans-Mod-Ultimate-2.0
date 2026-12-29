package com.flansmodultimate.common.driveables;

import com.flansmodultimate.api.parts.FlansRepairs;
import com.flansmodultimate.common.entity.Driveable;
import com.flansmodultimate.common.entity.Plane;

import java.util.Collection;
import java.util.EnumMap;
import java.util.Map;

/** Server-owned repair clocks. The {@link ShipCrew} left aboard sets the pace of ship damage control and pumping. */
public final class DriveableRepairs
{
    private final Map<EnumDriveablePart, Integer> clocks = new EnumMap<>(EnumDriveablePart.class);
    private int buoyancyClock;
    private int crewClock;

    public void tick(Driveable driveable, boolean repairing, boolean damageControl)
    {
        if (driveable.level().isClientSide || driveable.getDriveableData() == null)
            return;
        boolean carrier = servicedByCarrier(driveable);
        boolean idle = Math.abs(driveable.getThrottle()) < 0.1F;
        Collection<DriveablePart> parts = driveable.getDriveableData().getParts().values();
        if (idle && driveable.areWeaponBanksReady())
            replaceCrew(parts);
        float totalCrew = ShipCrew.share(ShipCrew.living(parts), ShipCrew.complement(parts));
        for (DriveablePart part : parts)
            tickPart(driveable, part, carrier, idle && (repairing || carrier), idle && damageControl, totalCrew);
        tickBuoyancy(driveable, totalCrew);
    }

    private void tickPart(Driveable driveable, DriveablePart part, boolean carrier, boolean repairing, boolean damageControl, float totalCrew)
    {
        EnumDriveablePart type = part.getType();
        if (part.isDestroyed() || part.getRepairDelay() > 0 || !driveable.canRepairPart(type))
        {
            clocks.remove(type);
            return;
        }
        boolean ship = damageControl && type != EnumDriveablePart.BUOYANCY;
        if (!(ship || repairing))
            return;
        int interval = ship ? ShipCrew.repairInterval(localCrew(part, totalCrew), totalCrew) : 20;
        int clock = clocks.getOrDefault(type, 0) + 1;
        if (clock >= interval)
            driveable.repairPart(type, carrier ? DriveableRepairRules.carrierAmount(part.getMaxHealth()) : DriveableRepairRules.timedAmount(type, part.getMaxHealth(), ship));
        clocks.put(type, clock >= interval ? 0 : clock);
    }

    private void tickBuoyancy(Driveable driveable, float totalCrew)
    {
        var type = driveable.getConfigType();
        DriveableData data = driveable.getDriveableData();
        if (type == null || !type.isEpicShip() || data == null)
            return;
        DriveablePart buoyancy = data.getPart(EnumDriveablePart.BUOYANCY);
        if (buoyancy == null || buoyancy.getRepairDelay() > 0)
        {
            buoyancyClock = 0;
            return;
        }
        if (++buoyancyClock >= ShipCrew.pumpInterval(totalCrew))
            buoyancyClock = 0;
        if (buoyancyClock == 0)
            driveable.repairPart(EnumDriveablePart.BUOYANCY, DriveableRepairRules.buoyancyAmount(buoyancy.getMaxHealth()));
    }

    /** Replaces the fallen in every part but the core while the machine lies still and its weapons are quiet. */
    private void replaceCrew(Iterable<DriveablePart> parts)
    {
        ++crewClock;
        for (DriveablePart part : parts)
        {
            if (part.getType() != EnumDriveablePart.CORE && part.getCrew() < part.getMaxCrew() && crewClock % ShipCrew.replacementTicks(part.getMaxCrew()) == 0)
                part.replaceCrewman();
        }
    }

    /** The crew left in a part; one without a crew of its own is served by the whole ship's. */
    private static float localCrew(DriveablePart part, float totalCrew)
    {
        return part.getMaxCrew() > 0 ? ShipCrew.share(part.getCrew(), part.getMaxCrew()) : totalCrew;
    }

    private static boolean servicedByCarrier(Driveable driveable)
    {
        if (!(driveable instanceof Plane))
            return false;
        Driveable parent = Driveable.ofRiddenEntity(driveable.getVehicle());
        if (parent != null && parent != driveable && parent.canMountEntity())
            return true;
        if (driveable.getVehicle() != null && FlansRepairs.isCarrier(driveable.getVehicle()))
            return true;
        if (Math.abs(driveable.getThrottle()) >= 0.1F)
            return false;
        return !driveable.level().getEntities(driveable, driveable.getBoundingBox().inflate(64D, 8D, 64D), candidate -> FlansRepairs.supports(candidate, driveable)).isEmpty();
    }
}
