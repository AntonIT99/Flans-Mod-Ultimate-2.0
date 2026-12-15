package com.flansmodultimate.common.update;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** The update notice compares the installed version with the one the loader's update check found. */
class ReleaseVersionTest
{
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
}
