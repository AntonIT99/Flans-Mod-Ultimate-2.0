package com.flansmodultimate.config;

import net.minecraft.network.FriendlyByteBuf;

/**
 * The settings for ammunition aboard vehicles, grouped because {@link CommonConfigSnapshot} has reached the limit of 255 constructor arguments.
 *
 * @param enabled
 *            whether hits set it off and it decides the blast
 * @param fireWarningSeconds
 *            seconds a fire smoulders before it burns
 * @param fireExtinguishers
 *            fires a crew can put out between two repairs
 */
public record AmmoDetonationConfigSnapshot(boolean enabled, int fireWarningSeconds, int fireExtinguishers)
{
    public static void write(FriendlyByteBuf buf, AmmoDetonationConfigSnapshot snapshot)
    {
        buf.writeBoolean(snapshot.enabled);
        buf.writeVarInt(snapshot.fireWarningSeconds);
        buf.writeVarInt(snapshot.fireExtinguishers);
    }

    public static AmmoDetonationConfigSnapshot read(FriendlyByteBuf buf)
    {
        return new AmmoDetonationConfigSnapshot(buf.readBoolean(), buf.readVarInt(), buf.readVarInt());
    }
}
