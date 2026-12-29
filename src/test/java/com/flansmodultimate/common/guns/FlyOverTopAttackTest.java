package com.flansmodultimate.common.guns;

import org.junit.jupiter.api.Test;

import net.minecraft.world.phys.Vec3;

import static org.junit.jupiter.api.Assertions.*;

class FlyOverTopAttackTest
{
    private static final FlyOverTopAttack TOW = new FlyOverTopAttack(35F, 3F, 3.5F, 1.25F, 0.1F);
    private static final Vec3 EAST = new Vec3(1.5D, 0D, 0D);

    @Test
    void findsAVehicleAheadWithinTheCorridor()
    {
        assertEquals(20D, TOW.passes(new Vec3(20D, 3.5D, 0D), EAST, 3D).orElseThrow(), 1.0E-6D);
        assertTrue(TOW.passes(new Vec3(20D, 3.5D, 5.9D), EAST, 3D).isPresent());
        assertTrue(TOW.passes(new Vec3(20D, 3.5D, 6.1D), EAST, 3D).isEmpty(), "beside the corridor");
        assertTrue(TOW.passes(new Vec3(-5D, 3.5D, 0D), EAST, 3D).isEmpty(), "behind");
        assertTrue(TOW.passes(new Vec3(36D, 3.5D, 0D), EAST, 3D).isEmpty(), "too far");
        assertTrue(TOW.passes(new Vec3(20D, 3.5D, 0D), Vec3.ZERO, 3D).isEmpty());
    }

    @Test
    void aimsAboveTheRoofAndAheadOfAMovingVehicle()
    {
        Vec3 aim = TOW.aim(new Vec3(15D, 2D, 0D), new Vec3(0D, 0D, 0.2D), Vec3.ZERO, EAST);
        assertEquals(15D, aim.x, 1.0E-6D);
        assertEquals(5.5D, aim.y, 1.0E-6D);
        assertEquals(2D, aim.z, 1.0E-6D, "ten ticks of its motion");
    }

    @Test
    void theMissileReachesTheRoofAndStrikesThere()
    {
        Vec3 aim = new Vec3(30D, 3D, 0D);
        Vec3 position = Vec3.ZERO;
        Vec3 velocity = EAST;
        for (int tick = 0; tick < 40; tick++)
        {
            velocity = TOW.steer(velocity, aim.subtract(position));
            assertEquals(1.5D, velocity.length(), 1.0E-6D, "turning costs no speed");
            if (TOW.strikes(aim.subtract(position), velocity))
            {
                assertTrue(aim.distanceTo(position) < 4D);
                return;
            }
            position = position.add(velocity);
        }
        fail("the missile flew past");
    }

    @Test
    void doesNotStrikeFromFarBelowOrBeside()
    {
        assertFalse(TOW.strikes(new Vec3(1D, 5D, 0D), EAST));
        assertFalse(TOW.strikes(new Vec3(1D, 0D, 2D), EAST));
        assertTrue(TOW.strikes(new Vec3(1D, 0D, 1D), EAST));
    }

    @Test
    void isCalledOffWhenTheOperatorTurnsAwayOrTheMissileHasPassed()
    {
        Vec3 ahead = new Vec3(20D, 0D, 0D);
        assertFalse(FlyOverTopAttack.isCalledOff(ahead, EAST, null));
        assertFalse(FlyOverTopAttack.isCalledOff(ahead, EAST, new Vec3(1D, 0D, 0.2D)));
        assertTrue(FlyOverTopAttack.isCalledOff(ahead, EAST, new Vec3(0D, 0D, 1D)));
        assertTrue(FlyOverTopAttack.isCalledOff(ahead.reverse(), EAST, null));
        assertFalse(FlyOverTopAttack.isCalledOff(new Vec3(5D, 0D, 0D), EAST, new Vec3(0D, 0D, 1D)), "too late to call off");
    }

    @Test
    void uselessTuningIsRaisedToTheForksMinimum()
    {
        assertEquals(new FlyOverTopAttack(4F, 0.25F, 0.25F, 0.25F, 1F), new FlyOverTopAttack(0F, -1F, Float.NaN, 0F, 5F));
    }
}
