package com.flansmodultimate.common.driveables.radar;

/**
 * One blip on a radar screen.
 *
 * @param friendly
 *            whether it is on the side of the player looking at the screen
 */
public record RadarContact(Kind kind, boolean friendly, double x, double y, double z)
{
    public enum Kind
    {
        AIRCRAFT, GROUND, MISSILE
    }
}
