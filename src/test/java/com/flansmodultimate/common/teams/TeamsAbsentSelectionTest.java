package com.flansmodultimate.common.teams;

import org.junit.jupiter.api.Test;

import net.minecraft.nbt.CompoundTag;

import java.util.*;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TeamsAbsentSelectionTest
{
    @Test
    void aNewRoundForgetsTheTeamsOfThoseWhoAreAway()
    {
        PlayerStats present = new PlayerStats(UUID.randomUUID(), "Present");
        PlayerStats absent = new PlayerStats(UUID.randomUUID(), "Absent");
        present.setSelection("allies", "rifleman");
        absent.setSelection("axis", "gunner");

        TeamsManager.forgetAbsentSelections(List.of(present, absent), Set.of(present.getPlayerId()));

        assertEquals("allies", present.getSelectedTeam());
        assertEquals("rifleman", present.getSelectedClass());
        // Back on spectators with no class, so logging in opens the team menu instead of resuming a round that is over.
        assertEquals("spectators", absent.getSelectedTeam());
        assertEquals("", absent.getSelectedClass());
    }

    @Test
    void whatAPlayerWearsAsEachClassIsKept()
    {
        String forest = "forest;chest.collar=signals";
        PlayerStats stats = new PlayerStats(UUID.randomUUID(), "Player");
        stats.setUniform("rifleman", forest);
        stats.setUniform("gunner", ";hat.left=none");
        stats.setSelection("axis", "gunner#;hat.left=none");

        // Another class, another team and the end of a round clear the selection only.
        TeamsManager.forgetAbsentSelections(List.of(stats), Set.of());
        PlayerStats loaded = PlayerStats.load(stats.save(null), null);

        assertEquals("", loaded.getSelectedClass());
        assertEquals(forest, loaded.getUniform("rifleman"));
        assertEquals(";hat.left=none", loaded.getUniform("gunner"));
        assertEquals("", loaded.getUniform("medic"));
        loaded.setUniform("rifleman", "");
        assertEquals("", loaded.getUniform("rifleman"), "back to the defaults");
        assertEquals("", PlayerStats.load(loaded.save(null), null).getUniform("rifleman"));
    }

    @Test
    void anOlderSaveBringsTheUniformOfTheSelectedClass()
    {
        PlayerStats stats = new PlayerStats(UUID.randomUUID(), "Player");
        stats.setSelection("axis", "rifleman#forest");
        CompoundTag saved = stats.save(null);
        saved.remove("uniforms");

        assertEquals("forest", PlayerStats.load(saved, null).getUniform("rifleman"));
    }
}
