package com.flansmodultimate.client.creative;

import com.flansmodultimate.FlansMod;

import net.minecraft.network.chat.Component;

import java.util.Locale;

/** How the items of the mod's creative tabs can be sorted. Items that are equal in an order keep the one of {@link #SETS}, which is that of the tab itself. */
public enum CreativeSortOrder
{
    /** By content pack, with armor in rows of sets and guns beside their paintjobs and ammunition. */
    SETS,
    /** Armor by body part, weapons by how they shoot, vehicles by how they move and so on. */
    KIND,
    /** By the date of introduction, the oldest first and what has none last. */
    YEAR,
    /** By the teams whose classes use it, each in a block of its own. What several teams use is shown in every block. */
    FACTION,
    /** By the displayed name, across all content packs. */
    NAME,
    /** By protection, damage or health, the highest first. */
    STRENGTH,
    /** By content pack and internal name, without sets. */
    PACK;

    private static final CreativeSortOrder[] ORDERS = values();

    public CreativeSortOrder next()
    {
        return ORDERS[(ordinal() + 1) % ORDERS.length];
    }

    public CreativeSortOrder previous()
    {
        return ORDERS[(ordinal() + ORDERS.length - 1) % ORDERS.length];
    }

    public Component getName()
    {
        return Component.translatable("gui." + FlansMod.MOD_ID + ".creative_sort." + name().toLowerCase(Locale.ROOT));
    }
}
