package com.flansmodultimate.common.driveables.damage;

import com.flansmodultimate.common.driveables.damage.HullDeflector.Load;
import com.flansmodultimate.common.driveables.damage.HullDeflector.Outcome;
import org.junit.jupiter.api.Test;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import static org.junit.jupiter.api.Assertions.*;

class HullDeflectorTest
{
    private static final float STRENGTH = 1000F;
    private static final float RECHARGE = 100F;
    /** A hull 40 long and 20 wide whose middle is not at its origin. */
    private static final AABB HULL = new AABB(-10D, 0D, -10D, 10D, 5D, 30D);

    private static Load energy(float damage)
    {
        return Load.of(damage, 0F, 1F, 1F, 0F);
    }

    private static Load solid(float damage)
    {
        return Load.of(damage, 0F, 1F, 0.5F, 0F);
    }

    @Test
    void takesTheWholeOfAnEnergyBoltWhileTheSideHolds()
    {
        HullDeflector shield = new HullDeflector(2);
        Outcome outcome = shield.hit(HullDeflector.FRONT, energy(400F), STRENGTH);
        assertEquals(new Outcome(0F, true, false), outcome);
        assertEquals(0.6F, shield.strength(HullDeflector.FRONT), 1.0E-5F);
        assertEquals(1F, shield.strength(HullDeflector.REAR));
    }

    @Test
    void passesOnWhatExceedsTheRest()
    {
        HullDeflector shield = new HullDeflector(1);
        Outcome outcome = shield.hit(0, energy(2500F), STRENGTH);
        assertEquals(0.6F, outcome.passed(), 1.0E-5F);
        assertTrue(outcome.broke());
        assertEquals(Outcome.UNSHIELDED, shield.hit(0, energy(10F), STRENGTH));
    }

    @Test
    void takesHalfOfSolidRounds()
    {
        HullDeflector shield = new HullDeflector(1);
        assertEquals(0.5F, shield.hit(0, solid(600F), STRENGTH).passed(), 1.0E-5F);
        assertEquals(0.7F, shield.strength(0), 1.0E-5F);
    }

    @Test
    void ionWeaponsDrainItWithoutDamageOfTheirOwn()
    {
        HullDeflector shield = new HullDeflector(1);
        assertFalse(shield.hit(0, Load.of(0F, 400F, 1F, 1F, 0F), STRENGTH).broke());
        assertEquals(0.6F, shield.strength(0), 1.0E-5F);
        shield.hit(0, Load.of(100F, 0F, 3F, 1F, 0F), STRENGTH);
        assertEquals(0.3F, shield.strength(0), 1.0E-5F);
    }

    @Test
    void piercingRoundsPassInPart()
    {
        HullDeflector shield = new HullDeflector(1);
        assertEquals(0.25F, shield.hit(0, Load.of(400F, 0F, 1F, 1F, 0.25F), STRENGTH).passed(), 1.0E-5F);
        assertEquals(0.7F, shield.strength(0), 1.0E-5F);
        assertEquals(Outcome.UNSHIELDED, shield.hit(0, Load.of(400F, 0F, 1F, 1F, 1F), STRENGTH));
    }

    @Test
    void rechargesUnderFireButABrokenSideOnlyReturnsWhenFull()
    {
        HullDeflector shield = new HullDeflector(1);
        shield.hit(0, energy(500F), STRENGTH);
        shield.tick(RECHARGE, 1F);
        assertEquals(0.51F, shield.strength(0), 1.0E-5F);
        shield.hit(0, energy(STRENGTH), STRENGTH);
        for (int tick = 0; tick < RECHARGE - 2; tick++)
            shield.tick(RECHARGE, 1F);
        assertFalse(shield.holds(0));
        for (int tick = 0; tick < 4; tick++)
            shield.tick(RECHARGE, 1F);
        assertTrue(shield.holds(0));
        assertEquals(1F, shield.strength(0));
    }

    @Test
    void lostGeneratorsTakeTheirShare()
    {
        HullDeflector shield = new HullDeflector(1);
        shield.tick(RECHARGE, 0.5F);
        assertEquals(0.5F, shield.strength(0));
        assertTrue(shield.holds(0));
        shield.hit(0, energy(100F), STRENGTH);
        shield.tick(RECHARGE, 0.5F);
        assertEquals(0.405F, shield.strength(0), 1.0E-5F);
        shield.tick(RECHARGE, 0F);
        assertFalse(shield.holds(0));
        shield.tick(RECHARGE, 1F);
        assertFalse(shield.holds(0));
    }

    @Test
    void findsTheSideByThePlaceOnTheHull()
    {
        assertEquals(HullDeflector.FRONT, HullDeflector.region(1, HULL, new Vec3(0D, 0D, 29D), false));
        assertEquals(HullDeflector.FRONT, HullDeflector.region(2, HULL, new Vec3(9D, 0D, 5D), false));
        assertEquals(HullDeflector.REAR, HullDeflector.region(2, HULL, new Vec3(9D, 0D, 15D), false));
        assertEquals(HullDeflector.FRONT, HullDeflector.region(4, HULL, new Vec3(2D, 0D, -9D), false));
        assertEquals(HullDeflector.REAR, HullDeflector.region(4, HULL, new Vec3(2D, 0D, 29D), false));
        assertEquals(HullDeflector.RIGHT, HullDeflector.region(4, HULL, new Vec3(9D, 0D, 15D), false));
        assertEquals(HullDeflector.LEFT, HullDeflector.region(4, HULL, new Vec3(-9D, 0D, 15D), false));
    }

    /** Seen in the game: a plane's nose is at the other end than a vehicle's front, while its flanks are where a vehicle has them. */
    @Test
    void findsTheFrontOfAPlaneAtTheOtherEnd()
    {
        assertEquals(HullDeflector.REAR, HullDeflector.region(2, HULL, new Vec3(9D, 0D, 5D), true));
        assertEquals(HullDeflector.FRONT, HullDeflector.region(2, HULL, new Vec3(9D, 0D, 15D), true));
        assertEquals(HullDeflector.FRONT, HullDeflector.region(4, HULL, new Vec3(2D, 0D, 29D), true));
        assertEquals(HullDeflector.RIGHT, HullDeflector.region(4, HULL, new Vec3(9D, 0D, 15D), true));
        assertEquals(HullDeflector.LEFT, HullDeflector.region(4, HULL, new Vec3(-9D, 0D, 15D), true));
    }

    @Test
    void stateTravelsInOneNumber()
    {
        HullDeflector shield = new HullDeflector(4);
        shield.hit(HullDeflector.REAR, energy(500F), STRENGTH);
        shield.hit(HullDeflector.RIGHT, energy(STRENGTH), STRENGTH);
        shield.hit(HullDeflector.LEFT, energy(999.9F), STRENGTH);
        HullDeflector copy = new HullDeflector(4);
        copy.unpack(shield.pack());
        for (int region = 0; region < 4; region++)
        {
            assertEquals(shield.strength(region), copy.strength(region), 0.01F);
            assertEquals(shield.holds(region), copy.holds(region));
        }
    }
}
