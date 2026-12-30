package com.flansmodultimate.content;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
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

/** Every text of the mod exists in every language it ships, with the values the English text shows. */
class LanguageFilesTest
{
    private static final Path ASSETS = Path.of("src/main/resources/assets");
    private static final List<String> NAMESPACES = List.of("flansmod", "flansmodapocalypse", "flansmodultimate");
    private static final Pattern PLACEHOLDER = Pattern.compile("%(?:\\d\\$)?s|%%");

    private static JsonObject read(String namespace, String language) throws IOException
    {
        return JsonParser.parseString(Files.readString(ASSETS.resolve(namespace).resolve("lang").resolve(language + ".json"))).getAsJsonObject();
    }

    private static List<String> placeholders(JsonObject texts, String key)
    {
        return PLACEHOLDER.matcher(texts.get(key).getAsString()).results().map(MatchResult::group).sorted().toList();
    }

    @ParameterizedTest
    @ValueSource(strings = {"de_de", "fr_fr", "zh_cn", "es_es", "pt_br", "ru_ru", "ja_jp", "ko_kr", "it_it", "pl_pl"})
    void everyTextIsTranslated(String language) throws IOException
    {
        for (String namespace : NAMESPACES)
        {
            JsonObject english = read(namespace, "en_us");
            JsonObject translated = read(namespace, language);
            Set<String> missing = new TreeSet<>(english.keySet());
            missing.removeAll(translated.keySet());
            assertEquals(Set.of(), missing, namespace);
            for (String key : english.keySet())
                assertEquals(placeholders(english, key), placeholders(translated, key), key);
        }
    }
}
