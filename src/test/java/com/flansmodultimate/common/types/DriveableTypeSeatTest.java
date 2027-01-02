package com.flansmodultimate.common.types;

import com.flansmod.common.vector.Vector3f;
import com.flansmodultimate.common.driveables.HandheldGunMount;
import com.flansmodultimate.common.driveables.SeatInfo;
import com.flansmodultimate.platform.PlatformPaths;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import com.flansmodultimate.content.ContentPack;
import com.flansmodultimate.content.IContentProvider;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.MockedStatic;

import net.minecraft.world.phys.Vec3;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mockStatic;

class DriveableTypeSeatTest
{
    @BeforeAll
    static void bootstrap(@TempDir Path gameFolder) throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
        // ContentManager reads the game and config folders as it initializes, and the loader does not set them here. Without
        // them it stays broken for all later tests.
        try (MockedStatic<PlatformPaths> paths = mockStatic(PlatformPaths.class))
        {
            paths.when(PlatformPaths::gameDir).thenReturn(gameFolder);
            paths.when(PlatformPaths::configDir).thenReturn(gameFolder.resolve("config"));
            assertNull(InfoType.getInfoType("no such type", null));
        }
    }

    @Test
    void opticsAreReadAfterSeatConstructionForVehiclesAndPlanes()
    {
        VehicleType vehicle = readVehicle("Driver 0 0 0", "HasScope true", "Gunsight day thermal", "GunsightZoom 3 8", "Passenger 1 16 32 48 core", "OpticsModeSeat 1 true",
            "SeatGunsight 1 periscope");
        assertEquals(8F, vehicle.getOptics().zoom(1));
        assertTrue(vehicle.getSeat(1).getOptics().isOpticsMode());
        assertEquals("periscope", vehicle.getSeat(1).getOptics().overlay(0));

        PlaneType plane = new PlaneType();
        plane.read(new TypeFile("plane", EnumType.PLANE, new ContentPack("test", Path.of("build", "test-packs", "seats")),
            List.of("Pilot 0 0 0", "PilotOptics true", "SeatGunsight 0 tv flir", "SeatGunsightZoom 0 2 10")));
        assertTrue(plane.getSeat(0).getOptics().isOpticsMode());
        assertEquals(10F, plane.getSeat(0).getOptics().zoom(1));
    }

    @Test
    void passengerAndGunOriginUseLegacyModelPixels()
    {
        IContentProvider pack = new ContentPack("test", Path.of("build", "test-packs", "seats"));
        VehicleType type = new VehicleType();
        type.read(new TypeFile("synthetic", EnumType.VEHICLE, pack, List.of("Driver 0 0 0", "Passenger 1 16 32 48 core -90 90 -20 30", "GunOrigin 1 64 80 96")));

        SeatInfo seat = type.getSeat(1);
        assertEquals(1F, seat.getPosition().x);
        assertEquals(2F, seat.getPosition().y);
        assertEquals(3F, seat.getPosition().z);
        assertEquals(4F, seat.getGunOrigin().x);
        assertEquals(5F, seat.getGunOrigin().y);
        assertEquals(6F, seat.getGunOrigin().z);
    }

    @Test
    void aSeatCirclesOnlyRoundAnAxisOfItsOwn()
    {
        VehicleType type = readVehicle("Driver 0 0 0", "Passenger 1 0 0 0 core", "Passenger 2 0 0 0 core", "PassengerTurnAxis 1 16 32 48", "PassengerTurnAxis 9 1 2 3");
        assertEquals(1F, type.getSeat(1).getTurnAxis().x);
        assertEquals(3F, type.getSeat(1).getTurnAxis().z);
        assertNull(type.getSeat(2).getTurnAxis());
    }

    @Test
    void onlyAPassengerSeatSharesItsGunWithTheDriver()
    {
        VehicleType type = readVehicle("Driver 0 0 0", "Passenger 1 0 0 0 core", "Passenger 2 0 0 0 core", "SharedGun 1 True", "SharedGun 9 True");
        assertTrue(type.getSeat(1).isSharedGun());
        assertFalse(type.getSeat(2).isSharedGun());
        assertTrue(type.hasSharedGun());
        assertFalse(type.isCentralControl(), "sharing a gun does not hand over the other seats");
        assertFalse(readVehicle("Driver 0 0 0", "Passenger 1 0 0 0 core", "SharedGun 0 True").hasSharedGun());
    }

    @Test
    void handheldGunMountsAreReadForTheirSeat()
    {
        VehicleType type = readVehicle("Driver 0 0 0", "Passenger 1 0 0 0 turret", "Passenger 2 0 0 0 turret", "HandheldGun 1 16 32 48", "HandheldGunAxis 1 -16 0 48", "HandheldGunGrip 1 5.5 1.75 0",
            "HandheldGunScale 1 0.5", "HandheldGun 2 16 0 0", "HandheldGunScale 2 0", "HandheldGunScale 9 2");

        HandheldGunMount mount = type.getSeat(1).getHandheldGun();
        assertEquals(2F, mount.getPivot().y);
        assertEquals(-1F, mount.getAxis().x);
        assertEquals(5.5F, mount.getGrip().x, "The grip is a point of the weapon's model, not of the vehicle");
        assertEquals(0.5F, mount.getScale());
        assertEquals(1F, type.getSeat(2).getHandheldGun().getAxis().x, "Without an axis the mount turns about the fork");
        assertEquals(HandheldGunMount.DEFAULT_SCALE, type.getSeat(2).getHandheldGun().getScale());
        assertNull(type.getSeat(0).getHandheldGun());
    }

    @Test
    void aHandheldGunPitchesAboutItsForkAndTraversesRoundTheAxis()
    {
        // Local frame: ahead is -z, right is +x. The fork is one block ahead of the axis, the muzzle one block ahead of the fork.
        Vec3 up = HandheldGunMount.aim(new Vec3(0D, 1D, -2D), new Vec3(0D, 1D, -1D), new Vec3(0D, 0D, 0D), 0F, 90F);
        assertEquals(1D, Math.abs(up.y - 1D), 1.0E-6D);
        assertEquals(-1D, up.z, 1.0E-6D);
        Vec3 aside = HandheldGunMount.aim(new Vec3(0D, 1D, -2D), new Vec3(0D, 1D, -1D), new Vec3(0D, 0D, 0D), 90F, 0F);
        assertEquals(2D, Math.abs(aside.x), 1.0E-6D);
        assertEquals(0D, aside.z, 1.0E-6D);
    }

    @Test
    void theHeadBehindAHandheldGunFollowsTheButt()
    {
        SeatInfo seat = readVehicle("Driver 0 0 0", "Passenger 1 0 0 0 turret", "HandheldGun 1 16 32 0").getSeat(1);
        HandheldGunMount mount = seat.getHandheldGun();
        assertEquals(0F, mount.getHeadLift(seat.getPosition(), 0F));
        assertEquals(0.5F, mount.getHeadLift(seat.getPosition(), 30F), 1.0E-5F, "Aiming down lifts the butt and the eye with it");
        assertEquals(-0.25F, mount.getHeadLift(seat.getPosition(), -60F), 1.0E-5F, "The gunner does not duck through the roof");
    }

    @Test
    void theGunnerWalksRoundTheMountWithTheGun()
    {
        // Local frame: ahead is -z. The gunner stands one block from the axis, on the side the butt points to.
        Vec3 axis = new Vec3(0D, 1D, -1D);
        Vec3 behind = new Vec3(0D, 0D, 0D);
        for (float rest : new float[] {0F, 180F})
        {
            assertEquals(0D, HandheldGunMount.follow(behind, axis, rest, rest).distanceTo(behind), 1.0E-6D, "At rest the seat is where the definition puts it");
            Vec3 butt = HandheldGunMount.aim(new Vec3(0D, 1D, 0D), axis, axis, 40F, 0F);
            Vec3 gunner = HandheldGunMount.follow(behind, axis, rest, rest + 40F);
            assertEquals(butt.x, gunner.x, 1.0E-6D);
            assertEquals(butt.z, gunner.z, 1.0E-6D);
            assertEquals(0D, gunner.y, 1.0E-6D);
        }
    }

    @Test
    void theMountOfAHandheldGunIsNotMeasuredAsItsBarrel()
    {
        IContentProvider pack = new ContentPack("test", Path.of("build", "test-packs", "seats"));
        GunType gun = new GunType();
        gun.load(new TypeFile("mountedgun", EnumType.GUN, pack, List.of("ShortName mountedgun")));
        gun.onItemRegistration("mountedgun");
        try
        {
            VehicleType type = readVehicle("Driver 0 0 0", "Passenger 1 0 0 0 turret -90 90 -20 30 mountedgun Hull", "Passenger 2 0 0 0 turret -90 90 -20 30 mountedgun Roof",
                "HandheldGun 2 16 32 0");

            assertTrue(type.applyMeasuredGunOrigin(1, new Vector3f(16F, 0F, 0F)), "The model holds this gun");
            assertFalse(type.applyMeasuredGunOrigin(2, new Vector3f(16F, 0F, 0F)));
            assertFalse(type.applyMeasuredGunPivot(2, new Vector3f(16F, 0F, 0F)));
            assertFalse(type.applyMeasuredGunBarrels(2, List.of(new Vector3f(16F, 0F, 0F))));
        }
        finally
        {
            InfoType.getInfoTypes().values().remove(gun);
        }
    }

    @Test
    void vehicleTurretRotationSpeedProvidesConvertedDriverYawFallback()
    {
        VehicleType type = readVehicle("Driver 0 0 0", "TurretRotationSpeed 0.06");

        assertEquals(2F, type.getSeat(0).getAimingSpeed().x, 0.0001F);
        assertEquals(2F, type.getSeat(0).getAimingSpeed().y);
    }

    @Test
    void driverAimSpeedHasPriorityOverTurretRotationSpeed()
    {
        VehicleType type = readVehicle("Driver 0 0 0", "TurretRotationSpeed 0.06", "DriverAimSpeed 0.75 0.5 0");

        assertEquals(0.75F, type.getSeat(0).getAimingSpeed().x);
        assertEquals(0.5F, type.getSeat(0).getAimingSpeed().y);
    }

    @Test
    void passengerParticlesAreOrderedSeatSpecificAndIndependentOfBanks()
    {
        VehicleType type = readVehicle("Driver 0 0 0", "Passenger 1 0 0 0 core", "Passenger 2 0 0 0 core", "ShootParticlesPassenger 1 smoke 0.2 0.03 -0.04",
            "shootparticlespassenger 1 flansmod.fmflame 0.58 0 0", "ShootParticlesPassenger 2 explode 0.7 0 0", "ShootParticlesPassenger 99 smoke 1 0 0", "ShootParticlesPassenger 0 smoke 1 0 0");
        assertEquals(List.of(new DriveableType.ShootParticle("smoke", 0.2F, 0.03F, -0.04F), new DriveableType.ShootParticle("flansmod.fmflame", 0.58F, 0F, 0F)), type.getShootParticlesPassenger(1));
        assertEquals(1, type.getShootParticlesPassenger(2).size());
        assertEquals(List.of(), type.getShootParticlesPassenger(0));
        assertEquals(List.of(), type.getShootParticlesPassenger(99));
        assertEquals(List.of(), type.getShootParticlesPrimary());
        assertEquals(List.of(), type.getShootParticlesSecondary());
        var passengerParticles = type.getShootParticlesPassenger(1);
        org.junit.jupiter.api.Assertions.assertThrows(UnsupportedOperationException.class, passengerParticles::clear);
    }

    @Test
    void planesAcceptPassengerParticlesWithoutEnablingFlashModels()
    {
        PlaneType type = new PlaneType();
        type.read(new TypeFile("plane", EnumType.PLANE, new ContentPack("test", Path.of("build", "test-packs", "seats")),
            List.of("Pilot 0 0 0", "Passenger 1 0 0 0 core", "ShootParticlesPassenger 1 smoke 0.2 0 0")));
        assertEquals(1, type.getShootParticlesPassenger(1).size());
        org.junit.jupiter.api.Assertions.assertFalse(type.isDefaultMuzzleFlash());
    }

    @Test
    void theGunsOfABatteryFireInTurn()
    {
        SeatInfo seat = readVehicle("Driver 0 0 0", "Passenger 1 0 0 0 core", "GunOrigin 1 16 32 48", "GunBattery 1 160 0 0", "GunBattery 1 320 16 0").getSeat(1);
        assertTrue(seat.isBattery());
        assertEquals(3, seat.getGunBarrelCount());
        assertEquals(1F, seat.getGunOrigin(0).x);
        assertEquals(11F, seat.getGunOrigin(1).x);
        assertEquals(21F, seat.getGunOrigin(2).x);
        assertEquals(3F, seat.getGunOrigin(2).y);
        assertEquals(1F, seat.getGunOrigin(3).x);
    }

    @Test
    void everyGunOfABatteryHasAllBarrels()
    {
        SeatInfo seat = readVehicle("Driver 0 0 0", "Passenger 1 0 0 0 core", "GunOrigin 1 0 0 0", "GunBattery 1 160 0 0").getSeat(1);
        seat.setAuthoredBarrels(2);
        seat.setBarrelSpread(1F);
        assertEquals(4, seat.getGunBarrelCount());
        assertEquals(new Vec3(0D, 0D, -0.5D), vec(seat.getGunOrigin(0)));
        assertEquals(new Vec3(10D, 0D, -0.5D), vec(seat.getGunOrigin(1)));
        assertEquals(new Vec3(0D, 0D, 0.5D), vec(seat.getGunOrigin(2)));
        assertEquals(new Vec3(10D, 0D, 0.5D), vec(seat.getGunOrigin(3)));
    }

    private static Vec3 vec(Vector3f vector)
    {
        return new Vec3(vector.x, vector.y, vector.z);
    }

    private static VehicleType readVehicle(String... lines)
    {
        IContentProvider pack = new ContentPack("test", Path.of("build", "test-packs", "seats"));
        VehicleType type = new VehicleType();
        type.read(new TypeFile("synthetic", EnumType.VEHICLE, pack, List.of(lines)));
        return type;
    }
}
