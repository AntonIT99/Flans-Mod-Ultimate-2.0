package com.flansmodultimate.common.driveables;

import com.flansmod.common.vector.Vector3f;
import com.flansmodultimate.common.driveables.VehicleClamps.Attitude;
import com.flansmodultimate.common.driveables.VehicleClamps.Fit;
import com.flansmodultimate.common.driveables.VehicleClamps.Order;
import org.junit.jupiter.api.Test;

import net.minecraft.world.phys.Vec3;

import static org.junit.jupiter.api.Assertions.*;

/** Which ground vehicles an aircraft takes, when, and how they hang on it. */
class VehicleClampsTest
{
    private static final Vec3 WALKER = new Vec3(12D, 7D, 9D);
    private static final Vec3 SCOUT = new Vec3(2.6D, 3.3D, 2.1D);
    private static final Vec3 BAY = new Vec3(3D, 3.5D, 2.5D);

    private static SeatInfo spot(boolean clamp, boolean bay)
    {
        SeatInfo seat = new SeatInfo(1, new Vector3f(), EnumDriveablePart.CORE, false, -180, 180, -45, 45, null, null);
        seat.setVehicleClamp(clamp);
        seat.setVehicleBay(bay);
        return seat;
    }

    @Test
    void aClampAsksForTheWeightAndABayForTheSizeToo()
    {
        SeatInfo clamp = spot(true, false);
        SeatInfo bay = spot(false, true);
        assertEquals(Fit.FITS, VehicleClamps.fit(clamp, 80000D, BAY, 80000D, WALKER), "the limit itself still fits");
        assertEquals(Fit.TOO_HEAVY, VehicleClamps.fit(clamp, 80000D, null, 80001D, WALKER));
        assertEquals(Fit.FITS, VehicleClamps.fit(bay, 1600D, BAY, 1000D, SCOUT));
        assertEquals(Fit.TOO_LARGE, VehicleClamps.fit(bay, 90000D, BAY, 80000D, WALKER));
        assertEquals(Fit.FITS, VehicleClamps.fit(bay, 90000D, null, 80000D, WALKER), "without a size anything goes in");
        assertEquals(Fit.NO_SPOT, VehicleClamps.fit(spot(false, false), 80000D, null, 1D, SCOUT));
        assertFalse(VehicleClamps.isSpot(null));
    }

    @Test
    void aClampReachesDownAndABayAround()
    {
        SeatInfo clamp = spot(true, false);
        assertTrue(VehicleClamps.reaches(clamp, new Vec3(4D, -15D, 3D)));
        assertFalse(VehicleClamps.reaches(clamp, new Vec3(0D, -19D, 0D)));
        assertFalse(VehicleClamps.reaches(clamp, new Vec3(0D, 3D, 0D)), "not what stands above it");
        assertFalse(VehicleClamps.reaches(clamp, new Vec3(7D, -3D, 0D)));
        assertTrue(VehicleClamps.reaches(spot(false, true), new Vec3(-8D, -1D, 2D)));
        assertFalse(VehicleClamps.reaches(spot(false, true), new Vec3(-8D, -5D, 2D)));
    }

    @Test
    void theKeyLoadsUntilItUnloadsAndThenEmptiesTheAircraft()
    {
        assertEquals(Order.NONE, VehicleClamps.order(0, false, false));
        assertEquals(Order.LOAD, VehicleClamps.order(0, true, false));
        assertEquals(Order.LOAD, VehicleClamps.order(2, true, false));
        assertEquals(Order.RELEASE, VehicleClamps.order(2, false, false));
        assertEquals(Order.RELEASE, VehicleClamps.order(1, true, true), "it does not take up again what it just set down");
        assertEquals(Order.LOAD, VehicleClamps.order(0, true, true));
    }

    @Test
    void aVehicleBelowAnAircraftLooksAndLeansAsTheAircraftDoes()
    {
        Attitude plane = new Attitude(37F, 21F, -33F);
        Attitude vehicle = VehicleClamps.follow(plane, true);
        for (Vec3 point : new Vec3[]{new Vec3(1D, 0D, 0D), new Vec3(0D, 1D, 0D), new Vec3(0D, 0D, 1D), new Vec3(2D, -3D, 5D)})
        {
            Vec3 onPlane = LegacyDriveableCoordinates.modelLocalToWorldDirection(LegacyDriveableCoordinates.applyPlaneModelFacing(point), plane.yaw(), plane.pitch(), plane.roll());
            Vec3 onVehicle = LegacyDriveableCoordinates.modelLocalToWorldDirection(point, vehicle.yaw(), vehicle.pitch(), vehicle.roll());
            assertEquals(0D, onPlane.distanceTo(onVehicle), 1.0E-4D);
        }
        assertEquals(LegacyDriveableCoordinates.renderedForwardYaw(plane.yaw(), true), LegacyDriveableCoordinates.renderedForwardYaw(vehicle.yaw(), false), 1.0E-4F);
        assertEquals(plane, VehicleClamps.follow(plane, false));
    }

    @Test
    void aHoistNeverOvershootsAndKeepsUpWithTheAircraft()
    {
        Vec3 carrier = new Vec3(0.1D, 0D, 0D);
        assertEquals(VehicleClamps.HOIST_SPEED, VehicleClamps.hoist(new Vec3(0D, 8D, 0D), Vec3.ZERO).y, 1.0E-9D);
        Vec3 last = VehicleClamps.hoist(new Vec3(0D, 0.1D, 0D), carrier);
        assertEquals(0.1D, last.y, 1.0E-9D);
        assertEquals(0.1D, last.x, 1.0E-9D);
    }

    @Test
    void onlyAHardKnockTearsItOff()
    {
        assertFalse(VehicleClamps.tearsOff(new Vec3(0D, -0.3D, 1D), new Vec3(0D, 0D, 1D)));
        assertTrue(VehicleClamps.tearsOff(new Vec3(2D, 0D, 0D), new Vec3(0.2D, 0D, 0D)));
    }
}
