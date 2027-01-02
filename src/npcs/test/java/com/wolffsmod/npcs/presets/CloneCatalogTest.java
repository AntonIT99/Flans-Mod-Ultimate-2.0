package com.wolffsmod.npcs.presets;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class CloneCatalogTest
{
    @Test
    void tabNamesAreTrimmedAndAnEmptyNameRemovesOne()
    {
        CloneCatalog catalog = new CloneCatalog();
        catalog.setTabName(3, "  Infantry  ");
        assertEquals("Infantry", catalog.tabName(3));
        catalog.setTabName(4, "Mechanised Infantry");
        assertEquals(CloneCatalog.MAX_TAB_NAME, catalog.tabName(4).length());
        catalog.setTabName(3, " ");
        assertEquals("", catalog.tabName(3));
    }

    @Test
    void tagsAreStoredInLowerCaseWithoutDuplicates()
    {
        assertEquals(List.of("rifleman", "crew"), CloneCatalog.parseTags(" Rifleman, crew,, RIFLEMAN ,"));
        CloneCatalog catalog = new CloneCatalog();
        catalog.setTags(1, "Soldier", List.of("Pilot", "crew"));
        assertEquals(Set.of("pilot", "crew"), catalog.tags(1, "Soldier"));
        catalog.setTags(1, "Soldier", List.of());
        assertTrue(catalog.tags(1, "Soldier").isEmpty());
    }

    @Test
    void theFilterMatchesTagStartsAndNameParts()
    {
        Set<String> tags = Set.of("rifleman", "crew");
        assertTrue(CloneCatalog.matches("US Soldier", tags, ""));
        assertTrue(CloneCatalog.matches("US Soldier", tags, "rifle"));
        assertTrue(CloneCatalog.matches("US Soldier", tags, "soldier CREW"));
        assertFalse(CloneCatalog.matches("US Soldier", tags, "pilot"));
        assertFalse(CloneCatalog.matches("US Soldier", tags, "man"), "a tag is matched from its start");
    }

    @Test
    void tagsMoveWithTheirCloneAndGoWithIt()
    {
        CloneCatalog catalog = new CloneCatalog();
        catalog.setTags(1, "Medic", List.of("medic"));
        catalog.setTags(2, "Gone", List.of("old"));
        catalog.move(1, "Medic", 5);
        assertTrue(catalog.tags(1, "Medic").isEmpty());
        assertEquals(Set.of("medic"), catalog.tags(5, "Medic"));
        assertTrue(catalog.prune((tab, name) -> !name.equals("Gone")));
        assertTrue(catalog.tags(2, "Gone").isEmpty());
        assertFalse(catalog.prune((tab, name) -> true));
    }

    @Test
    void aCatalogSurvivesTheFileAndThePacket(@TempDir Path directory)
    {
        CloneCatalog catalog = new CloneCatalog();
        catalog.setTabName(2, "Crews");
        catalog.setTags(2, "Tank crew/1", List.of("crew", "tank"));
        assertTrue(catalog.save(directory));

        CloneCatalog loaded = CloneCatalog.load(directory);
        assertEquals("Crews", loaded.tabName(2));
        assertEquals(Set.of("crew", "tank"), loaded.tags(2, "Tank crew/1"));

        CloneCatalog sent = CloneCatalog.fromTag(loaded.toTag());
        assertEquals("Crews", sent.tabName(2));
        assertEquals(Set.of("crew", "tank"), sent.tags(2, "Tank crew/1"));
        assertEquals("", CloneCatalog.load(directory.resolve("missing")).tabName(2));
    }
}
