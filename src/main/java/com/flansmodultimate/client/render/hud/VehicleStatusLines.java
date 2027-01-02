package com.flansmodultimate.client.render.hud;

import com.flansmodultimate.client.input.KeyInputHandler;
import com.flansmodultimate.common.driveables.DriveableData;
import com.flansmodultimate.common.driveables.DriveablePart;
import com.flansmodultimate.common.driveables.EnumDriveablePart;
import com.flansmodultimate.common.driveables.EnumPlaneMode;
import com.flansmodultimate.common.driveables.physics.DriveableControlPhysics;
import com.flansmodultimate.common.entity.Driveable;
import com.flansmodultimate.common.entity.Plane;
import com.flansmodultimate.common.entity.Vehicle;
import com.flansmodultimate.common.types.DriveableType;
import com.flansmodultimate.common.types.PlaneType;
import com.flansmodultimate.config.EnumSpeedUnit;
import com.flansmodultimate.config.ModClientConfig;
import com.flansmodultimate.config.ModCommonConfig;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** Lines of the vehicle readout that only some driveables have, or only at times: flooding, repairs, flaps, countermeasures, Mach number. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class VehicleStatusLines
{
    private static final int WHITE = 0xFFFFFF;
    private static final int GREEN = 0x00FF00;
    private static final int GOLD = 0xDAA520;
    private static final int RED = 0xFF5555;

    private static final String KEY = "hud.flansmodultimate.driveable.";

    /** From here on a driveable counts as whole; the health of many parts does not add up to exactly 100. */
    private static final float WHOLE_PERCENT = 99.95F;

    /** Speed of sound in blocks per tick. */
    private static final double SPEED_OF_SOUND = 343D / 20D;
    /** The compartments that keep a ship afloat. */
    private static final List<EnumDriveablePart> HULL = List.of(EnumDriveablePart.BOW, EnumDriveablePart.MIDSECTION, EnumDriveablePart.STEERING, EnumDriveablePart.LEFT, EnumDriveablePart.RIGHT,
        EnumDriveablePart.PORT, EnumDriveablePart.STARBOARD, EnumDriveablePart.STERN);

    record Line(Component text, int colour)
    {}

    /**
     * Something that is switched on or off.
     *
     * @param text
     *            the whole line for the extended readout
     * @param label
     *            the name on its lamp
     * @param colour
     *            its colour while it is on
     */
    record Setting(Component text, Component label, boolean on, int colour)
    {
        Line line()
        {
            return new Line(text, on ? colour : WHITE);
        }

        HudPanel.Lamp lamp()
        {
            return new HudPanel.Lamp(label, on, colour);
        }
    }

    /** How much water a ship has taken, by what is left of its hull, after the Labjac Edition. */
    enum Flooding
    {
        NONE(WHITE), MINOR(GREEN), HEAVY(GOLD), SEVERE(RED), ABANDON(RED);

        private final int colour;

        Flooding(int colour)
        {
            this.colour = colour;
        }

        static Flooding of(float hullPercent)
        {
            if (hullPercent >= WHOLE_PERCENT)
                return NONE;
            if (hullPercent > 75F)
                return MINOR;
            if (hullPercent > 40F)
                return HEAVY;
            return hullPercent > 10F ? SEVERE : ABANDON;
        }
    }

    enum Repair
    {
        RUNNING(GOLD), THROTTLE(WHITE), LAND(WHITE), READY(GREEN);

        private final int colour;

        Repair(int colour)
        {
            this.colour = colour;
        }

        /** @return null while there is nothing to repair */
        @Nullable
        static Repair of(boolean repairing, boolean damaged, boolean stopped, boolean grounded)
        {
            if (repairing)
                return RUNNING;
            if (!damaged)
                return null;
            if (!grounded)
                return LAND;
            return stopped ? READY : THROTTLE;
        }
    }

    /**
     * What a ship's hull is doing, below its crew.
     *
     * @param always
     *            whether to say so of a dry ship as well
     */
    static List<Line> hull(Driveable driveable, boolean always)
    {
        DriveableData data = driveable.getDriveableData();
        if (data == null || !driveable.getConfigType().isEpicShip())
            return List.of();
        float hull = percent(HULL.stream().map(data::getPart).toList());
        if (Float.isNaN(hull))
            return List.of();
        Flooding flooding = Flooding.of(hull);
        Component state = Component.translatable("hud.flansmodultimate.driveable.flooding." + flooding.name().toLowerCase(Locale.ROOT));
        float buoyancy = percent(Collections.singletonList(data.getPart(EnumDriveablePart.BUOYANCY)));
        if (!always && flooding == Flooding.NONE && (Float.isNaN(buoyancy) || !isDamaged(buoyancy)))
            return List.of();
        Component text = Float.isNaN(buoyancy) ? Component.translatable("hud.flansmodultimate.driveable.flooding", state)
            : Component.translatable("hud.flansmodultimate.driveable.flooding_buoyancy", state, Math.round(buoyancy));
        return List.of(new Line(text, !Float.isNaN(buoyancy) && buoyancy <= 25F ? RED : flooding.colour));
    }

    /** Says why a ship no longer answers its helm, or nothing while it does. */
    static List<Line> rudder(Driveable driveable)
    {
        return driveable instanceof Vehicle vehicle && vehicle.isRudderJammed() ? List.of(new Line(Component.translatable("hud.flansmodultimate.driveable.rudder_jammed"), RED)) : List.of();
    }

    /** Gear, doors, air brakes, flaps and afterburner, each only where the driveable has it. */
    static List<Setting> settings(Driveable driveable)
    {
        if (driveable instanceof Plane plane && plane.getPlaneType() != null)
            return settings(plane, plane.getPlaneType());
        // Few vehicles that have doors say so, but an open one gives itself away.
        boolean door = driveable.isDoorOpen() || driveable instanceof Vehicle vehicle && vehicle.getVehicleType() != null && vehicle.getVehicleType().isHasDoor();
        return door ? List.of(setting("door", driveable.isDoorOpen(), "open", "closed", GOLD)) : List.of();
    }

    private static List<Setting> settings(Plane plane, PlaneType type)
    {
        List<Setting> settings = new ArrayList<>();
            if (type.isHasGear())
                settings.add(setting("gear", plane.isGearDeployed(), "down", "up", GREEN));
            if (type.isHasDoor() || plane.isDoorOpen())
                settings.add(setting("door", plane.isDoorOpen(), "open", "closed", GOLD));
            // Air brakes are a pilot-held state with no model animation to read, so
            // the HUD is the only place the setting is visible.
            if (type.isHasAirBrake())
                settings.add(setting("air_brake", plane.isAirBrakeDeployed(), "on", "off", GOLD));
            if (type.getMode() == EnumPlaneMode.PLANE && type.hasLandingFlaps())
                settings.add(setting("flaps", plane.isLandingFlapsDeployed(), "down", "up", GOLD));
            if (type.isHasAfterBurner() && ModCommonConfig.enableAfterburners())
                settings.add(new Setting(Component.translatable(KEY + "afterburner." + (plane.isAfterburnerArmed() ? "on" : "off"), type.getAfterBurnName()), Component.literal(type.getAfterBurnName()),
                    plane.isAfterburnerArmed(), plane.isAfterburnerBurning() ? GOLD : WHITE));
        return settings;
    }

    private static Setting setting(String name, boolean on, String whenOn, String whenOff, int colour)
    {
        return new Setting(Component.translatable(KEY + name + "." + (on ? whenOn : whenOff)), Component.translatable(KEY + "lamp." + name), on, colour);
    }

    /** Whether the driver can repair the driveable, or what keeps them from it; null while there is nothing to repair. */
    @Nullable
    static Line repair(Driveable driveable)
    {
        DriveableData data = driveable.getDriveableData();
        DriveableType type = driveable.getConfigType();
        if (data == null || !type.isCanRepair() || driveable.isWreck() || !(driveable instanceof Vehicle || driveable instanceof Plane))
            return null;
        // A recovery vehicle also repairs others, so its driver needs the key without damage of their own.
        boolean damaged = type.getRepairRange() > 0F || isDamaged(percent(data.getParts().values()));
        Repair repair = Repair.of(driveable.isRepairing(), damaged, driveable.isStoppedForRepair(), driveable.isGroundedForRepair());
        if (repair == null)
            return null;
        String key = type.isEpicShip() && repair != Repair.LAND ? "hud.flansmodultimate.driveable.damage_control." : "hud.flansmodultimate.driveable.repair.";
        return new Line(Component.translatable(key + repair.name().toLowerCase(Locale.ROOT), KeyInputHandler.getRepairKeyName()), repair.colour);
    }

    /** Smoke launchers of a vehicle, or the flares of anything else that has them; a ship's crew uses that key for nothing. */
    @Nullable
    static Line countermeasures(Driveable driveable)
    {
        DriveableType type = driveable.getConfigType();
        if (!type.isHasFlare())
            return null;
        boolean smoke = driveable instanceof Vehicle vehicle && vehicle.getVehicleType() != null && !vehicle.getVehicleType().getSmokers().isEmpty();
        if (!smoke && type.isEpicShip())
            return null;
        String key = smoke ? "hud.flansmodultimate.driveable.smoke." : "hud.flansmodultimate.driveable.flares.";
        if (driveable.isVarFlare())
            return new Line(Component.translatable(key + "deploying"), RED);
        boolean reloading = driveable.isCountermeasureReloading();
        return new Line(Component.translatable(key + (reloading ? "reloading" : "ready")), reloading ? GOLD : GREEN);
    }

    /** The speed in the player's unit, with the Mach number above the speed of sound. */
    static Component speed(double blocksPerTick, double converted, String unit)
    {
        String value = String.format(Locale.ROOT, "%.1f", converted);
        double mach = mach(blocksPerTick);
        return mach > 1D ? Component.translatable("hud.flansmodultimate.driveable.speed_mach", value, unit, String.format(Locale.ROOT, "%.1f", mach))
            : Component.translatable("hud.flansmodultimate.driveable.speed", value, unit);
    }

    /** The throttle, speed and climb in one line. */
    static Component motion(Driveable driveable)
    {
        List<Component> parts = new ArrayList<>();
        if (!driveable.isEngineActive())
            parts.add(Component.translatable(KEY + "engine_off"));
        else
            parts.add(Component.translatable(KEY + "compact.throttle", DriveableControlPhysics.throttlePercent(driveable.getThrottle())));
        double blocksPerTick = driveable.getDisplayedVelocity().length();
        EnumSpeedUnit unit = ModClientConfig.get().driveableSpeedUnit;
        parts.add(Component.literal(String.format(Locale.ROOT, "%.0f %s", unit.convert(blocksPerTick * 20D), unit.getSymbol())));
        double mach = mach(blocksPerTick);
        if (mach > 1D)
            parts.add(Component.translatable(KEY + "compact.mach", String.format(Locale.ROOT, "%.1f", mach)));
        if (driveable instanceof Plane)
        {
            EnumSpeedUnit vertical = ModClientConfig.get().driveableVerticalSpeedUnit;
            String climb = String.format(Locale.ROOT, "%+.1f", vertical.convert(driveable.getDisplayedVelocity().y * 20D));
            parts.add(Component.literal(climb + " " + vertical.getSymbol()));
        }
        return join(parts);
    }

    /** Several short texts in one line, with some room between them. */
    static Component join(List<Component> parts)
    {
        MutableComponent line = Component.empty();
        for (int i = 0; i < parts.size(); i++)
        {
            if (i > 0)
                line.append("   ");
            line.append(parts.get(i));
        }
        return line;
    }

    static boolean isDamaged(float percent)
    {
        return percent < WHOLE_PERCENT;
    }

    static double mach(double blocksPerTick)
    {
        return blocksPerTick / SPEED_OF_SOUND;
    }

    /** @return the share of health the parts have left, in percent, or NaN when none of them exists */
    private static float percent(Iterable<DriveablePart> parts)
    {
        float health = 0F;
        float maximum = 0F;
        for (DriveablePart part : parts)
        {
            if (part == null || part.getMaxHealth() <= 0F)
                continue;
            health += Math.max(0F, part.getHealth());
            maximum += part.getMaxHealth();
        }
        return maximum > 0F ? health * 100F / maximum : Float.NaN;
    }
}
