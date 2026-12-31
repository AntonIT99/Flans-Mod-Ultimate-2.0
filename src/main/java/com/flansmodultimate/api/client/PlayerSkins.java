/*
 * Copyright (c) 2026 Wolff (AntonIT99)
 * SPDX-License-Identifier: MIT
 * See LICENSE-API at the root of the Flan's Mod Ultimate repository.
 */
package com.flansmodultimate.api.client;

import com.flansmodultimate.client.render.layer.PlayerSkinOverrides;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.ApiStatus;

import net.minecraft.resources.ResourceLocation;

import java.util.Optional;

/** Helps an addon draw the skins of content packs, many of which still use the old layout twice as wide as high. Render thread. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
@ApiStatus.Experimental
public final class PlayerSkins
{
    /**
     * Finds the sheet to draw a skin with on the present player model. A square skin is returned as it is. One in the old layout is
     * rebuilt once and then kept until resources are reloaded, so this may be called every frame.
     *
     * @param skin
     *            a texture of a resource or content pack
     * @return the square sheet, or empty when the texture is missing or not laid out as a player skin
     */
    public static Optional<ResourceLocation> modernLayout(ResourceLocation skin)
    {
        return Optional.ofNullable(PlayerSkinOverrides.entityTexture(skin, "an addon"));
    }
}
