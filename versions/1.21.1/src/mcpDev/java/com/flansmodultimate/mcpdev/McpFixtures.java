package com.flansmodultimate.mcpdev;

import com.flansmodultimate.apocalyse.client.ApocalypseWorldChoice;
import com.google.gson.JsonObject;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;

import java.io.IOException;

/** Fixed, disposable fixture isolated from ordinary development saves. */
final class McpFixtures
{
    static final String WORLD = "mcp-ui-fixture";

    private McpFixtures()
    {}

    static void requireProfile()
    {
        McpUi.requireControl();
        if (!Boolean.getBoolean("fmu.mcp.testProfile"))
            throw new IllegalStateException("Fixture operations require -PmcpTestProfile");
    }

    static JsonObject world() throws IOException
    {
        requireProfile();
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level != null || minecraft.getSingleplayerServer() != null)
            throw new IllegalStateException("Return to title before opening the fixture");
        minecraft.options.pauseOnLostFocus = false;
        // 1.21 world flows return to an explicit screen when opening fails.
        Screen previous = minecraft.screen == null ? new TitleScreen() : minecraft.screen;
        if (minecraft.getLevelSource().levelExists(WORLD))
        {
            if (ApocalypseWorldChoice.needsChoice(minecraft, WORLD))
                ApocalypseWorldChoice.record(minecraft, WORLD, false);
            minecraft.createWorldOpenFlows().openWorld(WORLD, () -> minecraft.setScreen(previous));
        }
        else
        {
            LevelSettings settings = new LevelSettings(WORLD, GameType.CREATIVE, false, Difficulty.PEACEFUL, true, new GameRules(), WorldDataConfiguration.DEFAULT);
            minecraft.createWorldOpenFlows().createFreshLevel(WORLD, settings, new WorldOptions(12345L, false, false),
                registries -> registries.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(), previous);
        }
        JsonObject result = new JsonObject();
        result.addProperty("opening_world", WORLD);
        return result;
    }
}
