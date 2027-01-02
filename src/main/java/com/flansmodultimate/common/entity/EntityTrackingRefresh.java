package com.flansmodultimate.common.entity;

import com.flansmodultimate.common.outside.OutsideWatcher;

import net.minecraft.server.level.ServerPlayer;

import java.util.List;

/** Internal bridge across the private vanilla tracker class. */
public interface EntityTrackingRefresh
{
    void flansmodultimateRefreshTracking(List<ServerPlayer> players);

    void flansmodultimateUpdatePlayer(ServerPlayer player);

    void flansmodultimateAddWatcher(OutsideWatcher watcher);

    void flansmodultimateRemoveWatcher(OutsideWatcher watcher);
}
