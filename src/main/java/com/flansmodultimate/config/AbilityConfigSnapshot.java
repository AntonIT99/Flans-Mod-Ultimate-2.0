package com.flansmodultimate.config;

import net.minecraft.network.FriendlyByteBuf;

/**
 * The server's settings for abilities. They are apart from {@link CommonConfigSnapshot} because that has as many values as a Java
 * constructor can take.
 *
 * @param slots how many ability slots a player has
 * @param loseLevelsOnDeath whether a death outside a Teams round costs the levels of the player's abilities
 * @param storms whether held abilities can end in a storm
 * @param pointsMultiplier multiplier on the points earned with abilities
 */
public record AbilityConfigSnapshot(int slots, double energyCostMultiplier, double energyRefillMultiplier, double cooldownMultiplier, boolean loseLevelsOnDeath, boolean storms, double pointsMultiplier)
{
    /** Used until the configuration is loaded. */
    public static final AbilityConfigSnapshot DEFAULT = new AbilityConfigSnapshot(8, 1D, 1D, 1D, false, true, 1D);

    public static void write(FriendlyByteBuf buf, AbilityConfigSnapshot s)
    {
        buf.writeVarInt(s.slots);
        buf.writeDouble(s.energyCostMultiplier);
        buf.writeDouble(s.energyRefillMultiplier);
        buf.writeDouble(s.cooldownMultiplier);
        buf.writeBoolean(s.loseLevelsOnDeath);
        buf.writeBoolean(s.storms);
        buf.writeDouble(s.pointsMultiplier);
    }

    public static AbilityConfigSnapshot read(FriendlyByteBuf buf)
    {
        return new AbilityConfigSnapshot(buf.readVarInt(), buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readBoolean(), buf.readBoolean(), buf.readDouble());
    }
}
