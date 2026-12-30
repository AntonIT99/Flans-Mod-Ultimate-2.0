package com.flansmodultimate.content;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Every text of the mod and its NPC module exists in every language it ships, with the values the English text shows. */
class LanguageFilesTest
{
    private static final Path ASSETS = Path.of("src/main/resources/assets");
    private static final Path NPC_ASSETS = Path.of("src/npcs/resources/assets");
    private static final List<String> NAMESPACES = List.of("flansmod", "flansmodapocalypse", "flansmodultimate");
    private static final Pattern PLACEHOLDER = Pattern.compile("%(?:\\d\\$)?s|%%");

    private static JsonObject read(Path assets, String namespace, String language) throws IOException
    {
        return JsonParser.parseString(Files.readString(assets.resolve(namespace).resolve("lang").resolve(language + ".json"))).getAsJsonObject();
    }

    private static List<String> placeholders(JsonObject texts, String key)
    {
        return PLACEHOLDER.matcher(texts.get(key).getAsString()).results().map(MatchResult::group).sorted().toList();
    }

    private static void assertTranslated(Path assets, String namespace, String language) throws IOException
    {
        JsonObject english = read(assets, namespace, "en_us");
        JsonObject translated = read(assets, namespace, language);
        Set<String> missing = new TreeSet<>(english.keySet());
        missing.removeAll(translated.keySet());
        assertEquals(Set.of(), missing, namespace);
        for (String key : english.keySet())
            assertEquals(placeholders(english, key), placeholders(translated, key), key);
    }

    @ParameterizedTest
    @ValueSource(strings = {"de_de", "fr_fr", "zh_cn", "es_es", "pt_br", "ru_ru", "ja_jp", "ko_kr", "it_it", "pl_pl"})
    void everyTextIsTranslated(String language) throws IOException
    {
        for (String namespace : NAMESPACES)
            assertTranslated(ASSETS, namespace, language);
    }

    /** The NPC module ships English and German only. */
    @Test
    void everyNpcTextIsTranslated() throws IOException
    {
        assertTranslated(NPC_ASSETS, "wolffsmodnpcs", "de_de");
    }
}
