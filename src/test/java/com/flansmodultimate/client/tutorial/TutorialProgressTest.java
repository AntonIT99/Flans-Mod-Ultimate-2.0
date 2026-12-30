package com.flansmodultimate.client.tutorial;

import com.flansmodultimate.common.teams.centre.ArenaGuide;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/** The file of the hints already seen, and the texts every hint needs. */
class TutorialProgressTest
{
    @TempDir
    Path directory;

    @Test
    void seenHintsSurviveARestart()
    {
        TutorialProgress progress = new TutorialProgress(directory.resolve("config/tutorial.txt"));
        assertEquals(Set.of(), progress.load());
        Set<TutorialHint> seen = Set.of(TutorialHint.GUN_HELD, TutorialHint.VEHICLE_PLACED);
        progress.save(seen);
        assertEquals(seen, progress.load());
        progress.save(Set.of());
        assertEquals(Set.of(), progress.load());
    }

    @Test
    void linesOfAnotherVersionAreIgnored() throws IOException
    {
        Path file = directory.resolve("tutorial.txt");
        Files.write(file, List.of("some_future_hint", " gun_held ", ""));
        assertEquals(Set.of(TutorialHint.GUN_HELD), new TutorialProgress(file).load());
    }

    @Test
    void handbookHasEveryHintOnce()
    {
        List<TutorialHint> hints = Stream.of(HandbookTopic.values()).flatMap(topic -> topic.getHints().stream()).toList();
        assertEquals(Set.of(TutorialHint.values()), Set.copyOf(hints));
        assertEquals(TutorialHint.values().length, hints.size());
    }

    @Test
    void everyHintAndEveryTextOfACardIsInTheLanguageFile() throws IOException
    {
        JsonObject texts = JsonParser.parseString(Files.readString(Path.of("src/main/resources/assets/flansmodultimate/lang/en_us.json"))).getAsJsonObject();
        for (TutorialHint hint : TutorialHint.values())
        {
            assertTrue(texts.has("gui.flansmodultimate.tutorial." + hint.id() + ".title"), hint.id());
            assertTrue(!hint.id().startsWith("round_") || hint == TutorialHint.ROUND_RESPAWN || texts.has("gui.flansmodultimate.tutorial." + hint.id() + ".goal"), hint.id());
        }
        for (HandbookTopic topic : HandbookTopic.values())
            assertTrue(texts.has("gui.flansmodultimate.handbook.topic." + topic.name().toLowerCase(Locale.ROOT)), topic.name());
        for (ArenaGuide.Step step : ArenaGuide.Step.values())
            assertTrue(texts.has("gui.flansmodultimate.tutorial.arena." + step.id()), step.id());

        String card = Files.readString(Path.of("src/main/java/com/flansmodultimate/client/tutorial/TutorialCard.java"));
        List<String> keys = Pattern.compile("\\b(?:text|vehicleText)\\(\"([a-z_.]+[a-z])\"").matcher(card).results().map(match -> match.group(1)).toList();
        assertFalse(keys.isEmpty());
        for (String key : keys)
            assertTrue(texts.has("gui.flansmodultimate.tutorial." + key), key);
        String input = Files.readString(Path.of("src/main/java/com/flansmodultimate/client/input/KeyInputHandler.java"));
        List<String> bindings = Pattern.compile("modKey\\(\"([a-z_.]+)\"").matcher(card).results().map(match -> match.group(1)).toList();
        assertFalse(bindings.isEmpty());
        for (String binding : bindings)
            assertTrue(input.contains("ey(\"" + binding + "\""), binding);
    }
}
