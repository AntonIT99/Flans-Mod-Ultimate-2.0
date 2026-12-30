package com.flansmodultimate.client.render.hud;

import com.flansmodultimate.client.input.KeyInputHandler;
import com.flansmodultimate.common.driveables.DriveableData;
import com.flansmodultimate.common.driveables.DriveablePart;
import com.flansmodultimate.common.driveables.EnumDriveablePart;
import com.flansmodultimate.common.driveables.EnumPlaneMode;
import com.flansmodultimate.common.entity.Driveable;
import com.flansmodultimate.common.entity.Plane;
import com.flansmodultimate.common.entity.Vehicle;
import com.flansmodultimate.common.types.DriveableType;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.network.chat.Component;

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
    private static final int RED = 0xFF0000;

    /** From here on a driveable counts as whole; the health of many parts does not add up to exactly 100. */
    private static final float WHOLE_PERCENT = 99.95F;

    /** Speed of sound in blocks per tick. */
    private static final double SPEED_OF_SOUND = 343D / 20D;
    /** The compartments that keep a ship afloat. */
    private static final List<EnumDriveablePart> HULL = List.of(EnumDriveablePart.BOW, EnumDriveablePart.MIDSECTION, EnumDriveablePart.STEERING, EnumDriveablePart.LEFT, EnumDriveablePart.RIGHT,
        EnumDriveablePart.PORT, EnumDriveablePart.STARBOARD, EnumDriveablePart.STERN);

    record Line(Component text, int colour)
    {}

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

    /** What a ship's hull is doing, below its crew. */
    static List<Line> hull(Driveable driveable)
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
        Component text = Float.isNaN(buoyancy) ? Component.translatable("hud.flansmodultimate.driveable.flooding", state)
            : Component.translatable("hud.flansmodultimate.driveable.flooding_buoyancy", state, Math.round(buoyancy));
        return List.of(new Line(text, !Float.isNaN(buoyancy) && buoyancy <= 25F ? RED : flooding.colour));
    }

    /** Settings and orders at the end of the readout. */
    static List<Line> controls(Driveable driveable, boolean driver)
    {
        List<Line> lines = new ArrayList<>();
        if (driveable instanceof Plane plane && plane.getPlaneType() != null && plane.getPlaneType().getMode() == EnumPlaneMode.PLANE && plane.getPlaneType().hasLandingFlaps())
        {
            boolean down = plane.isLandingFlapsDeployed();
            lines.add(new Line(Component.translatable(down ? "hud.flansmodultimate.driveable.flaps.down" : "hud.flansmodultimate.driveable.flaps.up"), down ? GOLD : WHITE));
        }
        Line repair = driver ? repair(driveable) : null;
        if (repair != null)
            lines.add(repair);
        return lines;
    }

    @Nullable
    private static Line repair(Driveable driveable)
    {
        DriveableData data = driveable.getDriveableData();
        DriveableType type = driveable.getConfigType();
        if (data == null || !type.isCanRepair() || driveable.isWreck() || !(driveable instanceof Vehicle || driveable instanceof Plane))
            return null;
        boolean damaged = isDamaged(percent(data.getParts().values()));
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
