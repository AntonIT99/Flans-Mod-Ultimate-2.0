package com.flansmodultimate.config;

import net.minecraft.network.FriendlyByteBuf;

/**
 * The server's settings for abilities. They are apart from {@link CommonConfigSnapshot} because that has as many values as a Java
 * constructor can take.
 *
 * @param slots how many ability slots a player has
 * @param loseLevelsOnDeath whether a death outside a Teams round costs the levels of the player's abilities
 */
public record AbilityConfigSnapshot(int slots, double energyCostMultiplier, double energyRefillMultiplier, double cooldownMultiplier, boolean loseLevelsOnDeath)
{
    /** Used until the configuration is loaded. */
    public static final AbilityConfigSnapshot DEFAULT = new AbilityConfigSnapshot(8, 1D, 1D, 1D, false);

    public static void write(FriendlyByteBuf buf, AbilityConfigSnapshot s)
    {
        buf.writeVarInt(s.slots);
        buf.writeDouble(s.energyCostMultiplier);
        buf.writeDouble(s.energyRefillMultiplier);
        buf.writeDouble(s.cooldownMultiplier);
        buf.writeBoolean(s.loseLevelsOnDeath);
    }

    public static AbilityConfigSnapshot read(FriendlyByteBuf buf)
    {
        return new AbilityConfigSnapshot(buf.readVarInt(), buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readBoolean());
    }
}
