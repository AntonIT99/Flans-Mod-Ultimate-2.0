package com.flansmodultimate.common;

import com.flansmodultimate.common.ForeignVehicles.Kind;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** Recognising other mods' vehicles, and those of their add-ons, by base class and reported type. */
class ForeignVehiclesTest
{
    /** Constants as Superb Warfare names them. */
    public enum VehicleType
    {
        EMPTY, TANK, AA, BOAT, AIRPLANE, HELICOPTER, AIRSHIP, DRONE
    }

    public static class BaseVehicle
    {
        private final VehicleType type;

        BaseVehicle(VehicleType type)
        {
            this.type = type;
        }

        public VehicleType getVehicleType()
        {
            return type;
        }
    }

    public static class AddOnVehicle extends BaseVehicle
    {
        AddOnVehicle(VehicleType type)
        {
            super(type);
        }
    }

    public static class BrokenVehicle
    {
        public VehicleType getVehicleType()
        {
            throw new IllegalStateException("data not loaded");
        }
    }

    @Test
    void addOnVehiclesAreRecognisedByTheirBaseClass()
    {
        String base = BaseVehicle.class.getName();

        assertTrue(ForeignVehicles.inherits(BaseVehicle.class, base));
        assertTrue(ForeignVehicles.inherits(AddOnVehicle.class, base));
        assertFalse(ForeignVehicles.inherits(BrokenVehicle.class, base));
    }

    @Test
    void theReportedTypeTellsAircraftFromGroundVehicles()
    {
        for (VehicleType type : new VehicleType[] {VehicleType.AIRPLANE, VehicleType.HELICOPTER, VehicleType.AIRSHIP, VehicleType.DRONE})
            assertEquals(Kind.AIRCRAFT, ForeignVehicles.reportedKind(new AddOnVehicle(type)), type.name());
        for (VehicleType type : new VehicleType[] {VehicleType.TANK, VehicleType.AA, VehicleType.BOAT})
            assertEquals(Kind.GROUND, ForeignVehicles.reportedKind(new AddOnVehicle(type)), type.name());
    }

    @Test
    void vehiclesThatDoNotTellStayUnknown()
    {
        assertEquals(Kind.UNKNOWN, ForeignVehicles.reportedKind(new AddOnVehicle(VehicleType.EMPTY)));
        assertEquals(Kind.UNKNOWN, ForeignVehicles.reportedKind(new AddOnVehicle(null)));
        assertEquals(Kind.UNKNOWN, ForeignVehicles.reportedKind(new BrokenVehicle()));
        assertEquals(Kind.UNKNOWN, ForeignVehicles.reportedKind("no vehicle"));
    }
}
