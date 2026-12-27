package com.flansmodultimate.common.cartridge;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/** Checks the built-in caliber mapping and that every cartridge can be drawn. */
class CartridgeMappingTest
{
    private static final String KEY = "Cartridge";

    @Test
    void everyMappedCategoryNamesACartridgeAndEveryCartridgeIsUsed() throws IOException
    {
        Set<EnumCartridge> used = EnumSet.noneOf(EnumCartridge.class);
        Set<String> mapped = new HashSet<>();
        for (Map.Entry<String, JsonElement> entry : json("/config/bullet_categories.json").entrySet())
        {
            JsonObject category = entry.getValue().getAsJsonObject();
            JsonElement key = category.getAsJsonObject("properties").get(KEY);
            if (key == null)
                continue;
            used.add(EnumCartridge.byKey(key.getAsString()).orElseThrow(() -> new AssertionError(entry.getKey() + ": " + key)));

            List<String> items = strings(category, "items");
            List<String> excepted = category.has("exceptions") ? strings(category.getAsJsonObject("exceptions"), KEY) : List.of();
            assertTrue(items.containsAll(excepted), entry.getKey());
            for (String item : items)
                if (!excepted.contains(item))
                    assertTrue(mapped.add(item), item + " is mapped twice");
        }
        assertEquals(EnumSet.allOf(EnumCartridge.class), used);
        assertTrue(mapped.contains("m16a4ammo"));
        assertFalse(mapped.contains("m16a4papammo"), "upgraded ammunition must not come out of ordinary cartridges");
        assertFalse(mapped.contains("usppoisonammo"));
    }

    @Test
    void everyCartridgeHasItsOwnModelAndTexture() throws IOException
    {
        Set<String> ids = new HashSet<>();
        for (EnumCartridge cartridge : EnumCartridge.values())
        {
            String id = cartridge.getItemId();
            assertTrue(ids.add(id), id);
            assertTrue(id.matches("[a-z0-9_]+"), id);
            JsonObject model = json("/assets/flansmod/models/item/" + id + ".json");
            assertEquals("flansmod:item/" + id, model.getAsJsonObject("textures").get("layer0").getAsString());
            assertNotNull(CartridgeMappingTest.class.getResource("/assets/flansmod/textures/item/" + id + ".png"), id);
        }
    }

    private static List<String> strings(JsonObject parent, String key)
    {
        List<String> values = new ArrayList<>();
        if (parent.has(key))
            parent.getAsJsonArray(key).forEach(value -> values.add(value.getAsString()));
        return values;
    }

    private static JsonObject json(String path) throws IOException
    {
        try (InputStream in = CartridgeMappingTest.class.getResourceAsStream(path))
        {
            assertNotNull(in, path);
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }
}
