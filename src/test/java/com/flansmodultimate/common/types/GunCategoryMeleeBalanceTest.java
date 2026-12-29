package com.flansmodultimate.common.types;

import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import com.google.gson.*;
import com.wolffsmod.npcs.combat.EquipmentAttributes;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.*;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Compare shipped melee defaults against the actual vanilla item attributes, including the base 1 damage. */
class GunCategoryMeleeBalanceTest
{
    private static final double EPSILON = 1.0E-5D;
    private static JsonObject categories;

    private record Profile(double damage, double speed)
    {
        double nominalDamagePerSecond()
        {
            return damage * speed;
        }
    }

    @BeforeAll
    static void load() throws ReflectiveOperationException, IOException
    {
        EntityTestBootstrap.initialize();
        try (var reader = new InputStreamReader(Objects.requireNonNull(GunCategoryMeleeBalanceTest.class.getResourceAsStream("/config/gun_categories.json")), StandardCharsets.UTF_8))
        {
            categories = JsonParser.parseReader(reader).getAsJsonObject();
        }
    }

    @Test
    void ordinaryCategoriesStayWithinVanillaBurstAndSustainedDamageCeilings()
    {
        Profile diamondSword = vanilla(Items.DIAMOND_SWORD);
        Profile netheriteSword = vanilla(Items.NETHERITE_SWORD);
        Profile netheriteAxe = vanilla(Items.NETHERITE_AXE);
        for (var category : categories.entrySet())
        {
            JsonObject properties = category.getValue().getAsJsonObject().getAsJsonObject("properties");
            if (!properties.has("MeleeDamage"))
                continue;
            assertTrue(properties.has("MeleeSpeed"), category.getKey());
            Profile weapon = category(category.getKey());
            double sustainedCeiling = switch (category.getKey())
            {
                case "Lightsaber (Fictional)", "Double-Bladed Lightsaber (Fictional)" -> netheriteSword.nominalDamagePerSecond() * 2D;
                case "Power Melee Weapon (Fictional)", "Powered Hammer (Fictional)", "Techstaff (Fictional)", "Force Pike (Fictional)", "Vibrosword (Fictional)" -> netheriteSword.nominalDamagePerSecond() * 1.25D;
                // Made to fight Jedi, so it comes closer to a lightsaber
                case "Electrostaff (Fictional)" -> netheriteSword.nominalDamagePerSecond() * 1.5D;
                case "Beskar Sabre (Fictional)", "Beskar Spear (Fictional)" -> netheriteSword.nominalDamagePerSecond();
                default -> diamondSword.nominalDamagePerSecond();
            };
            double burstCeiling = netheriteAxe.damage() + switch (category.getKey())
            {
                case "Sledgehammer", "Double-Bladed Lightsaber (Fictional)", "Electrostaff (Fictional)", "Force Pike (Fictional)" -> 1D;
                case "Lightsaber (Fictional)" -> 4D;
                case "Powered Hammer (Fictional)" -> 2D;
                default -> 0D;
            };
            assertTrue(weapon.damage() <= burstCeiling + EPSILON, category.getKey());
            assertTrue(weapon.nominalDamagePerSecond() <= sustainedCeiling + EPSILON, category.getKey());
            assertTrue(weapon.speed() > 0D && weapon.speed() <= 2D, category.getKey());
        }
    }

    @Test
    void dedicatedSwordsAndHeavyWeaponsHaveExplicitVanillaBenchmarks()
    {
        assertProfile(vanilla(Items.IRON_SWORD), category("Sword (Generic)"));
        assertProfile(vanilla(Items.IRON_SWORD), category("Cavalry Sabre (Generic)"));
        assertProfile(vanilla(Items.IRON_SWORD), category("Katana (Generic)"));
        assertTrue(category("Short Sword (Generic)").damage() < vanilla(Items.DIAMOND_SWORD).damage());
        Profile netheriteSword = vanilla(Items.NETHERITE_SWORD);
        Profile lightsaber = category("Lightsaber (Fictional)");
        // Allow modest balance tuning while retaining the exotic sword's damage and agility advantages.
        assertTrue(lightsaber.damage() >= netheriteSword.damage() + 4D - EPSILON);
        assertTrue(lightsaber.speed() >= netheriteSword.speed() - EPSILON);
        assertProfile(vanilla(Items.NETHERITE_AXE), category("Polearm (Generic)"));
        assertEquals(vanilla(Items.NETHERITE_AXE).damage() + 1D, category("Sledgehammer").damage(), EPSILON);
        assertTrue(category("Sledgehammer").speed() < vanilla(Items.NETHERITE_AXE).speed());
        assertTrue(category("Sledgehammer").nominalDamagePerSecond() < vanilla(Items.NETHERITE_AXE).nominalDamagePerSecond());
        assertTrue(category("Combat Knife").nominalDamagePerSecond() < vanilla(Items.IRON_SWORD).nominalDamagePerSecond());
    }

    @Test
    void materialAndHandlingSeparateKnivesShortSwordsAndOrdinaryIronSwords()
    {
        Profile knife = category("Combat Knife");
        Profile shortSword = category("Short Sword (Generic)");
        Profile sword = category("Sword (Generic)");
        Profile bronzeSword = category("Bronze Sword (Generic)");
        Profile spear = category("Polearm (Generic)");
        assertProfile(new Profile(5D, 1.8D), shortSword);
        assertTrue(spear.damage() > sword.damage());
        assertTrue(sword.damage() > shortSword.damage());
        assertTrue(shortSword.damage() > knife.damage());
        assertTrue(knife.speed() > shortSword.speed());
        assertTrue(shortSword.speed() > sword.speed());
        assertTrue(sword.speed() > spear.speed());
        assertTrue(bronzeSword.damage() < sword.damage());
        assertEquals(sword.speed(), bronzeSword.speed(), EPSILON);
        assertTrue(shortSword.nominalDamagePerSecond() <= vanilla(Items.IRON_SWORD).nominalDamagePerSecond());
    }

    @Test
    void categoryMembershipKeepsWeaponFormsAndMaterialsSeparate()
    {
        assertMember("Short Sword (Generic)", "romangladius");
        assertMember("Sword (Generic)", "spatha");
        assertMember("Bronze Sword (Generic)", "aegeansword");
        assertMember("Cavalry Sabre (Generic)", "shamshir");
    }

    @Test
    void poweredWeaponsTradeMassAndAgilityRatherThanKeepingLegacyUnboundedDamage()
    {
        Profile lightsaber = category("Lightsaber (Fictional)");
        Profile powerSword = category("Power Melee Weapon (Fictional)");
        Profile hammer = category("Powered Hammer (Fictional)");
        assertTrue(lightsaber.damage() >= hammer.damage() - EPSILON);
        assertTrue(lightsaber.damage() > powerSword.damage());
        assertTrue(lightsaber.speed() > powerSword.speed());
        assertTrue(powerSword.speed() > hammer.speed());
        assertTrue(hammer.speed() < category("Sledgehammer").speed());
        assertTrue(lightsaber.nominalDamagePerSecond() > vanilla(Items.NETHERITE_SWORD).nominalDamagePerSecond());
    }

    @Test
    void theDoubleBladedLightsaberIsFasterButHitsLessHardThanTheSingleOne()
    {
        Profile single = category("Lightsaber (Fictional)");
        Profile twin = category("Double-Bladed Lightsaber (Fictional)");
        assertTrue(twin.speed() > single.speed());
        assertTrue(twin.damage() < single.damage());
        assertTrue(twin.nominalDamagePerSecond() <= single.nominalDamagePerSecond());
        assertMember("Double-Bladed Lightsaber (Fictional)", "lightsaberdoublered");
        assertTrue(deflectChance("Double-Bladed Lightsaber (Fictional)") > deflectChance("Lightsaber (Fictional)"));
    }

    @Test
    void throwingWeaponsKeepTheirMeleeTradeoffs()
    {
        Profile gladius = category("Short Sword (Generic)");
        Profile spear = category("Polearm (Generic)");
        Profile pilum = category("Pilum");
        Profile javelin = category("Hasta Velitaris");
        assertTrue(spear.damage() > gladius.damage());
        assertTrue(spear.speed() < gladius.speed());
        assertTrue(pilum.damage() < spear.damage());
        assertTrue(pilum.speed() < spear.speed());
        assertTrue(javelin.damage() < gladius.damage());
        assertTrue(javelin.speed() < gladius.speed());
        assertProfile(pilum, category("Pilum (Generic)"));
        assertProfile(javelin, category("Javelin (Generic)"));
    }

    @Test
    void theElectrostaffParriesLightsabersButHitsLessHard()
    {
        Profile staff = category("Electrostaff (Fictional)");
        assertTrue(staff.nominalDamagePerSecond() < category("Double-Bladed Lightsaber (Fictional)").nominalDamagePerSecond());
        assertTrue(staff.nominalDamagePerSecond() > category("Power Melee Weapon (Fictional)").nominalDamagePerSecond());
        JsonObject properties = categories.getAsJsonObject("Electrostaff (Fictional)").getAsJsonObject("properties");
        assertTrue(properties.get("ShieldMaxBlockableMeleeDamage").getAsDouble() >= category("Lightsaber (Fictional)").damage());
        assertTrue(deflectChance("Electrostaff (Fictional)") < deflectChance("Lightsaber (Fictional)"));
        assertTrue(staff.damage() > category("Techstaff (Fictional)").damage());
        assertMember("Electrostaff (Fictional)", "electrostaff");
    }

    @Test
    void beskarAndVibroswordsHoldLightsabersButHitLessHard()
    {
        Profile lightsaber = category("Lightsaber (Fictional)");
        Profile sabre = category("Beskar Sabre (Fictional)");
        Profile spear = category("Beskar Spear (Fictional)");
        Profile vibrosword = category("Vibrosword (Fictional)");
        for (String name : new String[] {"Beskar Sabre (Fictional)", "Beskar Spear (Fictional)", "Vibrosword (Fictional)"})
        {
            assertTrue(category(name).nominalDamagePerSecond() < lightsaber.nominalDamagePerSecond(), name);
            assertTrue(categories.getAsJsonObject(name).getAsJsonObject("properties").get("ShieldMaxBlockableMeleeDamage").getAsDouble() >= lightsaber.damage(), name);
        }
        assertTrue(sabre.nominalDamagePerSecond() > category("Sword (Generic)").nominalDamagePerSecond());
        assertTrue(spear.nominalDamagePerSecond() > category("Polearm (Generic)").nominalDamagePerSecond());
        assertTrue(vibrosword.damage() > sabre.damage());
        assertTrue(spear.damage() > vibrosword.damage());
        assertTrue(spear.speed() < sabre.speed());
        assertMember("Sword Guard (Generic)", "beskad");
        assertMember("Sword Guard (Generic)", "vibrosword");
        assertMember("Sword Guard (Generic)", "hk55vibrosword");
        assertMember("Polearm Guard (Generic)", "beskarspear");
        assertMember("Techstaff (Fictional)", "techstaff");
    }

    @Test
    void swordAndPolearmGuardsStayWeakerThanShieldsAndLightsabers()
    {
        for (String guard : new String[] {"Sword Guard (Generic)", "Polearm Guard (Generic)"})
        {
            JsonObject properties = categories.getAsJsonObject(guard).getAsJsonObject("properties");
            assertTrue(properties.get("CanBlock").getAsBoolean(), guard);
            assertTrue(properties.get("BlockDamageReduction").getAsDouble() <= 0.5D, guard);
            assertFalse(properties.get("BlockProjectiles").getAsBoolean(), guard);
            assertFalse(properties.has("BlockDeflectChance"), guard);
            assertTrue(properties.get("ParryTime").getAsInt() > 0, guard);
        }
        assertFalse(categories.getAsJsonObject("Lightsaber (Fictional)").getAsJsonObject("properties").has("BlockDamageReduction"));
        assertMember("Sword Guard (Generic)", "romangladius");
        assertMember("Polearm Guard (Generic)", "greekdory");
        // The key that raises a guard throws these
        for (String thrown : new String[] {"romanpilum", "romanjavelin", "germanicframea", "germanicfrancisca"})
            assertFalse(categories.getAsJsonObject("Polearm Guard (Generic)").getAsJsonArray("items").contains(new JsonPrimitive(thrown)), thrown);
    }

    private static Profile vanilla(Item item)
    {
        ItemStack stack = new ItemStack(item);
        return new Profile(EquipmentAttributes.value(stack, EquipmentSlot.MAINHAND, Attributes.ATTACK_DAMAGE, 1D),
            EquipmentAttributes.value(stack, EquipmentSlot.MAINHAND, Attributes.ATTACK_SPEED, 4D));
    }

    private static double deflectChance(String category)
    {
        return categories.getAsJsonObject(category).getAsJsonObject("properties").get("BlockDeflectChance").getAsDouble();
    }

    private static Profile category(String name)
    {
        JsonObject properties = categories.getAsJsonObject(name).getAsJsonObject("properties");
        return new Profile(1D + properties.get("MeleeDamage").getAsDouble(), properties.get("MeleeSpeed").getAsDouble());
    }

    private static void assertProfile(Profile expected, Profile actual)
    {
        assertEquals(expected.damage(), actual.damage(), EPSILON);
        assertEquals(expected.speed(), actual.speed(), EPSILON);
    }

    private static void assertMember(String category, String alias)
    {
        assertTrue(categories.getAsJsonObject(category).getAsJsonArray("items").contains(new JsonPrimitive(alias)));
    }
}
