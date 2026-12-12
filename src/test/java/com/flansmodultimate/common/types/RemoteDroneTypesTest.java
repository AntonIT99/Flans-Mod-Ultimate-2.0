package com.flansmodultimate.common.types;

import com.flansmodultimate.common.driveables.EnumPlaneMode;
import com.flansmodultimate.common.driveables.EnumRemoteDroneFlightMode;
import com.flansmodultimate.common.driveables.KamikazeWarhead;
import com.flansmodultimate.common.driveables.damage.DriveableExplosion;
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

    @Test
    void theFpvDroneCarriesTheTapKamikazeWarhead()
    {
        KamikazeWarhead warhead = plane("Pilot 0 0 0", "RemoteDrone true", "Kamikaze true", "KamikazeManualDetonation True", "KamikazeArmDelay 40", "KamikazeImpactSpeed 0.10",
            "KamikazeDetonateOnBlockImpact True", "KamikazeDetonateOnEntityImpact True", "KamikazeDetonateOnDriveableImpact True", "KamikazeHEAT True", "KamikazeArmorPen 900",
            "KamikazeDamageVsLiving 100", "KamikazeDamageVsVehicles 550", "KamikazeDamageVsPlanes 5550", "KamikazeExplosionRadius 2", "KamikazeExplosionDamageVsPlayer 2.5",
            "KamikazeExplosionDamageVsVehicle 1.5", "KamikazeExplosionDamageVsPlane 5.0", "KamikazeExplosionBreaksBlocks false").getKamikaze();
        assertNotNull(warhead);
        assertTrue(warhead.manualDetonation());
        assertEquals(40, warhead.armDelay());
        assertEquals(0.1F, warhead.impactSpeed(), 1.0E-6F);
        assertEquals(new KamikazeWarhead.Fuse(true, true, true), warhead.fuse());
        assertEquals(new KamikazeWarhead.DirectHit(true, 900, 100F, 550F, 5550F), warhead.direct());
        assertEquals(new DriveableExplosion(0F, 2F, false, 1F, 2.5F, 5F, 1.5F), warhead.blast());
    }

    @Test
    void kamikazeKeysTakeTheForksMisspellingDefaultsAndLimits()
    {
        assertNull(plane("Pilot 0 0 0").getKamikaze());
        assertNull(plane("Pilot 0 0 0", "Kamikaze false", "KamikazeArmDelay 5").getKamikaze());
        KamikazeWarhead warhead = plane("Pilot 0 0 0", "Kamakazi true", "KamakaziArmDelay 5000", "KamikazeImpactSpeed -1", "KamikazeArmorPen 4000", "KamikazeDamageVsLiving -3",
            "KamikazeExplosionRadius 500", "KamikazeDetonateOnBlockImpact false").getKamikaze();
        assertNotNull(warhead, "the fork reads Kamakazi as Kamikaze");
        assertFalse(warhead.manualDetonation());
        assertEquals(1200, warhead.armDelay());
        assertEquals(0.2F, warhead.impactSpeed(), 1.0E-6F);
        assertEquals(new KamikazeWarhead.Fuse(false, true, true), warhead.fuse());
        assertEquals(new KamikazeWarhead.DirectHit(false, 1000, 0F, 0F, 0F), warhead.direct());
        assertEquals(new DriveableExplosion(0F, 128F, false, 1F, 1F, 1F, 1F), warhead.blast());
        assertEquals(20, plane("Pilot 0 0 0", "Kamikaze true").getKamikaze().armDelay(), "the fork arms after a second");
    }
}
