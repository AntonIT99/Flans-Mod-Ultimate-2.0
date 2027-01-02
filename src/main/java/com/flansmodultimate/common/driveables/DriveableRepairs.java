package com.flansmodultimate.common.driveables;

import com.flansmodultimate.api.parts.FlansRepairs;
import com.flansmodultimate.common.driveables.physics.HullFlooding;
import com.flansmodultimate.common.entity.Driveable;
import com.flansmodultimate.common.entity.Plane;
import lombok.Getter;

import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.Map;

/** Server-owned repair clocks. The {@link ShipCrew} left aboard sets the pace of ship damage control and pumping. */
public final class DriveableRepairs
{
    /** How often a recovery vehicle looks for others to repair, and how long each time lasts */
    public static final int SERVICE_TICKS = 20;
    /** How long a recovery vehicle takes to rebuild one destroyed part */
    public static final int REBUILD_TICKS = 200;

    private final Map<EnumDriveablePart, Integer> clocks = new EnumMap<>(EnumDriveablePart.class);
    /** The leaks the pumps work against */
    @Getter
    private final HullFlooding flooding = new HullFlooding();
    private int buoyancyClock;
    private int crewClock;
    private int serviceTicks;
    private int rebuildClock;

    /** A recovery vehicle works on the driveable for the next second. Several at once are no faster than one. */
    public void service()
    {
        serviceTicks = SERVICE_TICKS;
    }

    /** Whether a recovery vehicle can rebuild this part: it is destroyed, what it hangs on is not, and no fresh hit holds the crew up. */
    public static boolean canRebuild(Driveable driveable, DriveablePart part)
    {
        return part.isDestroyed() && part.getRepairDelay() <= 0 && !DriveableRepairRules.isUsedUp(part.getType()) && driveable.canRepairPart(part.getType());
    }

    public void tick(Driveable driveable, boolean repairing, boolean damageControl)
    {
        if (driveable.level().isClientSide || driveable.getDriveableData() == null)
            return;
        boolean carrier = servicedByCarrier(driveable);
        boolean serviced = serviceTicks > 0;
        if (serviced)
            --serviceTicks;
        boolean idle = Math.abs(driveable.getThrottle()) < 0.1F;
        Collection<DriveablePart> parts = driveable.getDriveableData().getParts().values();
        if (idle && driveable.areWeaponBanksReady())
            replaceCrew(parts);
        int crews = idle ? (repairing || carrier ? 1 : 0) + (serviced ? 1 : 0) : 0;
        float totalCrew = ShipCrew.share(ShipCrew.living(parts), ShipCrew.complement(parts));
        for (DriveablePart part : parts)
            tickPart(driveable, part, carrier, crews, idle && damageControl, totalCrew);
        tickBuoyancy(driveable, totalCrew);
        if (idle && serviced)
            tickRebuild(driveable, parts);
    }

    /** Destroyed parts are rebuilt one after another, the running gear first. */
    private void tickRebuild(Driveable driveable, Collection<DriveablePart> parts)
    {
        DriveablePart next = parts.stream().filter(part -> canRebuild(driveable, part))
            .min(Comparator.comparing((DriveablePart part) -> !DriveableRepairRules.isRunningGear(part.getType())).thenComparing(DriveablePart::getType)).orElse(null);
        if (next == null)
            return;
        if (++rebuildClock >= REBUILD_TICKS)
        {
            rebuildClock = 0;
            driveable.repairPart(next.getType(), DriveableRepairRules.rebuildHealth(next.getType(), next.getMaxHealth()));
        }
    }

    /**
     * @param crews
     *            how many work on it: its own, a carrier's or a recovery vehicle's
     */
    private void tickPart(Driveable driveable, DriveablePart part, boolean carrier, int crews, boolean damageControl, float totalCrew)
    {
        EnumDriveablePart type = part.getType();
        if (part.isDestroyed() || part.getRepairDelay() > 0 || !driveable.canRepairPart(type))
        {
            clocks.remove(type);
            return;
        }
        boolean ship = damageControl && type != EnumDriveablePart.BUOYANCY;
        if (!ship && crews <= 0)
            return;
        int interval = ship ? ShipCrew.repairInterval(localCrew(part, totalCrew), totalCrew) : 20;
        int clock = clocks.getOrDefault(type, 0) + 1;
        if (clock >= interval)
            driveable.repairPart(type, carrier ? DriveableRepairRules.carrierAmount(part.getMaxHealth()) : DriveableRepairRules.timedAmount(type, part.getMaxHealth(), ship) * (ship ? 1 : crews));
        clocks.put(type, clock >= interval ? 0 : clock);
    }

    private void tickBuoyancy(Driveable driveable, float totalCrew)
    {
        var type = driveable.getConfigType();
        DriveableData data = driveable.getDriveableData();
        if (type == null || !type.isEpicShip() || data == null)
            return;
        DriveablePart buoyancy = data.getPart(EnumDriveablePart.BUOYANCY);
        if (buoyancy != null && driveable.isAfloat() && flooding.tickInrush(HullFlooding.integrity(data.getParts().values())))
            buoyancy.flood(HullFlooding.inrushAmount(buoyancy.getMaxHealth()));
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
