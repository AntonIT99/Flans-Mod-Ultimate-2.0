package com.flansmodultimate.common.types;

import com.flansmod.common.vector.Vector3f;
import com.flansmodultimate.api.driveables.WeaponMount;
import com.flansmodultimate.api.entity.EntityTypeProperties.Sound;
import com.flansmodultimate.common.driveables.EnumDriveablePart;
import com.flansmodultimate.common.driveables.EnumWeaponType;
import com.flansmodultimate.common.driveables.collision.CollisionBox;
import com.flansmodultimate.common.driveables.damage.VehicleSquashDamage;
import com.flansmodultimate.common.driveables.weapons.PilotGun;
import com.flansmodultimate.common.driveables.weapons.ShootPoint;
import com.flansmodultimate.config.CommonConfigSnapshot;
import com.flansmodultimate.config.ModCommonConfig;
import com.flansmodultimate.content.ContentPack;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class EntityTypePropertySupportTest
{
    @Test
    void engineInspectionPrefersEngineLengthAndFallsBackForLegacyDefinitions()
    {
        VehicleType vehicle = new VehicleType()
        {
            @Override
            public float getEngineSoundRange()
            {
                return 90F;
            }
        };
        vehicle.engineSound = "engine";
        vehicle.engineSoundRange = 90;
        vehicle.engineSoundLength = 60;
        vehicle.startSoundLength = 100;
        var sound = EntityTypePropertySupport.engineSound(vehicle).orElseThrow();
        assertEquals(vehicle.getEngineSoundRange(), sound.range());
        assertEquals(60, sound.repeatTicks());
        vehicle.engineSoundLength = 0;
        assertEquals(100, EntityTypePropertySupport.engineSound(vehicle).orElseThrow().repeatTicks());
        vehicle.startSoundLength = 0;
        assertEquals(20, EntityTypePropertySupport.engineSound(vehicle).orElseThrow().repeatTicks());
        vehicle.engineSound = "";
        assertTrue(EntityTypePropertySupport.engineSound(vehicle).isEmpty());
        assertTrue(EntityTypePropertySupport.engineSound(new TestMecha()).isEmpty());
        assertTrue(EntityTypePropertySupport.engineSound(new TestAA()).isEmpty());
    }

    @Test
    void idleSoundFallsBackThroughStartAndMovementAndUsesAuthoredPitchCurve()
    {
        VehicleType vehicle = new VehicleType()
        {
            @Override
            public float getEngineSoundRange()
            {
                return 90F;
            }
        };
        vehicle.idleSound = "idle";
        vehicle.idleSoundLength = 30;
        vehicle.startSound = "start";
        vehicle.startSoundLength = 40;
        vehicle.engineSound = "engine";
        vehicle.engineSoundLength = 60;
        assertEquals("idle", EntityTypePropertySupport.engineIdleSound(vehicle).orElseThrow().sound());
        assertEquals(30, EntityTypePropertySupport.engineIdleSound(vehicle).orElseThrow().repeatTicks());
        vehicle.idleSound = "";
        assertEquals("start", EntityTypePropertySupport.engineIdleSound(vehicle).orElseThrow().sound());
        assertEquals(40, EntityTypePropertySupport.engineIdleSound(vehicle).orElseThrow().repeatTicks());
        vehicle.startSound = "";
        assertEquals(60, EntityTypePropertySupport.engineIdleSound(vehicle).orElseThrow().repeatTicks());
        vehicle.engineSoundPitchBase = 0.6F;
        vehicle.engineSoundPitchAt50 = 0.9F;
        vehicle.engineSoundPitchAt100 = 1.6F;
        assertEquals(0.6F, EntityTypePropertySupport.enginePitch(vehicle, 0F));
        assertEquals(0.9F, EntityTypePropertySupport.enginePitch(vehicle, 0.5F));
        assertEquals(1.6F, EntityTypePropertySupport.enginePitch(vehicle, 1F));
        assertTrue(EntityTypePropertySupport.engineIdleSound(new TestMecha()).isEmpty());
    }

    @Test
    void aaPropertiesExposeHealthTargetingCadenceAndTheDefaultVelocityButNoAmbientSounds()
    {
        var properties = EntityTypePropertySupport.read(new TestAA(), false).orElseThrow();
        assertEquals(250, properties.health().orElseThrow());
        assertEquals(80, properties.targetRange().orElseThrow());
        assertEquals(2, properties.shootDelay().orElseThrow());
        assertEquals(10, properties.weapons().get(0).damage());
        assertEquals(BulletType.DEFAULT_BULLET_SPEED, properties.weapons().get(0).speed().orElseThrow());
        assertTrue(properties.sounds().isEmpty());
        assertTrue(properties.takesFallDamage().isEmpty());
    }

    @Test
    void onlyAVehicleThatSquashesMobsDealsTheDriveablesDamageAboveTheSquashingSpeed()
    {
        TestVehicle vehicle = new TestVehicle();
        assertTrue(EntityTypePropertySupport.squashDamage(vehicle, 0.5D).isEmpty());
        vehicle.squashMobs = true;
        assertTrue(EntityTypePropertySupport.squashDamage(vehicle, 0.1D).isEmpty());
        // A definition with no authored mass is weighed at the configured ground
        // vehicle fallback of ten tonnes, which the energy curve then reads.
        assertEquals(VehicleSquashDamage.damage(10_000D, 0.5D), EntityTypePropertySupport.squashDamage(vehicle, 0.5D).orElseThrow(), 1.0E-9D);
        assertEquals(7.5396825D, EntityTypePropertySupport.squashDamage(vehicle, 0.5D).orElseThrow(), 1.0E-6D);
        assertEquals(100D, EntityTypePropertySupport.squashDamage(vehicle, 10D).orElseThrow(), 1.0E-9D);
        assertTrue(EntityTypePropertySupport.squashDamage(new TestAA(), 0.5D).isEmpty());
    }

    @Test
    void seatMountsTurnPositiveToTheRightForAnAircraftWhoseSeatsStateYawToTheLeft()
    {
        ContentPack pack = new ContentPack("mounts", Path.of("build", "test-packs", "mounts"));
        // A waist gun on the left, as the Warfare 44 B-17G states it, and a starboard gun, as the S100 states it.
        String seat = "Passenger 1 0 0 0 core 65 115 -18 18";
        VehicleType vehicle = new VehicleType();
        vehicle.read(new TypeFile("vehicle", EnumType.VEHICLE, pack, List.of("Driver 0 0 0", seat)));
        PlaneType plane = new PlaneType();
        plane.read(new TypeFile("plane", EnumType.PLANE, pack, List.of("Pilot 0 0 0", seat)));
        WeaponMount starboard = EntityTypePropertySupport.mounts(vehicle).get(1);
        WeaponMount left = EntityTypePropertySupport.mounts(plane).get(1);
        assertEquals(65F, starboard.minimum().yaw());
        assertEquals(115F, starboard.maximum().yaw());
        assertEquals(-115F, left.minimum().yaw());
        assertEquals(-65F, left.maximum().yaw());
        assertEquals(-90F, left.restYaw());
        // Pitch keeps its sense: positive downwards for both.
        assertEquals(18F, left.maximum().pitch());
        assertEquals(-18F, left.minimum().pitch());
    }

    @Test
    void aTurretSeatTurnsRoundTheTurretPointsInTheFrameOfItsSeat()
    {
        ContentPack pack = new ContentPack("mounts", Path.of("build", "test-packs", "mounts"));
        List<String> lines = List.of("Driver 0 0 0", "Passenger 1 16 0 0 turret", "TurretOrigin 0 0 16", "TurretOriginOffset 0 0 8");
        VehicleType vehicle = new VehicleType();
        vehicle.read(new TypeFile("vehicle", EnumType.VEHICLE, pack, lines));
        PlaneType plane = new PlaneType();
        plane.read(new TypeFile("plane", EnumType.PLANE, pack, lines));
        WeaponMount driven = EntityTypePropertySupport.mounts(vehicle).get(1);
        WeaponMount flown = EntityTypePropertySupport.mounts(plane).get(1);
        // Driveable takes a seat and the turret points it turns round through one basis, so an off-centre turret stays
        // on the authored side of its seats, as the legacy renderers drew it.
        assertEquals(1D, driven.pivot().x, 1.0E-9D);
        assertEquals(0.5D, driven.originOffset().x, 1.0E-9D);
        assertEquals(flown.pivot(), driven.pivot());
        assertEquals(flown.originOffset(), driven.originOffset());
        assertEquals(flown.position(), driven.position());
    }

    @Test
    void vehicleAndPlaneBanksExposeTheirOwnValuesAndTotalPartHealth()
    {
        TestVehicle vehicle = new TestVehicle();
        var primary = EntityTypePropertySupport.read(vehicle, false).orElseThrow();
        var secondary = EntityTypePropertySupport.read(vehicle, true).orElseThrow();
        assertEquals(300, primary.health().orElseThrow());
        assertEquals(2, primary.weapons().get(0).damage());
        assertEquals(3, secondary.weapons().get(0).damage());
        assertEquals("flansmod:primary", primary.weapons().get(0).firingSound());
        assertEquals("flansmod:secondary", secondary.weapons().get(0).firingSound());
        assertEquals(4, primary.shootDelay().orElseThrow());
        assertEquals(8, secondary.shootDelay().orElseThrow());
        assertEquals("flansmod:idle", primary.sounds().get(Sound.IDLE));
        assertEquals("flansmod:engine", primary.sounds().get(Sound.STEP));
        assertTrue(primary.targetRange().isEmpty());
        assertTrue(primary.walkingSpeed().isEmpty());
        assertTrue(EntityTypePropertySupport.read(new PlaneType(), false).isPresent());
        assertTrue(EntityTypePropertySupport.read(new GunType(), false).isEmpty());
    }

    @Test
    void aMountedGunThatDeclaresNoShootSoundReportsAnEmptyOne()
    {
        GunType gun = new GunType();
        gun.originalShortName = "silent_test_gun";
        // Resolving a gun by its name needs the loader, so the mount hands it over directly.
        PilotGun mount = mock(PilotGun.class);
        when(mount.getType()).thenReturn(gun);
        TestMecha mecha = new TestMecha();
        mecha.shootPointsPrimary.add(new ShootPoint(mount, new Vector3f()));
        CommonConfigSnapshot settings = mock(CommonConfigSnapshot.class);
        try (var config = mockStatic(ModCommonConfig.class))
        {
            config.when(ModCommonConfig::get).thenReturn(settings);
            var weapon = EntityTypePropertySupport.read(mecha, false).orElseThrow().weapons().get(0);
            assertEquals("silent_test_gun", weapon.name());
            assertEquals("", weapon.firingSound());
        }
    }

    @Test
    void mechaPropertiesUseResolvedMovementAndItsOwnFallAndStepSettings()
    {
        var properties = EntityTypePropertySupport.read(new TestMecha(), false).orElseThrow();
        assertEquals(0.43, properties.walkingSpeed().orElseThrow(), 1.0E-6);
        assertEquals(12, properties.meleeReach().orElseThrow());
        assertFalse(properties.takesFallDamage().orElseThrow());
        assertTrue(properties.worksUnderWater().orElseThrow());
        assertEquals("flansmod:stomp", properties.sounds().get(Sound.STEP));
    }

    @Test
    void aaReloadCycleCountsTriggersByHowTheBarrelsShareAndSpendAmmunition()
    {
        TestAA aa = new TestAA();
        aa.numBarrels = 4;
        aa.reloadTime = 60;
        // Four magazines, one per barrel, all fired together: a magazine lasts as many triggers as it holds rounds.
        var together = EntityTypePropertySupport.reloadCycle(aa, false, 10, 1F).orElseThrow();
        assertEquals(10, together.volleys());
        assertEquals(2, together.shotDelay());
        assertEquals(60, together.reloadTicks());
        assertTrue(together.chamberSoundTick().isEmpty());
        // Alternating barrels spend one round per trigger, so the four magazines last four times as long.
        aa.fireAlternately = true;
        assertEquals(40, EntityTypePropertySupport.reloadCycle(aa, false, 10, 1F).orElseThrow().volleys());
        // One shared magazine feeds one barrel per trigger...
        aa.shareAmmo = true;
        assertEquals(10, EntityTypePropertySupport.reloadCycle(aa, false, 10, 1F).orElseThrow().volleys());
        // ...or all four at once.
        aa.fireAlternately = false;
        assertEquals(3, EntityTypePropertySupport.reloadCycle(aa, false, 10, 1F).orElseThrow().volleys());
        // Heavy ammunition slows the reload, and a reload is never shorter than the firing interval.
        assertEquals(90, EntityTypePropertySupport.reloadCycle(aa, false, 10, 1.5F).orElseThrow().reloadTicks());
        aa.reloadTime = 0;
        assertEquals(2, EntityTypePropertySupport.reloadCycle(aa, false, 0, 1F).orElseThrow().reloadTicks());
        assertEquals(1, EntityTypePropertySupport.reloadCycle(aa, false, 0, 1F).orElseThrow().volleys());
    }

    @Test
    void driveableReloadCycleUsesTheSmallerOfDeclaredRoundsAndTheItemAndTimesTheChamberSound()
    {
        TestVehicle vehicle = new TestVehicle();
        assertTrue(EntityTypePropertySupport.reloadCycle(vehicle, false, 5, 1F).isEmpty());
        vehicle.primary = EnumWeaponType.SHELL;
        vehicle.secondary = EnumWeaponType.GUN;
        vehicle.reloadTimePrimary = 100;
        vehicle.reloadTimeSecondary = 50;
        var shell = EntityTypePropertySupport.reloadCycle(vehicle, false, 1, 2F).orElseThrow();
        assertEquals(1, shell.volleys());
        assertEquals(4, shell.shotDelay());
        // Ordnance chambers at its own pace whatever the round's reload multiplier.
        assertEquals(4, shell.reloadTicks());
        assertTrue(shell.chamberSoundTick().isEmpty());
        vehicle.shootReloadSound = "flansmod:chamber";
        vehicle.reloadSoundTick = 30;
        assertEquals(30, EntityTypePropertySupport.reloadCycle(vehicle, false, 1, 1F).orElseThrow().chamberSoundTick().orElseThrow());
        var belt = EntityTypePropertySupport.reloadCycle(vehicle, true, 250, 2F).orElseThrow();
        assertEquals(250, belt.volleys());
        assertEquals(8, belt.shotDelay());
        // A bank of mounted guns does slow down for heavy ammunition, and never sounds like a shell being chambered.
        assertEquals(100, belt.reloadTicks());
        assertTrue(belt.chamberSoundTick().isEmpty());
        vehicle.reloadRoundsSecondary = 100;
        assertEquals(100, EntityTypePropertySupport.reloadCycle(vehicle, true, 250, 1F).orElseThrow().volleys());
        assertEquals(40, EntityTypePropertySupport.reloadCycle(vehicle, true, 40, 1F).orElseThrow().volleys());
        assertTrue(EntityTypePropertySupport.reloadCycle(new GunType(), false, 5, 1F).isEmpty());
    }

    private static final class TestAA extends AAGunType
    {
        TestAA()
        {
            originalShortName = "aa";
            health = 250;
            targetRange = 80;
            roundsPerMin = 600;
            damage = 10;
        }
    }

    private static final class TestVehicle extends VehicleType
    {
        TestVehicle()
        {
            originalShortName = "vehicle";
            health.put(EnumDriveablePart.CORE, new CollisionBox(200, 0, 0, 0, 16, 16, 16));
            health.put(EnumDriveablePart.TURRET, new CollisionBox(100, 0, 0, 0, 16, 16, 16));
            damageMultiplierPrimary = 2;
            damageMultiplierSecondary = 3;
            shootDelayPrimary = 4;
            shootDelaySecondary = 8;
            shootSoundPrimary = "flansmod:primary";
            shootSoundSecondary = "flansmod:secondary";
            idleSound = "flansmod:idle";
            engineSound = "flansmod:engine";
        }
    }

    private static final class TestMecha extends MechaType
    {
        TestMecha()
        {
            originalShortName = "mecha";
            moveSpeed = 2;
            reach = 12;
            takeFallDamage = false;
            worksUnderWater = true;
            stompSound = "flansmod:stomp";
        }
    }
}
