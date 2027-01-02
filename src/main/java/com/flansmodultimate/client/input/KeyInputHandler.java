package com.flansmodultimate.client.input;

import com.flansmod.client.model.*;
import com.flansmodultimate.FlansMod;
import com.flansmodultimate.client.*;
import com.flansmodultimate.client.gui.GunAmmoSelectScreen;
import com.flansmodultimate.client.gui.TeamsMenuScreen;
import com.flansmodultimate.client.model.ModelCache;
import com.flansmodultimate.client.render.hud.VehicleOpticsHud;
import com.flansmodultimate.client.tutorial.HandbookScreen;
import com.flansmodultimate.common.PlayerData;
import com.flansmodultimate.common.driveables.CentralGunControl;
import com.flansmodultimate.common.driveables.DriveableInput;
import com.flansmodultimate.common.driveables.TroopHold;
import com.flansmodultimate.common.driveables.physics.DriveablePrediction;
import com.flansmodultimate.common.guns.DroneMunitionControls;
import com.flansmodultimate.common.entity.*;
import com.flansmodultimate.common.item.GunItem;
import com.flansmodultimate.common.types.VehicleType;
import com.flansmodultimate.config.ModClientConfig;
import com.flansmodultimate.network.PacketHandler;
import com.flansmodultimate.network.server.PacketSpeciesRequest;
import com.flansmodultimate.network.server.debug.PacketRequestDebug;
import com.flansmodultimate.network.server.driveable.PacketAutopilot;
import com.flansmodultimate.network.server.driveable.PacketCrashPrevention;
import com.flansmodultimate.network.server.driveable.PacketCentralGunOrder;
import com.flansmodultimate.network.server.driveable.PacketCompanionCall;
import com.flansmodultimate.network.server.driveable.PacketDriveableInput;
import com.flansmodultimate.network.server.driveable.PacketTroopOrder;
import com.flansmodultimate.network.server.gun.*;
import com.flansmodultimate.network.server.teams.PacketTeamsAction;
import com.flansmodultimate.platform.client.KeyContexts;
import com.mojang.blaze3d.platform.InputConstants;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import net.minecraft.client.*;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

import static com.flansmodultimate.platform.client.KeyContexts.key;
import static com.flansmodultimate.platform.client.KeyContexts.mouseKey;

/** Central client key router for guns, teams and server-authoritative driveables. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class KeyInputHandler
{
    private static final String KEY_CATEGORY_PREFIX = "key.categories.";
    private static final String CATEGORY_GENERAL = KEY_CATEGORY_PREFIX + FlansMod.MOD_ID + ".general";
    private static final String CATEGORY_DRIVEABLES = KEY_CATEGORY_PREFIX + FlansMod.MOD_ID + ".driveables";
    private static final String CATEGORY_VEHICLES = KEY_CATEGORY_PREFIX + FlansMod.MOD_ID + ".vehicles";
    private static final String CATEGORY_PLANES = KEY_CATEGORY_PREFIX + FlansMod.MOD_ID + ".planes";
    private static final int INPUT_KEEPALIVE_TICKS = 5;
    private static final float AIM_CHANGE_EPSILON = 0.1F;
    private static final float FLIGHT_CONTROL_EPSILON = 0.005F;

    // On foot: guns, teams and debugging.
    private static final KeyMapping reloadKey = key("reload", InputConstants.KEY_R, KeyContexts.IN_GAME, CATEGORY_GENERAL);
    private static final KeyMapping fireModeKey = key("fire_mode", InputConstants.KEY_B, KeyContexts.IN_GAME, CATEGORY_GENERAL);
    private static final KeyMapping lookAtGunKey = key("look_at_gun", InputConstants.KEY_M, KeyContexts.IN_GAME, CATEGORY_GENERAL);
    private static final KeyMapping preferredAmmoKey = key("preferred_ammo", InputConstants.KEY_LBRACKET, KeyContexts.IN_GAME, CATEGORY_GENERAL);
    private static final KeyMapping secondaryModeKey = key("secondary_mode", InputConstants.KEY_K, KeyContexts.IN_GAME, CATEGORY_GENERAL);
    private static final KeyMapping toggleKey = key("toggle", InputConstants.KEY_G, KeyContexts.IN_GAME, CATEGORY_GENERAL);
    private static final KeyMapping increaseZoomKey = key("increase_zoom", InputConstants.KEY_PAGEUP, KeyContexts.IN_GAME, CATEGORY_GENERAL);
    private static final KeyMapping decreaseZoomKey = key("decrease_zoom", InputConstants.KEY_PAGEDOWN, KeyContexts.IN_GAME, CATEGORY_GENERAL);
    private static final KeyMapping debugKey = key("debug", InputConstants.KEY_F10, KeyContexts.UNIVERSAL, CATEGORY_GENERAL);
    // The Teams menu reaches team, class and scoreboard alike, so the direct
    // binds start unbound and leave their keys to binds used outside Teams.
    private static final KeyMapping teamsMenuKey = key("teams_menu", InputConstants.KEY_U, KeyContexts.IN_GAME, CATEGORY_GENERAL);
    private static final KeyMapping speciesKey = key("species", InputConstants.UNKNOWN.getValue(), KeyContexts.IN_GAME, CATEGORY_GENERAL);
    private static final KeyMapping teamsScoresKey = key("teams_scores", InputConstants.UNKNOWN.getValue(), KeyContexts.IN_GAME, CATEGORY_GENERAL);
    private static final KeyMapping teamsClassKey = key("teams_class", InputConstants.UNKNOWN.getValue(), KeyContexts.IN_GAME, CATEGORY_GENERAL);
    private static final KeyMapping teamsEditorKey = key("teams_editor", InputConstants.UNKNOWN.getValue(), KeyContexts.IN_GAME, CATEGORY_GENERAL);
    private static final KeyMapping commandCentreKey = key("command_centre", GLFW.GLFW_KEY_F7, KeyContexts.IN_GAME, CATEGORY_GENERAL);
    private static final KeyMapping handbookKey = key("handbook", InputConstants.KEY_H, KeyContexts.IN_GAME, CATEGORY_GENERAL);
    private static final KeyMapping toggleAimPoseKey = key("toggle_aim_pose", InputConstants.KEY_N, KeyContexts.IN_GAME, CATEGORY_GENERAL);
    private static final KeyMapping proneKey = key("prone", InputConstants.KEY_Z, KeyContexts.IN_GAME, CATEGORY_GENERAL);
    private static final KeyMapping companionKey = key("companion", InputConstants.KEY_I, KeyContexts.IN_GAME, CATEGORY_GENERAL);

    // Every driveable: planes, ground vehicles and mechas alike.
    private static final KeyMapping driveableInventoryKey = key("driveable.inventory", InputConstants.KEY_R, EnumKeyConflictContext.DRIVEABLE, CATEGORY_DRIVEABLES);
    private static final KeyMapping primaryKey = mouseKey("driveable.primary", GLFW.GLFW_MOUSE_BUTTON_LEFT, EnumKeyConflictContext.DRIVEABLE, CATEGORY_DRIVEABLES);
    private static final KeyMapping primaryAlternativeKey = key("driveable.primary_alternative", InputConstants.UNKNOWN.getValue(), EnumKeyConflictContext.DRIVEABLE, CATEGORY_DRIVEABLES);
    private static final KeyMapping secondaryKey = mouseKey("driveable.secondary", GLFW.GLFW_MOUSE_BUTTON_RIGHT, EnumKeyConflictContext.DRIVEABLE, CATEGORY_DRIVEABLES);
    private static final KeyMapping secondaryAlternativeKey = key("driveable.secondary_alternative", InputConstants.UNKNOWN.getValue(), EnumKeyConflictContext.DRIVEABLE, CATEGORY_DRIVEABLES);
    // Custom NPCs takes numpad 0 to 3 for its scene keys.
    private static final KeyMapping changeSeatKey = key("driveable.change_seat", InputConstants.KEY_NUMPADENTER, EnumKeyConflictContext.DRIVEABLE, CATEGORY_DRIVEABLES);
    private static final KeyMapping doorKey = key("driveable.door", InputConstants.KEY_K, EnumKeyConflictContext.DRIVEABLE, CATEGORY_DRIVEABLES);
    private static final KeyMapping engineKey = key("driveable.engine", InputConstants.KEY_SEMICOLON, EnumKeyConflictContext.DRIVEABLE, CATEGORY_DRIVEABLES);
    private static final KeyMapping repairKey = key("driveable.repair", InputConstants.KEY_I, EnumKeyConflictContext.DRIVEABLE, CATEGORY_DRIVEABLES);
    private static final KeyMapping flareKey = key("driveable.flare", InputConstants.KEY_X, EnumKeyConflictContext.DRIVEABLE, CATEGORY_DRIVEABLES);
    // Labjac missile control: a TPV drone fired from a seat speeds up, brakes and drops its submunition on taps of these.
    private static final KeyMapping missileUpKey = key("driveable.missile_up", InputConstants.KEY_UP, EnumKeyConflictContext.DRIVEABLE, CATEGORY_DRIVEABLES);
    private static final KeyMapping missileDownKey = key("driveable.missile_down", InputConstants.KEY_DOWN, EnumKeyConflictContext.DRIVEABLE, CATEGORY_DRIVEABLES);
    private static final KeyMapping missileLeftKey = key("driveable.missile_left", InputConstants.KEY_LEFT, EnumKeyConflictContext.DRIVEABLE, CATEGORY_DRIVEABLES);
    private static final KeyMapping missileRightKey = key("driveable.missile_right", InputConstants.KEY_RIGHT, EnumKeyConflictContext.DRIVEABLE, CATEGORY_DRIVEABLES);

    // Ground vehicles and mechas. These default to the vanilla movement keys so
    // driving is unchanged, but they are explicit binds so the controls screen
    // shows what a tank or a mecha actually answers to.
    private static final KeyMapping driveForwardKey = key("vehicle.forward", InputConstants.KEY_W, EnumKeyConflictContext.GROUND_DRIVEABLE, CATEGORY_VEHICLES);
    private static final KeyMapping driveBackwardKey = key("vehicle.backward", InputConstants.KEY_S, EnumKeyConflictContext.GROUND_DRIVEABLE, CATEGORY_VEHICLES);
    private static final KeyMapping steerLeftKey = key("vehicle.left", InputConstants.KEY_A, EnumKeyConflictContext.GROUND_DRIVEABLE, CATEGORY_VEHICLES);
    private static final KeyMapping steerRightKey = key("vehicle.right", InputConstants.KEY_D, EnumKeyConflictContext.GROUND_DRIVEABLE, CATEGORY_VEHICLES);
    private static final KeyMapping brakeKey = key("vehicle.brake", InputConstants.KEY_SPACE, EnumKeyConflictContext.GROUND_DRIVEABLE, CATEGORY_VEHICLES);
    private static final KeyMapping decreaseVehicleThrottleKey = key("vehicle.throttle_decrease", InputConstants.KEY_Q, EnumKeyConflictContext.VEHICLE, CATEGORY_VEHICLES);
    private static final KeyMapping increaseVehicleThrottleKey = key("vehicle.throttle_increase", InputConstants.KEY_E, EnumKeyConflictContext.VEHICLE, CATEGORY_VEHICLES);
    private static final KeyMapping turretStabilizerKey = key("vehicle.turret_stabilizer", InputConstants.KEY_O, EnumKeyConflictContext.VEHICLE, CATEGORY_VEHICLES);
    private static final KeyMapping diveKey = key("vehicle.dive", InputConstants.KEY_V, EnumKeyConflictContext.VEHICLE, CATEGORY_VEHICLES);
    private static final KeyMapping surfaceKey = key("vehicle.surface", InputConstants.KEY_G, EnumKeyConflictContext.VEHICLE, CATEGORY_VEHICLES);
    private static final KeyMapping boostKey = key("vehicle.boost", InputConstants.KEY_LALT, EnumKeyConflictContext.VEHICLE, CATEGORY_VEHICLES);
    // M docks an aircraft; in a ground vehicle it puts the troops out. Neither context is live with the other.
    private static final KeyMapping deployTroopsKey = key("vehicle.deploy_troops", InputConstants.KEY_M, EnumKeyConflictContext.VEHICLE, CATEGORY_VEHICLES);
    private static final KeyMapping hitchKey = key("vehicle.hitch", InputConstants.KEY_J, EnumKeyConflictContext.VEHICLE, CATEGORY_VEHICLES);
    private static final KeyMapping recallTroopsKey = key("vehicle.recall_troops", InputConstants.KEY_COMMA, EnumKeyConflictContext.VEHICLE, CATEGORY_VEHICLES);
    private static final KeyMapping vehicleZoomKey = mouseKey("vehicle.zoom", GLFW.GLFW_MOUSE_BUTTON_MIDDLE, EnumKeyConflictContext.DRIVEABLE, CATEGORY_DRIVEABLES);
    private static final KeyMapping cycleSightKey = key("driveable.cycle_sight", InputConstants.KEY_B, EnumKeyConflictContext.DRIVEABLE, CATEGORY_DRIVEABLES);
    private static final KeyMapping rangefinderKey = key("driveable.rangefinder", InputConstants.KEY_Y, EnumKeyConflictContext.DRIVEABLE, CATEGORY_DRIVEABLES);
    private static final KeyMapping resetRangeKey = key("driveable.reset_range", InputConstants.KEY_H, EnumKeyConflictContext.DRIVEABLE, CATEGORY_DRIVEABLES);
    private static final KeyMapping opticsEditorKey = key("driveable.optics_editor", InputConstants.KEY_F8, EnumKeyConflictContext.DRIVEABLE, CATEGORY_DRIVEABLES);
    private static final KeyMapping radarKey = key("driveable.radar", InputConstants.KEY_F7, EnumKeyConflictContext.DRIVEABLE, CATEGORY_DRIVEABLES);
    private static final KeyMapping extendedHudKey = key("driveable.extended_hud", InputConstants.KEY_F9, EnumKeyConflictContext.DRIVEABLE, CATEGORY_DRIVEABLES);
    private static final KeyMapping shellCameraKey = key("driveable.shell_camera", InputConstants.KEY_F6, EnumKeyConflictContext.DRIVEABLE, CATEGORY_DRIVEABLES);

    // Central gun control. These share F and P with vanilla actions, which only driveables that have it take over.
    private static final KeyMapping fireEmptyGunsKey = key("driveable.fire_empty_guns", InputConstants.KEY_F, EnumKeyConflictContext.DRIVEABLE, CATEGORY_DRIVEABLES);
    private static final KeyMapping lockPassengersKey = key("driveable.lock_passengers", InputConstants.KEY_P, EnumKeyConflictContext.DRIVEABLE, CATEGORY_DRIVEABLES);

    // Planes and helicopters. Aircraft fly on their own binds rather than the
    // vanilla movement keys, so the flight axes can be rebound without changing
    // how a player walks or drives.
    private static final KeyMapping pitchDownKey = key("plane.pitch_down", InputConstants.KEY_W, EnumKeyConflictContext.PLANE, CATEGORY_PLANES);
    private static final KeyMapping pitchUpKey = key("plane.pitch_up", InputConstants.KEY_S, EnumKeyConflictContext.PLANE, CATEGORY_PLANES);
    private static final KeyMapping yawLeftKey = key("plane.yaw_left", InputConstants.KEY_Q, EnumKeyConflictContext.PLANE, CATEGORY_PLANES);
    private static final KeyMapping yawRightKey = key("plane.yaw_right", InputConstants.KEY_E, EnumKeyConflictContext.PLANE, CATEGORY_PLANES);
    private static final KeyMapping rollLeftKey = key("plane.roll_left", InputConstants.KEY_A, EnumKeyConflictContext.PLANE, CATEGORY_PLANES);
    private static final KeyMapping rollRightKey = key("plane.roll_right", InputConstants.KEY_D, EnumKeyConflictContext.PLANE, CATEGORY_PLANES);
    private static final KeyMapping throttleUpKey = key("plane.throttle_up", InputConstants.KEY_SPACE, EnumKeyConflictContext.PLANE, CATEGORY_PLANES);
    private static final KeyMapping throttleDownKey = key("plane.throttle_down", InputConstants.KEY_LCONTROL, EnumKeyConflictContext.PLANE, CATEGORY_PLANES);
    private static final KeyMapping controlModeKey = key("plane.control_mode", InputConstants.KEY_C, EnumKeyConflictContext.PLANE, CATEGORY_PLANES);
    private static final KeyMapping gearKey = key("plane.gear", InputConstants.KEY_G, EnumKeyConflictContext.PLANE, CATEGORY_PLANES);
    private static final KeyMapping airBrakeKey = key("plane.air_brake", InputConstants.KEY_V, EnumKeyConflictContext.PLANE, CATEGORY_PLANES);
    private static final KeyMapping afterburnerKey = key("plane.afterburner", InputConstants.KEY_LALT, EnumKeyConflictContext.PLANE, CATEGORY_PLANES);
    private static final KeyMapping modeKey = key("plane.mode", InputConstants.KEY_J, EnumKeyConflictContext.PLANE, CATEGORY_PLANES);
    // L opens the advancements, which only an aircraft that can hover takes over.
    private static final KeyMapping hoverKey = key("plane.hover", InputConstants.KEY_L, EnumKeyConflictContext.PLANE, CATEGORY_PLANES);
    // N changes how a gun is held, which only an aircraft with an autopilot takes over.
    private static final KeyMapping autopilotKey = key("plane.autopilot", InputConstants.KEY_N, EnumKeyConflictContext.PLANE, CATEGORY_PLANES);
    private static final KeyMapping crashPreventionKey = key("plane.crash_prevention", InputConstants.KEY_O, EnumKeyConflictContext.PLANE, CATEGORY_PLANES);
    // M looks at a handheld gun on foot, which checkKeys never reads at the controls.
    private static final KeyMapping dockKey = key("plane.dock", InputConstants.KEY_M, EnumKeyConflictContext.PLANE, CATEGORY_PLANES);
    private static final KeyMapping driveablePlayerInventoryKey = key("driveable.player_inventory", InputConstants.KEY_Z, EnumKeyConflictContext.DRIVEABLE, CATEGORY_DRIVEABLES);

    /**
     * General binds that checkKeys only reads on foot, behind the gun branch.
     * Mounting a driveable takes the other branch, so these can share a key with
     * a driveable bind without either losing anything.
     */
    private static final List<KeyMapping> ON_FOOT_BINDS = List.of(reloadKey, fireModeKey, lookAtGunKey, preferredAmmoKey, secondaryModeKey, toggleKey, increaseZoomKey, decreaseZoomKey, proneKey, companionKey);

    private static final List<KeyMapping> DRIVEABLE_BINDS = List.of(driveableInventoryKey, driveablePlayerInventoryKey, primaryKey, primaryAlternativeKey, secondaryKey, secondaryAlternativeKey,
        changeSeatKey, doorKey, engineKey, flareKey, repairKey, vehicleZoomKey, cycleSightKey, rangefinderKey, resetRangeKey, opticsEditorKey, radarKey, extendedHudKey, shellCameraKey);
    /** Binds that claim their key while the player is at the controls of an aircraft. */
    private static final List<KeyMapping> AIRCRAFT_BINDS = List.of(pitchDownKey, pitchUpKey, yawLeftKey, yawRightKey, rollLeftKey, rollRightKey, throttleUpKey, throttleDownKey, controlModeKey,
        gearKey, airBrakeKey, afterburnerKey, modeKey, dockKey, driveableInventoryKey, primaryKey, primaryAlternativeKey, secondaryKey, secondaryAlternativeKey, changeSeatKey, doorKey, engineKey, flareKey, repairKey,
        driveablePlayerInventoryKey, vehicleZoomKey, cycleSightKey, rangefinderKey, resetRangeKey, opticsEditorKey, radarKey, extendedHudKey, shellCameraKey);
    /** Binds that claim their key while the player is at the controls of anything else. */
    private static final List<KeyMapping> GROUND_BINDS = List.of(driveForwardKey, driveBackwardKey, steerLeftKey, steerRightKey, brakeKey, driveableInventoryKey, primaryKey, primaryAlternativeKey,
        secondaryKey, secondaryAlternativeKey, changeSeatKey, doorKey, flareKey, repairKey, driveablePlayerInventoryKey, vehicleZoomKey, cycleSightKey, rangefinderKey, resetRangeKey, opticsEditorKey,
        radarKey, extendedHudKey, shellCameraKey);
    /** Ground binds plus the persistent throttle lever that only vehicles answer. */
    private static final List<KeyMapping> VEHICLE_BINDS = List.of(driveForwardKey, driveBackwardKey, steerLeftKey, steerRightKey, brakeKey, decreaseVehicleThrottleKey, increaseVehicleThrottleKey,
        vehicleZoomKey, cycleSightKey, rangefinderKey, resetRangeKey, opticsEditorKey, driveableInventoryKey, primaryKey, primaryAlternativeKey, secondaryKey, secondaryAlternativeKey, changeSeatKey,
        doorKey, engineKey, flareKey, repairKey, driveablePlayerInventoryKey, turretStabilizerKey, diveKey, surfaceKey, boostKey, hitchKey, deployTroopsKey, recallTroopsKey, radarKey, extendedHudKey, shellCameraKey);
    /** Binds that claim their key only in a driveable with central gun control. */
    private static final List<KeyMapping> CENTRAL_GUN_BINDS = List.of(fireEmptyGunsKey, lockPassengersKey);
    private static final List<KeyMapping> SHARED_GUN_BINDS = List.of(fireEmptyGunsKey);
    /** Binds that claim their key only in an aircraft that has an autopilot. */
    private static final List<KeyMapping> AUTOPILOT_BINDS = List.of(autopilotKey);
    /** Binds that claim their key only in an aircraft that pulls up by itself. */
    private static final List<KeyMapping> CRASH_PREVENTION_BINDS = List.of(crashPreventionKey);
    /** Ticks after which a press of the autopilot key counts as held. */
    private static final int AUTOPILOT_HOLD_TICKS = 10;
    /** Binds that claim their key only in an aircraft that can hover. */
    private static final List<KeyMapping> HOVER_BINDS = List.of(hoverKey);
    /**
     * Binds read with consumeClick. Forge gates isDown on the conflict context
     * but not consumeClick, so a press made outside the context stays queued and
     * would fire the moment the player mounts. These are drained instead.
     */
    private static final List<KeyMapping> CLICK_BINDS = List.of(driveableInventoryKey, changeSeatKey, doorKey, engineKey, flareKey, repairKey, controlModeKey, gearKey, airBrakeKey, afterburnerKey, boostKey, modeKey, hoverKey, autopilotKey, crashPreventionKey, dockKey, hitchKey,
        driveablePlayerInventoryKey, vehicleZoomKey, cycleSightKey, rangefinderKey, resetRangeKey, opticsEditorKey, turretStabilizerKey, radarKey, extendedHudKey, shellCameraKey, lockPassengersKey);

    private static final int[] LEGACY_KEYS = {0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 18, 34};

    private static int lastControlEntityId = -1;
    private static int lastInputMask;
    private static int inputSequence;
    private static int ticksSinceInputPacket = INPUT_KEEPALIVE_TICKS;
    private static float lastAimYaw;
    private static float lastAimPitch;
    private static float lastFlightPitch;
    private static float lastFlightRoll;
    private static boolean lastMouseControl;
    private static boolean wasSneaking;
    /** Whether the troop keys were down last tick, so the server hears of each press and release once. */
    private static boolean wasDeployingTroops;
    private static boolean wasRecallingTroops;
    /** Whether the key that fires the empty gun seats was down last tick at the controls. */
    private static boolean wasFiringEmptyGuns;
    /** Ticks the autopilot key has been down since it was pressed, or negative once that press has been dealt with. */
    private static int autopilotKeyTicks = -1;
    private static boolean wasAutopilotActive;
    private static List<KeyMapping> claimableVanillaActions;

    /** The key currently bound to open and close driveable doors, as shown on the HUD. */
    public static Component getDoorKeyName()
    {
        return doorKey.getTranslatedKeyMessage();
    }

    /** The key currently bound to switch a driveable's radar between active and passive, as shown on the HUD. */
    public static Component getRadarKeyName()
    {
        return radarKey.getTranslatedKeyMessage();
    }

    /** The key currently bound to switch between the short and the extended readout, as shown on the HUD. */
    public static Component getExtendedHudKeyName()
    {
        return extendedHudKey.getTranslatedKeyMessage();
    }

    /** The key currently bound to start a repair, as shown on the HUD. */
    public static Component getRepairKeyName()
    {
        return repairKey.getTranslatedKeyMessage();
    }

    public static Component getModeKeyName()
    {
        return modeKey.getTranslatedKeyMessage();
    }

    /** The key currently bound to start and end hovering, as shown on the HUD. */
    public static Component getHoverKeyName()
    {
        return hoverKey.getTranslatedKeyMessage();
    }

    /** The key currently bound to the crash prevention, as shown on the HUD. */
    public static Component getCrashPreventionKeyName()
    {
        return crashPreventionKey.getTranslatedKeyMessage();
    }

    /** The key currently bound to the autopilot, as shown on the HUD. */
    public static Component getAutopilotKeyName()
    {
        return autopilotKey.getTranslatedKeyMessage();
    }

    /** The key with which the driver fires the guns of empty seats and the shared guns. */
    public static Component getFireSeatGunsKeyName()
    {
        return fireEmptyGunsKey.getTranslatedKeyMessage();
    }

    /** The current ammunition-switch binding, including whether it is unbound. */
    public static Component getPreferredAmmoKeyName()
    {
        return preferredAmmoKey.getTranslatedKeyMessage();
    }

    /** Whether a key pressed in a screen is the one that opens the Teams command centre, which closes it again. */
    public static boolean isCommandCentreKey(int keyCode, int scanCode)
    {
        return commandCentreKey.matches(keyCode, scanCode);
    }

    /** Whether a key pressed in a screen is the one that opens the Teams menu, which closes it again. */
    public static boolean isTeamsMenuKey(int keyCode, int scanCode)
    {
        return teamsMenuKey.matches(keyCode, scanCode);
    }

    /** Whether a key pressed in a screen is the one that opens the species selection, which closes it again. */
    public static boolean isSpeciesKey(int keyCode, int scanCode)
    {
        return speciesKey.matches(keyCode, scanCode);
    }

    /** Whether a key pressed in a screen is the one that opens the handbook, which closes it again. */
    public static boolean isHandbookKey(int keyCode, int scanCode)
    {
        return handbookKey.matches(keyCode, scanCode);
    }

    /** The key bound to the Teams command centre, as the controls screen names it. */
    public static Component commandCentreKeyName()
    {
        return commandCentreKey.getTranslatedKeyMessage();
    }

    /** Current bindings and localized action names for the compact Teams HUD. */
    public static List<Component> teamsControlHints()
    {
        return java.util.stream.Stream.of(teamsScoresKey, teamsClassKey, teamsMenuKey).filter(key -> !key.isUnbound())
            .map(key -> (Component) Component.empty().append(key.getTranslatedKeyMessage()).append(": ").append(Component.translatable(key.getName()))).toList();
    }

    public static void registerKeys(Consumer<KeyMapping> register)
    {
        register.accept(reloadKey);
        register.accept(fireModeKey);
        register.accept(lookAtGunKey);
        register.accept(preferredAmmoKey);
        register.accept(secondaryModeKey);
        register.accept(toggleKey);
        register.accept(increaseZoomKey);
        register.accept(decreaseZoomKey);
        register.accept(debugKey);
        register.accept(teamsMenuKey);
        register.accept(speciesKey);
        register.accept(teamsScoresKey);
        register.accept(teamsClassKey);
        register.accept(teamsEditorKey);
        register.accept(commandCentreKey);
        register.accept(handbookKey);
        register.accept(toggleAimPoseKey);
        register.accept(proneKey);
        register.accept(companionKey);
        AbilityKeys.register(register);
        register.accept(driveableInventoryKey);
        register.accept(primaryKey);
        register.accept(primaryAlternativeKey);
        register.accept(secondaryKey);
        register.accept(secondaryAlternativeKey);
        register.accept(changeSeatKey);
        register.accept(doorKey);
        register.accept(engineKey);
        register.accept(flareKey);
        register.accept(missileUpKey);
        register.accept(missileDownKey);
        register.accept(missileLeftKey);
        register.accept(missileRightKey);
        register.accept(repairKey);
        register.accept(driveForwardKey);
        register.accept(driveBackwardKey);
        register.accept(steerLeftKey);
        register.accept(steerRightKey);
        register.accept(brakeKey);
        register.accept(decreaseVehicleThrottleKey);
        register.accept(increaseVehicleThrottleKey);
        register.accept(turretStabilizerKey);
        register.accept(diveKey);
        register.accept(surfaceKey);
        register.accept(boostKey);
        register.accept(hitchKey);
        register.accept(deployTroopsKey);
        register.accept(recallTroopsKey);
        register.accept(vehicleZoomKey);
        register.accept(cycleSightKey);
        register.accept(rangefinderKey);
        register.accept(resetRangeKey);
        register.accept(opticsEditorKey);
        register.accept(radarKey);
        register.accept(extendedHudKey);
        register.accept(shellCameraKey);
        register.accept(fireEmptyGunsKey);
        register.accept(lockPassengersKey);
        register.accept(pitchDownKey);
        register.accept(pitchUpKey);
        register.accept(yawLeftKey);
        register.accept(yawRightKey);
        register.accept(rollLeftKey);
        register.accept(rollRightKey);
        register.accept(throttleUpKey);
        register.accept(throttleDownKey);
        register.accept(controlModeKey);
        register.accept(dockKey);
        register.accept(gearKey);
        register.accept(airBrakeKey);
        register.accept(afterburnerKey);
        register.accept(modeKey);
        register.accept(hoverKey);
        register.accept(autopilotKey);
        register.accept(crashPreventionKey);
        register.accept(driveablePlayerInventoryKey);
    }

    /**
     * Gives the player's own inventory a way back while controlling any
     * driveable, since its controls take over the vanilla key. Mirrors what
     * {@code Minecraft.handleKeybinds} does, because that is exactly the
     * handling claimConflictingVanillaKeys suppresses. The other claimed
     * actions get no stand-in: none of them is worth a key while driving.
     */
    private static void handleDriveableShortcuts(Minecraft mc, LocalPlayer player)
    {
        while (driveablePlayerInventoryKey.consumeClick())
        {
            if (mc.gameMode != null && mc.gameMode.isServerControlledInventory())
            {
                player.sendOpenInventory();
            }
            else
            {
                mc.getTutorial().onOpenInventory();
                mc.setScreen(new InventoryScreen(player));
            }
        }
    }

    /** True for a bind that this router stops reading as soon as the player mounts. */
    public static boolean isOnFootOnly(KeyMapping mapping)
    {
        return ON_FOOT_BINDS.contains(mapping) || AbilityKeys.isOnFootOnly(mapping);
    }

    /**
     * Reports the keys the local player commands their drone munitions with while one of theirs flies: taps of the missile control keys
     * for a TPV drone, and, read straight from the keyboard as the fork did, the movement keys and the mode key for a rotorcraft drone.
     */
    private static void updateDroneMunitionControls(Minecraft mc, boolean noScreen)
    {
        int up = consumeClicks(missileUpKey);
        int down = consumeClicks(missileDownKey);
        int left = consumeClicks(missileLeftKey);
        int right = consumeClicks(missileRightKey);
        if (!DroneMunitionClient.isFlyingOne(mc))
            return;
        int held = 0;
        if (noScreen)
        {
            held |= isRawKeyDown(mc, mc.options.keyUp) ? DroneMunitionControls.CLIMB : 0;
            held |= isRawKeyDown(mc, mc.options.keyDown) ? DroneMunitionControls.SINK : 0;
            held |= isRawKeyDown(mc, mc.options.keyLeft) ? DroneMunitionControls.YAW_LEFT : 0;
            held |= isRawKeyDown(mc, mc.options.keyRight) ? DroneMunitionControls.YAW_RIGHT : 0;
            held |= isRawKeyDown(mc, modeKey) ? DroneMunitionControls.HOVER : 0;
        }
        DroneMunitionClient.report(held, up, down, right, left);
    }

    private static int consumeClicks(KeyMapping key)
    {
        int clicks = 0;
        while (key.consumeClick())
            clicks++;
        return clicks;
    }

    /** Whether the keyboard key a bind is set to is down, whatever context the bind is in. */
    private static boolean isRawKeyDown(Minecraft mc, KeyMapping key)
    {
        InputConstants.Key bound = key.getKey();
        return bound.getType() == InputConstants.Type.KEYSYM && bound.getValue() != InputConstants.UNKNOWN.getValue() && InputConstants.isKeyDown(mc.getWindow().getWindow(), bound.getValue());
    }

    /**
     * Drops presses queued by binds that are not live for the driveable the
     * player is on right now, so tapping a plane key on foot does not fire the
     * moment they climb in.
     */
    private static void discardInactiveClicks()
    {
        for (KeyMapping bind : CLICK_BINDS)
        {
            if (!bind.isConflictContextAndModifierActive())
            {
                while (bind.consumeClick())
                {
                    /* never applied, so never queued */ }
            }
        }
    }

    /**
     * Claims keys shared with vanilla before {@code Minecraft.handleKeybinds}
     * gets to consume them. Drop and player inventory are always reserved while
     * driving, freeing Q and E for every driveable control scheme; the other
     * actions are claimed only when a live driveable bind uses their key.
     */
    public static void claimConflictingVanillaKeys()
    {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.screen != null)
            return;

        Driveable driveable = resolveDriveable(player);
        Entity mount = player.getVehicle();
        // Only the seat that actually steers loses the vanilla actions. In an
        // aircraft this can be the first passenger while the pilot seat is empty.
        boolean driving = driveable != null && (mount instanceof Seat seat ? driveable.isMovementController(seat) : mount instanceof Driveable);
        if (!driving)
            return;

        List<KeyMapping> surfaceBinds = driveable instanceof Vehicle ? VEHICLE_BINDS : GROUND_BINDS;
        List<KeyMapping> claimed = driveable instanceof Plane ? AIRCRAFT_BINDS : surfaceBinds;
        for (KeyMapping vanilla : claimableVanillaActions())
        {
            boolean alwaysReserved = vanilla == mc.options.keyInventory || vanilla == mc.options.keyDrop;
            if (vanilla.isUnbound() || !alwaysReserved && !isClaimedBy(vanilla, claimed) && !isClaimedByGunControl(vanilla, driveable) && !isClaimedByHover(vanilla, driveable))
                continue;
            // consumeClick drains one queued press at a time; the hotbar
            // activators are read as a held key instead, so clear that too.
            while (vanilla.consumeClick())
            {
                /* claimed by the driveable bind */ }
            vanilla.setDown(false);
        }
    }

    /**
     * Takes the keys that hover an aircraft or start its autopilot from the actions other mods have on them, before those mods hear
     * of the press. Vanilla actions on them are claimed by {@link #claimConflictingVanillaKeys()}.
     */
    public static void claimKeysOfOtherMods(int key, int scanCode)
    {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.screen != null || !hoverKey.matches(key, scanCode) && !autopilotKey.matches(key, scanCode)
            || !(player.getVehicle() instanceof Seat seat) || !(seat.getDriveable() instanceof Plane plane) || !plane.isMovementController(seat))
            return;
        for (KeyMapping other : mc.options.keyMappings)
        {
            if (!other.matches(key, scanCode) || KeyConflictFilter.isOurs(other) || !isClaimedByHover(other, plane))
                continue;
            while (other.consumeClick())
            {
                /* claimed by the bind of the aircraft */ }
            other.setDown(false);
        }
    }

    /**
     * Vanilla actions that a live driveable bind takes over. Everything here is
     * switched off while the player is at the controls, which is also why the
     * controls screen has nothing left to warn about for these keys.
     */
    private static List<KeyMapping> claimableVanillaActions()
    {
        if (claimableVanillaActions == null)
        {
            Options options = Minecraft.getInstance().options;
            claimableVanillaActions = List.of(options.keyInventory, options.keyDrop, options.keySwapOffhand, options.keyAdvancements, options.keySocialInteractions, options.keySaveHotbarActivator,
                options.keyLoadHotbarActivator);
        }
        return claimableVanillaActions;
    }

    /** True for a vanilla action a driveable bind is allowed to take over. */
    public static boolean isClaimableVanillaAction(KeyMapping mapping)
    {
        return claimableVanillaActions().contains(mapping);
    }

    private static boolean isClaimedByGunControl(KeyMapping vanilla, Driveable driveable)
    {
        if (driveable.hasCentralGunControl())
            return isClaimedBy(vanilla, CENTRAL_GUN_BINDS);
        return driveable.hasDriverFiredSeatGuns() && isClaimedBy(vanilla, SHARED_GUN_BINDS);
    }

    private static boolean isClaimedByHover(KeyMapping vanilla, Driveable driveable)
    {
        return driveable instanceof Plane plane && (plane.canHover() && isClaimedBy(vanilla, HOVER_BINDS) || plane.hasAutopilot() && isClaimedBy(vanilla, AUTOPILOT_BINDS)
            || plane.hasCrashPrevention() && isClaimedBy(vanilla, CRASH_PREVENTION_BINDS));
    }

    /** Whether these are the two binds that share a key but are never read in the same place. */
    static boolean areAutopilotAndAimPose(KeyMapping one, KeyMapping other)
    {
        return one == autopilotKey && other == toggleAimPoseKey || one == toggleAimPoseKey && other == autopilotKey;
    }

    /** @return the aircraft with an autopilot whose flight controls the player has, or null */
    @Nullable
    private static Plane autopilotAircraft(@Nullable LocalPlayer player)
    {
        return player != null && player.getVehicle() instanceof Seat seat && seat.getDriveable() instanceof Plane plane && plane.isMovementController(seat) && plane.hasAutopilot() ? plane : null;
    }

    private static boolean autopilotClaimsAimPoseKey(@Nullable LocalPlayer player)
    {
        return autopilotAircraft(player) != null && toggleAimPoseKey.getKey().equals(autopilotKey.getKey());
    }

    private static void updateCrashPreventionKey(@Nullable LocalPlayer player, boolean noScreen)
    {
        boolean pressed = consumeClicks(crashPreventionKey) > 0;
        if (pressed && noScreen && player != null && player.getVehicle() instanceof Seat seat && seat.getDriveable() instanceof Plane plane && plane.isMovementController(seat)
            && plane.hasCrashPrevention())
            PacketHandler.sendToServer(new PacketCrashPrevention());
    }

    /** Tells the server of the autopilot key once it is known whether it was pressed or held. Ending the autopilot does not wait for that. */
    private static void updateAutopilotKey(@Nullable LocalPlayer player, boolean noScreen)
    {
        Plane plane = autopilotAircraft(player);
        boolean pressed = consumeClicks(autopilotKey) > 0;
        boolean active = plane != null && plane.isAutopilotActive();
        // The stick of mouse flight starts from its centre when the pilot takes over again.
        if (active != wasAutopilotActive)
            MouseInputHandler.resetFlightControls();
        wasAutopilotActive = active;
        if (plane == null || !noScreen)
        {
            autopilotKeyTicks = -1;
            return;
        }
        if (pressed)
            autopilotKeyTicks = 0;
        if (autopilotKeyTicks < 0)
            return;
        boolean held = ++autopilotKeyTicks > AUTOPILOT_HOLD_TICKS;
        if (!active && !held && autopilotKey.isDown())
            return;
        autopilotKeyTicks = -1;
        PacketHandler.sendToServer(new PacketAutopilot(held));
    }

    private static boolean isClaimedBy(KeyMapping vanilla, List<KeyMapping> claimed)
    {
        for (KeyMapping bind : claimed)
        {
            // Compare the bound key directly. KeyMapping.same answers a
            // different question (should the options screen call this a
            // conflict) and is filtered by KeyMappingConflictMixin.
            if (!bind.isUnbound() && vanilla.getKey().equals(bind.getKey()))
                return true;
        }
        return false;
    }

    private static boolean repairClaimsScoreKey()
    {
        LocalPlayer player = Minecraft.getInstance().player;
        return player != null && player.getVehicle() instanceof Seat && teamsScoresKey.getKey().equals(repairKey.getKey());
    }

    /** The radar shares its default key with the command centre. Aboard a driveable that has one the key belongs to it. */
    private static boolean radarClaimsCommandCentreKey(@Nullable LocalPlayer player)
    {
        Driveable driveable = player == null || resolveControllable(player) == null ? null : resolveDriveable(player);
        return driveable != null && driveable.hasRadar() && commandCentreKey.getKey().equals(radarKey.getKey());
    }

    /** The rangefinder's reset shares its default key with the handbook. The key belongs to it while a sight shows a range. */
    private static boolean rangeClaimsHandbookKey(@Nullable LocalPlayer player)
    {
        return player != null && resolveControllable(player) != null && VehicleOpticsHud.showsRange() && handbookKey.getKey().equals(resetRangeKey.getKey());
    }

    public static void checkKeys()
    {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        boolean noScreen = mc.screen == null;

        discardInactiveClicks();
        updateDroneMunitionControls(mc, noScreen);
        updateAutopilotKey(player, noScreen);
        updateCrashPreventionKey(player, noScreen);
        ProneClient.checkKey(proneKey, player, noScreen);
        AbilityKeys.check(mc, player != null && resolveControllable(player) == null);
        if (player != null && resolveControllable(player) != null)
        {
            updateDriveableControls(mc, player, noScreen);
        }
        else
        {
            resetDriveableInputState();
            if (noScreen && player != null && companionKey.consumeClick())
                PacketHandler.sendToServer(new PacketCompanionCall());
            if (isGunContext() && noScreen)
            {
                if (reloadKey.consumeClick())
                {
                    doReload();
                    return;
                }
                if (fireModeKey.consumeClick())
                {
                    doSwitchFireMode();
                    return;
                }
                if (preferredAmmoKey.consumeClick())
                {
                    doOpenPreferredAmmoScreen();
                    return;
                }
                if (secondaryModeKey.consumeClick())
                {
                    doToggleSecondaryMode();
                    return;
                }
                if (toggleKey.consumeClick())
                {
                    doToggle();
                    return;
                }
                if (increaseZoomKey.consumeClick())
                {
                    doChangeVariableZoom(true);
                    return;
                }
                if (decreaseZoomKey.consumeClick())
                {
                    doChangeVariableZoom(false);
                    return;
                }
                if (lookAtGunKey.consumeClick())
                    doLookAtGun();
            }
        }

        if (noScreen && debugKey.consumeClick())
        {
            if (ModClient.isDebug())
            {
                ModClient.setDebug(false);
                PacketHandler.sendToServer(new PacketRequestDebug(false));
            }
            else
                PacketHandler.sendToServer(new PacketRequestDebug(true));
        }

        if (noScreen && teamsMenuKey.consumeClick())
            mc.setScreen(new TeamsMenuScreen());
        if (noScreen && speciesKey.consumeClick())
            PacketHandler.sendToServer(PacketSpeciesRequest.open());
        if (noScreen && teamsScoresKey.consumeClick() && !repairClaimsScoreKey())
            PacketHandler.sendToServer(PacketTeamsAction.openScoreboard());
        if (noScreen && teamsClassKey.consumeClick())
            PacketHandler.sendToServer(PacketTeamsAction.openClassMenu());
        if (noScreen && teamsEditorKey.consumeClick())
            PacketHandler.sendToServer(com.flansmodultimate.network.server.teams.PacketEditorAction.open());
        if (noScreen && commandCentreKey.consumeClick() && !radarClaimsCommandCentreKey(player))
            PacketHandler.sendToServer(com.flansmodultimate.network.server.teams.PacketCommandCentreAction.open());
        if (noScreen && handbookKey.consumeClick() && !rangeClaimsHandbookKey(player))
            mc.setScreen(new HandbookScreen(null));
        if (noScreen && toggleAimPoseKey.consumeClick() && !autopilotClaimsAimPoseKey(player))
            AimPoseClient.toggle();
    }

    private static void updateDriveableControls(Minecraft mc, LocalPlayer player, boolean acceptInput)
    {
        IControllable controllable = resolveControllable(player);
        Driveable driveable = resolveDriveable(player);
        // A remote drone is flown from its empty driver seat, as if the player sat in it.
        Entity mount = player.getVehicle() == null && driveable != null ? driveable.getDriverSeat() : player.getVehicle();
        if (mount == null || controllable == null || driveable == null)
        {
            resetDriveableInputState();
            return;
        }

        updateCentralGunOrders(driveable, mount instanceof Seat seat && seat.isDriverSeat(), acceptInput);

        int mask = 0;
        int edgeMask = 0;
        boolean aircraft = driveable instanceof Plane;
        if (acceptInput)
        {
            handleDriveableShortcuts(mc, player);
            if (aircraft)
            {
                // The flight axes are their own binds. FORWARD and BACKWARD
                // still mean throttle to the server; only the keys behind them
                // moved, off the stick and onto the throttle hand.
                if (throttleUpKey.isDown())
                    mask |= DriveableInput.FORWARD;
                if (throttleDownKey.isDown())
                    mask |= DriveableInput.BACKWARD;
                if (yawLeftKey.isDown())
                    mask |= DriveableInput.LEFT;
                if (yawRightKey.isDown())
                    mask |= DriveableInput.RIGHT;
                if (pitchUpKey.isDown())
                    mask |= DriveableInput.ASCEND;
                if (pitchDownKey.isDown())
                    mask |= DriveableInput.DESCEND;
                if (rollLeftKey.isDown())
                    mask |= DriveableInput.ROLL_LEFT;
                if (rollRightKey.isDown())
                    mask |= DriveableInput.ROLL_RIGHT;
            }
            else
            {
                // A vehicle reads these as throttle, steering and brake; a mecha
                // reads the same flags as walking, strafing and jumping.
                if (driveForwardKey.isDown())
                    mask |= DriveableInput.FORWARD;
                if (driveBackwardKey.isDown())
                    mask |= DriveableInput.BACKWARD;
                if (steerLeftKey.isDown())
                    mask |= DriveableInput.LEFT;
                if (steerRightKey.isDown())
                    mask |= DriveableInput.RIGHT;
                if (brakeKey.isDown())
                    mask |= DriveableInput.ASCEND;
                if (driveable instanceof Vehicle)
                {
                    if (diveKey.isDown())
                        mask |= DriveableInput.DESCEND;
                    if (surfaceKey.isDown())
                        mask |= DriveableInput.SURFACE;
                    // A vehicle that can strafe has its sideways thrusters on the keys of the throttle lever.
                    boolean strafes = driveable.getConfigType() instanceof VehicleType type && type.getHover() != null && type.getHover().strafeSpeed() > 0D;
                    if (increaseVehicleThrottleKey.isDown())
                        mask |= strafes ? DriveableInput.ROLL_RIGHT : DriveableInput.THROTTLE_INCREASE;
                    if (decreaseVehicleThrottleKey.isDown())
                        mask |= strafes ? DriveableInput.ROLL_LEFT : DriveableInput.THROTTLE_DECREASE;
                    if (driveable.getConfigType() != null && driveable.getConfigType().getTroopCapacity() > 0)
                        updateTroopOrders(deployTroopsKey.isDown(), recallTroopsKey.isDown());
                }
            }

            if (primaryKey.isDown() || primaryAlternativeKey.isDown())
                mask |= DriveableInput.PRIMARY_FIRE;
            if (secondaryKey.isDown() || secondaryAlternativeKey.isDown())
                mask |= DriveableInput.SECONDARY_FIRE;

            boolean sneaking = mc.options.keyShift.isDown();
            if (sneaking && !wasSneaking)
                edgeMask |= DriveableInput.EXIT;
            wasSneaking = sneaking;

            if (driveableInventoryKey.consumeClick())
                edgeMask |= DriveableInput.MENU;
            if (changeSeatKey.consumeClick())
                edgeMask |= DriveableInput.CHANGE_SEAT;
            // A remote drone's zoom key switches its feed to the thermal channel instead, as the fork's optics key does.
            if (vehicleZoomKey.consumeClick() && !RemoteDroneClient.toggleThermal(player))
                edgeMask |= DriveableInput.TOGGLE_SCOPE;
            if (cycleSightKey.consumeClick())
                edgeMask |= DriveableInput.CYCLE_SIGHT;
            if (rangefinderKey.consumeClick())
                VehicleOpticsHud.requestRange();
            if (resetRangeKey.consumeClick())
                VehicleOpticsHud.resetRange();
            if (opticsEditorKey.consumeClick())
                VehicleOpticsHud.openEditor();
            if (turretStabilizerKey.consumeClick() && mount instanceof Seat seat && (seat.supportsTurretStabilization() || seat.supportsHeliStabilization()))
            {
                String kind = seat.supportsTurretStabilization() ? "turret_stabilizer" : "sight_stabilizer";
                player.displayClientMessage(Component.translatable("gui.flansmodultimate." + kind + (seat.toggleTurretStabilizer() ? ".on" : ".off")), true);
            }
            if (gearKey.consumeClick())
                edgeMask |= DriveableInput.TOGGLE_GEAR;
            if (airBrakeKey.consumeClick())
                edgeMask |= DriveableInput.TOGGLE_AIR_BRAKE;
            if (afterburnerKey.consumeClick() || boostKey.consumeClick())
                edgeMask |= DriveableInput.TOGGLE_AFTERBURNER;
            if (doorKey.consumeClick())
                edgeMask |= DriveableInput.TOGGLE_DOOR;
            if (engineKey.consumeClick() && (driveable instanceof Vehicle || driveable instanceof Plane))
                edgeMask |= DriveableInput.TOGGLE_ENGINE;
            if (modeKey.consumeClick())
                edgeMask |= DriveableInput.TOGGLE_MODE;
            if (hoverKey.consumeClick() && driveable instanceof Plane plane && plane.canHover() && mount instanceof Seat pilotSeat && pilotSeat.isDriverSeat())
            {
                edgeMask |= DriveableInput.HOVER;
                MouseInputHandler.resetFlightControls();
            }
            if (dockKey.consumeClick() || hitchKey.consumeClick())
                edgeMask |= DriveableInput.DOCK;
            if (repairKey.consumeClick())
                edgeMask |= DriveableInput.REPAIR;
            if (extendedHudKey.consumeClick())
                ModClientConfig.toggleExtendedVehicleHud();
            if (radarKey.consumeClick() && driveable.hasRadar())
                edgeMask |= DriveableInput.TOGGLE_RADAR;
            if (shellCameraKey.consumeClick())
            {
                Boolean following = ModClient.toggleShellCamera(player);
                if (following != null)
                    player.displayClientMessage(Component.translatable(following ? "gui.flansmodultimate.shell_camera.on" : "gui.flansmodultimate.shell_camera.off"), true);
            }
            if (flareKey.consumeClick())
                edgeMask |= DriveableInput.FLARE;
            // The same key that picks a handheld gun's ammunition chambers the
            // next shell, bomb or missile while the player is at the controls.
            if (preferredAmmoKey.consumeClick())
                edgeMask |= DriveableInput.SWITCH_AMMO;
            if (controlModeKey.consumeClick())
                ModClient.tryToggleDriveableControlMode(player, driveable);
        }
        else
        {
            wasSneaking = false;
            for (KeyMapping key : List.of(vehicleZoomKey, cycleSightKey, rangefinderKey, resetRangeKey, opticsEditorKey))
                while (key.consumeClick())
                {
                    /* do not defer optics actions until a screen closes */ }
        }

        mask |= edgeMask;
        updateCompatibilityState(controllable, mask, edgeMask, player);

        float aimYaw;
        float aimPitch;
        if (mount instanceof Seat seat)
        {
            // A mecha consumes relative look into its torso. Send the resulting
            // world-space torso target so delayed retries remain idempotent.
            aimYaw = driveable instanceof Mecha ? Mth.wrapDegrees(driveable.getYaw() + seat.getRequestedAimYaw()) : seat.getRequestedAimYaw();
            aimPitch = seat.getRequestedAimPitch();
        }
        else
        {
            aimYaw = Mth.wrapDegrees(player.getYRot() - driveable.getYaw());
            aimPitch = player.getXRot();
        }

        boolean mouseControl = driveable instanceof Plane && ModClient.isMouseControlEnabled() && !(mount instanceof Seat opticSeat && opticSeat.isScoped());
        float flightPitch = mouseControl ? MouseInputHandler.getFlightPitchControl() : 0F;
        float flightRoll = mouseControl ? MouseInputHandler.getFlightRollControl() : 0F;

        boolean changedMount = driveable.getId() != lastControlEntityId;
        boolean changedMask = mask != lastInputMask;
        boolean changedAim = Math.abs(Mth.wrapDegrees(aimYaw - lastAimYaw)) >= AIM_CHANGE_EPSILON || Math.abs(aimPitch - lastAimPitch) >= AIM_CHANGE_EPSILON;
        boolean pendingAim = mount instanceof Seat seat && seat.isAimRequestPending(AIM_CHANGE_EPSILON);
        boolean changedFlightControl = Math.abs(flightPitch - lastFlightPitch) >= FLIGHT_CONTROL_EPSILON || Math.abs(flightRoll - lastFlightRoll) >= FLIGHT_CONTROL_EPSILON
            || mouseControl != lastMouseControl;
        boolean keepAlive = ++ticksSinceInputPacket >= INPUT_KEEPALIVE_TICKS;
        // A predicting driver simulates every tick, so every tick is one acknowledged input step.
        boolean predicting = mount instanceof Seat driverSeat && driverSeat.isDriverSeat() && driverSeat.getRiddenByEntity() == player && driveable.supportsClientPrediction()
            && ModClientConfig.get().predictDriveableMovement;

        if (predicting || changedMount || changedMask || changedAim || pendingAim || changedFlightControl || keepAlive)
        {
            Vec3 barrelPitchPivot = getActiveModelAimPivot(driveable, mount);
            if (mount instanceof Seat seat && !seat.isDriverSeat())
                driveable.setModelPassengerGunAimPivot(seat.getSeatIndex(), barrelPitchPivot);
            else
                driveable.setModelBarrelPitchPivot(barrelPitchPivot);
            PacketDriveableInput packet = mount instanceof Seat seat
                ? new PacketDriveableInput(seat, mask, aimYaw, aimPitch, flightPitch, flightRoll, mouseControl, barrelPitchPivot, ++inputSequence)
                : new PacketDriveableInput(driveable, mask, aimYaw, aimPitch, flightPitch, flightRoll, mouseControl, barrelPitchPivot, ++inputSequence);
            if (!(mount instanceof Seat seat && !seat.isDriverSeat()) && driveable.getConfigType() != null && ModelCache.getOrLoadTypeModel(driveable.getConfigType()) instanceof ModelVehicle model)
            {
                Vec3[] primary = model.getShootPointPitchPivots(driveable.getConfigType(), false);
                Vec3[] secondary = model.getShootPointPitchPivots(driveable.getConfigType(), true);
                driveable.setModelShootPointPitchPivots(false, primary);
                driveable.setModelShootPointPitchPivots(true, secondary);
                packet.withShootPointPitchPivots(primary, secondary);
            }
            PacketHandler.sendToServer(packet.withPrediction(predicting));
            if (predicting)
                driveable.submitPredictedInput(new DriveablePrediction.Frame(inputSequence, mask, flightPitch, flightRoll, mouseControl));
            lastControlEntityId = driveable.getId();
            lastInputMask = mask;
            lastAimYaw = aimYaw;
            lastAimPitch = aimPitch;
            lastFlightPitch = flightPitch;
            lastFlightRoll = flightRoll;
            lastMouseControl = mouseControl;
            ticksSinceInputPacket = 0;
        }
    }

    @Nullable
    private static Vec3 getVehicleBarrelPitchPivot(Driveable driveable)
    {
        return driveable.getConfigType() != null && ModelCache.getOrLoadTypeModel(driveable.getConfigType()) instanceof ModelVehicle model ? model.getPrimaryBarrelPitchPivot() : null;
    }

    @Nullable
    private static Vec3 getActiveModelAimPivot(Driveable driveable, Entity mount)
    {
        if (!(mount instanceof Seat seat) || seat.isDriverSeat())
            return getVehicleBarrelPitchPivot(driveable);
        if (seat.getSeatInfo() == null || driveable.getConfigType() == null || !(ModelCache.getOrLoadTypeModel(driveable.getConfigType()) instanceof ModelDriveable model))
            return null;
        return model.getRegisteredGunAimPivot(seat.getSeatInfo().getGunName());
    }

    private static void updateCompatibilityState(IControllable controllable, int mask, int edgeMask, Player player)
    {
        for (int legacyKey : LEGACY_KEYS)
        {
            int flag = DriveableInput.forLegacyKey(legacyKey);
            boolean held = flag != 0 && (mask & flag) != 0;
            controllable.updateKeyHeldState(legacyKey, held);
            if (flag != 0 && (edgeMask & flag) != 0)
                controllable.pressKey(legacyKey, player, true);
        }
    }

    /** Tells the server when the driver presses or releases a troop key; the server stops the order once they leave the seat. */
    private static void updateTroopOrders(boolean deploying, boolean recalling)
    {
        if (deploying != wasDeployingTroops)
            PacketHandler.sendToServer(new PacketTroopOrder(TroopHold.Order.DEPLOY, deploying));
        if (recalling != wasRecallingTroops)
            PacketHandler.sendToServer(new PacketTroopOrder(TroopHold.Order.RECALL, recalling));
        wasDeployingTroops = deploying;
        wasRecallingTroops = recalling;
    }

    /** Reports each press and release of the central gun control keys at the controls; a screen or a change of seat lets go of the trigger. */
    private static void updateCentralGunOrders(Driveable driveable, boolean atControls, boolean acceptInput)
    {
        boolean toggled = false;
        while (lockPassengersKey.consumeClick())
            toggled = true;
        boolean active = atControls && acceptInput && driveable.hasDriverFiredSeatGuns();
        boolean firing = active && fireEmptyGunsKey.isDown();
        if (firing != wasFiringEmptyGuns)
            PacketHandler.sendToServer(new PacketCentralGunOrder(driveable.getId(), CentralGunControl.Order.FIRE, firing));
        wasFiringEmptyGuns = firing;
        if (active && toggled && driveable.hasCentralGunControl())
            PacketHandler.sendToServer(new PacketCentralGunOrder(driveable.getId(), CentralGunControl.Order.TOGGLE_LOCK, true));
    }

    private static void resetDriveableInputState()
    {
        wasFiringEmptyGuns = false;
        wasDeployingTroops = false;
        wasRecallingTroops = false;
        lastControlEntityId = -1;
        lastInputMask = 0;
        lastAimYaw = 0F;
        lastAimPitch = 0F;
        lastFlightPitch = 0F;
        lastFlightRoll = 0F;
        lastMouseControl = false;
        ticksSinceInputPacket = INPUT_KEEPALIVE_TICKS;
        wasSneaking = false;
        MouseInputHandler.resetFlightControls();
    }

    @Nullable
    public static IControllable resolveControllable(Player player)
    {
        if (player == null)
            return null;
        Entity mount = player.getVehicle();
        if (mount instanceof IControllable controllable)
            return controllable;
        if (mount instanceof Seat seat)
            return seat.getDriveable();
        return mount == null ? RemoteDroneClient.activeDrone(player) : null;
    }

    /** @return the bind that moves a rider to the next free seat; live only in a Flan's driveable */
    public static KeyMapping changeSeatKey()
    {
        return changeSeatKey;
    }

    @Nullable
    public static Driveable resolveDriveable(Player player)
    {
        if (player == null)
            return null;
        Entity mount = player.getVehicle();
        if (mount instanceof Driveable driveable)
            return driveable;
        if (mount instanceof Seat seat)
            return seat.getDriveable();
        return mount == null ? RemoteDroneClient.activeDrone(player) : null;
    }

    private static void doSwitchFireMode()
    {
        LocalPlayer player = Objects.requireNonNull(Minecraft.getInstance().player);
        if (canSwitchFireMode(player.getMainHandItem()))
        {
            PacketHandler.sendToServer(new PacketGunFireMode(InteractionHand.MAIN_HAND));
            return;
        }
        if (canSwitchFireMode(player.getOffhandItem()))
            PacketHandler.sendToServer(new PacketGunFireMode(InteractionHand.OFF_HAND));
    }

    private static boolean canSwitchFireMode(ItemStack stack)
    {
        return stack.getItem() instanceof GunItem gunItem && gunItem.getConfigType().canSwitchFireMode(stack);
    }

    private static void doOpenPreferredAmmoScreen()
    {
        LocalPlayer player = Objects.requireNonNull(Minecraft.getInstance().player);
        InteractionHand hand = findGunHand(player, (gunItem, stack) -> !gunItem.getConfigType().getAmmoTypes().isEmpty());
        if (hand != null && PlayerData.getInstance(player).getShootTime(hand) <= 0F)
            Minecraft.getInstance().setScreen(new GunAmmoSelectScreen(hand));
    }

    private static void doToggleSecondaryMode()
    {
        LocalPlayer player = Objects.requireNonNull(Minecraft.getInstance().player);
        InteractionHand hand = findGunHand(player, (gunItem, stack) -> gunItem.getConfigType().canToggleSecondaryFire(stack));
        if (hand != null && PlayerData.getInstance(player).getShootTime(hand) <= 0F)
            PacketHandler.sendToServer(new PacketGunSecondaryMode(hand));
    }

    private static void doToggle()
    {
        LocalPlayer player = Objects.requireNonNull(Minecraft.getInstance().player);
        InteractionHand hand = findGunHand(player, (gunItem, stack) -> gunItem.getConfigType().canToggle(stack));
        if (hand != null && PlayerData.getInstance(player).getShootTime(hand) <= 0F)
            PacketHandler.sendToServer(new PacketGunToggle(hand));
    }

    private static void doChangeVariableZoom(boolean increase)
    {
        LocalPlayer player = Objects.requireNonNull(Minecraft.getInstance().player);
        InteractionHand hand = ModClient.getScopingHand(player);
        ItemStack stack = hand == null ? ItemStack.EMPTY : player.getItemInHand(hand);
        if (stack.getItem() instanceof GunItem gunItem && gunItem.hasVariableZoom(stack))
            PacketHandler.sendToServer(new PacketGunVariableZoom(hand, increase));
    }

    @Nullable
    private static InteractionHand findGunHand(Player player, java.util.function.BiPredicate<GunItem, ItemStack> predicate)
    {
        ItemStack main = player.getMainHandItem();
        if (main.getItem() instanceof GunItem gunItem && predicate.test(gunItem, main))
            return InteractionHand.MAIN_HAND;
        ItemStack off = player.getOffhandItem();
        if (off.getItem() instanceof GunItem gunItem && predicate.test(gunItem, off))
            return InteractionHand.OFF_HAND;
        return null;
    }

    private static boolean isGunContext()
    {
        Player player = Minecraft.getInstance().player;
        return player != null && (player.getMainHandItem().getItem() instanceof GunItem || player.getOffhandItem().getItem() instanceof GunItem);
    }

    private static void doReload()
    {
        LocalPlayer player = Objects.requireNonNull(Minecraft.getInstance().player);
        PlayerData data = PlayerData.getInstance(player);
        ItemStack mainHandStack = player.getMainHandItem();
        ItemStack offhandStack = player.getOffhandItem();

        if (data.getShootTimeRight() <= 0.0F && data.getShootTimeLeft() <= 0.0F)
        {
            if (mainHandStack.getItem() instanceof GunItem gunItem && !(offhandStack.getItem() instanceof GunItem))
            {
                if (gunItem.getGunItemHandler().canReload(mainHandStack, player.getInventory()))
                    PacketHandler.sendToServer(new PacketGunReload(InteractionHand.MAIN_HAND));
            }
            else if (offhandStack.getItem() instanceof GunItem gunItem && !(mainHandStack.getItem() instanceof GunItem))
            {
                if (gunItem.getGunItemHandler().canReload(offhandStack, player.getInventory()))
                    PacketHandler.sendToServer(new PacketGunReload(InteractionHand.OFF_HAND));
            }
            else if (mainHandStack.getItem() instanceof GunItem mainHandGunItem && offhandStack.getItem() instanceof GunItem offhandGunItem)
            {
                if (offhandGunItem.getGunItemHandler().canReload(offhandStack, player.getInventory())
                    && (!mainHandGunItem.getGunItemHandler().canReload(mainHandStack, player.getInventory()) || (!mainHandGunItem.getGunItemHandler().hasEmptyAmmo(mainHandStack, player.level().registryAccess())
                        && offhandGunItem.getGunItemHandler().hasEmptyAmmo(offhandStack, player.level().registryAccess()))))
                {
                    PacketHandler.sendToServer(new PacketGunReload(InteractionHand.OFF_HAND));
                }
                else if (mainHandGunItem.getGunItemHandler().canReload(mainHandStack, player.getInventory()))
                {
                    PacketHandler.sendToServer(new PacketGunReload(InteractionHand.MAIN_HAND));
                }
            }
        }
    }

    private static void doLookAtGun()
    {
        Player player = Minecraft.getInstance().player;
        ModClient.getGunAnimations(player, InteractionHand.MAIN_HAND).setLookAt(GunAnimations.EnumLookAtState.TILT1);
        ModClient.getGunAnimations(player, InteractionHand.OFF_HAND).setLookAt(GunAnimations.EnumLookAtState.TILT1);
    }
}
