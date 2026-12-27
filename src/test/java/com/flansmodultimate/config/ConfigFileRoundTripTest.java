package com.flansmodultimate.config;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.electronwill.nightconfig.toml.TomlFormat;
import org.junit.jupiter.api.Test;

import java.util.function.Consumer;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A config file the game has written must be accepted when it is read again. Otherwise the loader rewrites it on every
 * start, and its file watcher can do so at the same moment, which crashes the start.
 */
class ConfigFileRoundTripTest
{
    @Test
    void acceptsTheCommonConfigItWrote()
    {
        assertAcceptedAfterWriting(ModCommonConfig.configSpec::correct, ModCommonConfig.configSpec::isCorrect);
    }

    @Test
    void acceptsTheClientConfigItWrote()
    {
        assertAcceptedAfterWriting(ModClientConfig.configSpec::correct, ModClientConfig.configSpec::isCorrect);
    }

    @Test
    void acceptsTheApocalypseConfigItWrote()
    {
        assertAcceptedAfterWriting(ModApocalypseConfig.configSpec::correct, ModApocalypseConfig.configSpec::isCorrect);
    }

    @Test
    void writesTheArmorBreakingMode()
    {
        CommentedConfig config = CommentedConfig.inMemory();
        ModCommonConfig.configSpec.correct(config);

        assertEquals("CONTENT_PACK", String.valueOf(writeAndRead(config).<Object>get("Armor Settings.breakableArmor")));
    }

    private static void assertAcceptedAfterWriting(Consumer<CommentedConfig> correct, Predicate<CommentedConfig> isCorrect)
    {
        CommentedConfig config = CommentedConfig.inMemory();
        correct.accept(config);

        assertTrue(isCorrect.test(writeAndRead(config)));
    }

    private static CommentedConfig writeAndRead(CommentedConfig config)
    {
        return TomlFormat.instance().createParser().parse(TomlFormat.instance().createWriter().writeToString(config));
    }
}
