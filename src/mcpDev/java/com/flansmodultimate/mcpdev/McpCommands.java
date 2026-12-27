package com.flansmodultimate.mcpdev;

import com.flansmodultimate.client.input.MouseInputHandler;
import com.flansmodultimate.common.explosions.FlanExplosion;
import com.flansmodultimate.common.types.InfoType;
import com.flansmodultimate.common.types.ShootableType;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.InputConstants;
import com.sun.jna.Platform;
import com.sun.jna.Pointer;
import com.sun.jna.platform.win32.User32;
import com.sun.jna.platform.win32.WinDef;
import org.lwjgl.glfw.GLFWNativeWin32;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;

import java.util.Arrays;
import java.util.Comparator;

/** Commands that act in the opened fixture world. */
final class McpCommands
{
    /** What Entity.turn makes of one step of the mouse. */
    private static final double DEGREES_PER_MOUSE_STEP = 0.15D;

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
        User32.INSTANCE.PostMessage(windowHandle(), message, new WinDef.WPARAM(down ? heldButton : 0), new WinDef.LPARAM(position));
        JsonObject result = new JsonObject();
        result.addProperty("button", button);
        result.addProperty("down", down);
        return result;
    }

    private static WinDef.HWND windowHandle()
    {
        return new WinDef.HWND(new Pointer(GLFWNativeWin32.glfwGetWin32Window(Minecraft.getInstance().getWindow().getWindow())));
    }

    /**
     * Presses or releases the left Shift key for this client only. Screens ask GLFW whether it is down, so the message is
     * handled at once, before the next input or frame. GLFW releases it by itself at the end of the frame while the window has the focus.
     */
    static void shift(boolean down)
    {
        if (!Platform.isWindows())
            throw new IllegalStateException("Window messages need Windows");
        User32.INSTANCE.SendMessage(windowHandle(), down ? 0x100 : 0x101, new WinDef.WPARAM(0x10), new WinDef.LPARAM(down ? 0x2A0001L : 0xC02A0001L));
    }

    /** Moves the pointer the game sees, in window pixels, without touching the one of the desktop. */
    static void movePointer(int x, int y)
    {
        if (!Platform.isWindows())
            throw new IllegalStateException("Window messages need Windows");
        User32.INSTANCE.SendMessage(windowHandle(), 0x200, new WinDef.WPARAM(0), new WinDef.LPARAM((long)y << 16 | x));
    }

    /**
     * Holds or releases a key binding by its name, such as {@code key.sneak}, as long as no screen is open. Holding it
     * counts as a press too, which is what bindings such as {@code key.attack} act on.
     */
    static JsonObject holdKey(JsonObject request)
    {
        McpFixtures.requireProfile();
        String key = request.get("key").getAsString();
        boolean down = request.get("down").getAsBoolean();
        KeyMapping binding = Arrays.stream(Minecraft.getInstance().options.keyMappings).filter(mapping -> mapping.getName().equals(key)).findFirst()
            .orElseThrow(() -> new IllegalArgumentException("Not a key binding: " + key));
        binding.setDown(down);
        if (down)
            KeyMapping.click(InputConstants.getKey(binding.saveString()));
        JsonObject result = new JsonObject();
        result.addProperty("key", key);
        result.addProperty("down", down);
        return result;
    }

    /** Types text into the focused field of the open screen. */
    static JsonObject typeText(JsonObject request)
    {
        McpFixtures.requireProfile();
        Screen screen = Minecraft.getInstance().screen;
        if (screen == null)
            throw new IllegalStateException("Open a screen before typing");
        long typed = request.get("text").getAsString().chars().filter(character -> screen.charTyped((char)character, 0)).count();
        JsonObject result = new JsonObject();
        result.addProperty("typed", typed);
        return result;
    }

    /**
     * Turns the view by degrees the way the mouse does. Upstream sets the player's rotation, which a rider of a driveable
     * takes back from the aim of their seat.
     */
    static JsonObject turnView(JsonObject request)
    {
        McpFixtures.requireProfile();
        Player player = Minecraft.getInstance().player;
        if (player == null)
            throw new IllegalStateException("Open the fixture world before turning the view");
        double yaw = request.get("yaw").getAsDouble();
        double pitch = request.get("pitch").getAsDouble();
        if (!MouseInputHandler.turnMountedRider(player, yaw / DEGREES_PER_MOUSE_STEP, pitch / DEGREES_PER_MOUSE_STEP))
            player.turn(yaw / DEGREES_PER_MOUSE_STEP, pitch / DEGREES_PER_MOUSE_STEP);
        JsonObject result = new JsonObject();
        result.addProperty("yaw", player.getYRot());
        result.addProperty("pitch", player.getXRot());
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
     * as it is. A tag picks one of several. Injected clicks can miss a large modded hitbox; this reaches the entity's own interaction code.
     */
    static JsonObject interact(JsonObject request)
    {
        McpFixtures.requireProfile();
        var server = Minecraft.getInstance().getSingleplayerServer();
        if (server == null || server.getPlayerList().getPlayers().isEmpty())
            throw new IllegalStateException("Open the fixture world before interacting");
        String type = request.get("entity").getAsString();
        String tag = request.has("tag") ? request.get("tag").getAsString() : null;
        boolean sneak = request.has("sneak") && request.get("sneak").getAsBoolean();
        server.execute(() ->
        {
            ServerPlayer player = server.getPlayerList().getPlayers().get(0);
            player.level().getEntities(player, player.getBoundingBox().inflate(16D), entity -> EntityType.getKey(entity.getType()).toString().equals(type)
                    && (tag == null || entity.getTags().contains(tag))).stream()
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
