package com.flansmodultimate.common.driveables;

import com.flansmodultimate.api.driveables.DriveControl;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.util.EnumMap;
import java.util.Map;
import java.util.Set;

/**
 * Compact input flags shared by driveable controllers and the server runtime.
 *
 * <p>
 * The values deliberately describe intent rather than movement. The server
 * remains responsible for applying acceleration, rotation, weapon delays and
 * all other state changes.
 * </p>
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class DriveableInput
{
    public static final int FORWARD = 1;
    public static final int BACKWARD = 1 << 1;
    public static final int LEFT = 1 << 2;
    public static final int RIGHT = 1 << 3;
    public static final int ASCEND = 1 << 4;
    public static final int DESCEND = 1 << 5;
    public static final int PRIMARY_FIRE = 1 << 6;
    public static final int SECONDARY_FIRE = 1 << 7;
    public static final int ROLL_LEFT = 1 << 8;
    public static final int ROLL_RIGHT = 1 << 9;
    public static final int TOGGLE_GEAR = 1 << 10;
    public static final int TOGGLE_DOOR = 1 << 11;
    public static final int TOGGLE_MODE = 1 << 12;
    public static final int FLARE = 1 << 13;
    public static final int EXIT = 1 << 14;
    public static final int MENU = 1 << 15;
    public static final int TRIM = 1 << 16;
    public static final int BRAKE = 1 << 17;
    /** Client camera/controller scheme toggle. Synced for compatibility only. */
    public static final int CONTROL_MODE = 1 << 18;
    /** Persistent ground-vehicle throttle lever, independent of the forward pedal. */
    public static final int THROTTLE_INCREASE = 1 << 19;
    /** Persistent ground-vehicle throttle lever, independent of the reverse pedal. */
    public static final int THROTTLE_DECREASE = 1 << 20;
    /** Cycle to the next free, intact seat. The server selects the destination. */
    public static final int CHANGE_SEAT = 1 << 21;
    /** Toggle a vehicle or aircraft engine. The server owns the resulting engine state. */
    public static final int TOGGLE_ENGINE = 1 << 22;
    /** Toggle the air brakes of an aircraft. The server owns the resulting state. */
    public static final int TOGGLE_AIR_BRAKE = 1 << 23;
    /** Chamber the next shell, bomb or missile in slot order. The server owns the selection. */
    public static final int SWITCH_AMMO = 1 << 24;

    public static final int TOGGLE_SCOPE = 1 << 25;
    public static final int CYCLE_SIGHT = 1 << 26;

    public static final int REPAIR = 1 << 27;
    /** Arm or disarm the afterburner of an aircraft. The server owns the resulting state. */
    public static final int TOGGLE_AFTERBURNER = 1 << 28;
    /** Blow the ballast of a diving vehicle and rise; diving itself is {@link #DESCEND}. */
    public static final int SURFACE = 1 << 29;
    /** Switch the driver's radar between active and passive. The server owns the resulting state. */
    public static final int TOGGLE_RADAR = 1 << 30;
    /** Park an aircraft on a nearby carrier spot, or leave the one it is parked on. The last free bit, the sign bit. */
    public static final int DOCK = 1 << 31;
    /** Every bit is an input. */
    public static final int VALID_MASK = -1;
    public static final int CONTINUOUS_MASK = FORWARD | BACKWARD | LEFT | RIGHT | ASCEND | DESCEND | PRIMARY_FIRE | SECONDARY_FIRE | ROLL_LEFT | ROLL_RIGHT | BRAKE | THROTTLE_INCREASE
        | THROTTLE_DECREASE | SURFACE;
    public static final int EDGE_TRIGGERED_MASK = VALID_MASK & ~CONTINUOUS_MASK;

    /**
     * Flight controls a passenger may inherit while an aircraft has no pilot.
     * Weapon and auxiliary controls deliberately stay with their authored seat.
     */
    public static final int AIRCRAFT_FALLBACK_CONTROL_MASK = FORWARD | BACKWARD | LEFT | RIGHT | ASCEND | DESCEND | ROLL_LEFT | ROLL_RIGHT;
    /** The controls a non-player driver holds through the API, one for each {@link DriveControl}. */
    public static final int DRIVE_CONTROL_MASK = FORWARD | BACKWARD | LEFT | RIGHT | ASCEND | DESCEND | ROLL_LEFT | ROLL_RIGHT | BRAKE;
    public static final int TRIGGER_MASK = PRIMARY_FIRE | SECONDARY_FIRE;
    // spotless:off
    private static final Map<DriveControl, Integer> DRIVE_CONTROLS = new EnumMap<>(Map.of(
        DriveControl.FORWARD, FORWARD,
        DriveControl.BACKWARD, BACKWARD,
        DriveControl.LEFT, LEFT,
        DriveControl.RIGHT, RIGHT,
        DriveControl.ASCEND, ASCEND,
        DriveControl.DESCEND, DESCEND,
        DriveControl.ROLL_LEFT, ROLL_LEFT,
        DriveControl.ROLL_RIGHT, ROLL_RIGHT,
        DriveControl.BRAKE, BRAKE));
    // spotless:on

    public static int sanitize(int mask)
    {
        return mask & VALID_MASK;
    }

    public static int aircraftFallbackControls(int mask)
    {
        return sanitize(mask) & AIRCRAFT_FALLBACK_CONTROL_MASK;
    }

    public static boolean isDown(int mask, int input)
    {
        return (mask & input) != 0;
    }

    /** @return the input mask of the API's drive controls */
    public static int forControls(Set<DriveControl> controls)
    {
        int mask = 0;
        for (DriveControl control : controls)
            mask |= DRIVE_CONTROLS.getOrDefault(control, 0);
        return mask;
    }

    /** Maps the legacy controller key IDs retained by {@code IControllable}. */
    public static int forLegacyKey(int key)
    {
        return switch (key)
        {
            case 0 -> FORWARD;
            case 1 -> BACKWARD;
            case 2 -> LEFT;
            case 3 -> RIGHT;
            case 4 -> ASCEND;
            case 5 -> DESCEND;
            case 6 -> EXIT;
            case 7 -> MENU;
            case 8 -> SECONDARY_FIRE;
            case 9 -> PRIMARY_FIRE;
            case 10 -> CONTROL_MODE;
            case 11 -> ROLL_LEFT;
            case 12 -> ROLL_RIGHT;
            case 13 -> TOGGLE_GEAR;
            case 14 -> TOGGLE_DOOR;
            case 15 -> TOGGLE_MODE;
            case 16 -> TRIM;
            case 18 -> FLARE;
            case 34 -> REPAIR;
            default -> 0;
        };
    }
}
