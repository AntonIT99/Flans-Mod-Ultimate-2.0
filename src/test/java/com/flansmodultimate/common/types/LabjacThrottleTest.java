package com.flansmodultimate.common.types;

import com.flansmodultimate.common.driveables.physics.LabjacThrottle;
import com.flansmodultimate.content.ContentPack;
import com.flansmodultimate.content.IContentProvider;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** The Labjac throttle keys: pedal rates in the fork's units and the brake's strength. */
class LabjacThrottleTest
{
    private static final IContentProvider PACK = new ContentPack("test", Path.of("build", "test-packs", "test"));

    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    private static VehicleType vehicle(String... lines)
    {
        VehicleType type = new VehicleType();
        type.read(new TypeFile("testTank", EnumType.VEHICLE, PACK, List.of(lines)));
        return type;
    }

    @Test
    void pedalRatesUseTheForksSteps()
    {
        assertEquals(0.03F, LabjacThrottle.pedalStep(0.3F, true, false), 1.0E-6F);
        assertEquals(0.03F, LabjacThrottle.pedalStep(0.3F, false, false), 1.0E-6F);
        assertEquals(0.003F, LabjacThrottle.pedalStep(0.3F, true, true), 1.0E-6F, "an epic ship or a submarine moves its pedal a tenth as far");
        assertEquals(0.006F, LabjacThrottle.pedalStep(0.3F, false, true), 1.0E-6F);
        assertEquals(0F, LabjacThrottle.pedalStep(Float.NaN, true, false));
    }

    @Test
    void theBrakeMatchesTheForksDecayRatio()
    {
        assertEquals(1F, LabjacThrottle.brakeStrength(1F), 1.0E-5F);
        assertEquals(2.733F, LabjacThrottle.brakeStrength(1.2F), 1.0E-3F, "TaP's 1.2 halves the throttle 2.7 times as fast");
        assertEquals(0F, LabjacThrottle.brakeStrength(0.9F), "the fork's brake would not slow at all");
        assertEquals(10F, LabjacThrottle.brakeStrength(1000F));
        assertEquals(1F, LabjacThrottle.brakeStrength(Float.NaN));
    }

    @Test
    void vehiclesReadTheirPedalAndBrake()
    {
        VehicleType tank = vehicle("Driver 0 0 0", "AccelerationSpeed 0.3", "DecelerationSpeed 0.5", "BrakeMultiplier 1.2");
        assertEquals(0.03F, tank.labjacPedalStep(true), 1.0E-6F);
        assertEquals(0.05F, tank.labjacPedalStep(false), 1.0E-6F);
        assertEquals(2.733F, tank.getLabjacBrakeStrength(), 1.0E-3F);

        VehicleType plain = vehicle("Driver 0 0 0", "AccelerationSpeed 0");
        assertTrue(Float.isNaN(plain.labjacPedalStep(true)), "an unusable rate keeps the usual pedal");
        assertTrue(Float.isNaN(plain.labjacPedalStep(false)));
        assertEquals(1F, plain.getLabjacBrakeStrength());

        VehicleType submarine = vehicle("Driver 0 0 0", "CanDive true", "AccelerationSpeed 0.3");
        assertEquals(0.003F, submarine.labjacPedalStep(true), 1.0E-6F);
    }

    @Test
    void onlyAHijackablePilotCanBePunchedOut()
    {
        assertFalse(vehicle("Driver 0 0 0").isHijackablePilot());
        assertTrue(vehicle("Driver 0 0 0", "hijackablePilot true").isHijackablePilot());
    }

    @Test
    void terrainPenaltyIsAnOffRoadSpeedShare()
    {
        assertEquals(0.8F, vehicle("Driver 0 0 0", "terrainPenalty 0.8").getTerrainPenalty());
        assertEquals(1F, vehicle("Driver 0 0 0").getTerrainPenalty(), "no penalty unless authored, unlike the fork's 0.5");
        assertEquals(1F, vehicle("Driver 0 0 0", "terrainPenalty 1.5").getTerrainPenalty(), "no bonus off the road");
        assertEquals(1F, vehicle("Driver 0 0 0", "EpicShip true", "terrainPenalty 0.5").getTerrainPenalty(), "the fork leaves epic ships alone");
    }
}
