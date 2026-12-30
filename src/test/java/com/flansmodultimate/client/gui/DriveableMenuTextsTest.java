package com.flansmodultimate.client.gui;

import com.flansmodultimate.common.driveables.EnumDriveablePart;
import com.flansmodultimate.common.inventory.DriveableInventoryMenu.Page;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The vehicle menu and the key binds are translated in every language the mod ships. */
class DriveableMenuTextsTest
{
    private static final Path LANG = Path.of("src/main/resources/assets/flansmodultimate/lang");

    private static JsonObject read(String language) throws IOException
    {
        return JsonParser.parseString(Files.readString(LANG.resolve(language + ".json"))).getAsJsonObject();
    }

    private static boolean isChecked(String key)
    {
        return key.startsWith("key.") || key.startsWith("gui.flansmodultimate.driveable.") || key.startsWith("gui.flansmodultimate.mecha.");
    }

    private static int placeholders(JsonObject lang, String key)
    {
        return lang.get(key).getAsString().split("%(\\d\\$)?s", -1).length;
    }

    private static String key(Component text)
    {
        return ((TranslatableContents) text.getContents()).getKey();
    }

    @ParameterizedTest
    @ValueSource(strings = {"en_us", "de_de", "fr_fr", "zh_cn", "es_es", "pt_br", "ru_ru", "ja_jp", "ko_kr", "it_it", "pl_pl"})
    void everyTextIsTranslated(String language) throws IOException
    {
        JsonObject english = read("en_us");
        JsonObject lang = read(language);

        Set<String> expected = new TreeSet<>(english.keySet());
        expected.removeIf(key -> !isChecked(key));
        for (EnumDriveablePart part : EnumDriveablePart.values())
            expected.add(key(part.getDisplayName()));
        for (Page page : Page.values())
        {
            if (page != Page.MENU)
                expected.add(key(page.getDisplayName()));
        }

        Set<String> missing = new TreeSet<>(expected);
        missing.removeAll(lang.keySet());
        assertEquals(Set.of(), missing);
        for (String key : expected)
            assertEquals(placeholders(english, key), placeholders(lang, key), key);
    }

    @ParameterizedTest
    @ValueSource(strings = {"TURRET", "TURRET_3", "GENERIC_0", "GENERIC_3", "WEAK_SPOT_2", "LEFT_WING", "ERA_1", "DECK_2"})
    void englishNamesStayTheSame(String constant) throws IOException
    {
        EnumDriveablePart part = EnumDriveablePart.valueOf(constant);
        TranslatableContents contents = (TranslatableContents) part.getDisplayName().getContents();
        assertEquals(part.getName(), String.format(read("en_us").get(contents.getKey()).getAsString(), contents.getArgs()));
    }
}
