package com.wolffsmod.npcs.names;

import com.google.gson.Gson;
import com.wolffsmod.npcs.platform.NpcPlatform;
import com.wolffsmod.npcs.soldier.ContentNames;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mockStatic;

class SoldierNameAssociationsTest
{
    @Test
    void runtimeNormalizedIdsResolveMixedCaseListsGenderOverridesAndDisabledClasses()
    {
        SoldierNameAssociations associations = new SoldierNameAssociations(Map.of("WolffStarWars_RepublicStandardP1", "wolffsmodnpcs:clone_ct"),
            Map.of("WolffStarWars_RepublicStandardP1Commander", "wolffsmodnpcs:clone_cc", "DisabledClass", ""), Map.of("WolffStarWars_RepublicStandardP1", "mixed"),
            Map.of("WolffStarWars_RepublicStandardP1Commander", "female"));
        String team = com.flansmodultimate.util.ResourceUtils.sanitize("WolffStarWars_RepublicStandardP1");
        String playerClass = com.flansmodultimate.util.ResourceUtils.sanitize("WolffStarWars_RepublicStandardP1Commander");
        assertEquals(47, associations.find(team, playerClass).orElseThrow());
        assertEquals(46, associations.find(team, "ordinary").orElseThrow());
        assertEquals(2, associations.gender(team, playerClass));
        assertEquals(0, associations.gender(team, "ordinary"));
        assertTrue(associations.find(team, "disabledclass").isEmpty());
        Map<String, String> duplicate = Map.of("Team", "wolffsmodnpcs:german_21st", "team", "wolffsmodnpcs:british_21st");
        Map<String, String> empty = Map.of();
        assertThrows(IllegalArgumentException.class, () -> new SoldierNameAssociations(duplicate, empty));
        Map<String, String> duplicateGenders = Map.of("Class", "male", "class", "female");
        assertThrows(IllegalArgumentException.class, () -> new SoldierNameAssociations(empty, empty, empty, duplicateGenders));
    }

    @Test
    void genderDefaultsToMaleAndClassOverridesTeamWithoutChangingListInheritance()
    {
        SoldierNameAssociations defaults = new SoldierNameAssociations(Map.of(), Map.of());
        assertEquals(1, defaults.gender("team", "class"));
        SoldierNameAssociations configured = new Gson().fromJson("""
            {"teams":{"team":"wolffsmodnpcs:french_21st"},"teamGenders":{"team":"mixed"},
             "classGenders":{"women":"female","men":"male"}}
            """, SoldierNameAssociations.class);
        assertEquals(0, configured.gender("team", "ordinary"));
        assertEquals(2, configured.gender("team", "women"));
        assertEquals(1, configured.gender("team", "men"));
        assertEquals(70, configured.find("team", "women").orElseThrow());
        Map<String, String> invalid = Map.of("team", "unknown");
        Map<String, String> empty = Map.of();
        assertThrows(IllegalArgumentException.class, () -> new SoldierNameAssociations(empty, empty, invalid, empty));
    }

    @TempDir
    Path directory;

    @Test
    void classWinsAndEmptyClassDisablesTeamInheritance()
    {
        SoldierNameAssociations associations = new SoldierNameAssociations(Map.of("team", "wolffsmodnpcs:german_20th"), Map.of("override", "wolffsmodnpcs:british_20th", "disabled", ""));
        assertEquals(14, associations.find("team", "ordinary").orElseThrow());
        assertEquals(15, associations.find("team", "override").orElseThrow());
        assertEquals(15, associations.find("", "override").orElseThrow());
        assertTrue(associations.find("team", "disabled").isEmpty());
        assertTrue(associations.find("unknown", "unknown").isEmpty());
        assertEquals(14, associations.find("TEAM", "ordinary").orElseThrow());
    }

    @Test
    void forceUserDefaultsFollowTheClassRank() throws Exception
    {
        SoldierNameAssociations defaults = SoldierNameAssociations.read(directory.resolve("force-names.json"));
        assertEquals(71, defaults.find("WolffStarWars_JediOrder", "WolffStarWars_JediKnightBlue").orElseThrow());
        assertEquals(72, defaults.find("WolffStarWars_JediOrder", "WolffStarWars_JediMasterPurple").orElseThrow());
        assertEquals(73, defaults.find("WolffStarWars_JediOrder", "WolffStarWars_JediTempleGuardYellow").orElseThrow());
        assertEquals(74, defaults.find("WolffStarWars_JediOrder", "WolffStarWars_JediWayfarerWhite").orElseThrow());
        assertEquals(75, defaults.find("WolffStarWars_SithOrder", "WolffStarWars_SithApprentice").orElseThrow());
        assertEquals(79, defaults.find("WolffStarWars_SithOrder", "WolffStarWars_SithLord").orElseThrow());
    }

    @Test
    void missingConfigCopiesDefaults() throws Exception
    {
        Path file = directory.resolve("nested/soldier-names.json");
        SoldierNameAssociations defaults = SoldierNameAssociations.read(file);
        assertEquals(70, defaults.find("gign", "gignAssault1").orElseThrow());
        assertEquals(0, defaults.find("WolffRome_Empire", "WolffRome_LegionaryHamata").orElseThrow());
        assertEquals(0, defaults.find("WolffRome_Republic", "WolffRome_Hastati").orElseThrow());
        assertEquals(10, defaults.find("ksk", "kskAssault1").orElseThrow());
        assertTrue(defaults.find("", "kskAssault1").isEmpty());
        assertEquals(54, defaults.find("", "WolffStarWars_Republic501P1Rex").orElseThrow());
        assertEquals(55, defaults.find("", "WolffStarWars_Republic212P1Cody").orElseThrow());
        assertEquals(48, defaults.find("", "WolffStarWars_RepublicStandardP1ARCCaptain").orElseThrow());
        assertEquals(56, defaults.find("WolffStarWars_Imperial", "WolffStarWars_ImperialStormtrooper").orElseThrow());
        assertEquals(56, defaults.find("WolffStarWars_Imperial", "WolffStarWars_ImperialShadowtrooper").orElseThrow());
        assertEquals(63, defaults.find("WolffStarWars_SeparatistStandard", "WolffStarWars_SeparatistStandardBattleDroid").orElseThrow());
        assertEquals(64, defaults.find("WolffStarWars_SeparatistStandard", "WolffStarWars_SeparatistStandardCommander").orElseThrow());
        assertTrue(defaults.find("WolffStarWars_SeparatistStandard", "WolffStarWars_SeparatistStandardUmbaranSoldier").isEmpty());
        assertEquals(69, defaults.find("WolffStarWars_SeparatistGeonosis", "WolffStarWars_SeparatistGeonosisDroideka").orElseThrow());
        assertEquals(91, defaults.find("WolffStarWars_SeparatistStandard", "WolffStarWars_SeparatistStandardChameleonDroid").orElseThrow());
        assertEquals(80, defaults.find("WolffStarWars_SithEmpire", "WolffStarWars_SithEmpireHK47").orElseThrow());
        assertEquals(81, defaults.find("WolffStarWars_SithEmpire", "WolffStarWars_SithEmpireHK51").orElseThrow());
        assertEquals(81, defaults.find("WolffStarWars_OldRepublic", "WolffStarWars_OldRepublicHK51").orElseThrow());
        assertEquals(82, defaults.find("WolffStarWars_OldRepublic", "WolffStarWars_OldRepublicX9WarDroid").orElseThrow());
        assertEquals(83, defaults.find("WolffStarWars_SithEmpire", "WolffStarWars_SithEmpireBattleDroid").orElseThrow());
        assertEquals(84, defaults.find("WolffStarWars_SithEmpire", "WolffStarWars_SithEmpireWarDroid").orElseThrow());
        assertEquals(85, defaults.find("WolffStarWars_EternalEmpire", "WolffStarWars_EternalEmpireSkytrooper").orElseThrow());
        assertEquals(86, defaults.find("WolffStarWars_SithEmpire", "WolffStarWars_SithEmpireHK50").orElseThrow());
        assertEquals(87, defaults.find("WolffStarWars_OldRepublic", "WolffStarWars_OldRepublicHK55").orElseThrow());
        assertEquals(88, defaults.find("WolffStarWars_OldRepublic", "WolffStarWars_OldRepublicM14X").orElseThrow());
        assertEquals(89, defaults.find("WolffStarWars_OldRepublic", "WolffStarWars_OldRepublicT3M4").orElseThrow());
        assertEquals(90, defaults.find("WolffStarWars_FirstOrder", "WolffStarWars_FirstOrderStormtrooper").orElseThrow());
        assertEquals(44, defaults.find("W44_SovietArmy", "W44_SovietArmyRifleman").orElseThrow());
        Map<String, String> immutableTeams = defaults.teams();
        assertThrows(UnsupportedOperationException.class, () -> immutableTeams.put("extra", "wolffsmodnpcs:german_21st"));
    }

    @Test
    void existingConfigGetsOnlyTheMissingDefaults() throws Exception
    {
        Path file = directory.resolve("soldier-names.json");
        String edited = """
            {"note":"mine","teams":{"myTeam":"wolffsmodnpcs:japanese_20th","w44_sovietarmy":"wolffsmodnpcs:german_20th"},
            "classes":{"WolffStarWars_SeparatistStandardCommander":"","myClass":"wolffsmodnpcs:british_20th"},"classGenders":{"myClass":"female"}}""";
        Files.writeString(file, edited);
        SoldierNameAssociations completed = SoldierNameAssociations.read(file);
        assertEquals(45, completed.find("myTeam", "any").orElseThrow());
        assertEquals(2, completed.gender("myTeam", "myClass"));
        assertEquals(SoldierNames.generatorId("wolffsmodnpcs:german_20th"), completed.find("W44_SovietArmy", "any").orElseThrow());
        assertTrue(completed.find("WolffStarWars_SeparatistStandard", "WolffStarWars_SeparatistStandardCommander").isEmpty());
        assertEquals(SoldierNames.generatorId("wolffsmodnpcs:droid_bx"),
            completed.find("WolffStarWars_SeparatistStandard", "WolffStarWars_SeparatistStandardCommandoDroid").orElseThrow());

        String written = Files.readString(file);
        assertTrue(written.contains("\"note\": \"mine\""));
        assertFalse(written.contains("W44_SovietArmy\""));
        assertEquals(edited, Files.readString(directory.resolve("soldier-names.json.bak")));
        assertEquals(completed, SoldierNameAssociations.read(file));
        assertEquals(written, Files.readString(file));
        assertEquals(edited, Files.readString(directory.resolve("soldier-names.json.bak")));
    }

    @Test
    void completeConfigIsNotRewritten() throws Exception
    {
        Path file = directory.resolve("soldier-names.json");
        SoldierNameAssociations.read(file);
        String created = Files.readString(file);
        SoldierNameAssociations.read(file);
        assertEquals(created, Files.readString(file));
        assertFalse(Files.exists(directory.resolve("soldier-names.json.bak")));
    }

    @Test
    void entryUnderAnOldClassNameKeepsPrecedence() throws Exception
    {
        Path file = directory.resolve("soldier-names.json");
        Files.writeString(file, "{\"classes\":{\"oldCommando\":\"wolffsmodnpcs:british_20th\"}}");
        String commando = "WolffStarWars_SeparatistStandardCommandoDroid";
        try (var names = mockStatic(ContentNames.class, CALLS_REAL_METHODS))
        {
            names.when(() -> ContentNames.playerClass("oldcommando")).thenReturn(commando);
            SoldierNameAssociations completed = SoldierNameAssociations.read(file);
            assertEquals(SoldierNames.generatorId("wolffsmodnpcs:british_20th"), completed.find("any", commando).orElseThrow());
            assertFalse(Files.readString(file).contains(commando));
        }
    }

    @Test
    void invalidConfigIsPreservedAndNextServerCannotReusePreviousAssociations() throws Exception
    {
        Path file = directory.resolve("wolffsmodnpcs/soldier-names.json");
        try (var platform = mockStatic(NpcPlatform.class))
        {
            platform.when(NpcPlatform::configDir).thenReturn(directory);
            SoldierNameAssociations.load();
            assertFalse(SoldierNameAssociations.current().classes().isEmpty());
            for (String invalid : new String[]{"null", "{", "{\"teams\":{\"team\":\"wolffsmodnpcs:missing\"}}", "{\"classes\":{\"class\":null}}"})
            {
                Files.writeString(file, invalid);
                SoldierNameAssociations.load();
                assertTrue(SoldierNameAssociations.current().teams().isEmpty());
                assertTrue(SoldierNameAssociations.current().classes().isEmpty());
                assertEquals(invalid, Files.readString(file));
            }
        }
    }

}
