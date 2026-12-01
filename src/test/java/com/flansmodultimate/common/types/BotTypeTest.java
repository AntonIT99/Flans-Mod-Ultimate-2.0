package com.flansmodultimate.common.types;

import com.flansmodultimate.content.ContentPack;
import com.flansmodultimate.content.IContentProvider;
import org.junit.jupiter.api.Test;

import net.minecraft.world.entity.EquipmentSlot;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class BotTypeTest
{
    private static final IContentProvider PACK = new ContentPack("test", Path.of("build", "test-packs", "bots"));

    private static BotType read(String... lines)
    {
        BotType type = new BotType();
        type.read(new TypeFile("testBot", EnumType.BOT, PACK, List.of(lines)));
        return type;
    }

    @Test
    void readsALabjacEditionSoldier()
    {
        BotType type = read("Name Panzer Grenadier (Tier 1)", "ShortName PanzerGrenadier", "Texture GermanSoldier", "Hat m42Stahlhelm", "Chest m36Wehrmacht", "maxHealth 25",
            "armor 120", "coverage 0.3", "evil false", "CommonGun kar98k", "IQlevel 125");
        assertEquals(25D, type.getMaxHealth());
        assertEquals(120F, type.getArmorRating());
        assertEquals(0.3F, type.getArmorCoverage(), 1.0E-6F);
        assertFalse(type.isHostile());
        assertEquals(125F, type.getIntelligence());
        assertFalse(type.usesTeamArmour(EquipmentSlot.LEGS));
    }

    @Test
    void defaultsFollowTheLabjacEdition()
    {
        BotType type = read("ShortName plain");
        assertEquals(20D, type.getMaxHealth());
        assertEquals(0.3D, type.getMovementSpeed(), 1.0E-9D);
        assertEquals(5F, type.getArmorRating());
        assertEquals(0.6F, type.getArmorCoverage(), 1.0E-6F);
        assertEquals(100F, type.getIntelligence());
        // The fork's default of 5 is beyond the attribute's range: complete resistance.
        assertEquals(1D, type.getKnockbackResistance());
        assertFalse(type.isHostile());
    }

    @Test
    void hostileTypesAreRead()
    {
        assertTrue(read("ShortName goblino", "evil true").isHostile());
    }

    @Test
    void intelligenceStaysWithinTheHistoricalRange()
    {
        assertEquals(300F, read("ShortName genius", "IQlevel 500").getIntelligence());
        assertEquals(1F, read("ShortName dim", "IQlevel 0").getIntelligence());
    }

    @Test
    void movementSpeedIsCappedToKeepSoldiersAtAWalkingPace()
    {
        assertEquals(0.35D, read("ShortName runner", "movementSpeed 0.7").getMovementSpeed(), 1.0E-9D);
        assertEquals(0.25D, read("ShortName walker", "movementSpeed 0.25").getMovementSpeed(), 1.0E-9D);
    }

    @Test
    void protectionValuesStayInRange()
    {
        BotType type = read("ShortName odd", "coverage 4", "armor -3", "knockbackResistance 5", "maxHealth -2");
        assertEquals(1F, type.getArmorCoverage());
        assertEquals(0F, type.getArmorRating());
        assertEquals(1D, type.getKnockbackResistance());
        assertEquals(20D, type.getMaxHealth());
    }

    @Test
    void noWeaponGivesNoStartingItems()
    {
        assertTrue(read("ShortName unarmed").createStartingItems().isEmpty());
        assertTrue(read("ShortName none", "CommonGun None").createStartingItems().isEmpty());
    }
}
