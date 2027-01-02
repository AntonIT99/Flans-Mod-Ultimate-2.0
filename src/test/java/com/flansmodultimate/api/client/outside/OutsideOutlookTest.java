package com.flansmodultimate.api.client.outside;

import org.joml.Quaternionf;
import org.junit.jupiter.api.Test;

import net.minecraft.world.phys.Vec3;

import static org.junit.jupiter.api.Assertions.assertEquals;

class OutsideOutlookTest
{
    private static final Vec3 SHIP = new Vec3(5000D, 120D, -3000D);
    private static final Vec3 MIDDLE = new Vec3(40D, 64D, 20D);

    @Test
    void theMiddleOfTheRoomsIsWhereTheShipIs()
    {
        OutsideOutlook outlook = turned(new Quaternionf().rotateY(1F).rotateX(0.4F));
        assertClose(SHIP, outlook.toOutside(MIDDLE));
    }

    @Test
    void walkingInTheRoomsFollowsTheAttitudeOfTheShip()
    {
        // Turns the east outside into the north of the rooms.
        OutsideOutlook outlook = turned(new Quaternionf().rotateY((float) Math.PI / 2F));
        assertClose(SHIP.add(3D, 0D, 0D), outlook.toOutside(MIDDLE.add(0D, 0D, -3D)));
        assertClose(new Vec3(0D, 0D, -1D), outlook.toRooms(new Vec3(1D, 0D, 0D)));
    }

    @Test
    void directionsAndPlacesAreTurnedOppositeWays()
    {
        OutsideOutlook outlook = turned(new Quaternionf().rotateY(0.7F).rotateX(-0.3F).rotateZ(0.2F));
        Vec3 offset = new Vec3(4D, -2D, 7D);
        assertClose(offset, outlook.toRooms(outlook.toOutside(MIDDLE.add(offset)).subtract(SHIP)));
    }

    private static OutsideOutlook turned(Quaternionf attitude)
    {
        return new OutsideOutlook(SHIP, attitude, MIDDLE, 0L, 0F, 0F);
    }

    private static void assertClose(Vec3 expected, Vec3 actual)
    {
        assertEquals(0D, expected.distanceTo(actual), 1.0E-3D, () -> expected + " but was " + actual);
    }
}
