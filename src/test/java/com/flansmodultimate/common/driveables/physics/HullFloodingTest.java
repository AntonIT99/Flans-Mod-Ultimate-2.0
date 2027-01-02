package com.flansmodultimate.common.driveables.physics;

import com.flansmodultimate.common.driveables.DriveablePart;
import com.flansmodultimate.common.driveables.EnumDriveablePart;
import com.flansmodultimate.common.driveables.collision.CollisionBox;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class HullFloodingTest
{
    private static final EpicShipPhysics.PartHealth SOUND = new EpicShipPhysics.PartHealth(100F, 100F);
    private static final EpicShipPhysics.PartHealth HALF = new EpicShipPhysics.PartHealth(50F, 100F);
    private static final EpicShipPhysics.PartHealth LOST = new EpicShipPhysics.PartHealth(0F, 100F);

    @Test
    void waterOnlyComesInThroughTheHullAndFasterTheWorseItIs()
    {
        DriveablePart bow = part(EnumDriveablePart.BOW, 1000F);
        DriveablePart stern = part(EnumDriveablePart.STERN, 1000F);
        DriveablePart turret = part(EnumDriveablePart.TURRET, 1000F);
        turret.wear(900F);
        assertEquals(1F, HullFlooding.integrity(List.of(bow, stern, turret)));
        assertEquals(1F, HullFlooding.integrity(List.of(turret)));
        bow.wear(1000F);
        assertEquals(0.5F, HullFlooding.integrity(List.of(bow, stern, turret)));
        assertEquals(0, HullFlooding.inrushInterval(1F));
        assertEquals(85, HullFlooding.inrushInterval(0.5F));
        assertEquals(40, HullFlooding.inrushInterval(0F));
    }

    @Test
    void waterComesInAtTheInterval()
    {
        HullFlooding flooding = new HullFlooding();
        for (int tick = 1; tick < 40; ++tick)
            assertFalse(flooding.tickInrush(0F));
        assertTrue(flooding.tickInrush(0F));
        assertFalse(flooding.tickInrush(0F));
        assertFalse(flooding.tickInrush(1F));
    }

    @Test
    void floodingLeavesThePumpsWorkingAndATraceOfBuoyancy()
    {
        DriveablePart buoyancy = part(EnumDriveablePart.BUOYANCY, 600F);
        assertEquals(50F, HullFlooding.inrushAmount(600F), 0.001F);
        assertTrue(buoyancy.flood(50F));
        assertEquals(550F, buoyancy.getHealth());
        assertEquals(0, buoyancy.getRepairDelay());
        assertTrue(buoyancy.flood(1000F));
        assertFalse(buoyancy.isDestroyed());
        assertFalse(buoyancy.flood(50F));
        assertEquals(6F, buoyancy.getHealth(), 0.001F);
    }

    @Test
    void aBrokenHullIsLostInTimeEvenWhereItCannotSink()
    {
        EpicShipPhysics.Damage bow = EpicShipPhysics.damage(SOUND, LOST, SOUND, SOUND, SOUND, SOUND);
        EpicShipPhysics.Damage stern = EpicShipPhysics.damage(SOUND, SOUND, LOST, SOUND, SOUND, SOUND);
        assertEquals(1801, ticksUntilLost(bow));
        assertEquals(1201, ticksUntilLost(stern));
        HullFlooding repaired = new HullFlooding();
        for (int tick = 0; tick < 1200; ++tick)
            assertFalse(repaired.tickLost(stern));
        assertFalse(repaired.tickLost(EpicShipPhysics.damage(SOUND, SOUND, SOUND, SOUND, SOUND, SOUND)));
        assertFalse(repaired.tickLost(stern));
        assertTrue(repaired.tickLost(stern));
    }

    @Test
    void onlyAnOverkillHitTearsAtTheRestOfTheHull()
    {
        assertEquals(0F, HullFlooding.overkillSplash(200F, 100F));
        assertEquals(100F, HullFlooding.overkillSplash(250F, 100F), 0.001F);
        assertEquals(0F, HullFlooding.overkillSplash(250F, 1F));
        assertEquals(Set.of(EnumDriveablePart.STERN, EnumDriveablePart.LEFT, EnumDriveablePart.RIGHT), HullFlooding.splashedSections(EnumDriveablePart.BOW));
        assertEquals(4, HullFlooding.splashedSections(EnumDriveablePart.TURRET).size());
    }

    @Test
    void aListingHullLeansToItsDamagedSideAndRightsItselfWhenPumpedOut()
    {
        EpicShipPhysics.Damage flooded = EpicShipPhysics.listingDamage(HALF, HALF, SOUND, HALF, SOUND, SOUND);
        float roll = 0F;
        float pitch = 0F;
        for (int tick = 0; tick < 400; ++tick)
        {
            roll = EpicShipPhysics.roll(roll, flooded);
            pitch = EpicShipPhysics.pitch(pitch, flooded);
        }
        assertEquals(7.5F, roll, 0.01F);
        assertEquals(2.5F, pitch, 0.01F);
        EpicShipPhysics.Damage pumpedOut = EpicShipPhysics.listingDamage(SOUND, HALF, SOUND, HALF, SOUND, SOUND);
        for (int tick = 0; tick < 400; ++tick)
            roll = EpicShipPhysics.roll(roll, pumpedOut);
        assertEquals(0F, roll);
        assertEquals(0F, EpicShipPhysics.roll(0F, EpicShipPhysics.damage(HALF, HALF, SOUND, HALF, SOUND, SOUND)), "without the key a hull that holds stays level");
    }

    @Test
    void aBrokenSubmarineGoesDownAgainstItsHelm()
    {
        EpicShipPhysics.Damage broken = EpicShipPhysics.damage(SOUND, LOST, SOUND, SOUND, SOUND, SOUND);
        assertTrue(EpicShipPhysics.divingVelocity(0D, 0.1D, broken) < 0D);
        assertEquals(-0.2D, EpicShipPhysics.divingVelocity(0D, -0.2D, broken));
        EpicShipPhysics.Damage sound = EpicShipPhysics.damage(SOUND, SOUND, SOUND, SOUND, SOUND, SOUND);
        assertEquals(0.1D, EpicShipPhysics.divingVelocity(0D, 0.1D, sound));
        assertEquals(-0.1D, EpicShipPhysics.divingVelocity(0D, -0.1D, sound));
    }

    private static int ticksUntilLost(EpicShipPhysics.Damage damage)
    {
        HullFlooding flooding = new HullFlooding();
        int ticks = 1;
        while (!flooding.tickLost(damage))
            ++ticks;
        return ticks;
    }

    private static DriveablePart part(EnumDriveablePart type, float health)
    {
        return new DriveablePart(type, new CollisionBox(health, 0, 0, 0, 16, 16, 16));
    }
}
