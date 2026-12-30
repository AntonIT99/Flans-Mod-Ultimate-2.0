package com.flansmodultimate.config;

import com.electronwill.nightconfig.core.CommentedConfig;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.IConfigSpec;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.ModConfigSpec;

import java.lang.reflect.Constructor;
import java.nio.file.Path;
import java.util.concurrent.locks.ReentrantLock;

import static org.mockito.Mockito.mock;

/** Loads an in-memory NeoForge config without starting a mod container. */
final class TestConfigLoader
{
    private TestConfigLoader()
    {}

    static void load(ModConfigSpec spec, CommentedConfig config)
    {
        try
        {
            // ILoadedConfig is sealed in NeoForge; its only implementation is package-private.
            Class<?> implementation = Class.forName("net.neoforged.fml.config.LoadedConfig");
            Constructor<?> constructor = implementation.getDeclaredConstructor(CommentedConfig.class, Path.class, ModConfig.class);
            constructor.setAccessible(true);
            spec.acceptConfig((IConfigSpec.ILoadedConfig) constructor.newInstance(config, null, modConfig(spec)));
        }
        catch (ReflectiveOperationException ex)
        {
            throw new IllegalStateException("Could not attach in-memory NeoForge config", ex);
        }
    }

    /** Saving a config reports the change to the container of its mod. */
    private static ModConfig modConfig(ModConfigSpec spec) throws ReflectiveOperationException
    {
        Constructor<ModConfig> constructor = ModConfig.class.getDeclaredConstructor(ModConfig.Type.class, IConfigSpec.class, ModContainer.class, String.class, ReentrantLock.class);
        constructor.setAccessible(true);
        return constructor.newInstance(ModConfig.Type.CLIENT, spec, mock(ModContainer.class), "test.toml", new ReentrantLock());
    }
}
