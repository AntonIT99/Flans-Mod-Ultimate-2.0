package com.flansmodultimate.client.render.entity;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.resources.ResourceLocation;

import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

/** The skins of soldiers whose player class has none: a few of Minecraft's own that fit the wide player model. Client only. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class BotSkins
{
    private static final List<ResourceLocation> DEFAULTS = Stream.of("steve", "ari", "kai", "sunny", "efe")
        .map(name -> ResourceLocation.fromNamespaceAndPath("minecraft", "textures/entity/player/wide/" + name + ".png")).toList();

    /** @return the skin of a soldier, always the same for the same one */
    static ResourceLocation ofClass(UUID soldier)
    {
        return DEFAULTS.get(Math.floorMod(soldier.hashCode(), DEFAULTS.size()));
    }
}
