package com.flansmodultimate.client.gui;

import com.flansmodultimate.common.driveables.EnumDriveablePart;
import com.flansmodultimate.common.inventory.DriveableInventoryMenu.Page;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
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

/** The names the vehicle menu builds its keys from exist. {@code LanguageFilesTest} checks the other languages against them. */
class DriveableMenuTextsTest
{
    private static final Path ENGLISH = Path.of("src/main/resources/assets/flansmodultimate/lang/en_us.json");

    private static JsonObject readEnglish() throws IOException
    {
        return JsonParser.parseString(Files.readString(ENGLISH)).getAsJsonObject();
    }

    private static String key(Component text)
    {
        return ((TranslatableContents) text.getContents()).getKey();
    }

    @Test
    void everyPartAndPageHasAName() throws IOException
    {
        Set<String> missing = new TreeSet<>();
        for (EnumDriveablePart part : EnumDriveablePart.values())
            missing.add(key(part.getDisplayName()));
        for (Page page : Page.values())
        {
            if (page != Page.MENU)
                missing.add(key(page.getDisplayName()));
        }
        missing.removeAll(readEnglish().keySet());
        assertEquals(Set.of(), missing);
    }

    @ParameterizedTest
    @ValueSource(strings = {"TURRET", "TURRET_3", "GENERIC_0", "GENERIC_3", "WEAK_SPOT_2", "LEFT_WING", "ERA_1", "DECK_2"})
    void englishNamesStayTheSame(String constant) throws IOException
    {
        EnumDriveablePart part = EnumDriveablePart.valueOf(constant);
        TranslatableContents contents = (TranslatableContents) part.getDisplayName().getContents();
        assertEquals(part.getName(), String.format(readEnglish().get(contents.getKey()).getAsString(), contents.getArgs()));
    }
}
