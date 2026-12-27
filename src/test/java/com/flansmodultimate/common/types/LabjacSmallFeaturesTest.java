package com.flansmodultimate.common.types;

import com.flansmodultimate.api.equipment.WeaponBallistics;
import com.flansmodultimate.common.driveables.VehicleRecoil;
import com.flansmodultimate.common.driveables.optics.FcsReadout;
import com.flansmodultimate.common.driveables.optics.FireControlSolution;
import com.flansmodultimate.common.guns.InfraredSeeker;
import com.flansmodultimate.content.ContentPack;
import com.flansmodultimate.content.IContentProvider;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.world.phys.Vec3;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** The Labjac hull recoil, aircraft gun recoil, artillery calculator, FCS readout, early heat seeker and loud cannon keys. */
class LabjacSmallFeaturesTest
{
    private static final IContentProvider PACK = new ContentPack("test", Path.of("build", "test-packs", "test"));

    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @Test
    void theHullRocksQuicklyAndSettles()
    {
        assertEquals(0F, VehicleRecoil.hullRockDegrees(15F, 0F));
        float early = VehicleRecoil.hullRockDegrees(15F, 2F);
        float later = VehicleRecoil.hullRockDegrees(15F, 20F);
        assertTrue(early > 5F && early < 15F, "it tips most of the way within a few ticks");
        assertTrue(later < early && later > 0F, "and dies away");
        assertEquals(0F, VehicleRecoil.hullRockDegrees(15F, VehicleRecoil.SETTLED_TICKS + 1F));
        assertEquals(0F, VehicleRecoil.hullRockDegrees(0F, 3F), "no rock unless authored");
        assertEquals(445D / 4000D, VehicleRecoil.gunRecoilSpeedLoss(0.5F, 890F, 4000F), 1.0E-9D);
    }

    @Test
    void anEarlyHeatSeekerOnlySeesExhaustFromBehind()
    {
        Vec3 east = new Vec3(1D, 0D, 0D);
        assertTrue(InfraredSeeker.seesExhaust(east, new Vec3(2D, 0.2D, 0D)), "a target flying away");
        assertFalse(InfraredSeeker.seesExhaust(east, new Vec3(-2D, 0D, 0D)), "a target flying head on");
        assertFalse(InfraredSeeker.seesExhaust(east, new Vec3(0D, 0D, 2D)), "a target crossing");
        assertFalse(InfraredSeeker.seesExhaust(east, Vec3.ZERO), "a target standing still");
    }

    @Test
    void theArtilleryCalculatorFliesTheShellBackToTheMuzzleHeight()
    {
        WeaponBallistics vacuum = new WeaponBallistics(2D, 0.05D, 1D, false);
        double steep = FireControlSolution.groundRange(45F, vacuum);
        assertEquals(80D, steep, 4D, "close to v squared over g at 45 degrees without drag");
        assertTrue(FireControlSolution.groundRange(20F, vacuum) < steep);
        assertTrue(FireControlSolution.groundRange(45F, new WeaponBallistics(2D, 0.05D, 0.99D, false)) < steep, "drag shortens it");
        assertTrue(Double.isNaN(FireControlSolution.groundRange(45F, new WeaponBallistics(0D, 0.05D, 1D, true))), "a dropped bomb has no range");
    }

    @Test
    void raidVehiclesReadTheirPumpkinPlacement()
    {
        VehicleType raid = new VehicleType();
        raid.read(new TypeFile("raidGun", EnumType.VEHICLE, PACK, List.of("Driver 0 0 0", "placeableOnPumpkin true", "PlaceableOnLand false")));
        assertTrue(raid.isPlaceableOnPumpkin());
        assertFalse(raid.isPlaceableOnLand());

        VehicleType plain = new VehicleType();
        plain.read(new TypeFile("plainGun", EnumType.VEHICLE, PACK, List.of("Driver 0 0 0")));
        assertFalse(plain.isPlaceableOnPumpkin(), "only where authored");
    }

    @Test
    void centralGunControlIsOnlyThereWhereAuthored()
    {
        VehicleType ship = new VehicleType();
        ship.read(new TypeFile("gunShip", EnumType.VEHICLE, PACK, List.of("Driver 0 0 0", "centralControl true")));
        assertTrue(ship.isCentralControl());

        VehicleType plain = new VehicleType();
        plain.read(new TypeFile("plainShip", EnumType.VEHICLE, PACK, List.of("Driver 0 0 0")));
        assertFalse(plain.isCentralControl());
    }

    @Test
    void theFireControlReadoutReadsItsLayoutPerSight()
    {
        VehicleType type = new VehicleType();
        type.read(new TypeFile("testTank", EnumType.VEHICLE, PACK, List.of("Driver 0 0 0", "FCSMode AdjustingBarrel", "FCSColor 164 26 14", "FCSRangePos 0 185",
            "FCSLabel NONE", "FCSColorSight 2 243 83 54", "FCSRangePosSight 1 4 206", "FCSRangeScaleSight 1 2.40")));
        FcsReadout readout = type.getFcsReadout();
        assertEquals(0xA41A0E, readout.color(0));
        assertEquals(0xF35336, readout.color(1), "sights count from 1 in the definition");
        assertArrayEquals(new int[]{4, 206}, readout.rangePos(0));
        assertArrayEquals(new int[]{0, 185}, readout.rangePos(1));
        assertEquals(2.4F, readout.rangeScale(0), 1.0E-6F);
        assertTrue(readout.label().isEmpty(), "NONE means no label");
        assertEquals(1F, FcsReadout.screenScale(960, 540), 1.0E-6F);
    }

    @Test
    void vehiclesReadRecoilCalculatorAndLoudness()
    {
        VehicleType tank = new VehicleType();
        tank.read(new TypeFile("testTank", EnumType.VEHICLE, PACK, List.of("Driver 0 0 0", "primaryRecoilStrength 15", "walterCalculator true", "earRape true")));
        assertEquals(15F, tank.getPrimaryRecoilStrength());
        assertTrue(tank.isArtilleryCalculator());
        assertEquals(2, tank.getLoudCannonLevel());
        VehicleType plain = new VehicleType();
        plain.read(new TypeFile("testTruck", EnumType.VEHICLE, PACK, List.of("Driver 0 0 0", "loudCannon true", "walterCalculator false")));
        assertEquals(0F, plain.getPrimaryRecoilStrength(), "no rock unless authored, unlike the fork's default");
        assertFalse(plain.isArtilleryCalculator());
        assertEquals(1, plain.getLoudCannonLevel());
    }

    @Test
    void autoSmokeLeavesTheLaunchersToTheProtectionSystem()
    {
        VehicleType manual = new VehicleType();
        manual.read(new TypeFile("testTank", EnumType.VEHICLE, PACK, List.of("Driver 0 0 0", "HasPassiveAPS true")));
        assertFalse(manual.isAutoSmoke());
        VehicleType automatic = new VehicleType();
        automatic.read(new TypeFile("testTank", EnumType.VEHICLE, PACK, List.of("Driver 0 0 0", "HasPassiveAPS true", "PassiveAPSCanForceAim true", "autoSmoke true")));
        assertTrue(automatic.isAutoSmoke());
        assertTrue(automatic.isPassiveAPSCanForceAim());
    }

    @Test
    void primitivePlanesKeepTheirGearAndCannonPlanesFeelRecoil()
    {
        PlaneType biplane = new PlaneType();
        biplane.read(new TypeFile("testBiplane", EnumType.PLANE, PACK, List.of("Driver 0 0 0", "HasGear True", "needsGear false")));
        assertFalse(biplane.isHasGear(), "needsGear false is fixed gear");
        PlaneType gunship = new PlaneType();
        gunship.read(new TypeFile("testGunship", EnumType.PLANE, PACK, List.of("Driver 0 0 0", "needsGear true", "projectileMass 0.5", "muzzleVelocity 890")));
        assertTrue(gunship.isHasGear());
        assertEquals(0.5F, gunship.getProjectileMass());
        assertEquals(890F, gunship.getGunMuzzleVelocity());
    }

    @Test
    void gunsAndRoundsReadTheirPuffAndSeeker()
    {
        GunType gun = new GunType();
        gun.read(new TypeFile("testGun", EnumType.GUN, PACK, List.of("muzzleParticleHave true", "muzzleParticle largeexplode", "muzzleParticleCount 6", "muzzleOffset 5")));
        assertTrue(gun.isMuzzleParticleHave());
        assertEquals("largeexplode", gun.getMuzzleParticle());
        assertEquals(6, gun.getMuzzleParticleCount());
        assertEquals(5F, gun.getMuzzleOffset());
        BulletType missile = new BulletType();
        missile.read(new TypeFile("testMissile", EnumType.BULLET, PACK, List.of("earlyInfrared true")));
        assertTrue(missile.isEarlyInfrared());
    }
}
