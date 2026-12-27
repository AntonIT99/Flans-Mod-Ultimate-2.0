package com.flansmodultimate.common.tracksrivets;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** Flan's rounds in the terms the armour of a Tracks and Rivets tank reckons with. */
class TankRoundTest
{
    @Test
    void calibreFollowsFromTheMassOfBulletsAndShells()
    {
        assertEquals(0.0079D, TankRound.of(11.5F, 10F, 0F, false).calibre(), 0.0004D);
        assertEquals(0.0127D, TankRound.of(46F, 20F, 0F, false).calibre(), 0.0006D);
        assertEquals(0.020D, TankRound.of(120F, 30F, 0F, false).calibre(), 0.002D);
        assertEquals(0.075D, TankRound.of(6800F, 100F, 0F, false).calibre(), 0.004D);
        assertEquals(6.8D, TankRound.of(6800F, 100F, 0F, false).massKg(), 1.0E-6D);
    }

    @Test
    void roundWithoutMassIsSizedByItsPenetration()
    {
        TankRound rifle = TankRound.of(0F, 5F, 0F, false);
        TankRound shell = TankRound.of(0F, 90F, 0F, false);
        assertTrue(rifle.calibre() < 0.015D && rifle.massKg() > 0D);
        assertEquals(0.09D, shell.calibre(), 1.0E-6D);
        assertTrue(shell.massKg() > 5D);
    }

    @Test
    void onlyArmourPiercingShellsWithASmallFillerBurstBehindThePlate()
    {
        assertEquals(0D, TankRound.of(6800F, 100F, 0F, false).burstingCharge());
        assertEquals(0.636D, TankRound.of(6800F, 100F, 0.017F, false).burstingCharge(), 1.0E-3D);
        assertEquals(0D, TankRound.of(5740F, 10F, 0.68F, false).burstingCharge(), "high explosive goes off outside");
        assertEquals(0D, TankRound.of(20000F, 100F, 0.5F, true).burstingCharge(), "a shaped charge is spent on the plate");
    }

    @Test
    void brokenValuesGiveAHarmlessRound()
    {
        TankRound round = TankRound.of(Float.NaN, Float.POSITIVE_INFINITY, Float.NaN, false);
        assertEquals(0D, round.penetrationMm());
        assertTrue(round.calibre() > 0D && Double.isFinite(round.massKg()) && round.massKg() > 0D);
        assertEquals(0D, round.burstingCharge());
    }
}
