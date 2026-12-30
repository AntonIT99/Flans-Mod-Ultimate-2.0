package com.flansmodultimate.common.blockfront;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** Which releases of BlockFront the hooks are used with. */
class BlockFrontReleaseTest
{
    @Test
    void onlyTheReleasesTheNamesComeFromAreKnown()
    {
        assertEquals(BlockFrontRelease.V0_9_1_1B, BlockFrontRelease.of("0.9.1.1b"));
        assertEquals(BlockFrontRelease.V0_2_0_19A, BlockFrontRelease.of("0.2.0.19a"));
        assertNull(BlockFrontRelease.of("0.9.1.2b"), "another release gives the same names to other classes");
        assertNull(BlockFrontRelease.of(null), "the mod is not installed");
    }

    @Test
    void classesAreToldByTheirPackageInEveryRelease()
    {
        assertFalse(BlockFrontRelease.owns(BlockFrontRelease.class), "our own package only has a similar name");
        assertFalse(BlockFrontRelease.owns(String.class));
        assertEquals("com.boehmod.blockfront.Yn", BlockFrontRelease.className("Yn"));
    }
}
