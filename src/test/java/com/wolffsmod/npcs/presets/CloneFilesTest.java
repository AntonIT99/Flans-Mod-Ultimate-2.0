package com.wolffsmod.npcs.presets;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class CloneFilesTest
{
    @TempDir
    Path directory;

    @Test
    void savingOverACloneLeavesOnlyTheNewVersion() throws IOException
    {
        Path target = Files.writeString(directory.resolve("Guard.json"), "old");
        Path written = Files.writeString(directory.resolve("Guard.json_new"), "new");

        CloneFiles.replace(written, target);

        assertEquals("new", Files.readString(target));
        assertFalse(Files.exists(written));
    }

    @Test
    void aFirstSaveNeedsNoOldFile() throws IOException
    {
        Path target = directory.resolve("Guard.json");
        Path written = Files.writeString(directory.resolve("Guard.json_new"), "new");

        CloneFiles.replace(written, target);

        assertEquals("new", Files.readString(target));
    }

    @Test
    void aFailedSaveKeepsTheOldVersionAndReportsIt() throws IOException
    {
        Path target = Files.writeString(directory.resolve("Guard.json"), "old");
        Path missing = directory.resolve("Guard.json_new");

        assertThrows(IOException.class, () -> CloneFiles.replace(missing, target));

        assertEquals("old", Files.readString(target));
    }
}
