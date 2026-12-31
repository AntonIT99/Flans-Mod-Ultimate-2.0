/*
 * Copyright (c) 2026 Wolff (AntonIT99)
 * SPDX-License-Identifier: MIT
 * See LICENSE-API at the root of the Flan's Mod Ultimate repository.
 */
package com.flansmodultimate.api.world;

import org.jetbrains.annotations.ApiStatus;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;

import java.util.Set;

/**
 * An optional part of a world that adds dimensions, such as the Apocalypse. It is a data pack inside the jar of a mod, which
 * each world has switched on or off.
 *
 * <p>
 * The data pack holds the {@code dimension} files only. Everything they refer to, such as dimension types, biomes and noise
 * settings, belongs in the ordinary data of the mod: a world keeps its dimensions when the data pack is switched off, and
 * cannot be opened if something they refer to is missing.
 * </p>
 *
 * @param id
 *            the id of the mod whose jar has the data pack, and the name of its folder: {@code mymod:moons} is the folder
 *            {@code datapacks/moons} with its {@code pack.mcmeta}. Worlds remember their choice by this id.
 * @param title
 *            the name shown on the switch and in the list of data packs
 * @param description
 *            one or two sentences below the switch on what the player gets
 * @param dimensions
 *            all dimensions the data pack adds. A world that has one of them already is not asked about.
 * @param enabledByDefault
 *            whether the switch starts on. Dedicated servers, where nobody is asked, follow it too, unless
 *            {@code initial-enabled-packs} or {@code initial-disabled-packs} of the server properties name the id.
 */
@ApiStatus.Experimental
public record WorldAddition(ResourceLocation id, Component title, Component description, Set<ResourceKey<Level>> dimensions, boolean enabledByDefault)
{
    public WorldAddition
    {
        dimensions = Set.copyOf(dimensions);
    }
}
