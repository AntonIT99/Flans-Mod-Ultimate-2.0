package com.flansmodultimate.common.types;

import com.flansmodultimate.content.ContentPack;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class AnchoredVehicleTest
{
    @Test
    void aWeaponWithoutThrottleStaysPutInWaterToo()
    {
        VehicleType tripod = vehicle("MaxThrottle 0", "MaxNegativeThrottle 0", "RealMassKg 58");
        assertEquals(0F, tripod.getMaxThrottleInWater());
        assertTrue(tripod.isAnchored());
    }

    @Test
    void anAuthoredWaterThrottleIsKept()
    {
        VehicleType boat = vehicle("MaxThrottle 0", "MaxThrottleInWater 0.8");
        assertEquals(0.8F, boat.getMaxThrottleInWater());
        assertFalse(boat.isAnchored());
    }

    @Test
    void pushedAndDrivenVehiclesAreNotAnchored()
    {
        assertFalse(vehicle("MaxThrottle 0", "PushSpeedKmh 4", "MaxNegativeThrottle 1").isAnchored());
        assertFalse(vehicle("MaxThrottle 0.1").isAnchored());
        assertFalse(vehicle("MaxThrottle 0", "RealMassKg 12000", "RealEnginePowerHp 202", "RealMaxSpeedKmh 64").isAnchored());
        assertEquals(0.5F, vehicle("MaxThrottle 1").getMaxThrottleInWater());
    }

    private static VehicleType vehicle(String... lines)
    {
        List<String> all = new ArrayList<>(List.of("Driver 0 0 0", "SetupPart core 1000 0 0 0 16 16 16"));
        all.addAll(List.of(lines));
        VehicleType type = new VehicleType();
        type.read(new TypeFile("synthetic", EnumType.VEHICLE, new ContentPack("test", Path.of("build", "test-packs", "anchored")), all));
        return type;
    }
}
