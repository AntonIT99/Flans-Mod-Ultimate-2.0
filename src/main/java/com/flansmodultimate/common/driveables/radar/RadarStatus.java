package com.flansmodultimate.common.driveables.radar;

/** Whether a radar sees driveables at the moment, and if not, why. Missiles show up on every screen that has power. */
public enum RadarStatus
{
    WORKING,
    /** Too far below the sea level. */
    TOO_LOW,
    /** There is something between the radar and the sky. */
    COVERED,
    /** The electronics are down, for instance after an EMP. */
    OFFLINE
}
