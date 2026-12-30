package com.flansmodultimate.client.render.layer;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.client.renderer.entity.player.PlayerRenderer;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

/** Gives player renderers the layers that draw worn armour models and their capes. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ArmorLayers
{
    /** The player renderers that have the layers. Only used on the render thread. */
    private static final Set<PlayerRenderer> PLAYER_RENDERERS = Collections.newSetFromMap(new WeakHashMap<>());

    /**
     * Adds the layers to a player renderer that lacks them. Other mods, such as BlockFront, replace the player renderers long
     * after the game asked for layers, so this is also called before a player is drawn.
     */
    public static void ensureOn(PlayerRenderer renderer, boolean slimArms)
    {
        if (!PLAYER_RENDERERS.add(renderer))
            return;
        renderer.addLayer(new CustomArmorLayer<>(renderer, slimArms));
        renderer.addLayer(new ArmorCapeLayer<>(renderer));
    }
}
