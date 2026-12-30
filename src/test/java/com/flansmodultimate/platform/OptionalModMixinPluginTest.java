package com.flansmodultimate.platform;

import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mockStatic;

/** Which mixins are left out for want of the release they were made for. */
class OptionalModMixinPluginTest
{
    private static final String BLOCK_FRONT_MIXIN = "com.flansmodultimate.mixin.BlockFrontBulletTraceMixin";

    private final OptionalModMixinPlugin plugin = new OptionalModMixinPlugin();

    @Test
    void mixinsIntoAnObfuscatedModNeedTheKnownRelease()
    {
        try (MockedStatic<LoadingMods> mods = mockStatic(LoadingMods.class))
        {
            assertFalse(plugin.shouldApplyMixin("any", BLOCK_FRONT_MIXIN), "not installed");
            mods.when(() -> LoadingMods.version("bf")).thenReturn("0.9.2");
            assertFalse(plugin.shouldApplyMixin("any", BLOCK_FRONT_MIXIN), "another release");
            mods.when(() -> LoadingMods.version("bf")).thenReturn("0.9.1.1b");
            assertTrue(plugin.shouldApplyMixin("any", BLOCK_FRONT_MIXIN));
        }
    }

    @Test
    void allOtherMixinsApply()
    {
        assertTrue(plugin.shouldApplyMixin("any", "com.flansmodultimate.mixin.TaczEntityUtilMixin"));
    }
}
