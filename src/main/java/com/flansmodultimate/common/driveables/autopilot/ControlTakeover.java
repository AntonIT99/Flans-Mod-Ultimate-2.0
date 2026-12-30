package com.flansmodultimate.common.driveables.autopilot;

import com.flansmodultimate.common.driveables.DriveableInput;

/**
 * Tells when a pilot takes the aircraft over from its autopilot: with a flight control pressed after it started, or with a clear
 * movement of the mouse in mouse flight. One per flight of the autopilot, no world access.
 */
public final class ControlTakeover
{
    /** The controls that take over. Looking, shooting, doors, lights, seats and menus do not. */
    public static final int CONTROLS = DriveableInput.AIRCRAFT_FALLBACK_CONTROL_MASK | DriveableInput.TOGGLE_AIR_BRAKE | DriveableInput.TOGGLE_AFTERBURNER | DriveableInput.TOGGLE_GEAR
        | DriveableInput.TOGGLE_MODE | DriveableInput.HOVER | DriveableInput.TRIM;
    /** Deflection of the mouse stick that counts, a quarter of its range of 20. */
    public static final float MOUSE_DEFLECTION = 5F;

    /** What has been held since before the start, and so does not count until it was released. */
    private int held;
    private boolean mouseHeld;

    /**
     * @param mask
     *            the controls held when the autopilot starts
     */
    public ControlTakeover(int mask, float mousePitch, float mouseRoll)
    {
        held = mask & CONTROLS;
        mouseHeld = isDeflected(mousePitch, mouseRoll);
    }

    /** @return whether these controls of the pilot end the autopilot */
    public boolean takes(int mask, float mousePitch, float mouseRoll, boolean mouseControl)
    {
        int pressed = mask & CONTROLS & ~held;
        held &= mask;
        boolean deflected = mouseControl && isDeflected(mousePitch, mouseRoll);
        boolean moved = deflected && !mouseHeld;
        mouseHeld &= deflected;
        return pressed != 0 || moved;
    }

    private static boolean isDeflected(float pitch, float roll)
    {
        return Math.abs(pitch) > MOUSE_DEFLECTION || Math.abs(roll) > MOUSE_DEFLECTION;
    }
}
