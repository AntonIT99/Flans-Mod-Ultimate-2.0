package com.flansmodultimate.client.render.hud;

import com.flansmodultimate.FlansModTextures;
import com.flansmodultimate.api.parts.IFlanDamageModel;
import com.flansmodultimate.client.ModClient;
import com.flansmodultimate.client.RemoteDroneClient;
import com.flansmodultimate.client.abilities.AbilityHud;
import com.flansmodultimate.client.debug.DriveableArmorDebugHud;
import com.flansmodultimate.client.digitalammo.LocalBulletManager;
import com.flansmodultimate.client.gui.TeamsRankUpPopup;
import com.flansmodultimate.client.input.GrenadeThrowInput;
import com.flansmodultimate.client.input.KeyInputHandler;
import com.flansmodultimate.client.jetpack.JetpackHud;
import com.flansmodultimate.client.medicine.BleedingHud;
import com.flansmodultimate.client.render.effects.SuppressionOverlay;
import com.flansmodultimate.client.teams.TeamsClientState;
import com.flansmodultimate.client.tutorial.TutorialClient;
import com.flansmodultimate.common.driveables.*;
import com.flansmodultimate.common.driveables.physics.DriveableControlPhysics;
import com.flansmodultimate.common.driveables.physics.HoverFlight;
import com.flansmodultimate.common.entity.*;
import com.flansmodultimate.common.guns.EnumFireMode;
import com.flansmodultimate.common.guns.ShotCooldown;
import com.flansmodultimate.common.guns.reload.GunReloader;
import com.flansmodultimate.common.item.*;
import com.flansmodultimate.common.types.*;
import com.flansmodultimate.config.*;
import com.flansmodultimate.network.client.teams.PacketTeamsState;
import com.flansmodultimate.platform.client.HudOverlayPlatform;
import com.flansmodultimate.util.ModUtils;
import com.mojang.blaze3d.systems.RenderSystem;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.*;

import java.util.*;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ClientHudOverlays
{
    /** Milliradians in a degree, the unit gunners read an artillery calculator in. */
    private static final float MILS_PER_DEGREE = 1000F * Mth.PI / 180F;
    private static final float ABSORPTION_ICON_RED = 0.25F;
    private static final float ABSORPTION_ICON_GREEN = 0.95F;
    private static final float ABSORPTION_ICON_BLUE = 0.9F;
    private static final float ABSORPTION_EMPTY_RED = 0.06F;
    private static final float ABSORPTION_EMPTY_GREEN = 0.22F;
    private static final float ABSORPTION_EMPTY_BLUE = 0.22F;
    private static final int TEXTURE_WIDTH = 120;
    private static final int TEXTURE_HEIGHT = 64;
    private static final double BAR_MAX_WIDTH = 14.5;
    private static final int BAR_HEIGHT = 3;
    private static final int LEGACY_HUD_LEFT = 2;
    private static final int LEGACY_HUD_TOP = 2;
    private static final int LEGACY_HUD_LINE_HEIGHT = 10;
    private static final int HUD_WHITE = 0xFFFFFF;
    private static final int HUD_GREEN = 0x00FF00;
    private static final int HUD_AMMO_GREEN = 0x24FF62;
    private static final int HUD_GOLD = 0xDAA520;
    private static final int HUD_YELLOW = 0xFFD700;
    private static final int HUD_ORANGE = 0xFF8C00;
    private static final int HUD_RED = 0xFF0000;
    private static final int THROW_CHARGE_BAR_WIDTH = 32;
    private static final int THROW_CHARGE_BAR_HEIGHT = 3;
    /** Gap between the crosshair centre and the top of the throw charge bar */
    private static final int THROW_CHARGE_BAR_OFFSET = 10;
    private static final int THROW_CHARGE_BACKGROUND = 0x80000000;
    private static final int THROW_CHARGE_FILL = 0xFFFFFFFF;
    private static final int THROW_CHARGE_FULL = 0xFF24FF62;
    private static final int TEAM_INFO_HALF_WIDTH = 43;
    private static final int TEAM_INFO_HEIGHT = 27;
    private static final int TEAM_INFO_U = 85;
    private static final int TEAM_INFO_V = 0;
    private static final int TEAM_COLOUR_WIDTH = 24;
    private static final int TEAM_COLOUR_V = 98;
    private static final int TEAM_COLOUR_LEFT_U = 0;
    private static final int TEAM_COLOUR_RIGHT_U = 62;
    private static final int KILL_MESSAGE_LINE_HEIGHT = 16;
    /** Baseline of the newest kill feed line, kept above the ammo and fire mode HUD rows. */
    private static final int KILL_MESSAGE_BOTTOM = 48;
    private static final String KILL_MESSAGE_GAP = "     ";
    private static final String KILL_MESSAGE_HEADSHOT_GAP = "           ";
    private static final int HEADSHOT_SYMBOL_SIZE = 16;
    private static final int HEADSHOT_SYMBOL_SHEET = 64;
    private static final float HIT_MARKER_FADE_TICKS = 20F;
    /** On screen size every hit marker texture is drawn at, whatever its own resolution. */
    private static final int HIT_MARKER_SIZE = 16;
    /**
     * Offset of the hit marker's center within the drawn image. Every hit marker texture is centered on
     * the boundary between its four middle pixels, so its center is the middle of the drawn image.
     */
    private static final int HIT_MARKER_CENTER = HIT_MARKER_SIZE / 2;
    /** Pixels between the chat and the lower edge of the screen. */
    private static final int CHAT_BOTTOM = 40;
    private static final float WOUNDED_FLASH_FADE_TICKS = 20F;
    /** Fraction of a flashbang's duration spent fading back out. */
    private static final float FLASH_FADE_FRACTION = 0.4F;
    private static final double[] BAR_X_OFFSETS = {2.0, 19.0, 36.0, 53.0, 70.0, 87.0, 104.0};
    /** Entity id of the seat, AA gun or deployed gun the right readout block was last measured for. */
    private static int rightBlockOwner = -1;
    /** Widest the right readout block has been for {@link #rightBlockOwner}, in unscaled GUI pixels. */
    private static int rightBlockWidth;

    /** Altitude, ceiling and commanded lift of an airship. */
    private static void drawAirshipStatus(GuiGraphics g, Minecraft mc, Vehicle vehicle, VehicleType type, int x, int y)
    {
        Component label = Component.translatable("gui.flansmodultimate.airship.status", String.format(Locale.ROOT, "%.0f", vehicle.getY()), String.format(Locale.ROOT, "%.0f", type.getMaxAltitude()),
            Math.round(100F * vehicle.getDivingRate()));
        g.drawString(mc.font, label, x, y, vehicle.getY() >= type.getMaxAltitude() ? 0xFFAA00 : 0xFFFFFF);
    }

    /** A line at the right edge, above the chat, which reaches far to the right on small screens. */
    private static void drawAboveChat(GuiGraphics g, Minecraft mc, Component line, int sw, int sh, int color)
    {
        double chatHeight = ChatComponent.getHeight(mc.options.chatHeightUnfocused().get()) * mc.options.chatScale().get();
        int y = Math.max(sh / 4, sh - CHAT_BOTTOM - (int) Math.ceil(chatHeight) - mc.font.lineHeight - 2);
        g.drawString(mc.font, line, sw - mc.font.width(line) - 4, y, color);
    }

    /** The seat the player sits in, or the driver seat of the remote drone they fly when it shows its pilot HUD. */
    @Nullable
    private static Seat pilotSeat(@Nullable LocalPlayer player)
    {
        if (player == null)
            return null;
        return player.getVehicle() instanceof Seat seat ? seat : RemoteDroneClient.hudSeat(player);
    }

    public static void register(HudOverlayPlatform.Registrar registrar)
    {
        registrar.aboveCameraOverlays("scope", SCOPE);
        registrar.aboveCameraOverlays("armor", ARMOR);
        registrar.aboveCameraOverlays("aircraft_oil", (g, partialTick, sw, sh) -> AircraftCockpit.renderOil(g, sw, sh));
        registrar.aboveCameraOverlays("wounded_flash", WOUNDED_FLASH);
        registrar.aboveCameraOverlays("near_miss_suppression", SuppressionOverlay::render);
        registrar.aboveCameraOverlays("flash_bang", FLASH_BANG);
        registrar.aboveArmorLevel("damage_absorption", DAMAGE_ABSORPTION);
        registrar.aboveHotbar("hud", HUD);
        registrar.aboveHotbar("turret_stabilizer", TURRET_STABILIZER);
        registrar.aboveHotbar("fire_control", FIRE_CONTROL);
        registrar.aboveHotbar("submarine", SUBMARINE);
        registrar.aboveHotbar("radar", RADAR);
        registrar.aboveHotbar("hover_hold", HOVER_HOLD);
        registrar.aboveHotbar("hover", HOVER);
        registrar.aboveHotbar("jetpack", JetpackHud.LAYER);
        registrar.aboveHotbar("bleeding", BleedingHud.LAYER);
        registrar.aboveHotbar("abilities", AbilityHud.LAYER);
        registrar.aboveHotbar("mecha_morale", MECHA_MORALE);
        registrar.aboveHotbar("troops", TROOPS);
        registrar.aboveHotbar("artillery_calculator", ARTILLERY_CALCULATOR);
        registrar.aboveCameraOverlays("fighter_hud", FighterHud.LAYER);
        registrar.aboveHotbar("tutorial", TutorialClient.LAYER);
        registrar.aboveHotbar("teams_rank_up", (g, partialTick, sw, sh) -> TeamsRankUpPopup.render(g, sw));
        registrar.aboveHotbar("debug_armor", (g, partialTick, sw, sh) -> DriveableArmorDebugHud.render(g, sw, sh));
    }

    /** The driver's turret stabiliser state, green while engaged and red while released. */
    public static final HudOverlayPlatform.HudLayer TURRET_STABILIZER = (g, partialTick, sw, sh) ->
    {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.options.hideGui || !(player.getVehicle() instanceof Seat seat) || !seat.supportsTurretStabilization() && !seat.supportsHeliStabilization())
            return;
        Component label = Component.translatable("gui.flansmodultimate.turret_stabilizer.indicator");
        g.drawString(mc.font, label, sw / 2 + 96, sh - 15, seat.isTurretStabilizerEngaged() || seat.isHeliStabilizerEngaged() ? 0x55FF55 : 0xFF5555);
    };

    /** The range the adjusting-barrel fire control works with, beside the hotbar. */
    public static final HudOverlayPlatform.HudLayer FIRE_CONTROL = (g, partialTick, sw, sh) ->
    {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui || FireControlClient.fireControlSeat() == null)
            return;
        double range = FireControlClient.range();
        Component label = range < 0D ? Component.translatable("gui.flansmodultimate.fire_control.no_range")
            : Component.translatable("gui.flansmodultimate.fire_control.range", String.format(Locale.ROOT, "%.0f", range));
        g.drawString(mc.font, label, sw / 2 + 96, sh - 26, range < 0D ? 0xAAAAAA : 0xFFFFFF);
    };

    /** Depth and oxygen of a diving vehicle or the altitude of an airship, for its driver. */
    public static final HudOverlayPlatform.HudLayer SUBMARINE = (g, partialTick, sw, sh) ->
    {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.options.hideGui || !(player.getVehicle() instanceof Seat seat) || !seat.isDriverSeat() || !(seat.getDriveable() instanceof Vehicle vehicle))
            return;
        VehicleType type = vehicle.getVehicleType();
        if (type != null && type.isAirship())
            drawAirshipStatus(g, mc, vehicle, type, sw / 2 + 96, sh - 37);
        if (type == null || !type.isCanDive() || type.isAirship())
            return;
        double depth = vehicle.getDiveDepth();
        String depthText = Double.isFinite(depth) ? String.format(Locale.ROOT, "%.0f", depth) : "-";
        float oxygen = vehicle.getOxygen();
        int share = type.isUnlimitedOxygen() ? 100 : Math.round(100F * oxygen / Math.max(1F, type.getMaxOxygen()));
        boolean empty = !type.isUnlimitedOxygen() && oxygen <= 0.1F;
        Component label = empty ? Component.translatable("gui.flansmodultimate.submarine.no_oxygen")
            : Component.translatable("gui.flansmodultimate.submarine.status", depthText, share);
        boolean crushing = Double.isFinite(depth) && depth > type.getMaxDepth();
        g.drawString(mc.font, label, sw / 2 + 96, sh - 37, empty || crushing ? 0xFF5555 : share < 25 ? 0xFFAA00 : 0xFFFFFF);
    };

    /** Whether the driver's radar is emitting, green while active and red while passive, with the key that switches it. The radar screen says so itself. */
    public static final HudOverlayPlatform.HudLayer RADAR = (g, partialTick, sw, sh) ->
    {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        Seat seat = pilotSeat(player);
        if (player == null || mc.options.hideGui || seat == null || !seat.isDriverSeat() || seat.getDriveable() == null || !seat.getDriveable().hasRadar() || RadarHud.isShown(seat.getDriveable()))
            return;
        boolean emitting = seat.getDriveable().isRadarEmitting();
        Component label = Component.translatable(emitting ? "gui.flansmodultimate.radar.active" : "gui.flansmodultimate.radar.passive", KeyInputHandler.getRadarKeyName());
        g.drawString(mc.font, label, sw / 2 + 96, sh - 48, emitting ? 0x55FF55 : 0xFF5555);
    };

    /** A helicopter pilot's hover hold, green while it holds the height and white with the key that engages it. */
    public static final HudOverlayPlatform.HudLayer HOVER_HOLD = (g, partialTick, sw, sh) ->
    {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        Seat seat = pilotSeat(player);
        if (player == null || mc.options.hideGui || seat == null || !seat.isDriverSeat() || !(seat.getDriveable() instanceof Plane plane) || !plane.hasHoverHold())
            return;
        boolean engaged = plane.isHoverHoldEngaged();
        Component label = engaged ? Component.translatable("gui.flansmodultimate.hover_hold.on") : Component.translatable("gui.flansmodultimate.hover_hold.off", KeyInputHandler.getModeKeyName());
        g.drawString(mc.font, label, sw / 2 + 96, sh - 59, engaged ? 0x55FF55 : 0xFFFFFF);
    };

    /** Whether an aircraft that can hover does so, for its pilot: white with the key that starts it, green while it stands still. */
    public static final HudOverlayPlatform.HudLayer HOVER = (g, partialTick, sw, sh) ->
    {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        Seat seat = pilotSeat(player);
        if (player == null || mc.options.hideGui || seat == null || !seat.isDriverSeat() || !(seat.getDriveable() instanceof Plane plane) || !plane.canHover())
            return;
        Component autopilot = plane.getAutopilotText();
        if (autopilot != null)
        {
            Component line = Component.translatable("gui.flansmodultimate.autopilot", KeyInputHandler.getAutopilotKeyName(), autopilot);
            drawAboveChat(g, mc, line, sw, sh, 0x55FFFF);
            return;
        }
        HoverFlight.State state = plane.getHoverState();
        if (state == HoverFlight.State.STARTING && plane.getThrottle() > 0F)
            return;
        boolean braking = state.isHovering() && plane.getDeltaMovement().horizontalDistanceSqr() > 0D;
        String key = switch (state)
        {
            case FLYING -> "off";
            case STARTING -> "throttle";
            case LIFTING_OFF -> "rising";
            default -> braking ? "braking" : "holding";
        };
        int color = switch (state)
        {
            case FLYING -> 0xFFFFFF;
            case STARTING -> 0xFFFF55;
            default -> braking ? 0xFFFF55 : 0x55FF55;
        };
        drawAboveChat(g, mc, Component.translatable("gui.flansmodultimate.hover." + key, KeyInputHandler.getHoverKeyName()), sw, sh, color);
    };

    /** Soldiers aboard a troop transport's hold, out of its capacity, for its driver. */
    /**
     * Labjac artillery calculators: the gun's elevation and traverse, in degrees and mils, and how far it throws its shell at
     * that elevation, as the server works it out for the shell loaded.
     */
    public static final HudOverlayPlatform.HudLayer ARTILLERY_CALCULATOR = (g, partialTick, sw, sh) ->
    {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.options.hideGui || !(player.getVehicle() instanceof Seat seat) || !seat.isDriverSeat() || seat.getDriveable() == null
            || seat.getDriveable().getConfigType() == null || !seat.getDriveable().getConfigType().isArtilleryCalculator())
            return;
        float elevation = -seat.getAimPitch();
        float traverse = seat.getAimYaw();
        Component aim = Component.translatable("gui.flansmodultimate.artillery.aim", String.format(Locale.ROOT, "%.1f", elevation), Math.round(elevation * MILS_PER_DEGREE),
            String.format(Locale.ROOT, "%.1f", traverse), Math.round(traverse * MILS_PER_DEGREE));
        float range = seat.getDriveable().getArtilleryRange();
        Component estimate = Float.isFinite(range) && range > 0F ? Component.translatable("gui.flansmodultimate.artillery.range", Math.round(range))
            : Component.translatable("gui.flansmodultimate.artillery.no_range");
        g.drawString(mc.font, aim, sw / 2 + 96, sh - 92, 0xFFFFFF);
        g.drawString(mc.font, estimate, sw / 2 + 96, sh - 81, 0xFFFFFF);
    };

    public static final HudOverlayPlatform.HudLayer TROOPS = (g, partialTick, sw, sh) ->
    {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.options.hideGui || !(player.getVehicle() instanceof Seat seat) || !seat.isDriverSeat() || seat.getDriveable() == null
            || seat.getDriveable().getConfigType() == null || seat.getDriveable().getConfigType().getTroopCapacity() <= 0)
            return;
        int capacity = seat.getDriveable().getConfigType().getTroopCapacity();
        Component label = Component.translatable("gui.flansmodultimate.troops", seat.getDriveable().getTroopsAboard(), capacity);
        g.drawString(mc.font, label, sw / 2 + 96, sh - 70, 0xFFFFFF);
    };

    /** A panicking mount's morale for its rider, or a red warning while it bolts. */
    public static final HudOverlayPlatform.HudLayer MECHA_MORALE = (g, partialTick, sw, sh) ->
    {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.options.hideGui || !(player.getVehicle() instanceof Seat seat) || !seat.isDriverSeat() || !(seat.getDriveable() instanceof Mecha mecha) || mecha.getMechaType() == null
            || !mecha.getMechaType().isCanPanic())
            return;
        int morale = mecha.getMoraleDisplay();
        Component label = morale < 0 ? Component.translatable("gui.flansmodultimate.mecha.panic") : Component.translatable("gui.flansmodultimate.mecha.morale", morale);
        g.drawString(mc.font, label, sw / 2 + 96, sh - 15, morale < 0 ? 0xFF5555 : 0xFFFFFF);
    };

    public static final HudOverlayPlatform.HudLayer SCOPE = (g, partialTick, sw, sh) ->
    {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null || Minecraft.getInstance().options.getCameraType() != CameraType.FIRST_PERSON)
            return;

        if (VehicleOpticsHud.render(g, partialTick, sw, sh))
            return;
        ResourceLocation scopeTexture = null;

        boolean hasScope = ModClient.getCurrentScope() != null && ModClient.getCurrentScope().hasZoomOverlay();
        boolean noScreen = Minecraft.getInstance().screen == null;
        boolean zoomedIn = ModClient.getZoomProgress() > 0.8F;

        if (hasScope && noScreen && zoomedIn)
            scopeTexture = ModClient.getCurrentScope().getZoomOverlay();

        if (scopeTexture != null)
            renderScopeOverlay(g, scopeTexture, sw, sh);
    };

    public static final HudOverlayPlatform.HudLayer ARMOR = (g, partialTick, sw, sh) ->
    {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null || Minecraft.getInstance().options.getCameraType() != CameraType.FIRST_PERSON)
            return;

        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
        RenderSystem.disableCull();

        for (EquipmentSlot slot : EquipmentSlot.values())
        {
            if (!slot.isArmor())
                continue;
            if (player.getItemBySlot(slot).getItem() instanceof CustomArmorItem armorItem && !CustomArmorItem.isSwitchedOff(player.getItemBySlot(slot), player))
            {
                armorItem.getConfigType().getOverlay().ifPresent(overlayTexture -> g.blit(overlayTexture, sw / 2 - 2 * sh, 0, 0, 0, 4 * sh, sh, 4 * sh, sh));
            }
        }

        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        RenderSystem.enableCull();
    };

    public static final HudOverlayPlatform.HudLayer HUD = (g, partialTick, sw, sh) ->
    {
        if (!ModClientConfig.get().showFlansHud || Minecraft.getInstance().options.hideGui)
            return;

        renderAAGunHud(g, partialTick, sw);
        renderDeployedGunHud(g, sw);
        renderPlayerAmmo(g, sw, sh);
        renderGrenadeThrowCharge(g, partialTick, sw, sh);
        renderDigitalAmmo(g, sh);
        renderTeamInfo(g, sw);
        renderTeamsControls(g, sw);
        renderKillMessages(g, sw, sh);
        renderHealingTarget(g, sw, sh);
        renderVehicleDebug(g, sw, sh);
    };

    public static void renderAAGunHud(GuiGraphics g, float partialTick, int sw)
    {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.options.hideGui || !(player.getVehicle() instanceof AAGun aaGun))
            return;

        AAGunType type = aaGun.getConfigType();
        if (type == null)
            return;

        Font font = mc.font;
        float scale = ModClientConfig.vehicleHudScale();
        beginVehicleHudBlock(g, vehicleHudLeftX(), vehicleHudLeftY(), scale);
        g.drawString(font, ModUtils.getDisplayName(type), 0, 0, HUD_WHITE, false);
        int healthPercent = type.getHealth() <= 0 ? 0 : Mth.clamp(Math.round(aaGun.getHealth() * 100F / type.getHealth()), 0, 100);
        Component health = Component.translatable("hud.flansmodultimate.aa_gun.health", healthPercent, aaGun.getHealth(), type.getHealth());
        g.drawString(font, health, 0, LEGACY_HUD_LINE_HEIGHT, healthColor(healthPercent), false);
        g.pose().popPose();

        float yaw = Mth.rotLerp(partialTick, aaGun.getPrevGunYaw(), aaGun.getGunYaw());
        float pitch = Mth.lerp(partialTick, aaGun.getPrevGunPitch(), aaGun.getGunPitch());
        Component yawText = Component.translatable("hud.flansmodultimate.aa_gun.yaw", Math.round(yaw));
        Component pitchText = Component.translatable("hud.flansmodultimate.aa_gun.gun_pitch", Math.round(-pitch));

        Component currentAmmoName = aaGun.getCurrentAmmoName();
        // The mask is the authoritative loaded-state sync. The display name is
        // presentation data and can briefly be empty while a saved entity is
        // being spawned on the client.
        boolean hasCurrentAmmo = aaGun.getAmmoMask() != 0;
        // An AA gun reads its readiness from the same builder a driveable shell
        // bank does, so the two say the same thing in the same words.
        List<OrdnanceLine> readiness = new ArrayList<>();
        addWeaponLine(readiness, "hud.flansmodultimate.driveable.shell", aaGun.getHudReloadTicks(), hasCurrentAmmo, aaGun.getMagazineLeft(), aaGun.getMagazineSize());
        Component reloadText = readiness.get(0).text();
        Component ammoHeading = Component.translatable("hud.flansmodultimate.aa_gun.current_ammo");

        beginVehicleHudBlock(g, vehicleHudRightX(sw, stableRightBlockWidth(aaGun.getId(), maxWidth(font, yawText, pitchText, reloadText, ammoHeading, currentAmmoName)), scale), vehicleHudRightY(), scale);
        int rightX = 0;
        int rightY = 0;

        g.drawString(font, yawText, rightX, rightY, HUD_WHITE, false);
        g.drawString(font, pitchText, rightX, rightY + LEGACY_HUD_LINE_HEIGHT, HUD_WHITE, false);
        g.drawString(font, reloadText, rightX, rightY + LEGACY_HUD_LINE_HEIGHT * 2, readiness.get(0).color(), false);

        if (hasCurrentAmmo)
        {
            g.drawString(font, ammoHeading, rightX, rightY + LEGACY_HUD_LINE_HEIGHT * 3, HUD_WHITE, false);
            g.drawString(font, currentAmmoName, rightX, rightY + LEGACY_HUD_LINE_HEIGHT * 4, HUD_AMMO_GREEN, false);
        }
        g.pose().popPose();
    }

    /** Left edge of the left block of the vehicle, AA gun and deployed gun readouts. */
    private static int vehicleHudLeftX()
    {
        return ModClientConfig.vehicleHudOffset(ModClientConfig.VEHICLE_HUD_LEFT_X);
    }

    private static int vehicleHudLeftY()
    {
        return ModClientConfig.vehicleHudOffset(ModClientConfig.VEHICLE_HUD_LEFT_Y);
    }

    /**
     * Left edge of the right block, which is anchored by its right edge so the
     * configured margin holds however wide the longest line is. It never runs off
     * the left of the screen.
     *
     * @param blockWidth
     *            unscaled width of the block's longest line
     */
    private static int vehicleHudRightX(int sw, int blockWidth, float scale)
    {
        return Math.max(0, sw - ModClientConfig.vehicleHudOffset(ModClientConfig.VEHICLE_HUD_RIGHT_X) - Mth.ceil(blockWidth * scale));
    }

    /**
     * The right block's width, held at the widest it has been while the player stays at the same
     * seat or gun. Ammunition names differ in length, so measuring each frame alone would slide the
     * right-anchored block sideways every time the ammunition is switched.
     *
     * @param owner
     *            entity id of the seat or gun the player works
     * @param width
     *            unscaled width of this frame's longest line
     */
    private static int stableRightBlockWidth(int owner, int width)
    {
        if (owner != rightBlockOwner)
        {
            rightBlockOwner = owner;
            rightBlockWidth = 0;
        }
        rightBlockWidth = Math.max(rightBlockWidth, width);
        return rightBlockWidth;
    }

    /**
     * Starts a vehicle, AA gun or deployed gun readout block whose top-left corner sits at the given
     * screen position, drawn at the configured HUD scale. Lines are then drawn at block-local
     * coordinates until the caller pops the pose.
     */
    private static void beginVehicleHudBlock(GuiGraphics g, int x, int y, float scale)
    {
        g.pose().pushPose();
        g.pose().translate(x, y, 0F);
        g.pose().scale(scale, scale, 1F);
    }

    private static int vehicleHudRightY()
    {
        return ModClientConfig.vehicleHudOffset(ModClientConfig.VEHICLE_HUD_RIGHT_Y);
    }

    /**
     * What a gunner on a deployed gun needs: what is loaded, how much of it is
     * left and whether the gun is ready to fire.
     */
    public static void renderDeployedGunHud(GuiGraphics g, int sw)
    {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.options.hideGui || !(player.getVehicle() instanceof DeployedGun gun))
            return;

        GunType type = gun.getConfigType();
        if (type == null)
            return;

        Font font = mc.font;
        float scale = ModClientConfig.vehicleHudScale();
        beginVehicleHudBlock(g, vehicleHudLeftX(), vehicleHudLeftY(), scale);
        g.drawString(font, ModUtils.getDisplayName(type), 0, 0, HUD_WHITE, false);
        g.pose().popPose();

        List<OrdnanceLine> lines = new ArrayList<>();
        addGunAmmoLines(lines, ModUtils.getDisplayName(type), gun.getRoundsLeft(), gun.getMagazineSize(), gun.getHudReloadTicks());
        beginVehicleHudBlock(g, vehicleHudRightX(sw, stableRightBlockWidth(gun.getId(), maxLineWidth(font, lines)), scale), vehicleHudRightY(), scale);
        int line = 0;
        for (OrdnanceLine ordnance : lines)
            g.drawString(font, ordnance.text(), 0, LEGACY_HUD_LINE_HEIGHT * line++, ordnance.color(), false);
        g.pose().popPose();
    }

    /**
     * The one line shown for a gun a player is working directly: a deployed gun,
     * or the gun on the seat they are riding. Both read identically, naming the
     * gun so a gunner knows which weapon the numbers belong to.
     *
     * @param rounds
     *            rounds left to fire, or a negative number when there is no gun to report on
     * @param reloadTicks
     *            ticks of reload still owed, including a delay between shots long
     *            enough to count as loading the next round; see {@link ShotCooldown#hudReloadTicks}
     */
    private static void addGunAmmoLines(List<OrdnanceLine> lines, Component gunName, int rounds, int magazineSize, int reloadTicks)
    {
        if (rounds < 0)
            return;
        if (reloadTicks > 0)
        {
            lines.add(new OrdnanceLine(Component.translatable("hud.flansmodultimate.gun.reloading", gunName, String.format(Locale.ROOT, "%.1f", reloadTicks / 20F)), HUD_RED));
            return;
        }
        lines.add(rounds == 0
            ? new OrdnanceLine(Component.translatable("hud.flansmodultimate.gun.no_ammo", gunName), HUD_RED)
            : new OrdnanceLine(Component.translatable("hud.flansmodultimate.gun.rounds", gunName, rounds, Math.max(magazineSize, rounds)), HUD_AMMO_GREEN));
        // magazineSize is the capacity recorded at the last restock, so it can only
        // lag behind rounds if a restock has not been seen yet; max keeps the pair sane.
    }

    /**
     * The seat gun line for the seat a player is riding. The gun's name comes from
     * the driveable's own definition, which the client already has, so only the
     * numbers travel.
     *
     * @return whether the seat mounts a gun and so got a line
     */
    private static boolean addSeatGunLine(List<OrdnanceLine> lines, Driveable driveable, Seat seat)
    {
        if (seat.getGunRounds() < 0 || driveable.getConfigType() == null)
            return false;
        SeatInfo info = driveable.getConfigType().getSeat(seat.getSeatIndex());
        GunType gun = info == null ? null : info.getGunType();
        if (gun == null)
            return false;
        addGunAmmoLines(lines, ModUtils.getDisplayName(gun), seat.getGunRounds(), seat.getGunMagazineSize(), seat.getGunReloadTicks());
        return true;
    }

    /** Adds a loaded ammunition name to the Current Ammo list, once, skipping weapons with nothing loaded. */
    private static void addAmmoName(List<Component> names, Component name)
    {
        String text = name.getString();
        if (text.isEmpty())
            return;
        for (Component listed : names)
            if (listed.getString().equals(text))
                return;
        names.add(name);
    }

    private static int maxLineWidth(Font font, List<OrdnanceLine> lines)
    {
        int width = 0;
        for (OrdnanceLine line : lines)
            width = Math.max(width, font.width(line.text()));
        return width;
    }

    private static int healthColor(int healthPercent)
    {
        if (healthPercent >= 75)
            return HUD_GREEN;
        if (healthPercent >= 50)
            return HUD_YELLOW;
        if (healthPercent >= 25)
            return HUD_ORANGE;
        return HUD_RED;
    }

    private static int maxWidth(Font font, Component... lines)
    {
        int width = 0;
        for (Component line : lines)
            width = Math.max(width, font.width(line));
        return width;
    }

    private record OrdnanceLine(Component text, int color)
    {}

    /**
     * The readout for one of the driver's weapon banks.
     *
     * <p>
     * A bank firing mounted guns is reported as the gun it is, named and
     * counted exactly as the same weapon would be on a seat or a bipod, because
     * to the driver it is a machine gun and not an "ordnance bank". A bank firing
     * the vehicle's own ordnance gets the Shell/Bomb/Missile readiness line.
     */
    private static void addBankLine(List<OrdnanceLine> lines, Driveable driveable, boolean secondary, Component ammoName)
    {
        DriveableType type = driveable.getConfigType();
        EnumWeaponType weapon = type.weaponType(secondary);
        int reloadTicks = secondary ? driveable.getSecondaryReloadTicks() : driveable.getPrimaryReloadTicks();
        int left = driveable.getMagazineLeft(secondary);
        int size = driveable.getMagazineSize(secondary);

        if (weapon == EnumWeaponType.GUN)
        {
            GunType gun = type.getPilotGunType(secondary);
            if (gun != null)
                addGunAmmoLines(lines, ModUtils.getDisplayName(gun), left, size, reloadTicks);
            else
                addWeaponLine(lines, "hud.flansmodultimate.driveable.gun", reloadTicks, left > 0, left, size);
            return;
        }
        addOrdnanceLine(lines, weapon, reloadTicks, ammoName, left, size);
    }

    /** Appends a Shell/Bomb/Missile readiness line for a weapon bank, if that bank fires ordnance. */
    private static void addOrdnanceLine(List<OrdnanceLine> lines, EnumWeaponType weapon, int reloadTicks, Component ammoName, int magazineLeft, int magazineSize)
    {
        if (!EnumWeaponType.TAB_DRIVEABLES_TYPES.contains(weapon))
            return;
        addWeaponLine(lines, "hud.flansmodultimate.driveable." + weapon.name().toLowerCase(Locale.ROOT), reloadTicks, !ammoName.getString().isEmpty(), magazineLeft, magazineSize);
    }

    /**
     * The readiness line shared by driveable weapon banks and AA guns, so the two
     * read identically.
     *
     * <p>
     * A weapon is called ready whenever it is not reloading. A short delay
     * between shots deliberately does not show as a reload: a gunner holding the
     * trigger on an autocannon would otherwise see it flicker between reloading
     * and ready at the cyclic rate, which says nothing useful. A delay of a
     * second or more does, since the crew is then loading the next round; the
     * server folds it into the reload ticks, see {@link ShotCooldown#hudReloadTicks}.
     *
     * @param magazineSize
     *            rounds a full magazine holds; one or zero hides the count,
     *            since a weapon that reloads after every shot has none to show
     */
    private static void addWeaponLine(List<OrdnanceLine> lines, String labelKey, int reloadTicks, boolean hasAmmo, int magazineLeft, int magazineSize)
    {
        if (!hasAmmo)
        {
            lines.add(new OrdnanceLine(Component.translatable(labelKey + ".no_ammo"), HUD_RED));
            return;
        }
        if (reloadTicks > 0)
        {
            lines.add(new OrdnanceLine(Component.translatable(labelKey + ".reload_time", String.format(Locale.ROOT, "%.1f", reloadTicks / 20F)), HUD_RED));
            return;
        }
        Component ready = magazineSize > 1 ? Component.translatable(labelKey + ".ready_rounds", magazineLeft, magazineSize) : Component.translatable(labelKey + ".ready");
        lines.add(new OrdnanceLine(ready, HUD_GREEN));
    }

    private static Component compassDirection(float yaw)
    {
        float wrappedYaw = Mth.wrapDegrees(yaw);
        if (wrappedYaw >= -45F && wrappedYaw < 45F)
            return Component.translatable("hud.flansmodultimate.driveable.compass.south");
        if (wrappedYaw >= 45F && wrappedYaw < 135F)
            return Component.translatable("hud.flansmodultimate.driveable.compass.west");
        if (wrappedYaw >= -135F && wrappedYaw < -45F)
            return Component.translatable("hud.flansmodultimate.driveable.compass.east");
        return Component.translatable("hud.flansmodultimate.driveable.compass.north");
    }

    public static final HudOverlayPlatform.HudLayer DAMAGE_ABSORPTION = (g, partialTick, sw, sh) ->
    {
        if (!ModClientConfig.get().showArmorDamageAbsorptionBar || Minecraft.getInstance().options.hideGui || !HudOverlayPlatform.drawsSurvivalElements())
            return;

        LocalPlayer player = Minecraft.getInstance().player;
        boolean vanillaArmorVisible = player != null && player.getArmorValue() > 0;
        int top = HudOverlayPlatform.leftStatusRowTop(sh, vanillaArmorVisible);
        if (renderDamageAbsorptionArmorBar(player, g, sw / 2 - 91, top) && vanillaArmorVisible)
            HudOverlayPlatform.claimLeftStatusRow();
    };

    /** Draw the hit marker in the style selected in the client config, with fade-out alpha. */
    public static void renderHitMarker(GuiGraphics g, float partialTick, int sw, int sh)
    {
        if (ModClient.getHitMarkerTime() <= 0 || !ModClientConfig.get().showHitMarker)
            return;

        if (ModClientConfig.get().hitMarkerStyle == EnumHitMarkerStyle.ULTIMATE)
            renderUltimateHitMarker(g, partialTick, sw, sh);
        else
            renderClassicHitMarker(g, partialTick, sw, sh);
    }

    /** Flan's Mod 1.12.2 style: small icon at screen center. */
    private static void renderClassicHitMarker(GuiGraphics g, float partialTick, int sw, int sh)
    {
        float alpha = Math.max((ModClient.getHitMarkerTime() - 10F + partialTick) / 10F, 0F);

        ModClientConfig config = ModClientConfig.get();
        drawCenteredHitMarker(g, FlansModTextures.TEXTURE_GUI_BASICHITMARKER, sw, sh, config.hitMarkerRed, config.hitMarkerGreen, config.hitMarkerBlue, alpha * config.hitMarkerAlpha);
    }

    /**
     * Flan's Mod Ultimate 1.7.10 style: icon at screen center tinted by the kind of hit that was scored.
     * Red = no penetration, green = full damage, light blue = headshot, yellow = explosion.
     */
    private static void renderUltimateHitMarker(GuiGraphics g, float partialTick, int sw, int sh)
    {
        ModClientConfig config = ModClientConfig.get();
        float alpha = Mth.clamp((ModClient.getHitMarkerTime() - partialTick) / HIT_MARKER_FADE_TICKS, 0F, 1F) * config.hitMarkerAlpha;

        float red = config.hitMarkerRed;
        float green = config.hitMarkerGreen;
        float blue = config.hitMarkerBlue;

        if (ModClientConfig.get().fancyHitMarker)
        {
            if (ModClient.isHitMarkerExplosion())
            {
                red = 0.95F;
                green = 0.85F;
                blue = 0.3F;
            }
            else if (ModClient.isHitMarkerHeadshot())
            {
                red = 0F;
                green = 0.5F;
                blue = 1F;
            }
            else
            {
                // Two stage transition between red and green, to avoid going through yellow
                float penetration = Mth.clamp(ModClient.getHitMarkerPenAmount(), 0F, 1F);
                red = penetration < 0.5F ? 1F : 2F * (1F - penetration);
                green = penetration < 0.5F ? 2F * penetration : 1F;
                blue = 0F;
            }
        }

        // A content pack HitTexture keeps the legacy full screen overlay behaviour, as it is authored for it
        ResourceLocation customTexture = customHitTexture();
        if (customTexture != null)
            renderFullScreenOverlay(g, customTexture, sw, sh, red, green, blue, alpha);
        else
            drawCenteredHitMarker(g, ModClientConfig.get().hdHitMarker ? FlansModTextures.TEXTURE_GUI_FMUHITMARKERHD : FlansModTextures.TEXTURE_GUI_FMUHITMARKER, sw, sh, red, green, blue, alpha);
    }

    /**
     * Draw a hit marker texture whole, at a fixed on screen size, centered on the vanilla crosshair.
     * <p>
     * The uv extents match the claimed texture size, so the full image is sampled and scaled down
     * whatever its actual resolution is (16x16, the 32x32 HD variant or a content pack HitTexture).
     */
    private static void drawCenteredHitMarker(GuiGraphics g, ResourceLocation texture, int sw, int sh, float red, float green, float blue, float alpha)
    {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(red, green, blue, alpha);
        g.blit(texture, sw / 2 - HIT_MARKER_CENTER, sh / 2 - HIT_MARKER_CENTER, HIT_MARKER_SIZE, HIT_MARKER_SIZE, 0F, 0F, HIT_MARKER_SIZE, HIT_MARKER_SIZE, HIT_MARKER_SIZE, HIT_MARKER_SIZE);
        RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
    }

    /** The HitTexture of a held gun, which overrides the built-in hit marker, or null if no held gun defines one. */
    @Nullable
    private static ResourceLocation customHitTexture()
    {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player != null)
        {
            for (GunItem gunItem : ModUtils.getGunItemsInHands(player))
            {
                ResourceLocation hitTexture = gunItem.getConfigType().getHitTexture();
                if (hitTexture != null)
                    return hitTexture;
            }
        }
        return null;
    }

    /**
     * Blinding white overlay of a flashbang. It is held at full strength for most of
     * its time and then faded out, instead of the legacy hard cut back to normal.
     */
    public static final HudOverlayPlatform.HudLayer FLASH_BANG = (g, partialTick, sw, sh) ->
    {
        if (!ModClient.isInFlash() || ModClient.getFlashTime() <= 0 || Minecraft.getInstance().options.hideGui)
            return;

        float remaining = ModClient.getFlashTime() - partialTick;
        float fadeTicks = Math.max(1F, ModClient.getFlashDuration() * FLASH_FADE_FRACTION);
        float alpha = Mth.clamp(remaining / fadeTicks, 0F, 1F);
        renderFullScreenOverlay(g, FlansModTextures.TEXTURE_GUI_FLASH, sw, sh, 1F, 1F, 1F, alpha);
    };

    /** Flan's Mod Ultimate 1.7.10 style red flash shown while the player is wounded. */
    public static final HudOverlayPlatform.HudLayer WOUNDED_FLASH = (g, partialTick, sw, sh) ->
    {
        if (!ModClientConfig.get().showFlashesWhenWounded || ModClient.getWoundedTime() <= 0 || Minecraft.getInstance().options.hideGui)
            return;

        float alpha = Mth.clamp((ModClient.getWoundedTime() - partialTick) / WOUNDED_FLASH_FADE_TICKS, 0F, 1F);
        renderFullScreenOverlay(g, FlansModTextures.TEXTURE_GUI_BLOOD, sw, sh, 1F, 1F, 1F, alpha);
    };

    /** Half a pixel of shift when the given screen dimension is odd, so an even sized image stays exactly centered. */
    private static float halfPixelOffset(int screenSize)
    {
        return (screenSize & 1) == 0 ? 0F : 0.5F;
    }

    private static void renderFullScreenOverlay(GuiGraphics g, ResourceLocation texture, int sw, int sh, float red, float green, float blue, float alpha)
    {
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(red, green, blue, alpha);
        // The drawn rectangle is an even number of pixels wide, so on an odd screen width its center
        // would land half a pixel left of the screen center without this correction.
        g.pose().pushPose();
        g.pose().translate(halfPixelOffset(sw), 0F, 0F);
        g.blit(texture, sw / 2 - 2 * sh, 0, 0, 0, 4 * sh, sh, 4 * sh, sh);
        g.pose().popPose();
        RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
    }

    /** Fullscreen scope/helmet overlay; mirrors your old quad (centered square using screen height). */
    public static void renderScopeOverlay(GuiGraphics g, ResourceLocation texture, int sw, int sh)
    {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        g.blit(texture, sw / 2 - 2 * sh, 0, 0, 0, 4 * sh, sh, 4 * sh, sh);
    }

    private static boolean renderDamageAbsorptionArmorBar(LocalPlayer player, GuiGraphics g, int left, int top)
    {
        if (player == null)
            return false;

        double damageAbsorption = 0.0;
        double bulletAbsorption = 0.0;

        for (ItemStack stack : player.getArmorSlots())
        {
            if (!(stack.getItem() instanceof CustomArmorItem armorItem) || !SoleProtection.protects(stack, player))
                continue;

            ArmorType armorType = armorItem.getConfigType();
            damageAbsorption += armorType.getDefence();
            bulletAbsorption += armorType.getBulletDefence();
        }

        int absorptionPoints = toAbsorptionArmorPoints(Math.max(damageAbsorption, bulletAbsorption));
        if (absorptionPoints <= 0)
            return false;

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();

        for (int i = 0; i < 10; i++)
        {
            int x = left + i * 8;
            drawTintedArmorIcon(g, x, top, 0, ABSORPTION_EMPTY_RED, ABSORPTION_EMPTY_GREEN, ABSORPTION_EMPTY_BLUE, 0.65F);

            int point = i * 2 + 1;
            if (point < absorptionPoints)
                drawTintedArmorIcon(g, x, top, 2, ABSORPTION_ICON_RED, ABSORPTION_ICON_GREEN, ABSORPTION_ICON_BLUE, 1.0F);
            else if (point == absorptionPoints)
                drawTintedArmorIcon(g, x, top, 1, ABSORPTION_ICON_RED, ABSORPTION_ICON_GREEN, ABSORPTION_ICON_BLUE, 1.0F);
        }

        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.disableBlend();
        return true;
    }

    private static int toAbsorptionArmorPoints(double absorption)
    {
        return Mth.clamp((int) Math.round(absorption * 20.0), 0, 20);
    }

    private static void drawTintedArmorIcon(GuiGraphics g, int x, int y, int points, float red, float green, float blue, float alpha)
    {
        RenderSystem.setShaderColor(red, green, blue, alpha);
        HudOverlayPlatform.drawArmorIcon(g, x, y, points);
    }

    public static void renderPlayerAmmo(GuiGraphics g, int sw, int sh)
    {
        ModClientConfig config = ModClientConfig.get();
        if (!config.showAmmoHud)
            return;
        LocalPlayer spectatorCheck = Minecraft.getInstance().player;
        if (spectatorCheck != null && spectatorCheck.isSpectator())
            return;
        renderOffhandAmmoOverride(g, sw, sh);
        if (config.ammoHudLayout.isLegacy())
        {
            renderLegacyPlayerAmmo(g, sw, sh, config.ammoHudLayout);
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null)
            return;

        Font font = mc.font;

        for (InteractionHand hand : InteractionHand.values())
        {
            ItemStack stack = player.getItemInHand(hand);
            if (!isAmmoHudGun(stack))
                continue;

            GunItem gunItem = (GunItem) stack.getItem();
            GunType gunType = gunItem.getConfigType();

            // A bow shoots when it is let go, so it has no fire mode to show
            if (!gunType.isDrawn())
            {
                EnumFireMode currentMode = gunType.getFireMode(stack);
                String modeText = currentMode.getDisplayName();
                int modeX = (hand == InteractionHand.MAIN_HAND) ? sw / 2 + 96 : sw / 2 - 132 - font.width(modeText);
                int modeY = sh - 31;
                int modeColor = gunType.canSwitchFireMode(stack) ? 0xAAAAFF : 0x888888;
                g.drawString(font, modeText, modeX + 1, modeY + 1, 0x000000, false);
                g.drawString(font, modeText, modeX, modeY, modeColor, false);
            }

            int xAccum = 0;

            List<ItemStack> bulletStacks = gunItem.getBulletItemStackList(stack, Minecraft.getInstance().level.registryAccess());

            java.util.Map<ShootableItem, Integer> simpleAmmoTotals = new java.util.LinkedHashMap<>();
            java.util.Map<ShootableItem, ItemStack> simpleAmmoSamples = new java.util.LinkedHashMap<>();
            java.util.List<ItemStack> magazineAmmo = new java.util.ArrayList<>();

            for (ItemStack bulletStack : bulletStacks)
            {
                if (bulletStack == null || bulletStack.isEmpty())
                    continue;

                if (!(bulletStack.getItem() instanceof ShootableItem shootableItem))
                    continue;

                int roundsPerItem = shootableItem.getConfigType().getRoundsPerItem();
                if (roundsPerItem <= 1)
                {
                    simpleAmmoTotals.merge(shootableItem, bulletStack.getCount(), Integer::sum);
                    simpleAmmoSamples.putIfAbsent(shootableItem, bulletStack);
                }
                else
                {
                    magazineAmmo.add(bulletStack);
                }
            }

            for (java.util.Map.Entry<ShootableItem, Integer> entry : simpleAmmoTotals.entrySet())
            {
                ShootableItem shootableItem = entry.getKey();
                int totalCount = entry.getValue();
                ItemStack sampleStack = simpleAmmoSamples.get(shootableItem);

                int iconX = (hand == InteractionHand.MAIN_HAND) ? sw / 2 + 96 + xAccum : sw / 2 - 176 - xAccum;
                int iconY = sh - 19;

                g.renderItem(sampleStack, iconX, iconY);

                String s = totalCount > 1 ? String.valueOf(totalCount) : "";

                int textX = (hand == InteractionHand.MAIN_HAND) ? sw / 2 + 112 + xAccum : sw / 2 - 160 - xAccum;
                int textY = sh - 13;
                if (!s.isEmpty())
                {
                    g.drawString(font, s, textX + 1, textY + 1, 0x000000, false);
                    g.drawString(font, s, textX, textY, 0xFFFFFF, false);
                }

                xAccum += 16 + font.width(s);
            }

            for (ItemStack bulletStack : magazineAmmo)
            {
                int max = ((ShootableItem) bulletStack.getItem()).getConfigType().getRoundsPerItem();
                int remaining = ShootableItem.getRoundsRemaining(bulletStack);

                if (remaining <= 0)
                    continue;

                int iconX = (hand == InteractionHand.MAIN_HAND) ? sw / 2 + 96 + xAccum : sw / 2 - 176 - xAccum;
                int iconY = sh - 19;

                g.renderItem(bulletStack, iconX, iconY);
                g.renderItemDecorations(font, bulletStack, iconX, iconY);

                int stackCount = bulletStack.getCount();
                String s;
                if (stackCount > 1)
                    s = remaining + "/" + max + " x" + stackCount;
                else
                    s = remaining + "/" + max;

                int textX = (hand == InteractionHand.MAIN_HAND) ? sw / 2 + 112 + xAccum : sw / 2 - 160 - xAccum;
                int textY = sh - 13;
                g.drawString(font, s, textX + 1, textY + 1, 0x000000, false);
                g.drawString(font, s, textX, textY, 0xFFFFFF, false);

                xAccum += 16 + font.width(s);
            }
        }
    }

    /**
     * Names the ammo that an offhand stack is about to feed the main-hand gun. Holding a compatible stack
     * quietly decides the next reload, so the choice is written on the HUD rather than left to be discovered:
     * the player can see which type they are about to load without opening the preferred ammo screen.
     */
    private static void renderOffhandAmmoOverride(GuiGraphics g, int sw, int sh)
    {
        ModClientConfig config = ModClientConfig.get();
        if (config == null || !config.preferOffhandAmmoOnReload || !ModCommonConfig.preferOffhandAmmoOnReload())
            return;

        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null)
            return;

        ItemStack gunStack = player.getItemInHand(InteractionHand.MAIN_HAND);
        if (!isAmmoHudGun(gunStack))
            return;

        List<ShootableType> allowed = ((GunItem) gunStack.getItem()).getConfigType().getAmmoTypes(gunStack);
        if (allowed == null || allowed.isEmpty())
            return;

        // The stored preference is deliberately not read here: asking a gun for it writes a default back into
        // the stack, which a render pass must never do. Showing the offhand type whenever it is the one being
        // loaded says the same thing, and costs only a line the player sees while they hold compatible ammo.
        ItemStack offhandStack = player.getItemInHand(InteractionHand.OFF_HAND);
        if (GunReloader.offhandPreferredAmmo(allowed, offhandStack, null) == null)
            return;

        ShootableType offhandType = ((ShootableItem) offhandStack.getItem()).getConfigType();
        String name = ModUtils.getDisplayNameString(offhandType);
        Component text = Component.translatable("hud.flansmodultimate.offhand_ammo", name.isBlank() ? offhandType.getOriginalShortName() : name);
        Font font = mc.font;
        int x = sw / 2 - font.width(text) / 2;
        int y = sh - 43;
        g.drawString(font, text, x + 1, y + 1, 0x000000, false);
        g.drawString(font, text, x, y, 0xFFDD55, false);
    }

    private static boolean isAmmoHudGun(ItemStack stack)
    {
        return !stack.isEmpty() && stack.getItem() instanceof GunItem gunItem && !gunItem.getConfigType().isBayonetMode(stack) && !gunItem.getConfigType().isShootMelee();
    }

    private static void renderLegacyPlayerAmmo(GuiGraphics g, int sw, int sh, EnumAmmoHudLayout layout)
    {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null)
            return;

        for (InteractionHand hand : InteractionHand.values())
        {
            ItemStack gunStack = player.getItemInHand(hand);
            if (gunStack.isEmpty() || !(gunStack.getItem() instanceof GunItem gunItem))
                continue;

            renderLegacyAmmoHand(g, mc.font, gunStack, gunItem, hand, layout, sw, sh);
        }
    }

    private static void renderLegacyAmmoHand(GuiGraphics g, Font font, ItemStack gunStack, GunItem gunItem, InteractionHand hand, EnumAmmoHudLayout layout, int sw, int sh)
    {
        GunType gunType = gunItem.getConfigType();
        if (gunType.isBayonetMode(gunStack) || gunType.isShootMelee())
            return;
        EnumAmmoHudLayout.Placement placement = layout.placement(hand);
        int x = 0;

        for (ItemStack bulletStack : gunItem.getBulletItemStackList(gunStack, Minecraft.getInstance().level.registryAccess()))
        {
            if (bulletStack == null || bulletStack.isEmpty() || !(bulletStack.getItem() instanceof ShootableItem shootableItem))
                continue;

            int roundsPerItem = shootableItem.getConfigType().getRoundsPerItem();
            int remaining = roundsPerItem <= 1 ? bulletStack.getCount() : ShootableItem.getRoundsRemaining(bulletStack);
            if (remaining <= 0)
                continue;

            String text = legacyAmmoText(gunType, gunStack, bulletStack, roundsPerItem, remaining, layout);
            int iconX;
            int textX;
            if (hand == InteractionHand.MAIN_HAND)
            {
                iconX = sw / 2 + placement.iconX() + x;
                textX = sw / 2 + placement.textX() + x;
                x += 16 + font.width(text);
            }
            else
            {
                iconX = sw / 2 - placement.iconX() - x;
                x += 16 + font.width(text);
                textX = sw / 2 - placement.textX() - x;
            }

            int iconY = sh - placement.iconY();
            int textY = sh - placement.textY();
            g.renderItem(bulletStack, iconX, iconY);
            g.renderItemDecorations(font, bulletStack, iconX, iconY);
            g.drawString(font, text, textX, textY, 0x000000, false);
            g.drawString(font, text, textX + (hand == InteractionHand.MAIN_HAND ? 1 : -1), textY - 1, 0xFFFFFF, false);
        }
    }

    static String legacyAmmoText(GunType gunType, ItemStack gunStack, ItemStack bulletStack, int roundsPerItem, int remaining, EnumAmmoHudLayout layout)
    {
        if (roundsPerItem <= 1)
            return "";

        String text = remaining + "/" + roundsPerItem;
        if (bulletStack.getCount() > 1)
            text += " x" + bulletStack.getCount();
        if (gunType.canSwitchFireMode(gunStack))
        {
            String mode = gunType.getFireMode(gunStack).name();
            if (layout == EnumAmmoHudLayout.LEGACY_FANCY)
                mode = mode.replace("AUTO", "");
            text += (layout == EnumAmmoHudLayout.LEGACY_FANCY ? " [" : "[") + mode + "]";
        }
        return text;
    }

    public static void renderDigitalAmmo(GuiGraphics g, int sh)
    {
        if (!ModCommonConfig.get().enableDigitalAmmoSystem())
            return;

        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null)
            return;

        int numTypes = Math.min(LocalBulletManager.getNumTypes(), BAR_X_OFFSETS.length);

        RenderSystem.setShaderTexture(0, FlansModTextures.TEXTURE_GUI_AMMOGUI);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);

        int bgX = 10;
        int bgY = sh - 50;

        g.blit(FlansModTextures.TEXTURE_GUI_AMMOGUI, bgX, bgY, 0, 30, 120, 12, TEXTURE_WIDTH, TEXTURE_HEIGHT);

        for (int i = 0; i < numTypes; i++)
        {
            double amount = LocalBulletManager.getBullets(i + 1);
            double maxAmount = Math.max(1.0, ModCommonConfig.get().digitalAmmoMaxAmount());
            double percentage = Math.min(amount / maxAmount, 1.0);
            int barWidth = (int) (BAR_MAX_WIDTH * percentage);

            if (barWidth > 0)
            {
                int barX = (int) Math.round(bgX + BAR_X_OFFSETS[i]);
                int barY = bgY + 12;

                RenderSystem.setShaderTexture(0, FlansModTextures.TEXTURE_GUI_AMMOGUI);
                g.blit(FlansModTextures.TEXTURE_GUI_AMMOGUI, barX, barY, 2, 18, barWidth, BAR_HEIGHT, TEXTURE_WIDTH, TEXTURE_HEIGHT);
            }
        }

        RenderSystem.disableBlend();
    }

    /** Small binding reminders centred below the Teams banner and capture point indicators. */
    private static void renderTeamsControls(GuiGraphics g, int sw)
    {
        Minecraft mc = Minecraft.getInstance();
        PacketTeamsState state = TeamsClientState.get();
        if (!ModClientConfig.get().showTeamsControls || mc.player == null || mc.screen != null || state == null || !state.isEnabled() || !state.isRoundRunning())
            return;

        List<Component> hints = KeyInputHandler.teamsControlHints();
        if (hints.isEmpty())
            return;
        float scale = 0.6F;
        int width = hints.stream().mapToInt(mc.font::width).max().orElse(0);
        scale = Math.min(scale, (sw - 8F) / Math.max(1, width));
        g.pose().pushPose();
        g.pose().translate((sw - width * scale) / 2F, TeamsObjectiveHud.controlsTop(), 0);
        g.pose().scale(scale, scale, 1);
        g.fill(-2, -2, width + 2, hints.size() * LEGACY_HUD_LINE_HEIGHT, 0x66000000);
        for (int i = 0; i < hints.size(); i++)
            g.drawString(mc.font, hints.get(i), 0, i * LEGACY_HUD_LINE_HEIGHT, 0xFFCCCCCC, true);
        g.pose().popPose();
    }

    /**
     * Legacy Teams banner at the top of the screen: both team scores and colours, the map and
     * gametype names, the time left, and the local player's own score, kills and deaths.
     */
    public static void renderTeamInfo(GuiGraphics g, int sw)
    {
        // Rounds fought over capture points have a banner of their own.
        if (TeamsObjectiveHud.render(g, sw))
            return;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        PacketTeamsState state = TeamsClientState.get();
        if (player == null || mc.options.hideGui || state == null || !state.isEnabled() || state.getGameType().isBlank())
            return;

        PacketTeamsState.PlayerScore localScore = findPlayerScore(state, player.getGameProfile().getName());
        // Allied teams share a colour block and a score, so the banner counts sides rather than teams.
        List<Integer> sideIds = state.isSortedByTeam() ? state.getSideIds() : List.of();
        PacketTeamsState.TeamScore left = sideIds.size() == 2 ? state.getTeamScore(sideIds.get(0)) : null;
        PacketTeamsState.TeamScore right = sideIds.size() == 2 ? state.getTeamScore(sideIds.get(1)) : null;
        if (localScore == null || (state.getTeamScores().isEmpty() && state.isSortedByTeam()))
            return;

        int centre = sw / 2;
        Font font = mc.font;

        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
        g.blit(FlansModTextures.TEXTURE_GUI_TEAMSSCORES, centre - TEAM_INFO_HALF_WIDTH, 0, TEAM_INFO_U, TEAM_INFO_V, TEAM_INFO_HALF_WIDTH * 2, TEAM_INFO_HEIGHT, 256, 256);

        if (left != null && right != null)
        {
            drawTeamColourBlock(g, centre - TEAM_INFO_HALF_WIDTH, TEAM_COLOUR_LEFT_U, left.colour());
            drawTeamColourBlock(g, centre + TEAM_INFO_HALF_WIDTH - TEAM_COLOUR_WIDTH, TEAM_COLOUR_RIGHT_U, right.colour());
            RenderSystem.setShaderColor(1F, 1F, 1F, 1F);

            String leftScore = Integer.toString(left.score());
            String rightScore = Integer.toString(right.score());
            g.drawString(font, leftScore, centre - 36, 8, HUD_WHITE, true);
            g.drawString(font, rightScore, centre + 34 - font.width(rightScore), 8, HUD_WHITE, true);
        }
        else if (sideIds.size() > 2)
            drawSideScores(g, font, state, sideIds, centre);

        g.drawString(font, state.getGameType(), centre + 47, 8, HUD_WHITE, true);
        g.drawString(font, state.getMapName(), centre - 48 - font.width(state.getMapName()), 8, HUD_WHITE, true);

        String timeLeft = timeText(state);
        g.drawString(font, timeLeft, centre - font.width(timeLeft) / 2, 30, HUD_WHITE, true);

        g.drawString(font, Integer.toString(localScore.score()), centre - 7, 1, HUD_WHITE, true);
        g.drawString(font, Integer.toString(localScore.kills()), centre - 7, 9, HUD_WHITE, true);
        g.drawString(font, Integer.toString(localScore.deaths()), centre - 7, 17, HUD_WHITE, true);

        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
    }

    /** Remaining round time as m:ss, like the legacy banner. */
    private static String timeText(PacketTeamsState state)
    {
        return TeamsClientState.clock(state);
    }

    /** With more than two sides the banner has no end for each, so their scores go in a row under the clock, each in its colour. */
    private static void drawSideScores(GuiGraphics g, Font font, PacketTeamsState state, List<Integer> sideIds, int centre)
    {
        List<PacketTeamsState.TeamScore> sides = sideIds.stream().map(state::getTeamScore).filter(Objects::nonNull).toList();
        int gap = 10;
        int width = sides.stream().mapToInt(side -> font.width(Integer.toString(side.score()))).sum() + gap * Math.max(0, sides.size() - 1);
        int x = centre - width / 2;
        for (PacketTeamsState.TeamScore side : sides)
        {
            String score = Integer.toString(side.score());
            g.drawString(font, score, x, 40, 0xFF000000 | side.colour(), true);
            x += font.width(score) + gap;
        }
    }

    /** Tints one end of the banner with a team's colour. */
    private static void drawTeamColourBlock(GuiGraphics g, int x, int u, int colour)
    {
        RenderSystem.setShaderColor(((colour >> 16) & 0xFF) / 255F, ((colour >> 8) & 0xFF) / 255F, (colour & 0xFF) / 255F, 1F);
        g.blit(FlansModTextures.TEXTURE_GUI_TEAMSSCORES, x, 0, u, TEAM_COLOUR_V, TEAM_COLOUR_WIDTH, TEAM_INFO_HEIGHT, 256, 256);
    }

    @Nullable
    private static PacketTeamsState.PlayerScore findPlayerScore(PacketTeamsState state, String name)
    {
        return state.getTeamScores().stream().flatMap(team -> team.players().stream()).filter(entry -> entry.name().equalsIgnoreCase(name)).findFirst().orElse(null);
    }

    /** Bar under the crosshair filling up while a hold-to-throw grenade charges, turning green at full speed. */
    private static void renderGrenadeThrowCharge(GuiGraphics g, float partialTick, int sw, int sh)
    {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null || player.isSpectator())
            return;
        float charge = GrenadeThrowInput.chargeProgress(player, partialTick);
        if (charge < 0F)
            return;
        int left = (sw - THROW_CHARGE_BAR_WIDTH) / 2;
        int top = sh / 2 + THROW_CHARGE_BAR_OFFSET;
        g.fill(left - 1, top - 1, left + THROW_CHARGE_BAR_WIDTH + 1, top + THROW_CHARGE_BAR_HEIGHT + 1, THROW_CHARGE_BACKGROUND);
        int filled = Math.round(charge * THROW_CHARGE_BAR_WIDTH);
        g.fill(left, top, left + filled, top + THROW_CHARGE_BAR_HEIGHT, charge >= 1F ? THROW_CHARGE_FULL : THROW_CHARGE_FILL);
    }

    /** Medical tools reveal the living target in reach, independently of Teams state. */
    private static void renderHealingTarget(GuiGraphics g, int sw, int sh)
    {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null || mc.options.hideGui || player.isSpectator())
            return;
        boolean healing = false;
        for (InteractionHand hand : InteractionHand.values())
            if (player.getItemInHand(hand).getItem() instanceof ToolItem tool && tool.getConfigType().isHealPlayers())
                healing = true;
        if (!healing)
            return;
        Vec3 start = player.getEyePosition();
        Vec3 end = start.add(player.getViewVector(1F).scale(5D));
        HitResult block = mc.level.clip(new ClipContext(start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        end = block.getLocation();
        EntityHitResult hit = ProjectileUtil.getEntityHitResult(mc.level, player, start, end, player.getBoundingBox().expandTowards(end.subtract(start)).inflate(1D),
            entity -> entity instanceof LivingEntity living && living.isAlive() && !living.isSpectator());
        if (hit == null || !(hit.getEntity() instanceof LivingEntity target) || target instanceof IFlanDamageModel model && model.flansmodultimateDamageModel().isPresent())
            return;
        int percent = Mth.clamp(Math.round(target.getHealth() * 100F / Math.max(1F, target.getMaxHealth())), 0, 100);
        Component text = Component.translatable("hud.flansmodultimate.healing_target", target.getDisplayName(), Math.round(target.getHealth()), Math.round(target.getMaxHealth()), percent);
        g.drawString(mc.font, text, (sw - mc.font.width(text)) / 2, sh / 2 + 18, healthColor(percent), true);
    }

    /**
     * Kill feed in the bottom right corner: killer, weapon icon, an extra crosshair for a
     * headshot, and the victim, each line rising as newer kills come in.
     */
    public static void renderKillMessages(GuiGraphics g, int sw, int sh)
    {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui || KillMessageFeed.getMessages().isEmpty())
            return;

        Font font = mc.font;
        float scale = ModClientConfig.killFeedScale();
        g.pose().pushPose();
        g.pose().translate(sw - 6, sh - KILL_MESSAGE_BOTTOM, 0);
        g.pose().scale(scale, scale, 1F);
        for (KillMessageFeed.Entry message : KillMessageFeed.getMessages())
        {
            String killer = message.getKiller().getString();
            Component victimLabel = message.getVictim().copy();
            if (message.isWeaponKnown())
                victimLabel = victimLabel.copy().append(" [").append(message.getWeapon().getHoverName()).append("]");
            String victim = victimLabel.getString();
            String gap = message.isHeadshot() ? KILL_MESSAGE_HEADSHOT_GAP : KILL_MESSAGE_GAP;
            int textY = -message.getLine() * KILL_MESSAGE_LINE_HEIGHT;
            int iconY = textY - 4;

            Component line = Component.empty().append(message.getKiller()).append(Component.literal(gap)).append(victimLabel);
            g.drawString(font, line, -font.width(killer + gap + victim), textY, HUD_WHITE, true);

            if (!message.getWeapon().isEmpty())
                g.renderItem(message.getWeapon(), -font.width(gap + victim) + 6, iconY);

            if (message.isHeadshot())
            {
                RenderSystem.enableBlend();
                RenderSystem.defaultBlendFunc();
                RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
                g.blit(FlansModTextures.TEXTURE_GUI_HEADSHOTSYMBOL, -font.width(victim) - HEADSHOT_SYMBOL_SIZE - 3, iconY, HEADSHOT_SYMBOL_SIZE, HEADSHOT_SYMBOL_SIZE, 0F, 0F, HEADSHOT_SYMBOL_SHEET,
                    HEADSHOT_SYMBOL_SHEET, HEADSHOT_SYMBOL_SHEET, HEADSHOT_SYMBOL_SHEET);
            }
        }
        g.pose().popPose();
    }

    /** The men left of a ship's crew, for a ship that has one. */
    private static int drawCrew(GuiGraphics g, Font font, Driveable driveable, int x, int y)
    {
        int complement = driveable.getCrewComplement();
        if (complement <= 0)
            return y;
        int aboard = driveable.getCrewAboard();
        g.drawString(font, Component.translatable("hud.flansmodultimate.driveable.crew", aboard, complement), x, y, healthColor(Math.round(aboard * 100F / complement)), false);
        return y + LEGACY_HUD_LINE_HEIGHT;
    }

    /** @return where the next line goes */
    private static int drawStatusLines(GuiGraphics g, Font font, List<VehicleStatusLines.Line> lines, int x, int y)
    {
        for (VehicleStatusLines.Line line : lines)
        {
            g.drawString(font, line.text(), x, y, line.colour(), false);
            y += LEGACY_HUD_LINE_HEIGHT;
        }
        return y;
    }

    public static void renderVehicleDebug(GuiGraphics g, int sw, int sh)
    {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.options.hideGui)
            return;

        Driveable driveable = KeyInputHandler.resolveDriveable(player);
        if (driveable == null || driveable.getConfigType() == null || driveable == RemoteDroneClient.activeDrone(player) && RemoteDroneClient.hudSeat(player) == null)
            return;

        Font font = mc.font;
        float scale = ModClientConfig.vehicleHudScale();
        beginVehicleHudBlock(g, vehicleHudLeftX(), vehicleHudLeftY(), scale);
        int leftX = 0;
        int y = 0;
        g.drawString(font, ModUtils.getDisplayName(driveable.getConfigType()), leftX, y, HUD_WHITE, false);
        y += LEGACY_HUD_LINE_HEIGHT;

        DriveableData data = driveable.getDriveableData();
        if (data != null)
        {
            float totalHealth = 0F;
            float totalMaxHealth = 0F;
            for (DriveablePart part : data.getParts().values())
            {
                totalHealth += part.getHealth();
                totalMaxHealth += part.getMaxHealth();
            }
            if (totalMaxHealth > 0F)
            {
                int healthPercent = Mth.clamp(Math.round(totalHealth * 100F / totalMaxHealth), 0, 100);
                g.drawString(font, Component.translatable("hud.flansmodultimate.driveable.health", healthPercent, Math.round(totalHealth), Math.round(totalMaxHealth)), leftX, y,
                    healthColor(healthPercent), false);
                y += LEGACY_HUD_LINE_HEIGHT;
            }

            float tankSize = driveable.getConfigType().getFuelTankSize();
            if (tankSize > 0F)
            {
                int fuelPercent = Mth.clamp(Math.round(driveable.getFuel() * 100F / tankSize), 0, 100);
                g.drawString(font, Component.translatable("hud.flansmodultimate.driveable.fuel", fuelPercent), leftX, y, healthColor(fuelPercent), false);
                y += LEGACY_HUD_LINE_HEIGHT;
            }
            y = drawCrew(g, font, driveable, leftX, y);
            y = drawStatusLines(g, font, VehicleStatusLines.hull(driveable), leftX, y);
        }

        if (driveable.getConfigType().getOverheatLimit() > 0)
        {
            int heatPercent = (int) Math.min(100L, 100L * driveable.getWeaponHeat() / driveable.getConfigType().getOverheatLimit());
            Component heatText = driveable.isWeaponOverheated()
                ? Component.translatable("hud.flansmodultimate.driveable.overheated")
                : Component.translatable("hud.flansmodultimate.driveable.heat", heatPercent);
            g.drawString(font, heatText, leftX, y, driveable.isWeaponOverheated() ? 0xFF5555 : HUD_WHITE, false);
            y += LEGACY_HUD_LINE_HEIGHT;
        }
        int throttlePercent = DriveableControlPhysics.throttlePercent(driveable.getThrottle());
        double blocksPerTick = driveable.getDisplayedVelocity().length();
        double speed = ModClientConfig.get().driveableSpeedUnit.convert(blocksPerTick * 20D);
        Component throttleText = driveable.isEngineActive()
            ? Component.translatable("hud.flansmodultimate.driveable.throttle", throttlePercent)
            : Component.translatable("hud.flansmodultimate.driveable.engine_off");
        g.drawString(font, throttleText, leftX, y, HUD_WHITE, false);
        y += LEGACY_HUD_LINE_HEIGHT;
        g.drawString(font, VehicleStatusLines.speed(blocksPerTick, speed, ModClientConfig.get().driveableSpeedUnit.getSymbol()), leftX, y, HUD_WHITE, false);
        y += LEGACY_HUD_LINE_HEIGHT;
        if (driveable instanceof Plane)
        {
            double verticalSpeed = ModClientConfig.get().driveableVerticalSpeedUnit.convert(driveable.getDisplayedVelocity().y * 20D);
            g.drawString(font, Component.translatable("hud.flansmodultimate.driveable.vertical_speed", String.format(Locale.ROOT, "%+.1f", verticalSpeed),
                ModClientConfig.get().driveableVerticalSpeedUnit.getSymbol()), leftX, y, HUD_WHITE, false);
            y += LEGACY_HUD_LINE_HEIGHT;
        }

        Component gear = Component.translatable(driveable.isGearDeployed() ? "hud.flansmodultimate.driveable.gear.down" : "hud.flansmodultimate.driveable.gear.up");
        Component door = Component.translatable(driveable.isDoorOpen() ? "hud.flansmodultimate.driveable.door.open" : "hud.flansmodultimate.driveable.door.closed");
        g.drawString(font, gear, leftX, y, HUD_WHITE, false);
        y += LEGACY_HUD_LINE_HEIGHT;
        g.drawString(font, door, leftX, y, HUD_WHITE, false);
        // Air brakes are a pilot-held state with no model animation to read, so
        // the HUD is the only place the setting is visible.
        if (driveable instanceof Plane plane && plane.getPlaneType() != null && plane.getPlaneType().isHasAirBrake())
        {
            boolean airBrakeOn = plane.isAirBrakeDeployed();
            y += LEGACY_HUD_LINE_HEIGHT;
            g.drawString(font, Component.translatable(airBrakeOn ? "hud.flansmodultimate.driveable.air_brake.on" : "hud.flansmodultimate.driveable.air_brake.off"), leftX, y,
                airBrakeOn ? HUD_GOLD : HUD_WHITE, false);
        }
        if (driveable instanceof Plane plane && plane.getPlaneType() != null && plane.getPlaneType().isHasAfterBurner() && ModCommonConfig.enableAfterburners())
        {
            boolean armed = plane.isAfterburnerArmed();
            y += LEGACY_HUD_LINE_HEIGHT;
            g.drawString(font, Component.translatable(armed ? "hud.flansmodultimate.driveable.afterburner.on" : "hud.flansmodultimate.driveable.afterburner.off", plane.getPlaneType().getAfterBurnName()),
                leftX, y, plane.isAfterburnerBurning() ? HUD_GOLD : HUD_WHITE, false);
        }
        // The driver works the vehicle's weapon banks. A passenger works only the
        // gun on their own seat, so the driver's banks are none of their business.
        // Anyone else resolving to the driveable (a remote pilot) is the driver.
        Seat ridden = player.getVehicle() instanceof Seat seat ? seat : null;
        boolean atDriverControls = ridden == null || ridden.isDriverSeat();
        y = drawStatusLines(g, font, VehicleStatusLines.controls(driveable, atDriverControls), leftX, y + LEGACY_HUD_LINE_HEIGHT);
        AircraftCockpit.renderWarnings(driveable, g, font, leftX, y, LEGACY_HUD_LINE_HEIGHT);
        g.pose().popPose();

        boolean isVehicle = driveable instanceof Vehicle;
        boolean isPlane = driveable instanceof Plane;
        // Only the driver's aim reaches the turret. A passenger gunner traverses
        // their own seat, so read the angles back from whichever seat the local
        // player is actually sitting in.
        Seat gunnerSeat = player.getVehicle() instanceof Seat seat && !seat.isDriverSeat() ? seat : null;
        float driveableYaw = isVehicle ? driveable.getTurretYaw() : driveable.getYaw();
        float driveablePitch = isVehicle ? -driveable.getTurretPitch() : -driveable.getPitch();
        float yaw = gunnerSeat != null ? gunnerSeat.getHullAimYaw() : driveableYaw;
        float pitch = gunnerSeat != null ? -gunnerSeat.getAimPitch() : driveablePitch;
        Component yawText = Component.translatable("hud.flansmodultimate.driveable.yaw", Math.round(yaw));
        Component pitchText = Component.translatable("hud.flansmodultimate.driveable.pitch", Math.round(pitch));
        VehicleType vehicleType = isVehicle ? ((Vehicle) driveable).getVehicleType() : null;
        List<OrdnanceLine> ordnanceLines = new ArrayList<>();
        List<Component> ammoNames = new ArrayList<>();
        if (atDriverControls)
        {
            Component primaryAmmoName = driveable.getCurrentPrimaryAmmoName();
            Component secondaryAmmoName = driveable.getCurrentSecondaryAmmoName();
            addBankLine(ordnanceLines, driveable, false, primaryAmmoName);
            addBankLine(ordnanceLines, driveable, true, secondaryAmmoName);
            addAmmoName(ammoNames, primaryAmmoName);
            addAmmoName(ammoNames, secondaryAmmoName);
        }
        // A seat gun is named, with its rounds and its readiness, whoever sits
        // behind it, including a driver whose own seat mounts one.
        if (ridden != null && addSeatGunLine(ordnanceLines, driveable, ridden))
            addAmmoName(ammoNames, ridden.getGunAmmoName());
        Component ammoHeading = Component.translatable("hud.flansmodultimate.aa_gun.current_ammo");
        VehicleStatusLines.Line countermeasures = atDriverControls ? VehicleStatusLines.countermeasures(driveable) : null;
        boolean canSwitchAmmo = atDriverControls
            && (EnumWeaponType.TAB_DRIVEABLES_TYPES.contains(driveable.getConfigType().weaponType(false)) || EnumWeaponType.TAB_DRIVEABLES_TYPES.contains(driveable.getConfigType().weaponType(true)));
        Component switchAmmoText = Component.translatable("hud.flansmodultimate.driveable.switch_ammo", KeyInputHandler.getPreferredAmmoKeyName());
        Component nextAmmoName = canSwitchAmmo ? driveable.getNextAmmoName() : Component.empty();
        Component nextAmmoText = nextAmmoName.getString().isEmpty() ? null : Component.translatable("hud.flansmodultimate.driveable.next_ammo", nextAmmoName);
        Component rollText = Component.translatable("hud.flansmodultimate.driveable.roll", Math.round(driveable.getRoll()));
        long altitude = Math.round(driveable.getAltitude());
        float ceiling = driveable instanceof Plane plane && plane.getPlaneType() != null ? plane.getPlaneType().getFlightCeiling() : 0F;
        Component altitudeText = ceiling > 0F ? Component.translatable("hud.flansmodultimate.driveable.altitude_ceiling", altitude, Math.round(ceiling))
            : Component.translatable("hud.flansmodultimate.driveable.altitude", altitude);
        Component compassText = Component.translatable("hud.flansmodultimate.driveable.compass", compassDirection(driveable.getEntityFacingYaw(driveable.getYaw())));
        // Vehicles marked ShootWithOpenDoor arm their weapons with the door key, which the HUD reminds of
        String weaponArmingKey = driveable.isDoorOpen() ? "hud.flansmodultimate.driveable.weapon.ready" : "hud.flansmodultimate.driveable.weapon.disabled";
        Component weaponArmingText = atDriverControls && vehicleType != null && vehicleType.isShootWithOpenDoor() ? Component.translatable(weaponArmingKey, KeyInputHandler.getDoorKeyName()) : null;
        int rightWidth = maxWidth(font, yawText, pitchText, ammoHeading, rollText, altitudeText, compassText);
        if (countermeasures != null)
            rightWidth = Math.max(rightWidth, font.width(countermeasures.text()));
        if (canSwitchAmmo)
            rightWidth = Math.max(rightWidth, font.width(switchAmmoText));
        if (nextAmmoText != null)
            rightWidth = Math.max(rightWidth, font.width(nextAmmoText));
        if (weaponArmingText != null)
            rightWidth = Math.max(rightWidth, font.width(weaponArmingText));
        for (OrdnanceLine line : ordnanceLines)
            rightWidth = Math.max(rightWidth, font.width(line.text()));
        for (Component ammoName : ammoNames)
            rightWidth = Math.max(rightWidth, font.width(ammoName));
        int rightBlockX = vehicleHudRightX(sw, stableRightBlockWidth(ridden != null ? ridden.getId() : driveable.getId(), rightWidth), scale);
        beginVehicleHudBlock(g, rightBlockX, vehicleHudRightY(), scale);
        int hudRightX = 0;
        int rightY = 0;
        int rightLine = 0;
        g.drawString(font, yawText, hudRightX, rightY + LEGACY_HUD_LINE_HEIGHT * rightLine++, HUD_WHITE, false);
        g.drawString(font, pitchText, hudRightX, rightY + LEGACY_HUD_LINE_HEIGHT * rightLine++, HUD_WHITE, false);
        if (isPlane)
        {
            g.drawString(font, rollText, hudRightX, rightY + LEGACY_HUD_LINE_HEIGHT * rightLine++, HUD_WHITE, false);
            g.drawString(font, altitudeText, hudRightX, rightY + LEGACY_HUD_LINE_HEIGHT * rightLine++, HUD_WHITE, false);
            g.drawString(font, compassText, hudRightX, rightY + LEGACY_HUD_LINE_HEIGHT * rightLine++, HUD_WHITE, false);
        }
        for (OrdnanceLine line : ordnanceLines)
            g.drawString(font, line.text(), hudRightX, rightY + LEGACY_HUD_LINE_HEIGHT * rightLine++, line.color(), false);
        if (countermeasures != null)
            g.drawString(font, countermeasures.text(), hudRightX, rightY + LEGACY_HUD_LINE_HEIGHT * rightLine++, countermeasures.colour(), false);
        if (weaponArmingText != null)
            g.drawString(font, weaponArmingText, hudRightX, rightY + LEGACY_HUD_LINE_HEIGHT * rightLine++, driveable.isDoorOpen() ? HUD_GREEN : HUD_RED, false);
        if (!ammoNames.isEmpty())
        {
            // Listed in the same order as the weapon lines above.
            g.drawString(font, ammoHeading, hudRightX, rightY + LEGACY_HUD_LINE_HEIGHT * rightLine++, HUD_WHITE, false);
            for (Component ammoName : ammoNames)
                g.drawString(font, ammoName, hudRightX, rightY + LEGACY_HUD_LINE_HEIGHT * rightLine++, HUD_AMMO_GREEN, false);
        }

        if (nextAmmoText != null)
            g.drawString(font, nextAmmoText, hudRightX, rightY + LEGACY_HUD_LINE_HEIGHT * rightLine++, HUD_GOLD, false);
        if (canSwitchAmmo)
            g.drawString(font, switchAmmoText, hudRightX, rightY + LEGACY_HUD_LINE_HEIGHT * rightLine++, HUD_WHITE, false);
        g.pose().popPose();

        RadarHud.render(g, driveable, rightBlockX, vehicleHudRightY() + LEGACY_HUD_LINE_HEIGHT * rightLine * scale, sw - (float) ModClientConfig.vehicleHudOffset(ModClientConfig.VEHICLE_HUD_RIGHT_X),
            sh - KILL_MESSAGE_BOTTOM - KILL_MESSAGE_LINE_HEIGHT * ModClientConfig.killFeedLines() * ModClientConfig.killFeedScale(), atDriverControls);
        if (!ModClient.isDebug())
        {
            VehicleAttitudeHud.render(g, driveable, sw, sh);
            return;
        }

        Component id = Component.literal("Driveable #" + driveable.getId() + " / " + driveable.getShortName());
        Component position = Component.literal(String.format(Locale.ROOT, "XYZ %.2f / %.2f / %.2f", driveable.getX(), driveable.getY(), driveable.getZ()));
        Component rotation = Component.literal(String.format(Locale.ROOT, "YPR %.1f / %.1f / %.1f", driveable.getYaw(), driveable.getPitch(), driveable.getRoll()));
        Component turret = Component.literal(String.format(Locale.ROOT, "Turret %.1f / %.1f", driveable.getTurretYaw(), driveable.getTurretPitch()));
        Component input = Component.literal(String.format(Locale.ROOT, "Input 0x%05X", driveable.getInputMask()));
        int rightX = Math.max(LEGACY_HUD_LEFT, sw - 2 - maxWidth(font, id, position, rotation, turret, input));
        List<Component> debugLines = List.of(id, position, rotation, turret, input);
        int debugY = Math.max(LEGACY_HUD_TOP, sh - 2 - debugLines.size() * LEGACY_HUD_LINE_HEIGHT);
        for (Component line : debugLines)
        {
            g.drawString(font, line, rightX, debugY, HUD_GREEN, false);
            debugY += LEGACY_HUD_LINE_HEIGHT;
        }
    }
}
