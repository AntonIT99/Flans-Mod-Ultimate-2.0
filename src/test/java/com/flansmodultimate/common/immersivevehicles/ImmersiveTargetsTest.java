package com.flansmodultimate.common.immersivevehicles;

import com.flansmodultimate.common.ForeignVehicles.Kind;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ImmersiveTargetsTest
{
    private record Motor(boolean isAircraft, boolean isBlimp) {}
    private record Definition(Motor motorized) {}
    private record Body(Definition definition, boolean outOfHealth) {}

    @Test
    void distinguishesAircraftAndWrecks()
    {
        Definition plane = new Definition(new Motor(true, false));
        assertEquals(Kind.AIRCRAFT, ImmersiveVehicles.vehicleKind(new Body(plane, false)));
        assertEquals(Kind.UNKNOWN, ImmersiveVehicles.vehicleKind(new Body(plane, true)));
        assertEquals(Kind.AIRCRAFT, ImmersiveVehicles.vehicleKind(new Body(new Definition(new Motor(false, true)), false)));
        assertEquals(Kind.GROUND, ImmersiveVehicles.vehicleKind(new Body(new Definition(new Motor(false, false)), false)));
    }
}
