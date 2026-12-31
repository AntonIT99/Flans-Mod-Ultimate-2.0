package com.flansmodultimate.apocalyse;

import com.flansmodultimate.FlansMod;
import com.flansmodultimate.api.world.WorldAddition;
import com.flansmodultimate.api.world.WorldAdditions;
import com.flansmodultimate.config.ModApocalypseConfig;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.Set;

/**
 * Lets each world have the Apocalypse dimension or not. It starts switched off, because the dimension stays in a world for
 * good. A dedicated server gets it with {@code initial-enabled-packs} for a new world, or with {@code /datapack enable} and a
 * restart for an existing one.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ApocalypseWorldAddition
{
    private static final String NAME = "world_addition.flansmodultimate.apocalypse";

    /** Leaves it out where the config switches the dimension off, which takes a restart to change. */
    public static void register()
    {
        if (ModApocalypseConfig.apocalypseDimensionDatapackEnabled())
            WorldAdditions.register(new WorldAddition(ResourceLocation.fromNamespaceAndPath(FlansMod.MOD_ID, "apocalypse"), Component.translatable(NAME),
                Component.translatable(NAME + ".description"), Set.of(ApocalypseContent.APOCALYPSE_LEVEL), false));
    }
}
