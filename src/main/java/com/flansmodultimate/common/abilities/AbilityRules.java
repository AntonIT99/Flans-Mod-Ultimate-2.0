package com.flansmodultimate.common.abilities;

import com.flansmodultimate.common.types.AbilityType;
import com.flansmodultimate.config.ModCommonConfig;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.util.Mth;

import java.util.Locale;

/** What abilities cost and how fast they come back, worked out the same way by the server and in what the client shows. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class AbilityRules
{
    public static int slotCount()
    {
        return Mth.clamp(ModCommonConfig.abilities().slots(), 1, AbilityProgress.MAX_SLOTS);
    }

    public static float refillScale()
    {
        return (float) ModCommonConfig.abilities().energyRefillMultiplier();
    }

    /** Energy of one use, or of a second while held, for a player of this alignment. */
    public static float cost(AbilityType type, int level, AbilityAlignment alignment)
    {
        return type.getEnergy(level) * costFactor(type, alignment);
    }

    /** What every energy cost of the ability is multiplied with for a player of this alignment. */
    public static float costFactor(AbilityType type, AbilityAlignment alignment)
    {
        return alignment.costFactor(type.getSide()) * (float) ModCommonConfig.abilities().energyCostMultiplier();
    }

    /** Energy a storm costs when it breaks loose, besides that of its charge. */
    public static float stormCost(AbilityType type, AbilityAlignment alignment)
    {
        return type.getStormEnergy() * costFactor(type, alignment);
    }

    /** Whether the server lets abilities end in a storm. */
    public static boolean hasStorms()
    {
        return ModCommonConfig.abilities().storms();
    }

    /** The name under which the abilities of a side are closed to somebody for a while, beside the cooldowns of each. */
    public static String sideKey(AbilitySide side)
    {
        return "side:" + side.name().toLowerCase(Locale.ROOT);
    }

    /** @return the ticks until the ability can be used again, whether it cools down or its side is closed */
    public static int waitTicks(AbilityEnergy energy, AbilityType type)
    {
        return Math.max(energy.cooldown(type.getShortName()), energy.cooldown(sideKey(type.getSide())));
    }

    public static double pointsScale()
    {
        return ModCommonConfig.abilities().pointsMultiplier();
    }

    public static int cooldownTicks(int ticks)
    {
        return (int) Math.round(ticks * ModCommonConfig.abilities().cooldownMultiplier());
    }
}
