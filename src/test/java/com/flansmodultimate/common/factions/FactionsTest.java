package com.flansmodultimate.common.factions;

import com.flansmodultimate.api.factions.FactionRelation;
import com.flansmodultimate.api.factions.FactionStanding;
import com.flansmodultimate.api.factions.IFlansFaction;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/** Factions of data packs, how they stand toward each other and toward players, and what a world remembers of it. */
class FactionsTest
{
    private static final ResourceLocation REPUBLIC = id("republic");
    private static final ResourceLocation SITH = id("sith");
    private static final ResourceLocation REBELS = id("rebels");
    private static final ResourceLocation CLANS = id("clans");
    private static final UUID PLAYER = new UUID(1, 2);

    private static ResourceLocation id(String path)
    {
        return Objects.requireNonNull(ResourceLocation.tryParse("pack:" + path));
    }

    private static List<Faction> files()
    {
        Map<ResourceLocation, JsonElement> files = new HashMap<>();
        files.put(REPUBLIC, JsonParser.parseString("{\"name\": \"Republic\", \"colour\": \"D06020\", \"enemies\": [\"sith\", \"missing\"], \"allies\": [\"pack:rebels\", \"clans\"]}"));
        files.put(SITH, JsonParser.parseString("{\"name\": \"Sith\", \"allies\": [\"republic\"], \"rejoin_minutes\": 5}"));
        files.put(REBELS, JsonParser.parseString("{\"name\": \"Rebels\"}"));
        files.put(CLANS, JsonParser.parseString("{\"name\": \"Clans\"}"));
        files.put(id("nameless"), JsonParser.parseString("{}"));
        files.put(id("badcolour"), JsonParser.parseString("{\"name\": \"Bad\", \"colour\": \"red\"}"));
        return Factions.read(files);
    }

    private static Map<ResourceLocation, IFlansFaction> resolved(FactionRules.Changes changes)
    {
        return FactionRules.resolve(files(), changes);
    }

    @Test
    void unreadableFilesAreLeftOutAndTheRestIsRead()
    {
        assertEquals(List.of(CLANS, REBELS, REPUBLIC, SITH), files().stream().map(Faction::getId).toList());
        IFlansFaction republic = resolved(FactionRules.Changes.NONE).get(REPUBLIC);
        assertEquals("Republic", republic.getName());
        assertEquals(0xD06020, republic.getColour());
        assertEquals(Faction.DEFAULT_REJOIN_MINUTES, republic.getRejoinMinutes());
    }

    @Test
    void relationsHoldBothWaysAndWarComesFirst()
    {
        Map<ResourceLocation, IFlansFaction> factions = resolved(FactionRules.Changes.NONE);
        assertEquals(Set.of(SITH), factions.get(REPUBLIC).getEnemies(), "an unknown faction is no enemy");
        assertEquals(FactionRelation.ENEMY, factions.get(SITH).getRelation(REPUBLIC));
        assertEquals(FactionRelation.ALLIED, factions.get(REBELS).getRelation(REPUBLIC));
        assertEquals(FactionRelation.NEUTRAL, factions.get(REBELS).getRelation(SITH));
    }

    @Test
    void operatorsOverrideTheFiles()
    {
        FactionSavedData data = new FactionSavedData();
        data.setRelation(FactionPair.of(SITH, REPUBLIC), FactionRelation.NEUTRAL);
        data.setColour(SITH, 0x112233);
        data.setRejoinMinutes(SITH, 0);
        IFlansFaction sith = resolved(data.changes()).get(SITH);
        assertEquals(FactionRelation.NEUTRAL, sith.getRelation(REPUBLIC));
        assertEquals(0x112233, sith.getColour());
        assertEquals(0, sith.getRejoinMinutes());
        data.setRelation(FactionPair.of(REPUBLIC, SITH), null);
        assertEquals(FactionRelation.ENEMY, resolved(data.changes()).get(SITH).getRelation(REPUBLIC));
    }

    @Test
    void allegiancesDecideHowAFactionTreatsAPlayer()
    {
        Map<ResourceLocation, IFlansFaction> factions = resolved(FactionRules.Changes.NONE);
        IFlansFaction republic = factions.get(REPUBLIC);
        assertEquals(FactionStanding.NEUTRAL, FactionRules.standing(republic, Set.of()));
        assertEquals(FactionStanding.FRIENDLY, FactionRules.standing(republic, Set.of(REPUBLIC)));
        assertEquals(FactionStanding.FRIENDLY, FactionRules.standing(republic, Set.of(REBELS)));
        assertEquals(FactionStanding.HOSTILE, FactionRules.standing(republic, Set.of(SITH, REBELS)), "a direct war counts more than an ally");
        assertEquals(FactionStanding.NEUTRAL, FactionRules.standing(republic, Set.of(SITH, REPUBLIC)), "who stands on both sides has to choose");
        assertEquals(FactionStanding.NEUTRAL, FactionRules.standing(factions.get(CLANS), Set.of(SITH)));
    }

    @Test
    void waitingTimeIsRoundedUpAndRunsOut()
    {
        assertEquals(0, FactionRules.minutesLeft(20, OptionalLong.empty()));
        assertEquals(20, FactionRules.minutesLeft(20, OptionalLong.of(1)));
        assertEquals(1, FactionRules.minutesLeft(20, OptionalLong.of(20 * 1200 - 1)));
        assertEquals(0, FactionRules.minutesLeft(20, OptionalLong.of(20 * 1200)));
        assertEquals(0, FactionRules.minutesLeft(0, OptionalLong.of(0)));
    }

    @Test
    void aWorldRemembersSeveralFactionsPerPlayer()
    {
        FactionSavedData data = new FactionSavedData();
        assertTrue(data.set(PLAYER, REPUBLIC, true));
        assertFalse(data.set(PLAYER, REPUBLIC, true));
        assertTrue(data.set(PLAYER, CLANS, true));
        assertTrue(data.set(PLAYER, REBELS, true));
        assertTrue(data.set(PLAYER, REBELS, false));
        data.markLeft(PLAYER, REBELS, 100);
        data.setRelation(FactionPair.of(SITH, CLANS), FactionRelation.ENEMY);
        data.setColour(CLANS, 7);
        data.setRejoinMinutes(CLANS, 3);
        FactionSavedData loaded = FactionSavedData.load(data.save(new CompoundTag(), net.minecraft.core.RegistryAccess.EMPTY));
        assertEquals(Set.of(REPUBLIC, CLANS), loaded.of(PLAYER));
        assertEquals(1, loaded.count(CLANS));
        assertEquals(0, loaded.count(REBELS));
        assertEquals(OptionalLong.of(50), loaded.ticksSinceLeft(PLAYER, REBELS, 150));
        assertEquals(data.changes(), loaded.changes());
    }

    @Test
    void unreadableEntriesAreDropped()
    {
        CompoundTag members = new CompoundTag();
        members.putString("nobody", "x");
        CompoundTag tag = new CompoundTag();
        tag.put("members", members);
        assertEquals(FactionRules.Changes.NONE, FactionSavedData.load(tag).changes());
    }
}
