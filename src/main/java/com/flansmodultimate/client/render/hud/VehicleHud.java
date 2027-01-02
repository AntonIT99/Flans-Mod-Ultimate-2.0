package com.flansmodultimate.client.render.hud;

import com.flansmodultimate.client.ModClient;
import com.flansmodultimate.client.RemoteDroneClient;
import com.flansmodultimate.client.input.KeyInputHandler;
import com.flansmodultimate.common.driveables.CentralGunControl;
import com.flansmodultimate.common.driveables.DriveableData;
import com.flansmodultimate.common.driveables.DriveablePart;
import com.flansmodultimate.common.driveables.EnumWeaponType;
import com.flansmodultimate.common.driveables.SeatInfo;
import com.flansmodultimate.common.driveables.damage.DriveableDeflector;
import com.flansmodultimate.common.driveables.damage.HullDeflector;
import com.flansmodultimate.common.driveables.physics.DriveableControlPhysics;
import com.flansmodultimate.common.driveables.physics.HoverDrive;
import com.flansmodultimate.common.driveables.physics.HoverSpec;
import com.flansmodultimate.common.entity.AAGun;
import com.flansmodultimate.common.entity.DeployedGun;
import com.flansmodultimate.common.entity.Driveable;
import com.flansmodultimate.common.entity.Plane;
import com.flansmodultimate.common.entity.Seat;
import com.flansmodultimate.common.entity.Vehicle;
import com.flansmodultimate.common.guns.ShotCooldown;
import com.flansmodultimate.common.types.AAGunType;
import com.flansmodultimate.common.types.DriveableType;
import com.flansmodultimate.common.types.GunType;
import com.flansmodultimate.config.EnumSpeedUnit;
import com.flansmodultimate.config.ModClientConfig;
import com.flansmodultimate.mixin.ToastComponentAccessor;
import com.flansmodultimate.util.ModUtils;
import com.mojang.blaze3d.platform.Window;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * The readouts of driveables, AA guns and deployed guns: one block at the left with the state of the machine and one at the right
 * with its aim and weapons. The short form shows what matters in a fight, the extended one writes everything out.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class VehicleHud
{
    private static final Pattern NUMBER = Pattern.compile("-?\\d+");
    private static final String KEY = "hud.flansmodultimate.driveable.";
    /** In the order of the regions of a shield. */
    private static final String[] SHIELD_SIDES = {"shield.front", "shield.rear", "shield.left", "shield.right"};
    private static final int WHITE = 0xFFFFFF;
    private static final int GREY = 0xC8C8C8;
    private static final int GREEN = 0x00FF00;
    private static final int AMMO_GREEN = 0x24FF62;
    private static final int GOLD = 0xDAA520;
    private static final int YELLOW = 0xFFD700;
    private static final int ORANGE = 0xFF8C00;
    /** Lighter than the other colours of the scale, since pure red is hard to read in small letters. */
    private static final int RED = 0xFF5555;
    /** Below this the short readout puts the figure behind the fuel bar. */
    private static final int LOW_FUEL_PERCENT = 50;
    private static final int DEBUG_LINE_HEIGHT = 10;

    /** Entity id of the seat, AA gun or deployed gun the player works, or -1. */
    private static int owner = -1;
    private static long ownedSince;
    /** Widest the right block has been for this owner and form, in font pixels. */
    private static int rightWidth;
    private static boolean rightExtended;
    /** How far the right block is moved down for Minecraft's pop-ups. */
    private static float toastShift;
    private static long lastFrame;
    private static float leftBottom;

    /** GUI pixels per font pixel of the readouts. */
    static float textScale()
    {
        Window window = Minecraft.getInstance().getWindow();
        return VehicleHudLayout.textScale(window.getWidth(), window.getHeight(), window.getGuiScale(), ModClientConfig.vehicleHudScale());
    }

    /** @return how far down the readout at the left reaches, in GUI pixels, or 0 without one */
    public static float leftBottom()
    {
        return leftBottom;
    }

    static void render(GuiGraphics g, float partialTick, int sw, int sh)
    {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        leftBottom = 0F;
        if (player == null || mc.options.hideGui)
            return;

        Entity mount = player.getVehicle();
        if (mount instanceof AAGun gun && gun.getConfigType() != null)
        {
            own(gun.getId());
            renderAAGun(g, gun, gun.getConfigType(), partialTick, sw, sh);
        }
        else if (mount instanceof DeployedGun gun && gun.getConfigType() != null)
        {
            own(gun.getId());
            renderDeployedGun(g, gun, gun.getConfigType(), sw, sh);
        }
        else
        {
            Driveable driveable = KeyInputHandler.resolveDriveable(player);
            if (driveable == null || driveable.getConfigType() == null || driveable == RemoteDroneClient.activeDrone(player) && RemoteDroneClient.hudSeat(player) == null)
            {
                owner = -1;
                return;
            }
            Seat ridden = mount instanceof Seat seat ? seat : null;
            own(ridden != null ? ridden.getId() : driveable.getId());
            renderDriveable(g, driveable, ridden, sw, sh);
        }
    }

    private static void own(int entity)
    {
        if (entity == owner)
            return;
        owner = entity;
        ownedSince = Util.getMillis();
        rightWidth = 0;
    }

    private static void renderAAGun(GuiGraphics g, AAGun gun, AAGunType type, float partialTick, int sw, int sh)
    {
        boolean extended = ModClientConfig.extendedVehicleHud();
        HudPanel left = new HudPanel();
        int healthPercent = type.getHealth() <= 0 ? 0 : Mth.clamp(Math.round(gun.getHealth() * 100F / type.getHealth()), 0, 100);
        if (extended)
            left.line(Component.translatable("hud.flansmodultimate.aa_gun.health", healthPercent, gun.getHealth(), type.getHealth()), healthColor(healthPercent));
        else
            left.bar(Component.translatable(KEY + "compact.health"), healthPercent / 100F, percentBelow(healthPercent, 100), healthColor(healthPercent));
        renderLeft(g, ModUtils.getDisplayName(type), left);

        Component yaw = Component.translatable("hud.flansmodultimate.aa_gun.yaw", Math.round(Mth.rotLerp(partialTick, gun.getPrevGunYaw(), gun.getGunYaw())));
        Component pitch = Component.translatable("hud.flansmodultimate.aa_gun.gun_pitch", Math.round(-Mth.lerp(partialTick, gun.getPrevGunPitch(), gun.getGunPitch())));
        HudPanel right = new HudPanel(HudPanel.NARROW);
        addAim(right, List.of(yaw, pitch), extended);
        // The mask is the authoritative loaded-state sync. The display name is
        // presentation data and can briefly be empty while a saved entity is
        // being spawned on the client.
        boolean loaded = gun.getAmmoMask() != 0;
        // An AA gun reads its readiness from the same builder a driveable shell
        // bank does, so the two say the same thing in the same words.
        List<VehicleStatusLines.Line> readiness = new ArrayList<>();
        Component ammo = loaded ? gun.getCurrentAmmoName() : Component.empty();
        if (extended || ammo.getString().isEmpty())
            addWeaponLine(readiness, KEY + "shell", gun.getHudReloadTicks(), loaded, gun.getMagazineLeft(), gun.getMagazineSize());
        else
            addLoadedLine(readiness, ammo, gun.getHudReloadTicks(), gun.getMagazineLeft(), gun.getMagazineSize());
        right.lines(readiness);
        if (extended && loaded)
            addAmmoNames(right, List.of(ammo));
        renderRight(g, right, sw, sh);
    }

    /** What a gunner on a deployed gun needs: what is loaded, how much of it is left and whether the gun is ready to fire. */
    private static void renderDeployedGun(GuiGraphics g, DeployedGun gun, GunType type, int sw, int sh)
    {
        Component name = ModUtils.getDisplayName(type);
        renderLeft(g, name, new HudPanel());
        List<VehicleStatusLines.Line> lines = new ArrayList<>();
        addGunAmmoLines(lines, name, gun.getRoundsLeft(), gun.getMagazineSize(), gun.getHudReloadTicks(), ModClientConfig.extendedVehicleHud());
        renderRight(g, new HudPanel(HudPanel.NARROW).lines(lines), sw, sh);
    }

    private static void renderDriveable(GuiGraphics g, Driveable driveable, @Nullable Seat ridden, int sw, int sh)
    {
        boolean extended = ModClientConfig.extendedVehicleHud();
        // The driver works the vehicle's weapon banks. A passenger works only the
        // gun on their own seat, so the driver's banks are none of their business.
        // Anyone else resolving to the driveable (a remote pilot) is the driver.
        boolean atDriverControls = ridden == null || ridden.isDriverSeat();
        boolean cockpit = !extended && FighterHud.isShown();
        float hint = extended ? 1F : VehicleHudLayout.hintAlpha(Util.getMillis() - ownedSince);

        HudPanel left = new HudPanel();
        addHull(left, driveable, extended);
        addMotion(left, driveable, extended);
        VehicleStatusLines.Line repair = atDriverControls ? VehicleStatusLines.repair(driveable) : null;
        if (repair != null)
            left.line(repair.text(), repair.colour());
        left.lines(AircraftCockpit.warningLines(driveable));
        left.line(Component.translatable(KEY + (extended ? "hint.compact" : "hint.extended"), KeyInputHandler.getExtendedHudKeyName()), GREY, hint);
        renderLeft(g, ModUtils.getDisplayName(driveable.getConfigType()), left);

        HudPanel right = new HudPanel(HudPanel.NARROW);
        addAttitude(right, driveable, ridden, cockpit, extended);
        addWeapons(right, driveable, ridden, atDriverControls, extended, hint);
        renderRight(g, right, sw, sh);

        float scale = textScale();
        float margin = ModClientConfig.vehicleHudOffset(ModClientConfig.VEHICLE_HUD_RIGHT_X);
        boolean block = !right.isEmpty() && ModClientConfig.vehicleHudShows(ModClientConfig.SHOW_VEHICLE_WEAPONS);
        float blockLeft = block ? rightX(sw, scale) : sw - margin;
        // Beside the block the radar starts at the top, where a pop-up would cover it.
        if (toastShift > 0F)
            blockLeft = Math.min(blockLeft, (float) sw - VehicleHudLayout.TOAST_WIDTH);
        float blockBottom = rightY() + (block ? right.height() * scale : 0F);
        RadarHud.render(g, driveable, new RadarHud.Space(blockLeft, blockBottom, sw - margin, ClientHudOverlays.killFeedTop(sh)), atDriverControls, extended, hint > 0F);
        if (ModClient.isDebug())
            renderDebug(g, driveable, sw, sh);
        else
            VehicleAttitudeHud.render(g, driveable, sw, sh);
    }

    /** Health, fuel, crew, flooding and the heat of the weapons. */
    private static void addHull(HudPanel panel, Driveable driveable, boolean extended)
    {
        DriveableData data = driveable.getDriveableData();
        if (data != null)
        {
            addHealth(panel, data, extended);
            addDeflector(panel, driveable, extended);
            addFuel(panel, driveable, extended);
            addHyperdrive(panel, driveable, extended);
            addCrew(panel, driveable, extended);
        }
        addHeat(panel, driveable, extended);
        panel.lines(VehicleStatusLines.hull(driveable, extended));
        panel.lines(VehicleStatusLines.rudder(driveable));
    }

    private static void addHealth(HudPanel panel, DriveableData data, boolean extended)
    {
        float health = 0F;
        float maxHealth = 0F;
        for (DriveablePart part : data.getParts().values())
        {
            health += part.getHealth();
            maxHealth += part.getMaxHealth();
        }
        if (maxHealth <= 0F)
            return;
        int percent = Mth.clamp(Math.round(health * 100F / maxHealth), 0, 100);
        if (extended)
            panel.line(Component.translatable(KEY + "health", percent, Math.round(health), Math.round(maxHealth)), healthColor(percent));
        else
            panel.bar(Component.translatable(KEY + "compact.health"), health / maxHealth, percentBelow(percent, 100), healthColor(percent));
    }

    private static void addDeflector(HudPanel panel, Driveable driveable, boolean extended)
    {
        DriveableDeflector deflector = driveable.getDeflector();
        if (deflector == null)
            return;
        HullDeflector shield = deflector.getState();
        int colour = deflector.getType().getColour();
        if (!extended)
        {
            panel.shield(Component.translatable(KEY + "compact.shield"), shield, colour);
            return;
        }
        for (int region = 0; region < shield.regions(); region++)
        {
            int percent = Math.round(shield.strength(region) * 100F);
            Component strength = shield.isBroken(region) ? Component.translatable(KEY + "shield.broken", percent) : Component.literal(percent + "%");
            panel.line(Component.translatable(KEY + (shield.regions() == 1 ? "shield" : SHIELD_SIDES[region]), strength), ShieldColours.of(shield, region, colour, Util.getMillis()));
        }
    }

    private static void addFuel(HudPanel panel, Driveable driveable, boolean extended)
    {
        float tank = driveable.getFuelCapacity();
        if (tank <= 0F)
            return;
        float share = driveable.getFuel() / tank;
        int percent = Mth.clamp(Math.round(share * 100F), 0, 100);
        if (extended)
            panel.line(Component.translatable(KEY + "fuel", percent), healthColor(percent));
        else
            panel.bar(Component.translatable(KEY + "compact.fuel"), share, percentBelow(percent, LOW_FUEL_PERCENT), healthColor(percent));
    }

    private static void addHyperdrive(HudPanel panel, Driveable driveable, boolean extended)
    {
        int tank = driveable.getConfigType().getHyperdriveTankSize();
        if (tank <= 0)
            return;
        float share = driveable.getHyperdriveFuel() / tank;
        int percent = Mth.clamp(Math.round(share * 100F), 0, 100);
        if (extended)
            panel.line(Component.translatable(KEY + "hyperdrive", percent), healthColor(percent));
        else
            panel.bar(Component.translatable(KEY + "compact.hyperdrive"), share, percentBelow(percent, LOW_FUEL_PERCENT), healthColor(percent));
    }

    private static void addCrew(HudPanel panel, Driveable driveable, boolean extended)
    {
        int complement = driveable.getCrewComplement();
        if (complement <= 0)
            return;
        int aboard = driveable.getCrewAboard();
        int colour = healthColor(Math.round(aboard * 100F / complement));
        if (extended)
            panel.line(Component.translatable(KEY + "crew", aboard, complement), colour);
        else
            panel.bar(Component.translatable(KEY + "compact.crew"), (float) aboard / complement, aboard < complement ? Component.literal(aboard + "/" + complement) : Component.empty(), colour);
    }

    private static void addHeat(HudPanel panel, Driveable driveable, boolean extended)
    {
        int limit = driveable.getConfigType().getOverheatLimit();
        if (limit <= 0)
            return;
        int percent = (int) Math.min(100L, 100L * driveable.getWeaponHeat() / limit);
        if (driveable.isWeaponOverheated())
            panel.line(Component.translatable(KEY + "overheated"), RED);
        else if (extended)
            panel.line(Component.translatable(KEY + "heat", percent), WHITE);
        else if (percent > 0)
            panel.bar(Component.translatable(KEY + "compact.heat"), percent / 100F, Component.empty(), healthColor(100 - percent));
    }

    /** Engine, speed and everything that is switched on or off. */
    private static void addMotion(HudPanel panel, Driveable driveable, boolean extended)
    {
        List<VehicleStatusLines.Setting> settings = VehicleStatusLines.settings(driveable);
        if (!extended)
        {
            panel.line(VehicleStatusLines.motion(driveable), WHITE);
            panel.lamps(settings.stream().map(VehicleStatusLines.Setting::lamp).toList());
            addHover(panel, driveable);
            return;
        }

        panel.line(driveable.isEngineActive() ? Component.translatable(KEY + "throttle", DriveableControlPhysics.throttlePercent(driveable.getThrottle())) : Component.translatable(KEY + "engine_off"),
            WHITE);
        double blocksPerTick = driveable.getDisplayedVelocity().length();
        EnumSpeedUnit unit = ModClientConfig.get().driveableSpeedUnit;
        panel.line(VehicleStatusLines.speed(blocksPerTick, unit.convert(blocksPerTick * 20D), unit.getSymbol()), WHITE);
        if (driveable instanceof Plane)
        {
            EnumSpeedUnit vertical = ModClientConfig.get().driveableVerticalSpeedUnit;
            panel.line(Component.translatable(KEY + "vertical_speed", String.format(Locale.ROOT, "%+.1f", vertical.convert(driveable.getDisplayedVelocity().y * 20D)), vertical.getSymbol()), WHITE);
        }
        panel.lines(settings.stream().map(VehicleStatusLines.Setting::line).toList());
        addHover(panel, driveable);
    }

    /** Boost energy of a hover vehicle, and the height it is set to where its driver can change that. */
    private static void addHover(HudPanel panel, Driveable driveable)
    {
        HoverSpec hover = driveable instanceof Vehicle vehicle && vehicle.getVehicleType() != null ? vehicle.getVehicleType().getHover() : null;
        if (hover == null)
            return;
        Vehicle vehicle = (Vehicle) driveable;
        if (hover.adjustable())
            panel.line(Component.translatable(KEY + "hover_height", String.format(Locale.ROOT, "%.1f", vehicle.getHoverHeight())), WHITE);
        if (hover.boosts())
        {
            float energy = vehicle.getBoostEnergy();
            boolean ready = vehicle.isBoosting() || energy >= HoverDrive.MINIMUM_BOOST_ENERGY;
            panel.bar(Component.translatable(KEY + "boost"), energy, Component.empty(), ready ? GREEN : GOLD);
        }
    }

    /** Where the turret, the seat's gun or the aircraft points. */
    private static void addAttitude(HudPanel panel, Driveable driveable, @Nullable Seat ridden, boolean cockpit, boolean extended)
    {
        boolean isVehicle = driveable instanceof Vehicle;
        // Only the driver's aim reaches the turret. A passenger gunner traverses
        // their own seat, so read the angles back from whichever seat the local
        // player is actually sitting in.
        Seat gunnerSeat = ridden != null && !ridden.isDriverSeat() ? ridden : null;
        float driveableYaw = isVehicle ? driveable.getTurretYaw() : driveable.getYaw();
        float driveablePitch = isVehicle ? -driveable.getTurretPitch() : -driveable.getPitch();
        Component yaw = Component.translatable(KEY + "yaw", Math.round(gunnerSeat != null ? gunnerSeat.getHullAimYaw() : driveableYaw));
        Component pitch = Component.translatable(KEY + "pitch", Math.round(gunnerSeat != null ? -gunnerSeat.getAimPitch() : driveablePitch));
        if (driveable instanceof Plane plane)
            addPlaneAttitude(panel, plane, yaw, pitch, gunnerSeat != null, cockpit, extended);
        else
            addAim(panel, List.of(yaw, pitch), extended);
    }

    private static void addPlaneAttitude(HudPanel panel, Plane plane, Component yaw, Component pitch, boolean gunner, boolean cockpit, boolean extended)
    {
        Component roll = Component.translatable(KEY + "roll", Math.round(plane.getRoll()));
        long altitude = Math.round(plane.getAltitude());
        float ceiling = plane.getPlaneType() != null ? plane.getPlaneType().getFlightCeiling() : 0F;
        Component height = ceiling > 0F ? Component.translatable(KEY + "altitude_ceiling", altitude, Math.round(ceiling)) : Component.translatable(KEY + "altitude", altitude);
        Component compass = compassDirection(plane.getEntityFacingYaw(plane.getYaw()));
        if (extended)
        {
            addAim(panel, List.of(yaw, pitch, roll, height, Component.translatable(KEY + "compass", compass)), true);
            return;
        }

        // The compass takes the place of the aircraft's own yaw, and the radar screen or the cockpit display that of the compass.
        if (gunner)
            addAim(panel, List.of(yaw, pitch), false);
        if (cockpit)
        {
            panel.line(height, WHITE);
            return;
        }
        addAim(panel, gunner ? List.of(roll) : List.of(pitch, roll), false);
        addAim(panel, RadarHud.isShown(plane) ? List.of(height) : List.of(height, compass), false);
    }

    /** The figures share a line where they fit on one with long numbers too, so that they do not jump while the numbers change. */
    private static void addAim(HudPanel panel, List<Component> figures, boolean extended)
    {
        Component joined = VehicleStatusLines.join(figures);
        String widest = NUMBER.matcher(joined.getString()).replaceAll("-000");
        if (extended || Minecraft.getInstance().font.width(widest) > HudPanel.NARROW)
            figures.forEach(figure -> panel.line(figure, WHITE));
        else
            panel.line(joined, WHITE);
    }

    private static void addWeapons(HudPanel panel, Driveable driveable, @Nullable Seat ridden, boolean atDriverControls, boolean extended, float hint)
    {
        List<VehicleStatusLines.Line> weapons = new ArrayList<>();
        List<Component> ammoNames = new ArrayList<>();
        if (atDriverControls)
        {
            addBank(weapons, ammoNames, driveable, false, extended);
            addBank(weapons, ammoNames, driveable, true, extended);
        }
        // A seat gun is named, with its rounds and its readiness, whoever sits
        // behind it, including a driver whose own seat mounts one.
        if (ridden != null && addSeatGunLine(weapons, driveable, ridden, null, extended))
            addAmmoName(weapons, ammoNames, ridden.getGunAmmoName(), extended);
        if (atDriverControls)
            addSharedGuns(weapons, ammoNames, driveable, extended);
        panel.lines(weapons);

        VehicleStatusLines.Line countermeasures = atDriverControls ? VehicleStatusLines.countermeasures(driveable) : null;
        if (countermeasures != null)
            panel.line(countermeasures.text(), countermeasures.colour());
        // Vehicles marked ShootWithOpenDoor arm their weapons with the door key, which the HUD reminds of
        if (atDriverControls && driveable instanceof Vehicle vehicle && vehicle.getVehicleType() != null && vehicle.getVehicleType().isShootWithOpenDoor())
            panel.line(Component.translatable(KEY + (driveable.isDoorOpen() ? "weapon.ready" : "weapon.disabled"), KeyInputHandler.getDoorKeyName()), driveable.isDoorOpen() ? GREEN : RED);

        // Listed in the same order as the weapon lines above. The short form has them there already.
        if (extended)
            addAmmoNames(panel, ammoNames);
        if (atDriverControls)
            addAmmoSwitch(panel, driveable, extended, hint);
    }

    /** What the driver loads next and the key that changes it. */
    private static void addAmmoSwitch(HudPanel panel, Driveable driveable, boolean extended, float hint)
    {
        DriveableType type = driveable.getConfigType();
        boolean canSwitchAmmo = EnumWeaponType.TAB_DRIVEABLES_TYPES.contains(type.weaponType(false)) || EnumWeaponType.TAB_DRIVEABLES_TYPES.contains(type.weaponType(true));
        if (!canSwitchAmmo)
            return;
        Component next = driveable.getNextAmmoName();
        if (!next.getString().isEmpty())
            panel.line(Component.translatable(KEY + (extended ? "next_ammo" : "compact.next_ammo"), next), GOLD);
        panel.line(Component.translatable(KEY + "switch_ammo", KeyInputHandler.getPreferredAmmoKeyName()), GREY, hint);
    }

    private static void addAmmoNames(HudPanel panel, List<Component> names)
    {
        if (!names.isEmpty())
            panel.line(Component.translatable("hud.flansmodultimate.aa_gun.current_ammo"), WHITE);
        names.forEach(name -> panel.line(name, AMMO_GREEN));
    }

    private static Component percentBelow(int percent, int limit)
    {
        return percent < limit ? Component.literal(percent + "%") : Component.empty();
    }

    /** The name stands in a box of its own, so that a long one does not widen the box of the readout below. */
    private static void renderLeft(GuiGraphics g, Component name, HudPanel panel)
    {
        float scale = textScale();
        float y = ModClientConfig.vehicleHudOffset(ModClientConfig.VEHICLE_HUD_LEFT_Y);
        float x = ModClientConfig.vehicleHudOffset(ModClientConfig.VEHICLE_HUD_LEFT_X);
        float panelY = y;
        if (ModClientConfig.vehicleHudShows(ModClientConfig.SHOW_VEHICLE_NAME))
        {
            HudPanel title = new HudPanel().line(name, WHITE);
            title.render(g, x, y, scale);
            leftBottom = y + title.height() * scale;
            panelY = snap(y + title.pitch() * scale);
        }
        if (panel.isEmpty() || !ModClientConfig.vehicleHudShows(ModClientConfig.SHOW_VEHICLE_STATUS))
            return;
        panel.render(g, x, panelY, scale);
        leftBottom = panelY + panel.height() * scale;
    }

    /**
     * The right block keeps the place of the greatest width it has had while the player stays at the same seat or gun. Ammunition names differ
     * in length, so measuring each frame alone would slide the right-anchored block sideways every time the ammunition is switched.
     */
    private static void renderRight(GuiGraphics g, HudPanel panel, int sw, int sh)
    {
        boolean extended = ModClientConfig.extendedVehicleHud();
        rightWidth = extended == rightExtended ? Math.max(rightWidth, panel.width()) : panel.width();
        rightExtended = extended;
        float scale = textScale();
        moveForToasts(sw, sh);
        if (ModClientConfig.vehicleHudShows(ModClientConfig.SHOW_VEHICLE_WEAPONS))
            panel.render(g, rightX(sw, scale), rightY(), scale);
    }

    /** Left edge of the right block, which is anchored by its right edge and never runs off the left of the screen. */
    private static float rightX(int sw, float scale)
    {
        return snap(Math.max(0F, sw - ModClientConfig.vehicleHudOffset(ModClientConfig.VEHICLE_HUD_RIGHT_X) - rightWidth * scale));
    }

    private static float rightY()
    {
        return snap(Math.max(ModClientConfig.vehicleHudOffset(ModClientConfig.VEHICLE_HUD_RIGHT_Y), toastShift));
    }

    private static void moveForToasts(int sw, int sh)
    {
        Minecraft mc = Minecraft.getInstance();
        int slots = ((ToastComponentAccessor) mc.getToasts()).flansmodultimateOccupiedSlots().length();
        float bottom = VehicleHudLayout.toastBottom(slots, sw, sh, sw - (float) ModClientConfig.vehicleHudOffset(ModClientConfig.VEHICLE_HUD_RIGHT_X));
        long now = Util.getMillis();
        toastShift = VehicleHudLayout.ease(toastShift, bottom > 0F ? bottom + RadarLayout.GAP : 0F, now - lastFrame);
        lastFrame = now;
    }

    /** Text only stays sharp when it starts on a whole pixel of the screen. */
    private static float snap(float position)
    {
        float guiScale = (float) Minecraft.getInstance().getWindow().getGuiScale();
        return Math.round(position * guiScale) / guiScale;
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
    private static void addGunAmmoLines(List<VehicleStatusLines.Line> lines, Component gunName, int rounds, int magazineSize, int reloadTicks, boolean extended)
    {
        if (rounds < 0)
            return;
        if (reloadTicks > 0)
        {
            String key = extended ? "hud.flansmodultimate.gun.reloading" : KEY + "compact.reloading";
            lines.add(new VehicleStatusLines.Line(Component.translatable(key, gunName, String.format(Locale.ROOT, "%.1f", reloadTicks / 20F)), RED));
            return;
        }
        lines.add(rounds == 0
            ? new VehicleStatusLines.Line(Component.translatable("hud.flansmodultimate.gun.no_ammo", gunName), RED)
            : new VehicleStatusLines.Line(Component.translatable("hud.flansmodultimate.gun.rounds", gunName, rounds, Math.max(magazineSize, rounds)), AMMO_GREEN));
        // magazineSize is the capacity recorded at the last restock, so it can only
        // lag behind rounds if a restock has not been seen yet; max keeps the pair sane.
    }

    /** The guns the driver shares with their gunners, each with the key that fires it, which is not that of the driver's own weapons. */
    private static void addSharedGuns(List<VehicleStatusLines.Line> weapons, List<Component> ammoNames, Driveable driveable, boolean extended)
    {
        for (Seat seat : driveable.getSeats())
            if (seat != null && CentralGunControl.isShared(driveable, seat) && addSeatGunLine(weapons, driveable, seat, KeyInputHandler.getFireSeatGunsKeyName(), extended))
                addAmmoName(weapons, ammoNames, seat.getGunAmmoName(), extended);
    }

    /**
     * The seat gun line for the seat a player is riding, or for one whose gun the driver shares. The gun's name comes from
     * the driveable's own definition, which the client already has, so only the
     * numbers travel.
     *
     * @param fireKey
     *            the key to name before the gun, or null where it is the usual fire key
     * @return whether the seat mounts a gun and so got a line
     */
    private static boolean addSeatGunLine(List<VehicleStatusLines.Line> lines, Driveable driveable, Seat seat, @Nullable Component fireKey, boolean extended)
    {
        if (seat.getGunRounds() < 0 || driveable.getConfigType() == null)
            return false;
        SeatInfo info = driveable.getConfigType().getSeat(seat.getSeatIndex());
        GunType gun = info == null ? null : info.getGunType();
        if (gun == null)
            return false;
        Component name = ModUtils.getDisplayName(gun);
        if (fireKey != null)
            name = Component.literal("[").append(fireKey).append("] ").append(name);
        addGunAmmoLines(lines, name, seat.getGunRounds(), seat.getGunMagazineSize(), seat.getGunReloadTicks(), extended);
        return true;
    }

    /**
     * Adds a loaded ammunition name to the Current Ammo list, once, skipping weapons with nothing loaded. The short form has no
     * such list and puts the name below its weapon.
     */
    private static void addAmmoName(List<VehicleStatusLines.Line> weapons, List<Component> names, Component name, boolean extended)
    {
        String text = name.getString();
        if (text.isEmpty())
            return;
        for (Component listed : names)
            if (listed.getString().equals(text))
                return;
        names.add(name);
        if (!extended)
            weapons.add(new VehicleStatusLines.Line(name, AMMO_GREEN));
    }

    /** From green to red by what is left of something. */
    static int healthColor(int healthPercent)
    {
        if (healthPercent >= 75)
            return GREEN;
        if (healthPercent >= 50)
            return YELLOW;
        if (healthPercent >= 25)
            return ORANGE;
        return RED;
    }

    /** One of the driver's weapon banks and what is loaded in it. The short form takes a single line for both where it can. */
    private static void addBank(List<VehicleStatusLines.Line> weapons, List<Component> ammoNames, Driveable driveable, boolean secondary, boolean extended)
    {
        Component ammo = secondary ? driveable.getCurrentSecondaryAmmoName() : driveable.getCurrentPrimaryAmmoName();
        EnumWeaponType weapon = driveable.getConfigType().weaponType(secondary);
        if (!extended && !ammo.getString().isEmpty() && EnumWeaponType.TAB_DRIVEABLES_TYPES.contains(weapon))
        {
            int reloadTicks = secondary ? driveable.getSecondaryReloadTicks() : driveable.getPrimaryReloadTicks();
            addLoadedLine(weapons, ammo, reloadTicks, driveable.getMagazineLeft(secondary), driveable.getMagazineSize(secondary));
            return;
        }
        addBankLine(weapons, driveable, secondary, ammo, extended);
        addAmmoName(weapons, ammoNames, ammo, extended);
    }

    /** Names what is loaded: green when it is ready to fire, red with the seconds left while it is being loaded. */
    private static void addLoadedLine(List<VehicleStatusLines.Line> lines, Component ammo, int reloadTicks, int magazineLeft, int magazineSize)
    {
        if (reloadTicks > 0)
            lines.add(new VehicleStatusLines.Line(Component.translatable(KEY + "compact.reloading", ammo, String.format(Locale.ROOT, "%.1f", reloadTicks / 20F)), RED));
        else
            lines.add(new VehicleStatusLines.Line(magazineSize > 1 ? Component.translatable("hud.flansmodultimate.gun.rounds", ammo, magazineLeft, magazineSize) : ammo, GREEN));
    }

    /**
     * The readout for one of the driver's weapon banks.
     *
     * <p>
     * A bank firing mounted guns is reported as the gun it is, named and
     * counted exactly as the same weapon would be on a seat or a bipod, because
     * to the driver it is a machine gun and not an "ordnance bank". A bank firing
     * the vehicle's own ordnance gets the Shell/Bomb/Missile readiness line.
     */
    private static void addBankLine(List<VehicleStatusLines.Line> lines, Driveable driveable, boolean secondary, Component ammoName, boolean extended)
    {
        if (!driveable.hasMountedWeapon(secondary))
            return;
        DriveableType type = driveable.getConfigType();
        EnumWeaponType weapon = type.weaponType(secondary);
        int reloadTicks = secondary ? driveable.getSecondaryReloadTicks() : driveable.getPrimaryReloadTicks();
        int left = driveable.getMagazineLeft(secondary);
        int size = driveable.getMagazineSize(secondary);

        if (weapon == EnumWeaponType.GUN)
        {
            GunType gun = type.getPilotGunType(secondary);
            if (gun != null)
                addGunAmmoLines(lines, ModUtils.getDisplayName(gun), left, size, reloadTicks, extended);
            else
                addWeaponLine(lines, "hud.flansmodultimate.driveable.gun", reloadTicks, left > 0, left, size);
            return;
        }
        addOrdnanceLine(lines, weapon, reloadTicks, ammoName, left, size);
    }

    /** Appends a Shell/Bomb/Missile readiness line for a weapon bank, if that bank fires ordnance. */
    private static void addOrdnanceLine(List<VehicleStatusLines.Line> lines, EnumWeaponType weapon, int reloadTicks, Component ammoName, int magazineLeft, int magazineSize)
    {
        if (!EnumWeaponType.TAB_DRIVEABLES_TYPES.contains(weapon))
            return;
        addWeaponLine(lines, KEY + weapon.name().toLowerCase(Locale.ROOT), reloadTicks, !ammoName.getString().isEmpty(), magazineLeft, magazineSize);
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
    private static void addWeaponLine(List<VehicleStatusLines.Line> lines, String labelKey, int reloadTicks, boolean hasAmmo, int magazineLeft, int magazineSize)
    {
        if (!hasAmmo)
        {
            lines.add(new VehicleStatusLines.Line(Component.translatable(labelKey + ".no_ammo"), RED));
            return;
        }
        if (reloadTicks > 0)
        {
            lines.add(new VehicleStatusLines.Line(Component.translatable(labelKey + ".reload_time", String.format(Locale.ROOT, "%.1f", reloadTicks / 20F)), RED));
            return;
        }
        Component ready = magazineSize > 1 ? Component.translatable(labelKey + ".ready_rounds", magazineLeft, magazineSize) : Component.translatable(labelKey + ".ready");
        lines.add(new VehicleStatusLines.Line(ready, GREEN));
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

    private static void renderDebug(GuiGraphics g, Driveable driveable, int sw, int sh)
    {
        Font font = Minecraft.getInstance().font;
        List<Component> lines = List.of(Component.literal("Driveable #" + driveable.getId() + " / " + driveable.getShortName()),
            Component.literal(String.format(Locale.ROOT, "XYZ %.2f / %.2f / %.2f", driveable.getX(), driveable.getY(), driveable.getZ())),
            Component.literal(String.format(Locale.ROOT, "YPR %.1f / %.1f / %.1f", driveable.getYaw(), driveable.getPitch(), driveable.getRoll())),
            Component.literal(String.format(Locale.ROOT, "Turret %.1f / %.1f", driveable.getTurretYaw(), driveable.getTurretPitch())),
            Component.literal(String.format(Locale.ROOT, "Input 0x%05X", driveable.getInputMask())));
        int x = Math.max(2, sw - 2 - lines.stream().mapToInt(font::width).max().orElse(0));
        int y = Math.max(2, sh - 2 - lines.size() * DEBUG_LINE_HEIGHT);
        for (Component line : lines)
        {
            g.drawString(font, line, x, y, GREEN, false);
            y += DEBUG_LINE_HEIGHT;
        }
    }
}
