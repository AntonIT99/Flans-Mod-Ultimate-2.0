package com.flansmodultimate.common.types;

import com.flansmodultimate.api.teams.ArmourVariant;
import com.flansmodultimate.common.teams.editor.EditedPlayerClass;
import com.flansmodultimate.common.teams.editor.EditorDescriptions;
import com.flansmodultimate.content.ContentManager;
import com.flansmodultimate.content.ContentPack;
import com.flansmodultimate.platform.PlatformPaths;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.MockedStatic;

import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EquipmentSlot;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mockStatic;

class ArmourVariantsTest
{
    private static final ContentPack PACK = new ContentPack("Uniform Test", Path.of("build/test-packs/uniform-test"));

    @TempDir
    static Path gameFolder;
    private static MockedStatic<ContentManager> content;

    /** Looking up a piece asks the content manager, which reads the game and config folders as it initializes. */
    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
        try (MockedStatic<PlatformPaths> paths = mockStatic(PlatformPaths.class))
        {
            paths.when(PlatformPaths::gameDir).thenReturn(gameFolder);
            paths.when(PlatformPaths::configDir).thenReturn(gameFolder.resolve("config"));
            content = mockStatic(ContentManager.class);
        }
        content.when(() -> ContentManager.getShortnameAliasInContentPack(anyString(), any())).thenAnswer(call -> call.getArgument(0));
    }

    @AfterAll
    static void releaseContentManager()
    {
        content.close();
    }

    private static PlayerClass playerClass(String name, String... lines)
    {
        PlayerClass result = new PlayerClass();
        result.load(new TypeFile(name, EnumType.PLAYER_CLASS, PACK, lines(name, lines)));
        return result;
    }

    private static Team team(String name, String... lines)
    {
        Team result = new Team();
        result.load(new TypeFile(name, EnumType.TEAM, PACK, lines(name, lines)));
        return result;
    }

    private static List<String> lines(String name, String... lines)
    {
        List<String> all = new ArrayList<>(List.of("ShortName " + name, "Name " + name));
        all.addAll(List.of(lines));
        return all;
    }

    @Test
    void variantsKeepTheirOrderSetAndCommonPieces()
    {
        ArmourVariants variants = ArmourVariants.read(new TypeFile("uniformParsing", EnumType.PLAYER_CLASS, PACK,
            List.of("ArmourVariant Feldgrau", "ArmourVariant Forest Set=Camouflage Hat=forestHelmet Legs=none", "ArmourVariant forest Hat=other", "ArmourVariant bad#name")));
        assertEquals(List.of(new ArmourVariant("Feldgrau", "Feldgrau"), new ArmourVariant("Forest", "Camouflage")), variants.list());
        assertEquals("common", variants.armour(EquipmentSlot.HEAD, "Feldgrau", "common"));
        assertEquals("forestHelmet", variants.armour(EquipmentSlot.HEAD, "FOREST", "common"));
        assertEquals("common", variants.armour(EquipmentSlot.CHEST, "Forest", "common"));
        assertNull(variants.armour(EquipmentSlot.LEGS, "Forest", "common"));
        assertTrue(variants.leavesEmpty(EquipmentSlot.LEGS, "Forest"));
        assertFalse(variants.leavesEmpty(EquipmentSlot.CHEST, "Forest"));
    }

    @Test
    void theWishComesBeforeTheIssuedSetAndTheIssuedSetBeforeTheFirstVariant()
    {
        PlayerClass rifleman = playerClass("uniformChoice", "ArmourVariant Feldgrau", "ArmourVariant Forest Set=Camouflage", "ArmourVariant Splinter Set=Camouflage", "ArmourVariant Winter");
        assertEquals("Feldgrau", rifleman.chooseUniform("", "", type -> true, null));
        assertEquals("Forest", rifleman.chooseUniform("", "camouflage", type -> true, null));
        assertEquals("Winter", rifleman.chooseUniform("winter", "camouflage", type -> true, null));
        assertEquals("Forest", rifleman.chooseUniform("unknown", "camouflage", type -> true, null));
        Set<String> drawn = new HashSet<>();
        RandomSource random = RandomSource.create(3);
        for (int i = 0; i < 40; i++)
            drawn.add(rifleman.chooseUniform("camouflage", "", type -> true, random));
        assertEquals(Set.of("Forest", "Splinter"), drawn);
        assertEquals("", playerClass("uniformPlain").chooseUniform("winter", "winter", type -> true, null));
    }

    @Test
    void referencesAndOldNamesLeadToTheClassAndItsUniform()
    {
        PlayerClass rifleman = playerClass("uniformRifleman", "ArmourVariant Feldgrau", "ArmourVariant Forest", "Replaces uniformRiflemanForest Forest", "Replaces uniformRiflemanOld");
        assertSame(rifleman, PlayerClass.getPlayerClass("uniformrifleman#forest"));
        assertEquals("forest", PlayerClass.uniformOf("uniformrifleman#forest"));
        assertEquals("uniformrifleman#forest", rifleman.getReference("Forest"));
        assertEquals("uniformrifleman", rifleman.getReference(""));
        assertSame(rifleman, PlayerClass.getPlayerClass("uniformRiflemanForest"));
        assertEquals("Forest", PlayerClass.uniformOf("uniformRiflemanForest"));
        assertEquals("winter", PlayerClass.uniformOf("uniformRiflemanForest#winter"));
        assertSame(rifleman, PlayerClass.getPlayerClass("uniformRiflemanOld"));
        assertEquals("", PlayerClass.uniformOf("uniformRiflemanOld"));
        assertEquals("", PlayerClass.uniformOf(null));
        assertFalse(PlayerClass.values().stream().anyMatch(type -> type.getShortName().equals("uniformriflemanforest")));

        PlayerClass still = playerClass("uniformRiflemanForest");
        assertSame(still, PlayerClass.getPlayerClass("uniformRiflemanForest"), "a class that is still loaded keeps its name");
        assertEquals("", PlayerClass.uniformOf("uniformRiflemanForest"));
    }

    @Test
    void aTeamInAUniformIsATeamOfItsOwnWithTheClassesOfThatSet()
    {
        PlayerClass both = playerClass("uniformBoth", "ArmourVariant Feldgrau", "ArmourVariant Forest Set=Camouflage", "Replaces uniformBothCamo Forest");
        PlayerClass summer = playerClass("uniformSummer", "ArmourVariant Feldgrau");
        PlayerClass plain = playerClass("uniformAlways");
        Team army = team("uniformArmy", "TeamColour 1 2 3", "AddClass uniformBoth", "AddClass uniformSummer", "AddClass uniformAlways", "Replaces uniformArmyCamouflage Camouflage");
        assertEquals(List.of(both, summer, plain), army.getClasses());
        assertEquals(List.of("Feldgrau", "Camouflage"), army.getUniforms());

        Team camouflaged = Team.getTeam("uniformArmy#camouflage");
        assertNotNull(camouflaged);
        assertNotSame(army, camouflaged);
        assertSame(camouflaged, Team.getTeam("uniformarmy#CAMOUFLAGE"));
        assertSame(camouflaged, Team.getTeam("uniformArmyCamouflage"), "the team it replaces");
        assertSame(army, camouflaged.getBase());
        assertSame(army, army.getBase());
        assertEquals("uniformarmy#camouflage", camouflaged.getShortName());
        assertEquals("Camouflage", camouflaged.getUniform());
        assertEquals(List.of(both, plain), camouflaged.getClasses());
        assertEquals(army.getTeamColour(), camouflaged.getTeamColour());
        assertNull(Team.getTeam("uniformArmy#swimwear"));
        assertEquals("uniformarmy#camouflage", Team.canonicalId("UniformArmyCamouflage"));
        assertEquals("some_other", Team.canonicalId("Some_Other"));
        assertTrue(Team.references().toList().containsAll(List.of("uniformarmy", "uniformarmy#feldgrau", "uniformarmy#camouflage")));
        assertFalse(Team.values().contains(camouflaged));

        Team summerOnly = team("uniformSummerArmy", "AddClass uniformSummer", "AddClass uniformAlways", "Replaces uniformSummerArmyFeldgrau Feldgrau");
        assertEquals(List.of(), summerOnly.getUniforms(), "a single set leaves nothing to choose");
        assertEquals("Feldgrau", Team.getTeam("uniformSummerArmyFeldgrau").getUniform());
    }

    @Test
    void theEditorChangesOneUniformOrAllOfThem()
    {
        PlayerClass original = playerClass("uniformEdited", "ArmourVariant Feldgrau", "ArmourVariant Forest Set=Camouflage Hat=none");
        PlayerClass edited = new EditedPlayerClass("uniformedited", original,
            JsonParser.parseString("{\"armour\":{\"legs\":\"empty\"},\"uniforms\":{\"Forest\":{\"head\":\"inherit\"},\"Night\":{\"set\":\"Dark\",\"chest\":\"empty\"}}}").getAsJsonObject());
        assertEquals(List.of(new ArmourVariant("Feldgrau", "Feldgrau"), new ArmourVariant("Forest", "Camouflage"), new ArmourVariant("Night", "Dark")), edited.getArmourVariants());
        assertFalse(original.usesTeamArmour(EquipmentSlot.HEAD, "Forest"));
        assertTrue(edited.usesTeamArmour(EquipmentSlot.HEAD, "Forest"));
        assertFalse(edited.usesTeamArmour(EquipmentSlot.LEGS, "Forest"));
        assertFalse(edited.usesTeamArmour(EquipmentSlot.CHEST, "Night"));
        assertTrue(edited.usesTeamArmour(EquipmentSlot.CHEST, "Feldgrau"));
    }

    @Test
    void theEditorSavesOnlyWhatChangedInAUniform()
    {
        JsonObject before = JsonParser.parseString("{\"uniforms\":{\"A\":{\"set\":\"S\",\"head\":\"empty\",\"legs\":\"empty\"},\"B\":{\"head\":\"empty\"}}}").getAsJsonObject();
        JsonObject after = before.deepCopy();
        after.getAsJsonObject("uniforms").getAsJsonObject("A").addProperty("head", "inherit");
        JsonObject changes = EditorDescriptions.changes(before, after);
        assertEquals(JsonParser.parseString("{\"uniforms\":{\"A\":{\"head\":\"inherit\"}}}"), changes);
        JsonObject merged = before.deepCopy();
        EditorDescriptions.merge(merged, changes);
        assertEquals(after, merged);
    }

    @Test
    void playersCombineTheOptionsOfAUniformFreely()
    {
        PlayerClass rifleman = playerClass("optionPlayer", "Hat helmet", "ArmourVariant Feldgrau Legs=greenTrousers", "ArmourVariant Forest Set=Camouflage",
            "ArmourOption Hat=fieldCap Hat=none Bots=false", "ArmourOption Legs=greyTrousers For=feldgrau Bots=greyTunic", "ArmourOption Hat=forestCap For=Camouflage", "ArmourOption Hat=helmet");
        assertEquals(List.of("fieldCap", "none"), rifleman.getArmourOptions(EquipmentSlot.HEAD, "Feldgrau").stream().map(ArmourOption::piece).toList(), "a uniform's own piece is no option");
        assertEquals("Feldgrau;hat=fieldCap;legs=greyTrousers", rifleman.chooseUniform("feldgrau;legs=greytrousers;hat=FIELDCAP", "", type -> true, null));
        assertEquals("Forest;hat=fieldCap", rifleman.chooseUniform("forest;hat=fieldcap;legs=greytrousers;chest=unknown", "", type -> true, null), "pieces that do not fit are dropped");
        assertEquals("Forest;hat=forestCap", rifleman.chooseUniform(";hat=forestcap", "Camouflage", type -> true, null));
        assertEquals("Feldgrau", rifleman.chooseUniform("", "", type -> true, null));
        assertFalse(rifleman.usesTeamArmour(EquipmentSlot.HEAD, "Feldgrau;hat=none"));
        assertTrue(rifleman.usesTeamArmour(EquipmentSlot.HEAD, "Feldgrau;hat=fieldCap"));
        assertEquals("Feldgrau", ArmourVariant.nameOf("Feldgrau;hat=fieldCap"));
        assertEquals("", ArmourVariant.nameOf(";hat=fieldCap"));
        assertEquals(";hat=fieldcap", PlayerClass.uniformOf("optionPlayer#;hat=fieldcap"));

        PlayerClass plain = playerClass("optionPlain", "ArmourOption Hat=fieldCap");
        assertEquals(";hat=fieldCap", plain.chooseUniform(";hat=fieldcap", "", type -> true, null));
        PlayerClass edited = new EditedPlayerClass("optionplain", plain, new JsonObject());
        assertEquals(";hat=fieldCap", edited.chooseUniform(";hat=fieldcap", "", type -> true, null));
    }

    @Test
    void soldiersOnlyCombineWhatTheDefinitionLetsThem()
    {
        PlayerClass rifleman = playerClass("optionBot", "Chest greenTunic", "Legs greenTrousers", "ArmourOption Hat=parade Bots=false", "ArmourOption Chest=greyTunic Bots=greyTrousers,whiteTrousers",
            "ArmourOption Legs=greyTrousers Bots=greyTunic", "ArmourOption Shoes=lowBoots Bots=true");
        Set<String> drawn = new HashSet<>();
        RandomSource random = RandomSource.create(5);
        for (int i = 0; i < 200; i++)
            drawn.add(rifleman.chooseUniform("", "", type -> true, random));
        assertEquals(Set.of("", ";shoes=lowBoots", ";chest=greyTunic;legs=greyTrousers", ";chest=greyTunic;legs=greyTrousers;shoes=lowBoots"), drawn);
        assertEquals(";hat=parade;chest=greyTunic", rifleman.chooseUniform(";hat=parade;chest=greyTunic", "", type -> true, random), "a wish is not bound to what soldiers draw");
    }
}
