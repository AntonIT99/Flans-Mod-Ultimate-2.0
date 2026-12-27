package com.flansmodultimate.mcpdev;

import com.flansmodultimate.common.explosions.FlanExplosion;
import com.flansmodultimate.common.types.InfoType;
import com.flansmodultimate.common.types.ShootableType;
import com.google.gson.JsonObject;
import com.sun.jna.Platform;
import com.sun.jna.Pointer;
import com.sun.jna.platform.win32.User32;
import com.sun.jna.platform.win32.WinDef;
import org.lwjgl.glfw.GLFWNativeWin32;

import net.minecraft.client.Minecraft;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;

import java.util.Comparator;

/** Commands that act in the opened fixture world. */
final class McpCommands
{
    private McpCommands()
    {}

    /** Sends a slash command as the fixture player. Its feedback arrives in chat, and so in the profile's log. */
    static JsonObject command(JsonObject request)
    {
        McpFixtures.requireProfile();
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null)
            throw new IllegalStateException("Open the fixture world before running a command");
        String command = request.get("command").getAsString();
        minecraft.player.connection.sendCommand(command.startsWith("/") ? command.substring(1) : command);
        JsonObject result = new JsonObject();
        result.addProperty("sent", command);
        return result;
    }

    /**
     * Presses or releases a mouse button at the middle of this client's window with a posted window message. Guns read the
     * button from GLFW, which only a window message reaches, and a client on another PC can only post it to itself.
     */
    static JsonObject mouseButton(JsonObject request)
    {
        McpFixtures.requireProfile();
        if (!Platform.isWindows())
            throw new IllegalStateException("Window messages need Windows");
        String button = request.get("button").getAsString();
        boolean down = request.get("down").getAsBoolean();
        int message = switch (button)
        {
            case "left" -> down ? 0x201 : 0x202;
            case "right" -> down ? 0x204 : 0x205;
            default -> throw new IllegalArgumentException("Not a mouse button: " + button);
        };
        int heldButton = button.equals("left") ? 1 : 2;
        var window = Minecraft.getInstance().getWindow();
        long position = (long)(window.getScreenHeight() / 2) << 16 | window.getScreenWidth() / 2;
        WinDef.HWND handle = new WinDef.HWND(new Pointer(GLFWNativeWin32.glfwGetWin32Window(window.getWindow())));
        User32.INSTANCE.PostMessage(handle, message, new WinDef.WPARAM(down ? heldButton : 0), new WinDef.LPARAM(position));
        JsonObject result = new JsonObject();
        result.addProperty("button", button);
        result.addProperty("down", down);
        return result;
    }

    /** Detonates a shootable type's explosion at a point of the fixture world, on the server, without a thrower or fuse. */
    static JsonObject explode(JsonObject request)
    {
        McpFixtures.requireProfile();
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
        McpFixtures.requireProfile();
        var server = Minecraft.getInstance().getSingleplayerServer();
        if (server == null || server.getPlayerList().getPlayers().isEmpty())
            throw new IllegalStateException("Open the fixture world before interacting");
        String type = request.get("entity").getAsString();
        boolean sneak = request.has("sneak") && request.get("sneak").getAsBoolean();
        server.execute(() ->
        {
            ServerPlayer player = server.getPlayerList().getPlayers().get(0);
            player.level().getEntities(player, player.getBoundingBox().inflate(16D), entity -> EntityType.getKey(entity.getType()).toString().equals(type)).stream()
                .min(Comparator.comparingDouble(player::distanceToSqr)).ifPresent(target ->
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
}
