package com.flansmodultimate.config;

import com.electronwill.nightconfig.core.CommentedConfig;
import net.neoforged.neoforge.common.ModConfigSpec;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.lang.reflect.Field;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ModClientConfigTest
{
    @TempDir
    Path tempDir;

    @Test
    void valueNotSavedYetSurvivesAReloadOfTheFile()
    {
        TestConfigLoader.load(ModClientConfig.configSpec, defaults());
        assertTrue(ModClientConfig.set(ModClientConfig.RADAR_SCREEN_Y, 77));
        TestConfigLoader.load(ModClientConfig.configSpec, defaults());
        assertEquals(3, ModClientConfig.RADAR_SCREEN_Y.get());

        ModClientConfig.flushPendingChanges();
        assertEquals(77, ModClientConfig.RADAR_SCREEN_Y.get());

        // Back to the value a reload has already put there
        ModClientConfig.set(ModClientConfig.RADAR_SCREEN_Y, 90);
        TestConfigLoader.load(ModClientConfig.configSpec, defaults());
        assertTrue(ModClientConfig.set(ModClientConfig.RADAR_SCREEN_Y, 3));
        ModClientConfig.flushPendingChanges();
        assertEquals(3, ModClientConfig.RADAR_SCREEN_Y.get());
    }

    @Test
    void explosionVisualMultipliersPreserveDefaultsAndRejectUnsafeValues() throws IllegalAccessException
    {
        int checked = 0;
        for (Field field : ModClientConfig.class.getFields())
        {
            if (field.getType() != ModConfigSpec.DoubleValue.class)
                continue;
            ModConfigSpec.DoubleValue value = (ModConfigSpec.DoubleValue) field.get(null);
            if (!value.getPath().get(0).equals("Explosion Visual Settings"))
                continue;
            ModConfigSpec.ValueSpec spec = ModClientConfig.configSpec.getSpec().get(value.getPath());
            assertEquals(1D, value.getDefault(), field.getName());
            assertTrue(spec.test(0.5D), field.getName());
            assertTrue(spec.test(4D), field.getName());
            assertFalse(spec.test(-1D), field.getName());
            assertFalse(spec.test(5D), field.getName());
            assertFalse(spec.test(Double.NaN), field.getName());
            assertEquals(!field.getName().equals("EXPLOSION_PARTICLE_LIFETIME"), spec.test(0D), field.getName());
            checked++;
        }
        assertEquals(22, checked);
    }

    @Test
    void readsEnabledUncensoredContentBeforeForgeLoadsTheConfig() throws IOException
    {
        Path configPath = tempDir.resolve("flansmodultimate-client.toml");
        Files.writeString(configPath, """
            ["General Settings"]
            enableUncensoredContent = true
            """);

        assertTrue(ModClientConfig.readUncensoredContentSetting(configPath));
    }

    @Test
    void defaultsToDisabledWhenStartupConfigDoesNotExist()
    {
        assertFalse(ModClientConfig.readUncensoredContentSetting(tempDir.resolve("missing.toml")));
    }

    private static CommentedConfig defaults()
    {
        CommentedConfig config = CommentedConfig.inMemory();
        ModClientConfig.configSpec.correct(config);
        return config;
    }
}
