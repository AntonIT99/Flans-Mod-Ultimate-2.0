package com.flansmodultimate.common;

import com.flansmodultimate.common.guns.ShotRefusal;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MilestonesTest
{
    @ParameterizedTest
    @ValueSource(strings = {"root", "first_gun", "first_vehicle", "first_flight"})
    void advancementHasItsCriterionParentAndTexts(String name) throws IOException
    {
        JsonObject advancement = advancement(name);
        assertEquals(1, advancement.getAsJsonObject("criteria").size());
        assertTrue(advancement.getAsJsonObject("criteria").has("done"));
        if (advancement.has("parent"))
            assertNotNull(advancement(advancement.get("parent").getAsString().replace("flansmodultimate:", "")));
        JsonObject texts = read("assets/flansmodultimate/lang/en_us.json");
        assertNotNull(texts);
        for (String part : new String[] {"title", "description"})
            assertTrue(texts.has(advancement.getAsJsonObject("display").getAsJsonObject(part).get("translate").getAsString()), part);
    }

    @Test
    void everyRefusalHasAText() throws IOException
    {
        JsonObject texts = read("assets/flansmodultimate/lang/en_us.json");
        assertNotNull(texts);
        for (ShotRefusal refusal : ShotRefusal.values())
            assertTrue(texts.has(refusal.translationKey()), refusal.name());
    }

    /** 1.20.1 and 1.21.1 read advancements from different folders. */
    private static JsonObject advancement(String name) throws IOException
    {
        JsonObject modern = read("data/flansmodultimate/advancement/" + name + ".json");
        JsonObject advancement = modern != null ? modern : read("data/flansmodultimate/advancements/" + name + ".json");
        assertNotNull(advancement, name);
        return advancement;
    }

    private static JsonObject read(String path) throws IOException
    {
        try (InputStream stream = MilestonesTest.class.getClassLoader().getResourceAsStream(path))
        {
            return stream == null ? null : JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }
}
