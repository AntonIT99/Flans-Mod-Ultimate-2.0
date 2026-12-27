package com.wolffsmod.npcs.services;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SquadTextTest
{
    @Test
    void countAndTeamMayBeLeftOut()
    {
        List<SquadText.Member> squad = SquadText.parse("4 allies/rifleman, 2x medic, sniper");
        assertEquals(List.of(new SquadText.Member(4, "allies", "rifleman"), new SquadText.Member(2, "", "medic"), new SquadText.Member(1, "", "sniper")), squad);
        assertEquals(7, SquadText.size(squad));
        assertEquals("4 allies/rifleman, 2 medic, 1 sniper", SquadText.format(squad));
    }

    @Test
    void nonsenseIsLeftOutAndTheSquadIsLimited()
    {
        assertTrue(SquadText.parse(null).isEmpty());
        assertTrue(SquadText.parse(" , 0 medic, allies/ ").isEmpty());
        assertEquals(SquadText.MAX_SOLDIERS, SquadText.size(SquadText.parse("30 rifleman, 30 medic")));
    }

    @Test
    void addingASoldierCountsUpItsClass()
    {
        assertEquals("1 allies/medic", SquadText.add("", "allies/medic"));
        assertEquals("2 allies/medic", SquadText.add("1 allies/medic", "allies/medic"));
        assertEquals("1 allies/medic, 1 medic", SquadText.add("1 allies/medic", "medic"));
    }

    @Test
    void aCallerWithLittleRoomCallsPartOfItsSquad()
    {
        List<SquadText.Member> squad = SquadText.parse("4 rifleman, 2 medic");
        assertEquals("4 rifleman, 1 medic", SquadText.format(ReinforcementCall.cut(squad, 5)));
        assertEquals("3 rifleman", SquadText.format(ReinforcementCall.cut(squad, 3)));
        assertEquals(squad, ReinforcementCall.cut(squad, 20));
        assertTrue(ReinforcementCall.cut(squad, 0).isEmpty());
    }
}
