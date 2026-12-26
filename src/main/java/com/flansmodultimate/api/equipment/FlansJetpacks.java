/*
 * Copyright (c) 2026 Wolff (AntonIT99)
 * SPDX-License-Identifier: MIT
 * See LICENSE-API at the root of the Flan's Mod Ultimate repository.
 */
package com.flansmodultimate.api.equipment;

import com.flansmodultimate.common.PlayerData;
import com.flansmodultimate.common.entity.JetpackSupport;
import com.flansmodultimate.common.entity.MobJetpacks;
import com.flansmodultimate.common.types.JetpackType;
import org.jetbrains.annotations.ApiStatus;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.Optional;

/** The jetpacks that armor pieces carry, and flying with one for living entities an addon controls. */
@ApiStatus.Experimental
public final class FlansJetpacks
{
    private FlansJetpacks()
    {}

    /** @return the jetpack a living entity wears in any armor slot; empty without one or on a used-up armor piece. Either side. */
    public static Optional<JetpackProperties> getWorn(LivingEntity wearer)
    {
        JetpackType jetpack = JetpackSupport.getWorn(wearer);
        return jetpack == null ? Optional.empty()
            : Optional.of(new JetpackProperties(jetpack.getClimbSpeed(), jetpack.getFlightSpeed(), jetpack.getThrust(), jetpack.getFuelSeconds(), jetpack.getRechargeSeconds()));
    }

    /**
     * @return how full the jetpack tank of a living entity is, from 0 to 1. The tank belongs to the entity, so changing the
     *         armor does not fill it. Server thread.
     */
    public static float getFuel(LivingEntity wearer)
    {
        return wearer instanceof Player player ? PlayerData.getInstance(player).getJetpack().getFuel() : MobJetpacks.getFuel(wearer);
    }

    /**
     * Thrusts for one tick with the jetpack a living entity wears, toward the velocity it should have, within what the
     * jetpack can do. It burns a tick of fuel, draws the exhaust and plays the sound for everyone who sees the entity, and
     * softens a fall as far as it slows it. Call it every tick of the flight: the thrust ends with the first tick without a
     * call. The tank fills while the entity stands on the ground or rides. Server thread.
     *
     * @param velocity
     *            wanted velocity in blocks per tick; a jetpack only pushes upward, so an entity already rising faster, or
     *            wanting to fall faster than it does, is left to gravity
     * @return whether the jetpack thrusts; false for a player, who flies their own, without a jetpack or fuel, in a fluid,
     *         while riding, on a client, or for a flag carrier in a round whose carriers may not fly
     */
    public static boolean fly(LivingEntity wearer, Vec3 velocity)
    {
        return MobJetpacks.fly(wearer, velocity);
    }
}
