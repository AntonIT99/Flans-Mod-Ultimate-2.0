package com.flansmodultimate.common.abilities;

import org.junit.jupiter.api.Test;

import net.minecraft.world.phys.Vec3;

import static org.junit.jupiter.api.Assertions.*;

/** The numbers behind carrying things, giving back what was caught, and the pull of a dark orb. */
class AbilityOrbTest
{
    @Test
    void severalLoadsHangEvenlyAroundTheMiddle()
    {
        assertEquals(0D, AbilityTelekinesis.aside(0, 1));
        assertEquals(-0.5D, AbilityTelekinesis.aside(0, 2));
        assertEquals(0.5D, AbilityTelekinesis.aside(1, 2));
        assertEquals(0D, AbilityTelekinesis.aside(1, 3));
    }

    @Test
    void theHeavierAVehicleTheLessFarItIsHurled()
    {
        double light = AbilityTelekinesis.vehicleShare(2000D, 100000D);
        double heavy = AbilityTelekinesis.vehicleShare(100000D, 100000D);
        assertTrue(light > heavy);
        assertTrue(heavy > 0D);
        assertEquals(1D, AbilityTelekinesis.vehicleShare(0D, 100000D), 1.0E-9D);
        assertEquals(heavy, AbilityTelekinesis.vehicleShare(500000D, 100000D), 1.0E-9D);
    }

    @Test
    void moreIsGivenBackTheMoreWasCaught()
    {
        assertTrue(AbilityTutaminis.blastShare(0F) > 0F);
        assertTrue(AbilityTutaminis.blastShare(0.2F) < AbilityTutaminis.blastShare(0.8F));
        assertEquals(1F, AbilityTutaminis.blastShare(1F), 1.0E-6F);
        assertEquals(1F, AbilityTutaminis.blastShare(3F), 1.0E-6F);
    }

    @Test
    void theBurstOfAnOrbIsStrongestInItsMiddle()
    {
        assertEquals(1D, AbilityDestruction.falloff(0D, 8D), 1.0E-9D);
        assertTrue(AbilityDestruction.falloff(4D, 8D) < 1D);
        assertTrue(AbilityDestruction.falloff(8D, 8D) > 0D);
    }

    @Test
    void anOrbDrawsInwardsAndLetsGoOfWhatIsThere()
    {
        Vec3 near = AbilityDestruction.drag(new Vec3(2D, 0D, 0D), 8D);
        Vec3 far = AbilityDestruction.drag(new Vec3(7D, 0D, 0D), 8D);
        assertTrue(near.x > far.x);
        assertTrue(far.x > 0D);
        assertEquals(Vec3.ZERO, AbilityDestruction.drag(new Vec3(0.2D, 0D, 0D), 8D));
    }
}
