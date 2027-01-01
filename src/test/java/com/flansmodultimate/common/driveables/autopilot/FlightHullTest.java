package com.flansmodultimate.common.driveables.autopilot;

import com.flansmodultimate.common.driveables.autopilot.FlightHull.Part;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class FlightHullTest
{
    @Test
    @DisplayName("A wreck comes to rest on its broad underside, not on the belly below it")
    void bearsOnBroadUnderside()
    {
        Part hull = new Part(-400D, 400D, -200D, 200D, -24D, 20D);
        Part belly = new Part(-200D, 50D, -60D, 60D, -58D, 0D);
        assertEquals(-24D, new FlightHull(List.of(hull, belly), List.of(), -58D).bearingHeight(), 1.0E-6D);
    }

    @Test
    @DisplayName("Only so much of a ship is crushed, by its length, and a flat one not at all")
    void crushesLittle()
    {
        Part wings = new Part(-10D, 10D, -10D, 10D, 5D, 6D);
        Part body = new Part(-10D, 10D, -1D, 1D, 0D, 6D);
        assertEquals(1.2D, new FlightHull(List.of(wings, body), List.of(), 0D).bearingHeight(), 1.0E-6D);
        assertEquals(0D, new FlightHull(List.of(body), List.of(), 0D).bearingHeight(), 1.0E-6D);
    }
}
