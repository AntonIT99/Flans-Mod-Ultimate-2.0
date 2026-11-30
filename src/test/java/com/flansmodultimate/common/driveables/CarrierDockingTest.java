package com.flansmodultimate.common.driveables;

import com.flansmod.common.vector.Vector3f;
import com.flansmodultimate.common.driveables.CarrierDocking.Aircraft;
import com.flansmodultimate.common.driveables.CarrierDocking.Fit;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** The fork's carrier rules: which aircraft each kind of spot takes, the weight limit, and the catapult. */
class CarrierDockingTest
{
    private static final Aircraft CARRIER_FIGHTER = new Aircraft(350F, true, false, false);
    private static final Aircraft HELICOPTER = new Aircraft(3000F, false, true, false);
    private static final Aircraft PARASITE = new Aircraft(1800F, false, false, true);
    private static final Aircraft LAND_BOMBER = new Aircraft(7000F, false, false, false);

    private static SeatInfo spot(boolean carrier, boolean helipad, boolean hardpoint)
    {
        SeatInfo seat = new SeatInfo(1, new Vector3f(), EnumDriveablePart.CORE, false, -180, 180, -45, 45, null, null);
        seat.setCarrierSpot(carrier);
        seat.setHelipad(helipad);
        seat.setHardpoint(hardpoint);
        return seat;
    }

    @Test
    void eachSpotTakesItsOwnKindOfAircraft()
    {
        SeatInfo deck = spot(true, false, false);
        SeatInfo helipad = spot(false, true, false);
        SeatInfo hardpoint = spot(false, false, true);

        assertTrue(CarrierDocking.accepts(deck, CARRIER_FIGHTER));
        assertTrue(CarrierDocking.accepts(deck, HELICOPTER), "a deck takes helicopters too");
        assertFalse(CarrierDocking.accepts(helipad, CARRIER_FIGHTER), "a fixed-wing aircraft cannot use a helipad");
        assertTrue(CarrierDocking.accepts(helipad, HELICOPTER));
        assertTrue(CarrierDocking.accepts(hardpoint, PARASITE));
        assertFalse(CarrierDocking.accepts(hardpoint, HELICOPTER));
        assertFalse(CarrierDocking.accepts(deck, LAND_BOMBER), "a land aircraft never lands on a deck");
        assertFalse(CarrierDocking.isSpot(spot(false, false, false)));
    }

    @Test
    void theWeightLimitDecidesBetweenParkingAOneWayLaunchAndNothing()
    {
        SeatInfo deck = spot(true, false, false);
        assertEquals(Fit.FITS, CarrierDocking.fit(deck, 5001, CARRIER_FIGHTER));
        assertEquals(Fit.FITS, CarrierDocking.fit(deck, 350, CARRIER_FIGHTER), "the limit itself still fits");
        assertEquals(Fit.LAUNCH_ONLY, CarrierDocking.fit(deck, 300, CARRIER_FIGHTER), "up to half again too heavy launches once");
        assertEquals(Fit.TOO_HEAVY, CarrierDocking.fit(deck, 200, CARRIER_FIGHTER));
        assertEquals(Fit.LAUNCH_ONLY, CarrierDocking.fit(deck, 5000, LAND_BOMBER), "a land aircraft may be loaded for a one-way launch");
        assertEquals(Fit.WRONG_SPOT, CarrierDocking.fit(deck, 4000, LAND_BOMBER), "but not when it is far too heavy");
        assertEquals(Fit.TOO_HEAVY, CarrierDocking.fit(spot(false, true, false), 2000, HELICOPTER));
        assertEquals(Fit.WRONG_SPOT, CarrierDocking.fit(spot(false, true, false), 2000, CARRIER_FIGHTER));
        assertEquals(Fit.WRONG_SPOT, CarrierDocking.fit(spot(false, false, false), 5000, CARRIER_FIGHTER));
    }

    @Test
    void theCatapultWindsUpWhileParkedAndThrowsPastTakeoffSpeed()
    {
        int charge = 0;
        for (int tick = 0; tick < 30; tick++)
            charge = CarrierDocking.chargeCatapult(charge, true);
        assertEquals(CarrierDocking.CATAPULT_FULL, charge, "it is full after 22 ticks and stays full");
        assertEquals(0, CarrierDocking.chargeCatapult(10, false), "helicopters do not use it");

        assertEquals(2.2D, CarrierDocking.launchSpeed(CarrierDocking.CATAPULT_FULL, 2D), 1.0E-9D);
        assertEquals(1.1D, CarrierDocking.launchSpeed(CarrierDocking.CATAPULT_FULL / 2, 2D), 1.0E-9D, "a half-wound catapult throws half as fast");
        assertEquals(0D, CarrierDocking.launchSpeed(0, 2D));
        assertEquals(0D, CarrierDocking.launchSpeed(CarrierDocking.CATAPULT_FULL, Double.NaN));
    }

    @Test
    void parkedFixedWingAircraftSpoolDownWhileHelicoptersKeepTheirRotorReady()
    {
        assertEquals(0.97F, CarrierDocking.parkedThrottle(1F, false), 1.0E-6F);
        assertEquals(0.4F, CarrierDocking.parkedThrottle(0.4F, true), "a helicopter holds up to half throttle");
        assertEquals(0.97F * 0.8F, CarrierDocking.parkedThrottle(0.8F, true), 1.0E-6F);
    }
}
