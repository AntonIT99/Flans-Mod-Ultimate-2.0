package com.flansmodultimate.common.update;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** The update check reads the repository's release tags: one module, one Minecraft version and one version each. */
class ReleaseCatalogTest
{
    private static final String RELEASES = """
        [
          {"tag_name": "flansmodultimate-1.21.1-2.3.1", "html_url": "https://example.invalid/a", "draft": false, "prerelease": false},
          {"tag_name": "flansmodultimate-1.20.1-2.3.1", "html_url": "https://example.invalid/b", "draft": false, "prerelease": false},
          {"tag_name": "flansmodultimate-1.20.1-2.4", "html_url": "https://example.invalid/c", "draft": false, "prerelease": false},
          {"tag_name": "flansmodultimate-1.20.1-2.5", "html_url": "https://example.invalid/d", "draft": false, "prerelease": true},
          {"tag_name": "wolffsmodnpcs-1.20.1-2.4.0", "html_url": "https://example.invalid/e", "draft": false, "prerelease": false},
          {"tag_name": "wolffgermanypack-1.20.1-1.2", "html_url": "https://example.invalid/f", "draft": false, "prerelease": false},
          {"tag_name": "nightly", "html_url": "https://example.invalid/g", "draft": false, "prerelease": false}
        ]
        """;

    @Test
    void readsVersionsTheWayTagsAndMetadataWriteThem()
    {
        assertEquals("2.4", String.valueOf(ReleaseVersion.parse("2.4")));
        assertEquals("2.4.1-beta2", String.valueOf(ReleaseVersion.parse("v2.4.1-beta2")));
        assertEquals(0, ReleaseVersion.parse("2.4").compareTo(ReleaseVersion.parse("2.4.0")));
        assertTrue(ReleaseVersion.parse("2.4.1").isNewerThan(ReleaseVersion.parse("2.4")));
        assertTrue(ReleaseVersion.parse("2.10").isNewerThan(ReleaseVersion.parse("2.9.9")));
        // A release outranks the pre-releases leading up to it, and a development build names no version at all
        assertTrue(ReleaseVersion.parse("2.4").isNewerThan(ReleaseVersion.parse("2.4-rc1")));
        assertNull(ReleaseVersion.parse("NONE"));
        assertNull(ReleaseVersion.parse(null));
    }

    @Test
    void splitsTagsIntoModuleMinecraftVersionAndVersion()
    {
        ModuleRelease release = ModuleRelease.fromTag("flansmodultimate-1.20.1-2.4", "https://example.invalid/c");
        assertNotNull(release);
        assertEquals("flansmodultimate", release.module());
        assertEquals("1.20.1", release.minecraftVersion());
        assertEquals("2.4", release.version().toString());

        assertNull(ModuleRelease.fromTag("nightly", ""));
        assertNull(ModuleRelease.fromTag("flansmodultimate-1.20.1", ""));
        assertNull(ModuleRelease.fromTag("flansmodultimate-nightly-build", ""));
    }

    @Test
    void takesTheNewestReleaseOfOneModuleForOneMinecraftVersion()
    {
        List<ModuleRelease> releases = ReleaseCatalog.parse(RELEASES);

        ModuleRelease main = ReleaseCatalog.newest(releases, "flansmodultimate", "1.20.1");
        assertNotNull(main);
        assertEquals("2.4", main.version().toString());
        assertEquals("https://example.invalid/c", main.pageUrl());

        ModuleRelease other = ReleaseCatalog.newest(releases, "flansmodultimate", "1.21.1");
        assertNotNull(other);
        assertEquals("2.3.1", other.version().toString());

        ModuleRelease npcs = ReleaseCatalog.newest(releases, "wolffsmodnpcs", "1.20.1");
        assertNotNull(npcs);
        assertEquals("2.4.0", npcs.version().toString());

        assertNull(ReleaseCatalog.newest(releases, "flansmodultimate", "1.19.2"));
        assertNull(ReleaseCatalog.newest(releases, "wolffsmodnpcs", "1.21.1"));
    }

    @Test
    void skipsPreReleasesDraftsAndAnswersItCannotRead()
    {
        List<ModuleRelease> releases = ReleaseCatalog.parse(RELEASES);
        assertTrue(releases.stream().noneMatch(release -> release.version().toString().equals("2.5")));
        assertTrue(releases.stream().anyMatch(release -> release.module().equals("wolffgermanypack")));

        assertTrue(ReleaseCatalog.parse("{\"message\": \"API rate limit exceeded\"}").isEmpty());
        assertTrue(ReleaseCatalog.parse("not json").isEmpty());
        assertTrue(ReleaseCatalog.parse("[{\"tag_name\": \"flansmodultimate-1.20.1-2.4\", \"draft\": true}]").isEmpty());
    }
}
