package com.flansmodultimate.mcpdev;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

/**
 * Development source set registered only while Minecraft MCP is prepared. ModDevGradle loads every registered mod in every
 * run, so the companion stays idle unless its MCP client run sets {@code fmu.mcp.port}.
 */
@Mod("flansmcpdev")
@Mod.EventBusSubscriber(modid = "flansmcpdev", bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
@SuppressWarnings("java:S1118") // Forge instantiates the mod entrypoint.
public final class McpDevMod
{
    @SubscribeEvent
    public static void setup(FMLClientSetupEvent event)
    {
        Integer port = Integer.getInteger("fmu.mcp.port");
        if (port == null)
            return;
        // The HTTP server's own threads keep it alive.
        event.enqueueWork(() -> new McpDevServer(port).start());
    }
}
