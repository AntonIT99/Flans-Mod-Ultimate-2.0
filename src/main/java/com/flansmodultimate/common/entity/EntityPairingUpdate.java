package com.flansmodultimate.common.entity;

import com.flansmodultimate.common.outside.OutsideWatcher;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

/** Internal bridge into the vanilla chunk map, to pair or unpair one entity with one player, or somebody who watches it from a ship, at once. */
public interface EntityPairingUpdate
{
    /** @return whether the watcher is sent the entity now, which takes an entity that is tracked */
    boolean flansmodultimateWatch(Entity entity, OutsideWatcher watcher);

    void flansmodultimateUnwatch(Entity entity, OutsideWatcher watcher);

    void flansmodultimateUpdatePairing(Entity entity, ServerPlayer player);
}
