package com.flansmodultimate.common.types;

import com.flansmodultimate.api.teams.ClassHorse;
import com.flansmodultimate.common.teams.editor.EditedPlayerClass;
import com.flansmodultimate.common.teams.editor.EditorDescriptions;
import com.flansmodultimate.content.ContentPack;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.world.entity.animal.horse.Markings;
import net.minecraft.world.entity.animal.horse.Variant;
import net.minecraft.world.item.Items;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class HorseDefinitionTest
{
    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    private static PlayerClass read(String... lines)
    {
        PlayerClass type = new PlayerClass();
        type.read(new TypeFile("testClass", EnumType.PLAYER_CLASS, new ContentPack("test", Path.of("build", "test-packs", "horses")), List.of(lines)));
        return type;
    }

    @Test
    void onlyHorseTrueMountsAClass()
    {
        assertTrue(read("ShortName foot").getHorse().isEmpty());
        assertTrue(read("ShortName foot", "HorseColour Black", "HorseSpeed 12").getHorse().isEmpty());
        ClassHorse horse = read("ShortName rider", "Horse True").getHorse().orElseThrow();
        assertNull(horse.colour());
        assertNull(horse.markings());
        assertTrue(horse.armour().isEmpty());
        assertEquals(HorseDefinition.DEFAULT.health(), horse.health());
        assertEquals(HorseDefinition.DEFAULT.speed(), horse.speed());
        assertEquals(HorseDefinition.DEFAULT.jumpHeight(), horse.jumpHeight());
    }

    @Test
    void readsEverySetting()
    {
        ClassHorse horse = read("ShortName rider", "Horse True", "HorseColour DarkBrown", "HorseMarkings white_field", "HorseArmour minecraft:iron_horse_armor", "HorseHealth 30",
            "HorseSpeed 12.5", "HorseJump 1.5").getHorse().orElseThrow();
        assertEquals(Variant.DARK_BROWN, horse.colour());
        assertEquals(Markings.WHITE_FIELD, horse.markings());
        assertTrue(horse.armour().is(Items.IRON_HORSE_ARMOR));
        assertEquals(30D, horse.health());
        assertEquals(12.5D, horse.speed());
        assertEquals(1.5D, horse.jumpHeight());
    }

    @Test
    void mistakesFallBackAndExtremesAreHeldBack()
    {
        ClassHorse horse = read("ShortName rider", "Horse True", "HorseColour Purple", "HorseMarkings Stripes", "HorseArmour minecraft:iron_chestplate", "HorseHealth 0", "HorseSpeed 500",
            "HorseJump -3").getHorse().orElseThrow();
        assertNull(horse.colour());
        assertNull(horse.markings());
        assertTrue(horse.armour().isEmpty());
        assertEquals(HorseDefinition.MIN_HEALTH, horse.health());
        assertEquals(HorseDefinition.MAX_SPEED, horse.speed());
        assertEquals(0D, horse.jumpHeight());
    }

    @Test
    void abilitiesMatchTheVanillaHorseTheyDescribe()
    {
        // The usual horse: 0.225 movement speed gallops at 9.7 blocks per second, and a player's 0.42 jump clears 1.25 blocks.
        assertEquals(0.225D, HorseDefinition.speedAttribute(9.71D), 0.001D);
        assertEquals(0.42D, HorseDefinition.jumpAttribute(1.252D), 0.001D);
        for (double height : new double[]{0D, 0.5D, 2D, 5D, HorseDefinition.MAX_JUMP})
            assertEquals(height, HorseDefinition.jumpHeight(HorseDefinition.jumpAttribute(height)), 0.001D);
    }

    @Test
    void editorChangesOnlyWhatItNames()
    {
        PlayerClass original = read("ShortName rider", "Horse True", "HorseColour Black", "HorseArmour golden_horse_armor", "HorseSpeed 11");
        ClassHorse edited = edit(original, "{\"horseSpeed\":13,\"horseColour\":\"random\"}").getHorse().orElseThrow();
        assertEquals(13D, edited.speed());
        assertNull(edited.colour());
        assertTrue(edited.armour().is(Items.GOLDEN_HORSE_ARMOR));
        assertTrue(edit(original, "{\"horse\":false}").getHorse().isEmpty());
        assertTrue(edit(original, "{\"horseArmour\":\"\"}").getHorse().orElseThrow().armour().isEmpty());
        assertTrue(edit(read("ShortName foot"), "{\"horseSpeed\":13}").getHorse().isEmpty());
        assertEquals(13D, edit(null, "{\"horse\":true,\"horseSpeed\":13}").getHorse().orElseThrow().speed());
    }

    @Test
    void editorDescribesTheHorseAndReadsItBack()
    {
        PlayerClass original = read("ShortName rider", "Horse True", "HorseColour Black", "HorseMarkings none", "HorseArmour diamond_horse_armor", "HorseHealth 26");
        JsonObject description = EditorDescriptions.playerClass(original);
        assertEquals("black", description.get("horseColour").getAsString());
        assertEquals("none", description.get("horseMarkings").getAsString());
        assertEquals("minecraft:diamond_horse_armor", description.get("horseArmour").getAsString());
        ClassHorse copy = new EditedPlayerClass("custom:copy", null, description).getHorse().orElseThrow();
        assertEquals(Variant.BLACK, copy.colour());
        assertEquals(Markings.NONE, copy.markings());
        assertTrue(copy.armour().is(Items.DIAMOND_HORSE_ARMOR));
        assertEquals(26D, copy.health());
        assertFalse(EditorDescriptions.playerClass(read("ShortName foot")).get("horse").getAsBoolean());
    }

    private static PlayerClass edit(PlayerClass original, String patch)
    {
        return new EditedPlayerClass("custom:edited", original, JsonParser.parseString(patch).getAsJsonObject());
    }
}
