package com.flansmodultimate.common.driveables;

import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/** Labjac {@code RemoteDroneFlightMode}: the flight model a remotely piloted aircraft flies by. */
public enum EnumRemoteDroneFlightMode
{
    /** The aircraft's own {@code Mode}. */
    INHERIT,
    PLANE,
    HELICOPTER,
    /** In helicopter mode, flown by {@link com.flansmodultimate.common.driveables.physics.QuadcopterPhysics}. */
    QUADCOPTER;

    /** Reads the fork's names and aliases; anything else inherits the aircraft's own mode, as in the fork. */
    public static EnumRemoteDroneFlightMode parse(@Nullable String value)
    {
        if (value == null)
            return INHERIT;
        return switch (value.trim().toLowerCase(Locale.ROOT))
        {
            case "plane", "fixedwing", "fixed-wing" -> PLANE;
            case "helicopter", "heli" -> HELICOPTER;
            case "quadcopter", "quad", "multirotor" -> QUADCOPTER;
            default -> INHERIT;
        };
    }

    /** @return the plane mode this flight model forces, or {@code authored} when it inherits */
    public EnumPlaneMode planeMode(EnumPlaneMode authored)
    {
        return switch (this)
        {
            case PLANE -> EnumPlaneMode.PLANE;
            case HELICOPTER, QUADCOPTER -> EnumPlaneMode.HELI;
            case INHERIT -> authored;
        };
    }
}
