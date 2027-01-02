package com.wolffsmod.npcs.sim;

import com.wolffsmod.npcs.sim.NpcTuning.Collision;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class NpcPushingTest
{
    @Test
    void npcsArePushedByEverythingUntilTheSettingSaysOtherwise()
    {
        assertEquals(Collision.EVERYTHING, new NpcTuning().collision());
        assertTrue(Collision.EVERYTHING.movedBy(false, false, false));
        assertTrue(Collision.EVERYTHING.movedBy(true, false, false));
        assertTrue(Collision.EVERYTHING.movedBy(true, true, false));
        assertTrue(Collision.EVERYTHING.movedBy(false, false, true));
    }

    @Test
    void eachChoiceLetsOnlyItsKindsPushTheNpc()
    {
        assertFalse(Collision.NOTHING.movedBy(true, true, false));
        assertFalse(Collision.NOTHING.movedBy(false, false, true));
        assertTrue(Collision.NPCS.movedBy(true, false, false));
        assertTrue(Collision.NPCS.movedBy(true, true, false));
        assertFalse(Collision.NPCS.movedBy(false, false, true));
        assertFalse(Collision.PLAYERS.movedBy(true, true, false));
        assertTrue(Collision.PLAYERS.movedBy(false, false, true));
        assertTrue(Collision.NPCS_AND_PLAYERS.movedBy(true, false, false));
        assertTrue(Collision.NPCS_AND_PLAYERS.movedBy(false, false, true));
        for (Collision choice : new Collision[] {Collision.NPCS, Collision.PLAYERS, Collision.NPCS_AND_PLAYERS, Collision.VEHICLES})
            assertFalse(choice.movedBy(false, false, false), choice + " lets other mobs push the NPC");
    }

    @Test
    void vehiclesArePushedByOtherVehiclesOnly()
    {
        assertTrue(Collision.VEHICLES.movedBy(true, true, false));
        assertFalse(Collision.VEHICLES.movedBy(true, false, false));
        assertFalse(Collision.VEHICLES.movedBy(false, false, true));
    }
}
