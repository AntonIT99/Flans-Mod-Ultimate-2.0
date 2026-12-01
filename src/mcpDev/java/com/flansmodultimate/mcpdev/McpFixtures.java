package com.flansmodultimate.mcpdev;

import com.flansmodultimate.apocalyse.client.ApocalypseWorldChoice;
import com.flansmodultimate.common.explosions.FlanExplosion;
import com.flansmodultimate.common.types.InfoType;
import com.flansmodultimate.common.types.ShootableType;
import com.google.gson.JsonObject;
import com.wolffsmod.npcs.client.GuiWolffsMod;
import noppes.npcs.CustomEntities;
import noppes.npcs.CustomItems;
import noppes.npcs.NoppesUtilServer;
import noppes.npcs.client.NoppesUtil;
import noppes.npcs.entity.EntityCustomNpc;
import noppes.npcs.entity.EntityNPCInterface;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;

import java.io.IOException;
import java.util.concurrent.*;

/** Fixed, disposable fixture isolated from ordinary development saves. */
final class McpFixtures
{
    private static final String WORLD = "mcp-ui-fixture";
    private static final String NPC_TAG = "flans_mcp_fixture";

    private McpFixtures()
    {}

    static void requireProfile()
    {
        McpUi.requireControl();
        if (!Boolean.getBoolean("fmu.mcp.testProfile"))
            throw new IllegalStateException("Fixture operations require -PmcpTestProfile");
    }

    /** Sends a slash command as the fixture player. Its feedback arrives in chat, and so in the profile's log. */
    static JsonObject command(JsonObject request)
    {
        requireProfile();
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null)
            throw new IllegalStateException("Open the fixture world before running a command");
        String command = request.get("command").getAsString();
        minecraft.player.connection.sendCommand(command.startsWith("/") ? command.substring(1) : command);
        JsonObject result = new JsonObject();
        result.addProperty("sent", command);
        return result;
    }

    /** Detonates a shootable type's explosion at a point of the fixture world, on the server, without a thrower or fuse. */
    static JsonObject explode(JsonObject request)
    {
        requireProfile();
        var server = Minecraft.getInstance().getSingleplayerServer();
        if (server == null)
            throw new IllegalStateException("Open the fixture world before detonating");
        String type = request.get("type").getAsString();
        if (!(InfoType.getInfoType(type) instanceof ShootableType shootable))
            throw new IllegalArgumentException("Not a shootable type: " + type);
        double x = request.get("x").getAsDouble();
        double y = request.get("y").getAsDouble();
        double z = request.get("z").getAsDouble();
        server.execute(() -> new FlanExplosion(server.overworld(), null, null, shootable, x, y, z, false));
        JsonObject result = new JsonObject();
        result.addProperty("detonated", type);
        return result;
    }

    /**
     * Has the fixture player interact with the nearest entity of a type on the server, with an empty or held main hand
     * as it is. Injected clicks can miss a large modded hitbox; this reaches the entity's own interaction code.
     */
    static JsonObject interact(JsonObject request)
    {
        requireProfile();
        var server = Minecraft.getInstance().getSingleplayerServer();
        if (server == null || server.getPlayerList().getPlayers().isEmpty())
            throw new IllegalStateException("Open the fixture world before interacting");
        String type = request.get("entity").getAsString();
        boolean sneak = request.has("sneak") && request.get("sneak").getAsBoolean();
        server.execute(() ->
        {
            ServerPlayer player = server.getPlayerList().getPlayers().get(0);
            player.level().getEntities(player, player.getBoundingBox().inflate(16D), entity -> net.minecraft.world.entity.EntityType.getKey(entity.getType()).toString().equals(type)).stream()
                .min(java.util.Comparator.comparingDouble(player::distanceToSqr)).ifPresent(target ->
                {
                    player.setShiftKeyDown(sneak);
                    target.interact(player, InteractionHand.MAIN_HAND);
                    player.setShiftKeyDown(false);
                });
        });
        JsonObject result = new JsonObject();
        result.addProperty("interacting_with", type);
        return result;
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

    // Called on the HTTP thread: never block the client waiting for server work.
    static JsonObject editor() throws InterruptedException, ExecutionException, TimeoutException
    {
        Minecraft minecraft = Minecraft.getInstance();
        var server = minecraft.submit(() ->
        {
            requireProfile();
            var integrated = minecraft.getSingleplayerServer();
            if (integrated == null || !WORLD.equals(integrated.getWorldData().getLevelName()))
                throw new IllegalStateException("Open the isolated fixture world first");
            return integrated;
        }).get(10, TimeUnit.SECONDS);
        int id = server.submit(() ->
        {
            var player = server.getPlayerList().getPlayer(minecraft.getUser().getProfileId());
            if (player == null)
                throw new IllegalStateException("Fixture player is not ready");
            EntityCustomNpc fixture = prepareNpc(player);
            NoppesUtilServer.setEditingNpc(player, fixture);
            return fixture.getId();
        }).get(10, TimeUnit.SECONDS);
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (System.nanoTime() < deadline)
        {
            boolean opened = minecraft.submit(() ->
            {
                requireProfile();
                if (minecraft.level == null || !(minecraft.level.getEntity(id) instanceof EntityNPCInterface npc))
                    return false;
                NoppesUtil.openGUI(minecraft.player, new GuiWolffsMod(npc));
                return true;
            }).get(10, TimeUnit.SECONDS);
            if (opened)
            {
                JsonObject result = new JsonObject();
                result.addProperty("npc_id", id);
                result.addProperty("opened", "GuiWolffsMod");
                return result;
            }
            TimeUnit.MILLISECONDS.sleep(100);
        }
        throw new IllegalStateException("Fixture NPC did not reach the client within 5 seconds");
    }

    private static EntityCustomNpc prepareNpc(ServerPlayer player)
    {
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(CustomItems.wand));
        player.inventoryMenu.broadcastChanges();
        for (var entity : player.serverLevel().getAllEntities())
            if (entity instanceof EntityCustomNpc npc && entity.getTags().contains(NPC_TAG))
                return npc;
        EntityCustomNpc fixture = new EntityCustomNpc(CustomEntities.entityCustomNpc, player.serverLevel());
        fixture.addTag(NPC_TAG);
        fixture.setCustomName(Component.literal("MCP editor fixture"));
        fixture.setNoAi(true);
        fixture.moveTo(player.getX() + 2, player.getY(), player.getZ());
        player.serverLevel().addFreshEntity(fixture);
        return fixture;
    }
}
