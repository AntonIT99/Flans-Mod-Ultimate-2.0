package com.flansmodultimate.common.types;

import com.flansmodultimate.common.driveables.EnumPlaneMode;
import com.flansmodultimate.common.driveables.EnumRemoteDroneFlightMode;
import com.flansmodultimate.common.driveables.physics.QuadcopterPhysics;
import com.flansmodultimate.content.ContentPack;
import com.flansmodultimate.content.IContentProvider;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** The Labjac remote drone keys, through the real parsers, as the Tyrants and Plebeians drones and controller author them. */
class RemoteDroneTypesTest
{
    private static final IContentProvider PACK = new ContentPack("test", Path.of("build", "test-packs", "test"));

    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    private static PlaneType plane(String... lines)
    {
        PlaneType type = new PlaneType();
        type.read(new TypeFile("testDrone", EnumType.PLANE, PACK, List.of(lines)));
        return type;
    }

    @Test
    void theFpvDroneIsARemoteQuadcopterThatLeavesBlocksStanding()
    {
        PlaneType type = plane("Pilot 12 -21 0", "Mode Heli", "RemoteDrone true", "RemoteDroneBreakBlocks false", "RemoteDroneFlightMode Quadcopter");
        assertTrue(type.isRemoteDrone());
        assertEquals(EnumRemoteDroneFlightMode.QUADCOPTER, type.getRemoteDroneFlightMode());
        assertEquals(EnumPlaneMode.HELI, type.getMode());
        assertFalse(type.isRemoteDroneBreakBlocks());
    }

    @Test
    void theReaperIsARemoteFixedWingAircraft()
    {
        PlaneType type = plane("Pilot 0 0 0", "Mode Plane", "RemoteDrone true", "RemoteDroneFlightMode Plane");
        assertTrue(type.isRemoteDrone());
        assertEquals(EnumPlaneMode.PLANE, type.getMode());
    }

    @Test
    void aRemoteDronesFlightModeForcesItsModeOnlyOnARemoteDrone()
    {
        assertEquals(EnumPlaneMode.HELI, plane("Pilot 0 0 0", "Mode Plane", "RemoteDrone true", "RemoteDroneFlightMode Heli").getMode());
        assertEquals(EnumPlaneMode.PLANE, plane("Pilot 0 0 0", "Mode Heli", "RemoteDrone true", "DroneFlightMode fixed-wing").getMode());
        assertEquals(EnumPlaneMode.PLANE, plane("Pilot 0 0 0", "Mode Plane", "RemoteDroneFlightMode Heli").getMode(), "an ordinary aircraft keeps its mode");
        assertEquals(EnumPlaneMode.VTOL, plane("Pilot 0 0 0", "Mode VTOL", "RemoteDrone true").getMode(), "a drone without a flight mode inherits");
    }

    @Test
    void aircraftAreNotRemoteDronesByDefault()
    {
        PlaneType type = plane("Pilot 0 0 0");
        assertFalse(type.isRemoteDrone());
        assertEquals(EnumRemoteDroneFlightMode.INHERIT, type.getRemoteDroneFlightMode());
        assertFalse(type.isRemoteDroneBreakBlocks());
    }

    @Test
    void theFpvDroneAuthorsItsQuadcopterProfile()
    {
        PlaneType type = plane("Pilot 0 0 0", "Mode Heli", "RemoteDrone true", "RemoteDroneFlightMode Quadcopter", "QuadcopterMassKg 1", "QuadcopterMaxSpeedKmh 120",
            "QuadcopterMaxClimbMps 10", "QuadcopterMaxTiltDegrees 35", "QuadcopterYawRate 10.0", "QuadcopterLinearDrag 0.15");
        assertTrue(type.isQuadcopter());
        assertEquals(new QuadcopterPhysics.Profile(120F, 10F, 35F, 10F), type.getQuadcopterProfile());
    }

    @Test
    void quadcopterLimitsAreValidatedAsInTheFork()
    {
        PlaneType type = plane("Pilot 0 0 0", "RemoteDrone true", "DroneFlightMode quad", "QuadcopterMaxSpeedKmh -5", "QuadcopterMaxTiltDegrees 90", "QuadcopterYawRate 50");
        assertEquals(new QuadcopterPhysics.Profile(80F, 8F, 75F, 20F), type.getQuadcopterProfile());
        assertFalse(plane("Pilot 0 0 0", "RemoteDroneFlightMode Quadcopter").isQuadcopter(), "only a remote drone flies as a quadcopter");
    }

    @Test
    void flightModeNamesFollowTheFork()
    {
        assertEquals(EnumRemoteDroneFlightMode.PLANE, EnumRemoteDroneFlightMode.parse("FixedWing"));
        assertEquals(EnumRemoteDroneFlightMode.HELICOPTER, EnumRemoteDroneFlightMode.parse("helicopter"));
        assertEquals(EnumRemoteDroneFlightMode.QUADCOPTER, EnumRemoteDroneFlightMode.parse("multirotor"));
        assertEquals(EnumRemoteDroneFlightMode.QUADCOPTER, EnumRemoteDroneFlightMode.parse(" Quad "));
        assertEquals(EnumRemoteDroneFlightMode.INHERIT, EnumRemoteDroneFlightMode.parse("blimp"));
        assertEquals(EnumRemoteDroneFlightMode.INHERIT, EnumRemoteDroneFlightMode.parse(null));
    }

    @Test
    void theUavControllerIsADroneController()
    {
        ToolType controller = new ToolType();
        controller.read(new TypeFile("uavController", EnumType.TOOL, PACK, List.of("StackSize 1", "RemoteDroneController true")));
        assertTrue(controller.isRemoteDroneController());

        ToolType other = new ToolType();
        other.read(new TypeFile("wrench", EnumType.TOOL, PACK, List.of("Repair true")));
        assertFalse(other.isRemoteDroneController());
    }

    @Test
    void theFeedKeysShowThePilotHudAndPlayNoStaticSoundUnlessTold()
    {
        PlaneType fpv = plane("Pilot 0 0 0", "RemoteDrone true", "RemoteDronePilotHUD true");
        assertTrue(fpv.isRemoteDronePilotHud());
        assertEquals("", fpv.getRemoteDroneStaticSound());
        assertTrue(plane("Pilot 0 0 0").isRemoteDronePilotHud(), "the fork shows the pilot HUD unless told not to");

        PlaneType quiet = plane("Pilot 0 0 0", "RemoteDrone true", "RemoteDronePilotHUD false", "RemoteDroneStaticSound dronestatic");
        assertFalse(quiet.isRemoteDronePilotHud());
        assertEquals("dronestatic", quiet.getRemoteDroneStaticSound());
    }
}
