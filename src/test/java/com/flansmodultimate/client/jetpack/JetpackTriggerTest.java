package com.flansmodultimate.client.jetpack;

import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import net.minecraft.world.phys.Vec3;

import static org.junit.jupiter.api.Assertions.*;

/** When the jump key thrusts, and where the exhaust leaves. */
class JetpackTriggerTest
{
    private final JetpackTrigger trigger = new JetpackTrigger();

    @Test
    void pressingJumpInTheAirThrustsAtOnce()
    {
        trigger.update(false, false);
        assertTrue(trigger.update(true, false));
        assertFalse(trigger.update(false, false));
    }

    @Test
    void holdingAJumpThrustsOnlyAfterAMoment()
    {
        trigger.update(false, true);
        assertFalse(trigger.update(true, true));
        for (int i = 0; i < JetpackTrigger.HOLD_TICKS; i++)
            assertFalse(trigger.update(true, false));
        assertTrue(trigger.update(true, false));
    }

    @Test
    void jumpingOnTheSpotNeverThrusts()
    {
        for (int i = 0; i < 40; i++)
            assertFalse(trigger.update(true, i % 5 == 0));
    }

    @Test
    void aShutOffJetpackWaitsForTheKeyToBeReleased()
    {
        trigger.update(false, false);
        assertTrue(trigger.update(true, false));
        trigger.shutOff();
        assertFalse(trigger.update(true, false));
        trigger.update(false, false);
        assertTrue(trigger.update(true, false));
    }

    @Test
    void exhaustLeavesBehindTheWearer()
    {
        // At yaw 0 the wearer looks along +z, with their left to +x
        Vec3 south = JetpackClient.nozzleOffset(new Vector3f(2F, 8F, 4F), 0F);
        assertTrue(south.x > 0.05D && south.z < -0.1D);
        assertEquals(0.9375D, south.y, 1e-6);
        // At yaw 90 they look along -x, with their left to +z
        Vec3 west = JetpackClient.nozzleOffset(new Vector3f(2F, 8F, 4F), 90F);
        assertEquals(-south.z, west.x, 1e-3);
        assertEquals(south.x, west.z, 1e-3);
    }
}
