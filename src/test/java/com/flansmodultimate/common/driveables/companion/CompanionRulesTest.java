package com.flansmodultimate.common.driveables.companion;

import com.flansmodultimate.common.driveables.companion.CompanionRules.Following;
import com.flansmodultimate.common.driveables.companion.CompanionRules.Move;
import org.junit.jupiter.api.Test;

import net.minecraft.world.phys.Vec3;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CompanionRulesTest
{
    private static final double STOP = 6D;
    private static final Vec3 NORTH = new Vec3(0D, 0D, -1D);

    private static Move follow(double distance, boolean walking, boolean called, boolean noWay, boolean mayFly)
    {
        return CompanionRules.follow(new Following(distance, STOP, walking, called, noWay, mayFly, Double.POSITIVE_INFINITY));
    }

    @Test
    void standsNearItsOwnerAndSetsOffOnceTheyAreAway()
    {
        assertEquals(Move.STAND, follow(8D, false, false, false, true));
        assertEquals(Move.WALK, follow(8D, true, false, false, true), "goes on until it has arrived");
        assertEquals(Move.WALK, follow(12D, false, false, false, true));
        assertEquals(Move.STAND, follow(6D, true, true, false, true));
        assertEquals(Move.WALK, follow(8D, false, true, false, true), "a call is answered from anywhere");
    }

    @Test
    void fliesWhereWalkingTakesTooLongOrIsImpossible()
    {
        assertEquals(Move.WALK, follow(30D, true, false, false, true));
        assertEquals(Move.FLY, follow(50D, true, false, false, true));
        assertEquals(Move.WALK, follow(30D, false, true, false, true), "walking there is as fast");
        assertEquals(Move.FLY, follow(30D, true, false, true, true));
        assertEquals(Move.STAND, follow(15D, true, false, true, true), "waits in front of the house its owner is in");
        assertEquals(Move.WALK, follow(50D, true, false, false, false));
    }

    @Test
    void doesNotFlyAgainToWhereItCouldNotLandCloser()
    {
        assertEquals(Move.STAND, CompanionRules.follow(new Following(30D, STOP, false, false, true, true, 2D)));
        assertEquals(Move.FLY, CompanionRules.follow(new Following(30D, STOP, false, true, true, true, 2D)), "unless it is called");
    }

    @Test
    void letsGoOfTheKeyBeforeItLooksWhereItShould()
    {
        assertEquals(1, CompanionRules.turn(40F, 0F));
        assertEquals(-1, CompanionRules.turn(-40F, 0F));
        assertEquals(0, CompanionRules.turn(20F, 20F));
        assertEquals(-1, CompanionRules.turn(5F, 20F), "brakes a turn that would go too far");
    }

    @Test
    void bendsItsShotsToTheTargetButNotBehindItself()
    {
        assertEquals(1D, CompanionRules.bend(NORTH, new Vec3(0D, -3D, -4D)).dot(new Vec3(0D, -0.6D, -0.8D)), 1.0E-6D);
        assertEquals(NORTH, CompanionRules.bend(NORTH, new Vec3(0D, 0D, 5D)));
        assertTrue(CompanionRules.isInAim(10F, CompanionRules.elevation(new Vec3(0D, 3D, -4D))));
        assertFalse(CompanionRules.isInAim(20F, 0F));
        assertFalse(CompanionRules.isInAim(0F, CompanionRules.elevation(new Vec3(0D, -4D, -2D))));
    }

    @Test
    void shootsAheadOfAMovingTarget()
    {
        assertEquals(new Vec3(2D, 0D, 20D), CompanionRules.lead(Vec3.ZERO, new Vec3(0D, 0D, 20D), new Vec3(0.2D, 0D, 0D), 2D));
    }
}
