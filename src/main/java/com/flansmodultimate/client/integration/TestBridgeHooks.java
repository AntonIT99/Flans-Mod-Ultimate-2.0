package com.flansmodultimate.client.integration;

import com.flansmod.client.model.GunAnimations;
import com.flansmodultimate.FlansMod;
import com.flansmodultimate.client.input.MouseInputHandler;
import com.flansmodultimate.common.explosions.FlanExplosion;
import com.flansmodultimate.common.types.InfoType;
import com.flansmodultimate.common.types.ShootableType;
import com.flansmodultimate.client.ModClient;
import com.flansmodultimate.client.abilities.AbilityClient;
import com.flansmodultimate.client.gui.AbilitiesScreen;
import com.flansmodultimate.client.render.effects.GunScreenShake;
import com.flansmodultimate.common.abilities.AbilityProgress;
import com.flansmodultimate.common.abilities.AbilityRules;
import com.flansmodultimate.common.item.GunItem;
import com.flansmodultimate.common.types.AbilityType;
import com.flansmodultimate.common.types.GunType;
import com.flansmodultimate.network.PacketHandler;
import com.flansmodultimate.network.server.gun.PacketGunToggle;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.apache.commons.lang3.StringUtils;

import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.EntityHitResult;

import dev.testbridge.api.BridgeTool;
import dev.testbridge.api.StateBuilder;
import dev.testbridge.api.TestBridge;

import java.util.Arrays;

/**
 * The only class in this mod that mentions the Test Bridge, so that a run without the bridge never
 * loads a {@code dev.testbridge} class. Entered behind a {@code ModList} check in
 * {@link com.flansmodultimate.event.handler.ModClientEventHandler}; see {@code docs/test-bridge.md}.
 *
 * <p>
 * What it reports is deliberately narrow: the numbers this mod's own code <em>applied</em>, which a
 * driving script cannot work out for itself. A script can already read the player and the world
 * from the bridge, and it can read a gun's configured recoil out of the pack files. What it cannot
 * see is the camera offset the shake actually produced this frame, or what the first-person
 * renderer believes it is drawing. Those are the values that turn "the recoil looks wrong" into a
 * comparison.
 * </p>
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class TestBridgeHooks
{
    /** What Entity.turn makes of one step of the mouse. */
    private static final double DEGREES_PER_MOUSE_STEP = 0.15D;

    /** Registers this mod's state under its own mod id, so two consuming mods cannot collide. */
    public static void register()
    {
        TestBridge.registerStateSource(FlansMod.MOD_ID, TestBridgeHooks::writeState);

        // Without this the applied-recoil numbers above could only ever be read at rest: the
        // bridge injects no mouse input, by design, so nothing it can do pulls a trigger. This is
        // the entry point a real shot uses, camera kick included, so a test drives the path a
        // trigger pull drives rather than a stand-in for it. The offsets answered here are the
        // ones from before the shot, because the shake is folded into them by the next client
        // tick: ask for a tick with POST /wait?ticks=1, then read appliedRecoil.
        TestBridge.registerAction(FlansMod.MOD_ID + ".screen_shake", (request, result) ->
        {
            float intensity = (float) request.number("intensity", 1);
            float cameraRecoil = (float) request.number("cameraRecoil", 1);
            boolean sustained = request.flag("sustained", true);
            GunScreenShake.addShot(sustained, intensity, cameraRecoil);
            result.put("intensity", intensity);
            result.put("cameraRecoil", cameraRecoil);
            result.put("sustained", sustained);
            result.put("fovOffsetBefore", GunScreenShake.fovOffset(1F));
        });
        registerBladeActions();
        registerAbilityActions();
        registerSeatTurn();
        registerExplosion();
        // Presses the button of the open screen whose caption contains the text, in any case.
        TestBridge.registerAction(FlansMod.MOD_ID + ".press_button", (request, result) ->
        {
            Screen screen = Minecraft.getInstance().screen;
            if (screen == null)
                throw new IllegalStateException("No screen is open");
            String text = request.string("text", "");
            AbstractButton button = screen.children().stream().filter(AbstractButton.class::isInstance).map(AbstractButton.class::cast)
                .filter(widget -> widget.visible && widget.active && StringUtils.containsIgnoreCase(widget.getMessage().getString(), text)).findFirst()
                .orElseThrow(() -> new IllegalStateException("No active button with the text '" + text + "'"));
            button.onPress();
            result.put("pressed", button.getMessage().getString());
        });
        // A right click with the held item that hits neither a block nor an entity.
        TestBridge.registerAction(FlansMod.MOD_ID + ".use_item", (request, result) ->
        {
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft.player == null || minecraft.gameMode == null)
                throw new IllegalStateException("No world is loaded");
            result.put("used", minecraft.gameMode.useItem(minecraft.player, InteractionHand.MAIN_HAND).consumesAction());
        });
    }

    /**
     * Turns the view of a rider by {@code yaw} and {@code pitch} degrees. A seat's aim is kept in the frame of the driveable,
     * where the bridge's own {@code turn_view} does not reach; see {@link com.flansmodultimate.mixin.MountedRiderTurnMixin}.
     */
    private static void registerSeatTurn()
    {
        TestBridge.registerAction(FlansMod.MOD_ID + ".turn_seat", (request, result) ->
        {
            LocalPlayer player = Minecraft.getInstance().player;
            if (player == null)
                throw new IllegalStateException("No world is loaded");
            if (!MouseInputHandler.turnMountedRider(player, request.number("yaw", 0) / DEGREES_PER_MOUSE_STEP, request.number("pitch", 0) / DEGREES_PER_MOUSE_STEP))
                throw new IllegalStateException("The player sits in nothing that has an aim of its own; use turn_view");
            result.put("yaw", player.getYRot());
            result.put("pitch", player.getXRot());
        });
    }

    /** Vanilla explosions and edited health do nothing to a driveable's parts, so a damage test needs one of ours without a shooter or fuse. */
    private static void registerExplosion()
    {
        TestBridge.registerTool(BridgeTool.onServer(FlansMod.MOD_ID + "_explode", "Detonates a grenade, shell or bomb at a point, without a thrower or fuse, to test damage. It destroys blocks as in the game.")
            .text("type", "Its short name, in lower case.").required().position("position", "Where.").required().run((request, result) ->
            {
                MinecraftServer server = Minecraft.getInstance().getSingleplayerServer();
                if (server == null)
                    throw new IllegalStateException("Open a single-player world first");
                if (!(InfoType.getInfoType(request.string("type")) instanceof ShootableType shootable))
                    throw new IllegalArgumentException("No shootable type has the short name " + request.string("type"));
                double[] position = request.position("position");
                new FlanExplosion(server.overworld(), null, null, shootable, position[0], position[1], position[2], false);
                result.put("exploded", shootable.getShortName());
            }));
    }

    /** What the keys of the ability slots do: {@code level} chooses the level first, {@code pressed} false lets go of a held ability. */
    private static void registerAbilityActions()
    {
        TestBridge.registerAction(FlansMod.MOD_ID + ".ability", (request, result) ->
        {
            int slot = (int) request.number("slot", 0);
            AbilityType type = AbilityClient.progress().getSlot(slot, AbilityRules.slotCount());
            if (type == null)
                throw new IllegalStateException("No ability in slot " + slot);
            int level = (int) request.number("level", 0);
            if (level > 0)
                AbilityClient.chooseLevel(type, level);
            AbilityClient.use(slot, request.flag("pressed", true));
            result.put("ability", type.getShortName());
        });
        TestBridge.registerAction(FlansMod.MOD_ID + ".abilities_screen", (request, result) ->
        {
            boolean open = request.flag("open", true);
            Minecraft.getInstance().setScreen(open ? new AbilitiesScreen(null) : null);
            result.put("open", open);
        });
    }

    /** What the toggle key, a click and the perspective key do, so a script can switch a blade on, swing it and look at it from outside. */
    private static void registerBladeActions()
    {
        TestBridge.registerAction(FlansMod.MOD_ID + ".toggle", (request, result) -> PacketHandler.sendToServer(new PacketGunToggle(InteractionHand.MAIN_HAND)));
        TestBridge.registerAction(FlansMod.MOD_ID + ".attack", (request, result) ->
        {
            Minecraft minecraft = Minecraft.getInstance();
            LocalPlayer player = minecraft.player;
            if (player == null || minecraft.gameMode == null)
                throw new IllegalStateException("No world is loaded");
            boolean hits = minecraft.hitResult instanceof EntityHitResult;
            if (minecraft.hitResult instanceof EntityHitResult hit)
                minecraft.gameMode.attack(player, hit.getEntity());
            player.swing(InteractionHand.MAIN_HAND);
            result.put("hitsEntity", hits);
        });
        TestBridge.registerAction(FlansMod.MOD_ID + ".camera", (request, result) ->
        {
            CameraType[] views = CameraType.values();
            CameraType view = views[Math.floorMod((int) request.number("view", 0), views.length)];
            Minecraft.getInstance().options.setCameraType(view);
            result.putString("view", view);
        });
        TestBridge.registerAction(FlansMod.MOD_ID + ".key", (request, result) ->
        {
            String name = request.string("key", "");
            boolean pressed = request.flag("pressed", true);
            KeyMapping key = Arrays.stream(Minecraft.getInstance().options.keyMappings).filter(mapping -> mapping.getName().equals(name)).findAny()
                .orElseThrow(() -> new IllegalStateException("No key is named " + name));
            key.setDown(pressed);
            result.put("pressed", pressed);
        });
    }

    /**
     * Runs on the client thread: the bridge hands this call to {@code Minecraft.submit(...)} and
     * waits, so reading the player and the render state directly is safe, and must be quick.
     */
    private static void writeState(StateBuilder state)
    {
        writeAppliedRecoil(state);

        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null)
        {
            state.putNull("heldGun");
            return;
        }
        writeHeldGun(state, player);
        writeAbilities(state);
    }

    /** The abilities as the HUD shows them, by short name with the level in use. */
    private static void writeAbilities(StateBuilder state)
    {
        AbilityProgress progress = AbilityClient.progress();
        state.object("abilities", abilities ->
        {
            abilities.put("energy", progress.getEnergy().getEnergy());
            abilities.put("lightPoints", progress.getLightPoints());
            abilities.put("darkPoints", progress.getDarkPoints());
            abilities.put("round", AbilityClient.isRound());
            abilities.object("levels", levels -> progress.getAbilities().forEach(type -> levels.put(type.getShortName(), progress.getChosenLevel(type))));
            abilities.object("cooldowns", cooldowns -> progress.getEnergy().getCooldowns().forEach(cooldowns::put));
        });
    }

    /**
     * The offsets the camera was actually given, not the intensity a shot asked for. Zero on both
     * means no shake is running, which is the baseline a test asserts a shot departs from.
     */
    private static void writeAppliedRecoil(StateBuilder state)
    {
        state.object("appliedRecoil", recoil ->
        {
            // A partial tick of 1 is the end of the current tick, which is the value the renderer
            // used on the frame it last drew.
            recoil.put("fovOffset", GunScreenShake.fovOffset(1F));
            recoil.put("pitchOffset", GunScreenShake.pitchOffset(1F));
        });
    }

    private static void writeHeldGun(StateBuilder state, LocalPlayer player)
    {
        ItemStack stack = player.getItemInHand(InteractionHand.MAIN_HAND);
        if (!(stack.getItem() instanceof GunItem gunItem))
        {
            state.putNull("heldGun");
            return;
        }

        GunType gunType = gunItem.getConfigType();
        GunAnimations animations = ModClient.getGunAnimations(player, InteractionHand.MAIN_HAND);
        state.object("heldGun", gun ->
        {
            gun.putString("item", BuiltInRegistries.ITEM.getKey(gunItem));
            gun.put("type", gunType.getShortName());
            gun.putString("fireMode", gunType.getFireMode(stack));
            // The label the HUD draws, so a screenshot and this response can be checked against
            // each other without translating between them by hand.
            if (gunType.isDrawn())
                gun.putNull("fireModeLabel");
            else
                gun.put("fireModeLabel", gunType.getFireMode(stack).getDisplayName());
            gun.put("canSwitchFireMode", gunType.canSwitchFireMode(stack));
            gun.object("animation", animation ->
            {
                // The first-person renderer's own working state for this gun. It is what is being
                // drawn, which is not the same as what the gun's definition says should be drawn.
                animation.put("recoil", animations.getGunRecoil());
                animation.put("slide", animations.getGunSlide());
                animation.put("empty", animations.isGunEmpty());
                animation.put("reloading", animations.isReloading());
                animation.put("reloadProgress", animations.getReloadAnimationProgress());
                animation.put("pumping", animations.isPumping());
                animation.put("charging", animations.isCharging());
                animation.put("toggleExtension", animations.getToggleExtension(1F));
            });
        });
    }
}
