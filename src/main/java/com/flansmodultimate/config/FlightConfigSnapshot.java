package com.flansmodultimate.config;

import net.minecraft.network.FriendlyByteBuf;

/**
 * The server settings on flying, which the clients need as well.
 *
 * @param maxPlaneSpeedKmh
 *            hard limit of the speed of aircraft
 * @param autopilot
 *            whether aircraft that have an autopilot may use it
 * @param autopilotSearchRadius
 *            how far from its goal the autopilot looks for room to land, in blocks
 */
public record FlightConfigSnapshot(double maxPlaneSpeedKmh, boolean autopilot, int autopilotSearchRadius)
{
    void write(FriendlyByteBuf buf)
    {
        buf.writeDouble(maxPlaneSpeedKmh);
        buf.writeBoolean(autopilot);
        buf.writeVarInt(autopilotSearchRadius);
    }

    static FlightConfigSnapshot read(FriendlyByteBuf buf)
    {
        return new FlightConfigSnapshot(buf.readDouble(), buf.readBoolean(), buf.readVarInt());
    }
}
