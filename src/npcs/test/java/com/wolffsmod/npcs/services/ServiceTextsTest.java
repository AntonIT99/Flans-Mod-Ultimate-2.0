package com.wolffsmod.npcs.services;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ServiceTextsTest
{
    private static final Path LANG = Path.of("src/npcs/resources/assets/wolffsmodnpcs/lang");

    private static JsonObject read(String language) throws IOException
    {
        return JsonParser.parseString(Files.readString(LANG.resolve(language + ".json"))).getAsJsonObject();
    }

    private static Set<String> keys(JsonObject lang)
    {
        Set<String> keys = new TreeSet<>(lang.keySet());
        keys.removeIf(key -> !key.startsWith("wolffsmodnpcs.service."));
        return keys;
    }

    private static int placeholders(JsonObject lang, String key)
    {
        return lang.get(key).getAsString().split("%s", -1).length;
    }

    @Test
    void everyKindAndRuleIsNamedAndExplained() throws IOException
    {
        JsonObject lang = read("en_us");
        for (ServiceKind kind : ServiceKind.values())
        {
            assertTrue(lang.has(kind.key()), kind.key());
            assertTrue(lang.has(kind.key() + ".help"), kind.key());
            assertTrue(kind.isJob() || lang.has(kind.key() + ".hint"), kind.key());
        }
        for (ServiceValue value : ServiceValue.values())
        {
            assertTrue(lang.has(value.key()), value.key());
            assertTrue(lang.has(value.key() + ".tip"), value.key());
        }
        for (WorkshopTask task : WorkshopTask.values())
            assertTrue(lang.has(task.key() + ".tip"), task.key());
    }

    @Test
    void bothLanguagesSayTheSame() throws IOException
    {
        JsonObject english = read("en_us");
        JsonObject german = read("de_de");
        assertEquals(keys(english), keys(german));
        for (String key : keys(english))
            assertEquals(placeholders(english, key), placeholders(german, key), key);
    }
}
