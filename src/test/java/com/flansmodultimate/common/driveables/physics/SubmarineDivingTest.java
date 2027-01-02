package com.flansmodultimate.common.driveables.physics;

import com.flansmodultimate.common.driveables.SurfaceOnlyWeapons;
import com.flansmodultimate.common.driveables.optics.Periscope;
import com.flansmodultimate.common.driveables.physics.SubmarineDiving.DepthWarning;
import com.flansmodultimate.common.types.EnumType;
import com.flansmodultimate.common.types.TypeFile;
import com.flansmodultimate.common.types.VehicleType;
import com.flansmodultimate.content.ContentPack;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SubmarineDivingTest
{
    private static final ContentPack PACK = new ContentPack("test", Path.of("build", "test-packs", "submarine"));

    @Test
    void heldControlsBuildTheRateAndReleasedItSettlesToHoldDepth()
    {
        float rate = 0F;
        for (int tick = 0; tick < 50; tick++)
            rate = SubmarineDiving.stepRate(rate, true, false, false, true);
        assertEquals(-0.5F, rate, 1E-4F);
        for (int tick = 0; tick < 60; tick++)
            rate = SubmarineDiving.stepRate(rate, false, false, false, true);
        assertEquals(0F, rate);
        for (int tick = 0; tick < 300; tick++)
            rate = SubmarineDiving.stepRate(rate, false, true, false, true);
        assertEquals(1F, rate);
        assertTrue(SubmarineDiving.stepRate(0.5F, false, false, true, true) < 0.4F);
    }

    @Test
    void outOfOxygenTheHullIsDrivenUp()
    {
        float rate = -1F;
        for (int tick = 0; tick < 200; tick++)
            rate = SubmarineDiving.stepRate(rate, true, false, true, false);
        assertEquals(1F, rate);
        assertTrue(SubmarineDiving.verticalVelocity(rate, 0.3F, 0.8F) > 0D);
        assertEquals(-0.15D, SubmarineDiving.verticalVelocity(-1F, 0.3F, 0.8F), 1E-6D);
        assertEquals(0.4D, SubmarineDiving.verticalVelocity(1F, 0.3F, 0.8F), 1E-6D);
    }

    @Test
    void oxygenIsUsedDeepAndRefilledNearTheSurface()
    {
        assertEquals(99F, SubmarineDiving.stepOxygen(100F, 10D, 9000F, false));
        assertEquals(100F, SubmarineDiving.stepOxygen(100F, 10D, 9000F, true));
        assertEquals(115F, SubmarineDiving.stepOxygen(100F, 1D, 9000F, false));
        assertEquals(9000F, SubmarineDiving.stepOxygen(8995F, 0D, 9000F, false));
        assertEquals(0F, SubmarineDiving.stepOxygen(0.5F, 10D, 9000F, false));
    }

    @Test
    void warnsOfTheCrushDepthAtTheSharesOfTheFork()
    {
        assertEquals(DepthWarning.NONE, DepthWarning.of(Double.NaN, 100D));
        assertEquals(DepthWarning.NONE, DepthWarning.of(70D, 100D));
        assertEquals(DepthWarning.APPROACHING, DepthWarning.of(71D, 100D));
        assertEquals(DepthWarning.CRITICAL, DepthWarning.of(91D, 100D));
        assertEquals(DepthWarning.CRITICAL, DepthWarning.of(100D, 100D));
        assertEquals(DepthWarning.CRUSHING, DepthWarning.of(100.5D, 100D));
    }

    @Test
    void airIsCountedInWholeSeconds()
    {
        assertEquals(450, SubmarineDiving.seconds(9000F));
        assertEquals(1, SubmarineDiving.seconds(1F));
        assertEquals(0, SubmarineDiving.seconds(-1F));
    }

    @Test
    void theBatteryGoesFartherCreepingAndFillsInItsChargingTime()
    {
        assertEquals(1F, SubmarineBattery.load(1F), 1E-6F);
        assertEquals(1F, SubmarineBattery.load(-3F), 1E-6F);
        assertTrue(SubmarineBattery.load(0.5F) < 0.3F);
        assertTrue(SubmarineBattery.load(0F) > 0F);
        float charge = 100F;
        for (int tick = 0; tick < 100 * 20; tick++)
            charge = SubmarineBattery.drain(charge, 1F);
        assertEquals(0F, charge, 0.05F);
        assertEquals(0F, SubmarineBattery.drain(0F, 1F));
        for (int tick = 0; tick < 50 * 20; tick++)
            charge = SubmarineBattery.charge(charge, 100F, 50F);
        assertEquals(100F, charge, 0.1F);
        assertEquals(100F, SubmarineBattery.charge(100F, 100F, 50F));
    }

    @Test
    void submarineExtrasAreOptIn()
    {
        VehicleType plain = read("CanDive true");
        assertNull(plain.getPeriscope());
        assertFalse(plain.hasBattery());
        assertEquals(1F, plain.getSubmergedSpeed());
        assertEquals(SurfaceOnlyWeapons.NONE, plain.getSurfaceOnlyWeapons());
        VehicleType ship = read("BatterySeconds 600", "Periscope 0 100 0 12");
        assertFalse(ship.hasBattery(), "a ship that cannot dive has no use for a battery");
        assertNull(ship.getPeriscope());
    }

    @Test
    void readsTheSubmarineExtras()
    {
        VehicleType sub = read("CanDive true", "Gunsight binoculars", "BatterySeconds 600", "BatteryChargeSeconds 300", "SubmergedSpeed 0.43", "SurfaceOnlyWeapons Secondary 1 2",
            "Periscope 16 96 -8 12");
        assertEquals(600F, sub.getBatterySeconds());
        assertEquals(300F, sub.getBatteryChargeSeconds());
        assertEquals(0.43F, sub.getSubmergedSpeed());
        SurfaceOnlyWeapons locked = sub.getSurfaceOnlyWeapons();
        assertFalse(locked.locksBank(false));
        assertTrue(locked.locksBank(true));
        assertTrue(locked.locksSeat(1) && locked.locksSeat(2));
        assertFalse(locked.locksSeat(3));
        Periscope periscope = sub.getPeriscope();
        assertNotNull(periscope);
        assertEquals(6F, periscope.getPosition().y);
        assertTrue(periscope.reaches(12D));
        assertFalse(periscope.reaches(12.5D));
        assertFalse(periscope.reaches(Double.NaN));
        assertTrue(periscope.getOptics().available());
        assertEquals("binoculars", periscope.getOptics().overlay(0));
        assertEquals(2, periscope.getOptics().sightCount());
        assertEquals(1.5F, periscope.getOptics().zoom(0));
        assertEquals(6F, periscope.getOptics().zoom(1));
    }

    @Test
    void chargesInTheSameTimeUnlessToldOtherwiseAndIgnoresBadValues()
    {
        VehicleType sub = read("CanDive true", "BatterySeconds 600", "SubmergedSpeed -1", "SurfaceOnlyWeapons Seats turret", "Periscope 16 96 12", "PeriscopeZoom 8");
        assertEquals(600F, sub.getBatteryChargeSeconds());
        assertEquals(1F, sub.getSubmergedSpeed());
        assertTrue(sub.getSurfaceOnlyWeapons().locksSeat(7));
        assertNull(sub.getPeriscope());
        Periscope own = read("CanDive true", "Periscope 0 0 0 9", "PeriscopeGunsight sight_a", "PeriscopeZoom 8").getPeriscope();
        assertNotNull(own);
        assertEquals("sight_a", own.getOptics().overlay(0));
        assertEquals(8F, own.getOptics().zoom(0));
    }

    @Test
    void thePeriscopeRisesJustOverTheWater()
    {
        assertEquals(60D + Periscope.HEAD_ABOVE_WATER, Periscope.headHeight(55D, 60D));
        assertEquals(64D, Periscope.headHeight(64D, 60D));
        assertEquals(55D, Periscope.headHeight(55D, Double.NaN));
    }

    private static VehicleType read(String... lines)
    {
        List<String> definition = new ArrayList<>(List.of("ShortName subExtras"));
        definition.addAll(List.of(lines));
        VehicleType type = new VehicleType();
        type.load(new TypeFile("subExtras", EnumType.VEHICLE, PACK, definition));
        return type;
    }

    @Test
    void readsLabjacDivingKeys()
    {
        VehicleType defaults = new VehicleType();
        defaults.load(new TypeFile("subDefault", EnumType.VEHICLE, PACK, List.of("ShortName subDefault")));
        assertFalse(defaults.isCanDive());

        VehicleType sub = new VehicleType();
        sub.load(new TypeFile("subTest", EnumType.VEHICLE, PACK,
            List.of("ShortName subTest", "canDive true", "DiveSpeed 0.3", "SurfaceSpeed 0.8", "maxOxygen 9600", "unlimitedOxygen true", "MaxDepth 40")));
        assertTrue(sub.isCanDive());
        assertEquals(0.3F, sub.getDiveSpeed());
        assertEquals(0.8F, sub.getSurfaceSpeed());
        assertEquals(9600F, sub.getMaxOxygen());
        assertTrue(sub.isUnlimitedOxygen());
        assertEquals(40, sub.getMaxDepth());
    }
}
