package com.flansmodultimate.config;

import net.minecraft.network.FriendlyByteBuf;

/**
 * The server's settings for species, apart from {@link CommonConfigSnapshot} for the reason {@link AbilityConfigSnapshot} is.
 *
 * @param changes when players may change their species themselves
 * @param freeArmor who gets the armor that is the body of a species without carrying it
 * @param classChoice whether players may pick one of the species of their class in the class menu
 */
public record SpeciesConfigSnapshot(EnumSpeciesChanges changes, EnumFreeSpeciesArmor freeArmor, boolean classChoice)
{
    /** Used until the configuration is loaded. */
    public static final SpeciesConfigSnapshot DEFAULT = new SpeciesConfigSnapshot(EnumSpeciesChanges.ANYTIME, EnumFreeSpeciesArmor.CREATIVE_AND_OPERATORS, true);

    public static void write(FriendlyByteBuf buf, SpeciesConfigSnapshot s)
    {
        buf.writeEnum(s.changes);
        buf.writeEnum(s.freeArmor);
        buf.writeBoolean(s.classChoice);
    }

    public static SpeciesConfigSnapshot read(FriendlyByteBuf buf)
    {
        return new SpeciesConfigSnapshot(buf.readEnum(EnumSpeciesChanges.class), buf.readEnum(EnumFreeSpeciesArmor.class), buf.readBoolean());
    }
}
