package com.flansmodultimate.client.distant;

import com.flansmodultimate.network.client.driveable.PacketDistantContacts;
import org.junit.jupiter.api.Test;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import static org.junit.jupiter.api.Assertions.*;

class DistantContactTrackTest
{
    private static final int INTERVAL = 5;
    private static final double EPSILON = 1.0E-6D;

    /** A plane flying east at 2 blocks per tick. */
    private static PacketDistantContacts.Contact at(double x, float yaw)
    {
        return new PacketDistantContacts.Contact(1, "plane", 0, x, 100D, 0D, 2F, 0F, 0F, yaw, 0F, 0F, 0F, new int[0], false, 1F, true, false);
    }

    private static void assertPosition(double x, Vec3 position)
    {
        assertEquals(x, position.x, EPSILON);
        assertEquals(100D, position.y, EPSILON);
        assertEquals(0D, position.z, EPSILON);
    }

    @Test
    void aFirstSightingIsShownAlongItsVelocityAtOnce()
    {
        DistantContactTrack track = DistantContactTrack.first(at(1000D, 90F), 0L);
        assertPosition(1000D, track.position(0D, INTERVAL));
        assertPosition(1005D, track.position(2.5D, INTERVAL));
        // But not indefinitely
        assertPosition(1020D, track.position(10D, INTERVAL));
        assertPosition(1020D, track.position(50D, INTERVAL));
        assertEquals(90F, track.yaw(2.5D, INTERVAL));
    }

    @Test
    void anUpdateIsFollowedFromWhereTheDriveableWasShown()
    {
        DistantContactTrack first = DistantContactTrack.first(at(1000D, 90F), 0L);
        // The update arrives on time, with the plane 10 blocks on
        DistantContactTrack next = first.next(at(1010D, 90F), INTERVAL, INTERVAL);
        // Nothing jumps as it arrives
        assertPosition(first.position(INTERVAL, INTERVAL).x, next.position(0D, INTERVAL));
        // It was shown where the update puts it, so it simply carries on along its velocity
        assertPosition(1015D, next.position(2.5D, INTERVAL));
        assertPosition(1020D, next.position(INTERVAL, INTERVAL));
        assertPosition(1030D, next.position(INTERVAL * 2D, INTERVAL));
        assertPosition(1030D, next.position(INTERVAL * 5D, INTERVAL));
    }

    @Test
    void aDriveableThatSlowedIsEasedIntoRatherThanPulledBack()
    {
        DistantContactTrack first = DistantContactTrack.first(at(1000D, 90F), 0L);
        // The plane only made 6 blocks, where it was shown making 10
        DistantContactTrack next = first.next(at(1006D, 90F), INTERVAL, INTERVAL);
        double previous = next.position(0D, INTERVAL).x;
        assertEquals(1010D, previous, EPSILON);
        // After one interval nothing of the difference is left
        assertPosition(1016D, next.position(INTERVAL, INTERVAL));
        for (double age = 0.5D; age <= INTERVAL * 2D; age += 0.5D)
        {
            double x = next.position(age, INTERVAL).x;
            assertTrue(x >= previous - EPSILON, "moved back at age " + age);
            previous = x;
        }
    }

    @Test
    void anglesTurnTheShortWayFromWhatWasShown()
    {
        DistantContactTrack first = DistantContactTrack.first(at(1000D, 170F), 0L);
        DistantContactTrack next = first.next(at(1010D, -170F), INTERVAL, INTERVAL);
        assertEquals(170F, next.yaw(0D, INTERVAL), 1.0E-4F);
        // Through 180 degrees, not back through 0
        assertEquals(180F, Math.abs(Mth.wrapDegrees(next.yaw(2.5D, INTERVAL))), 1.0E-3F);
        assertEquals(-170F, Mth.wrapDegrees(next.yaw(INTERVAL, INTERVAL)), 1.0E-4F);
        assertEquals(-170F, Mth.wrapDegrees(next.yaw(INTERVAL * 3D, INTERVAL)), 1.0E-4F);
    }

    @Test
    void aTeleportIsNotCrossed()
    {
        DistantContactTrack first = DistantContactTrack.first(at(1000D, 90F), 0L);
        DistantContactTrack next = first.next(at(5000D, 90F), INTERVAL, INTERVAL);
        assertNull(next.start());
        assertPosition(5000D, next.position(0D, INTERVAL));
    }
}
