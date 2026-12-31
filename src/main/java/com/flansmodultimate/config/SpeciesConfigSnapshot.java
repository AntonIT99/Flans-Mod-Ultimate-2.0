package com.flansmodultimate.config;

import net.minecraft.network.FriendlyByteBuf;

import java.util.List;

/**
 * The server's settings for species, apart from {@link CommonConfigSnapshot} for the reason {@link AbilityConfigSnapshot} is.
 *
 * @param changes when players may change their species themselves
 * @param freeArmor who gets the armor that is the body of a species without carrying it
 * @param classChoice whether players may pick one of the species of their class in the class menu
 * @param skinHosts the sites players may use a skin from by its web address, see {@link com.flansmodultimate.common.species.SkinTexture}
 */
public record SpeciesConfigSnapshot(EnumSpeciesChanges changes, EnumFreeSpeciesArmor freeArmor, boolean classChoice, List<String> skinHosts)
{
    /** Sites that only host images, so that whoever sees a skin shows their IP address to none that a player runs. */
    public static final List<String> DEFAULT_SKIN_HOSTS = List.of("textures.minecraft.net", "s.namemc.com", "novask.in", "www.minecraftskins.com", "static.planetminecraft.com", "i.imgur.com",
        "raw.githubusercontent.com");

    /** Used until the configuration is loaded. */
    public static final SpeciesConfigSnapshot DEFAULT = new SpeciesConfigSnapshot(EnumSpeciesChanges.ANYTIME, EnumFreeSpeciesArmor.CREATIVE_AND_OPERATORS, true, DEFAULT_SKIN_HOSTS);

    public static void write(FriendlyByteBuf buf, SpeciesConfigSnapshot s)
    {
        buf.writeEnum(s.changes);
        buf.writeEnum(s.freeArmor);
        buf.writeBoolean(s.classChoice);
        buf.writeCollection(s.skinHosts, FriendlyByteBuf::writeUtf);
    }

    public static SpeciesConfigSnapshot read(FriendlyByteBuf buf)
    {
        return new SpeciesConfigSnapshot(buf.readEnum(EnumSpeciesChanges.class), buf.readEnum(EnumFreeSpeciesArmor.class), buf.readBoolean(), buf.readList(FriendlyByteBuf::readUtf));
    }
}
