package com.flansmodultimate.common.driveables;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * Rules of the Labjac fork's carrier operations: aircraft park on a ship's or a mothership's deck seats ({@code carrier},
 * {@code helipad}, {@code hardpoint}), up to the ship's {@code weightLimit}, and leave them by catapult.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class CarrierDocking
{
    /** The fork's weight limit of a ship that authors none, in kilograms. */
    public static final int DEFAULT_WEIGHT_LIMIT = 5000;
    /** The fork's plane mass when a plane authors none, in kilograms. */
    public static final float DEFAULT_AIRCRAFT_MASS = 4000F;
    /** How much heavier than the limit an aircraft loaded from land may be, for a one-way launch. */
    public static final float LAUNCH_ONLY_FACTOR = 1.5F;
    /** How far from a free spot the dock key reaches, in blocks. */
    public static final double KEY_RANGE = 20D;
    /** How far from a spot a landing aircraft is caught horizontally, in blocks. */
    public static final double LANDING_REACH = 3D;
    /** How far above or below a spot a landing aircraft is caught, in blocks. */
    public static final double LANDING_HEIGHT = 1D;
    /** How far from a spot a carrier aircraft placed beside it is loaded onto it, in blocks. */
    public static final double PLACED_REACH = 3D;
    /** How far from a carrier spot a land aircraft placed nearby is loaded onto it, in blocks. */
    public static final double PLACED_LAUNCH_ONLY_REACH = 20D;
    /** How many ticks after it is placed an aircraft looks for a spot to be loaded onto, as in the fork. */
    public static final int PLACED_LOAD_TICK = 10;
    /** Charge of a fully wound catapult; the fork launches with this many ticks of boost. */
    public static final int CATAPULT_FULL = 44;
    /** Catapult charge gained each tick an aircraft is parked. */
    public static final int CATAPULT_CHARGE_STEP = 2;
    /** Throttle a launching aircraft gains each tick of the catapult stroke. */
    public static final float CATAPULT_THROTTLE_STEP = 0.025F;
    /** How far past its takeoff speed a full catapult stroke throws an aircraft. */
    public static final double CATAPULT_SPEED_MARGIN = 1.1D;
    /** Throttle below which a fixed-wing aircraft lands on a deck. */
    public static final float LANDING_THROTTLE = 0.2F;
    /** Throttle at or below which a parked aircraft folds its wings. */
    public static final float WING_FOLD_THROTTLE = 0.05F;
    /** Throttle a parked helicopter may hold to keep its rotor ready. */
    public static final float PARKED_ROTOR_THROTTLE = 0.5F;
    /** Throttle a parked aircraft keeps each tick it is not held up. */
    public static final float PARKED_THROTTLE_DECAY = 0.97F;

    /** What an aircraft can do with a spot. */
    public enum Fit
    {
        /** It can park there, take off from there and land there again. */
        FITS,
        /** It is too heavy to land there, but light enough to be loaded from land for a one-way launch. */
        LAUNCH_ONLY,
        /** It is too heavy for the ship altogether. */
        TOO_HEAVY,
        /** The spot is not one this kind of aircraft uses. */
        WRONG_SPOT
    }

    /** The aircraft traits the rules read. */
    public record Aircraft(float mass, boolean carrierLandable, boolean helipadLandable, boolean parasite)
    {
        /** Whether the aircraft can use some spot at all: the fork docks only these. */
        public boolean dockable()
        {
            return carrierLandable || helipadLandable || parasite;
        }
    }

    /** Whether a seat is a parking spot for aircraft. */
    public static boolean isSpot(SeatInfo seat)
    {
        return seat != null && (seat.isCarrierSpot() || seat.isHelipad() || seat.isHardpoint());
    }

    /**
     * Whether an aircraft of this kind may use a spot: a carrier deck takes every dockable aircraft, a helipad only those
     * that land vertically, a hardpoint only parasite fighters.
     */
    public static boolean accepts(SeatInfo seat, Aircraft aircraft)
    {
        if (seat == null)
            return false;
        return seat.isCarrierSpot() && aircraft.dockable() || seat.isHelipad() && aircraft.helipadLandable() || seat.isHardpoint() && aircraft.parasite();
    }

    /** What an aircraft can do with a spot of a ship carrying {@code weightLimit} kilograms. */
    public static Fit fit(SeatInfo seat, int weightLimit, Aircraft aircraft)
    {
        if (!isSpot(seat))
            return Fit.WRONG_SPOT;
        boolean accepted = accepts(seat, aircraft);
        if (accepted && aircraft.mass() <= weightLimit)
            return Fit.FITS;
        // An aircraft not meant for the deck can still be launched from a carrier spot once, as in the fork.
        if (seat.isCarrierSpot() && aircraft.mass() <= LAUNCH_ONLY_FACTOR * weightLimit)
            return Fit.LAUNCH_ONLY;
        return accepted ? Fit.TOO_HEAVY : Fit.WRONG_SPOT;
    }

    /** The catapult charge after one more parked tick. Helicopters do not use the catapult. */
    public static int chargeCatapult(int charge, boolean fixedWing)
    {
        return fixedWing ? Math.min(CATAPULT_FULL, charge + CATAPULT_CHARGE_STEP) : 0;
    }

    /** The speed a catapult of this charge throws an aircraft with this takeoff speed to, in blocks per tick. */
    public static double launchSpeed(int charge, double takeoffSpeed)
    {
        if (charge <= 0 || Double.isNaN(takeoffSpeed) || takeoffSpeed <= 0D)
            return 0D;
        return takeoffSpeed * CATAPULT_SPEED_MARGIN * Math.min(charge, CATAPULT_FULL) / CATAPULT_FULL;
    }

    /** The throttle a parked aircraft keeps this tick: helicopters keep up to half, fixed-wing aircraft spool down. */
    public static float parkedThrottle(float throttle, boolean helicopter)
    {
        if (helicopter && throttle <= PARKED_ROTOR_THROTTLE)
            return throttle;
        return throttle * PARKED_THROTTLE_DECAY;
    }
}
