package com.flansmodultimate.config;

import com.flansmodultimate.common.driveables.armor.ArmorPlate;
import com.flansmodultimate.common.driveables.armor.EnumArmorFacing;
import com.flansmodultimate.common.types.EnumType;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/** The table giving other mods' vehicles and weapons a category of Flan's. */
class ForeignMappingsTest
{
    private static final ForeignMappings.CategoryLookup NONE = (type, name) -> null;

    @Test
    void platesKeepTheSlopeACategoryOrAnEntryWritesBehindTheThickness()
    {
        ForeignMappings.CategoryLookup lookup = (type, name) -> type == EnumType.VEHICLE ? Map.of("RealMassKg", List.of("57250"), "ArmorFrontMm", List.of("100 9"), "ArmorRearMm", List.of("80 9"), "ArmorTopMm", List.of("x 9")) : null;
        JsonObject document = ForeignMappings.parseDocument("{\"vehicles\":{\"mod:tiger\":{\"category\":\"Tiger\",\"armorSideMm\":\"60 30\"}}}");

        ForeignMappings.VehicleProfile tiger = ForeignMappings.build(List.of(document), lookup, warning -> fail(warning)).vehicles().get("mod:tiger");

        assertEquals(new ArmorPlate(100F, 9F), tiger.plate(EnumArmorFacing.FRONT, false));
        assertEquals(80F, tiger.armorMm(EnumArmorFacing.REAR, false));
        assertEquals(new ArmorPlate(60F, 30F), tiger.plate(EnumArmorFacing.LEFT, false));
        assertFalse(tiger.plate(EnumArmorFacing.TOP, false).isArmoured());
    }

    @Test
    void builtInTableNamesOnlyExistingCategoriesAndResolvesEveryEntry() throws IOException
    {
        Map<EnumType, JsonObject> files = new EnumMap<>(EnumType.class);
        for (EnumType type : List.of(EnumType.VEHICLE, EnumType.PLANE, EnumType.BULLET))
            files.put(type, resource(type.getIdentifier() + "_categories.json"));
        ForeignMappings.CategoryLookup lookup = (type, name) -> properties(files.get(type), name);
        JsonObject document = resource(ForeignMappings.FILE_NAME);
        List<String> warnings = new ArrayList<>();

        ForeignMappings.Tables tables = ForeignMappings.build(List.of(document), lookup, warnings::add);

        assertEquals(List.of(), warnings);
        assertEquals(document.getAsJsonObject("vehicles").size(), tables.vehicles().size());
        assertTrue(tables.vehicles().get("bf:tiger_ausf_h_tank").armorMm(EnumArmorFacing.REAR, false) >= 80F, "a sloped plate is armour");
        assertEquals(document.getAsJsonObject("weapons").size(), tables.weapons().size());
        ForeignMappings.VehicleProfile abrams = tables.vehicles().get("superbwarfare:m_1a_2");
        assertTrue(abrams.massKg() > 50_000F && abrams.armorMm(EnumArmorFacing.FRONT, false) > abrams.armorMm(EnumArmorFacing.REAR, false));
        assertTrue(abrams.armorMm(EnumArmorFacing.FRONT, true) > abrams.armorMm(EnumArmorFacing.FRONT, false));
        assertNotNull(tables.vehicles().get("superbwarfare:t_90a").turret(), "turret armour comes from the category");
        assertNull(tables.vehicles().get("superbwarfare:bl_132").turret(), "a gun mount's turret armour is its hull");
        assertTrue(tables.vehicles().get("superbwarfare:bl_132").hull().front().isArmoured());
        assertTrue(tables.weapons().get("superbwarfare:cannon_shell@superbwarfare:m_1a_2").penetrationMm() > 400F);
        ForeignMappings.WeaponProfile rocket = tables.weapons().get("tacz:rpg_rocket");
        assertTrue(rocket.heat() && rocket.penetrationMm() > 100F);
        assertTrue(tables.weapons().get("pointblank:ak47").velocityMs() > 0F);
        ForeignMappings.VehicleProfile leopard = tables.vehicles().get("vvp:leopard_2a7v");
        assertTrue(leopard.massKg() > 60_000F && leopard.armorMm(EnumArmorFacing.FRONT, true) > leopard.armorMm(EnumArmorFacing.REAR, true), "the add-on's entry adds the armour its category lacks");
        assertTrue(tables.weapons().get("superbwarfare:cannon_shell@vvp:d30").penetrationMm() < 100F, "a howitzer of an add-on does not fire the default tank round");
    }

    @Test
    void inlineValuesOverrideTheCategoryAndStandAlone()
    {
        ForeignMappings.CategoryLookup lookup = (type, name) -> type == EnumType.VEHICLE && name.equals("Tank") ? Map.of("RealMassKg", List.of("40000"), "ArmorFrontMm", List.of("100")) : null;
        JsonObject document = ForeignMappings.parseDocument(
            "{\"vehicles\":{\"Mod:Tank\":{\"category\":\"Tank\",\"armorFrontMm\":250},\"mod:car\":{\"massKg\":1200}},\"weapons\":{\"mod:gun\":{\"mass\":4,\"velocity\":900}}}");

        ForeignMappings.Tables tables = ForeignMappings.build(List.of(document), lookup, Assertions::fail);

        assertEquals(new ForeignMappings.VehicleProfile(40000F, new ForeignMappings.Armor(250F, 0F, 0F, 0F, 0F), null), tables.vehicles().get("mod:tank"));
        assertEquals(1200F, tables.vehicles().get("mod:car").massKg());
        assertEquals(new ForeignMappings.WeaponProfile(4F, 900F, 0F, 0F, false), tables.weapons().get("mod:gun"));
    }

    @Test
    void laterDocumentsOverrideAndEmptyEntriesRemove()
    {
        JsonObject builtIn = ForeignMappings.parseDocument("{\"vehicles\":{\"mod:a\":{\"massKg\":1000},\"mod:b\":{\"massKg\":2000}}}");
        JsonObject user = ForeignMappings.parseDocument("{\"vehicles\":{\"mod:a\":{},\"mod:b\":{\"massKg\":3000}}}");

        ForeignMappings.Tables tables = ForeignMappings.build(List.of(builtIn, user), NONE, Assertions::fail);

        assertFalse(tables.vehicles().containsKey("mod:a"));
        assertEquals(3000F, tables.vehicles().get("mod:b").massKg());
    }

    @Test
    void unusableEntriesAreReportedAndSkipped()
    {
        JsonObject document = ForeignMappings.parseDocument("{\"vehicles\":{\"mod:a\":{\"category\":\"Missing\"}},\"weapons\":{\"mod:g\":{\"bullet\":\"Missing\"}}}");
        List<String> warnings = new ArrayList<>();

        ForeignMappings.Tables tables = ForeignMappings.build(List.of(document), NONE, warnings::add);

        assertTrue(tables.vehicles().isEmpty() && tables.weapons().isEmpty());
        assertEquals(4, warnings.size());
    }

    private static JsonObject resource(String name) throws IOException
    {
        try (InputStream in = Objects.requireNonNull(ForeignMappingsTest.class.getResourceAsStream("/config/" + name), name); Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8))
        {
            return JsonParser.parseReader(reader).getAsJsonObject();
        }
    }

    /** The category's own properties; the built-in table names no category that only inherits its values. */
    private static Map<String, List<String>> properties(JsonObject file, String name)
    {
        if (!file.has(name) || !file.getAsJsonObject(name).has("properties"))
            return null;
        Map<String, List<String>> properties = new HashMap<>();
        for (Map.Entry<String, JsonElement> entry : file.getAsJsonObject(name).getAsJsonObject("properties").entrySet())
        {
            List<String> values = new ArrayList<>();
            if (entry.getValue() instanceof JsonArray array)
                array.forEach(value -> values.add(value.getAsString()));
            else
                values.add(entry.getValue().getAsString());
            properties.put(entry.getKey(), values);
        }
        return properties;
    }
}
