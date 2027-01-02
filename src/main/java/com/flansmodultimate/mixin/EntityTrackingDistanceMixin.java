package com.flansmodultimate.mixin;

import com.flansmodultimate.common.driveables.RemoteDroneViews;
import com.flansmodultimate.common.entity.EntityDistancePolicy;
import com.flansmodultimate.common.entity.EntityTrackingPins;
import com.flansmodultimate.common.entity.EntityTrackingRefresh;
import com.flansmodultimate.common.outside.OutsideViews;
import com.flansmodultimate.common.outside.OutsideWatcher;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.server.level.ServerEntity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerPlayerConnection;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Set;

/**
 * Hooks into the vanilla per-entity tracker.
 *
 * <ul>
 * <li>Overrides the cached registration range only for managed entities, before vanilla server scaling.</li>
 * <li>Pairs driveables and their proxies up to that range, past the server view distance.</li>
 * <li>Keeps an entity pinned for a player paired with that player whatever the distance.</li>
 * <li>Pairs a remote drone pilot with the entities around the drone they fly rather than around themselves.</li>
 * <li>Counts those who watch an entity from the rooms of a ship among those who see it.</li>
 * </ul>
 */
@Mixin(targets = "net.minecraft.server.level.ChunkMap$TrackedEntity")
public abstract class EntityTrackingDistanceMixin implements EntityTrackingRefresh
{
    @Shadow @Final
    Entity entity;
    @Shadow @Final
    ServerEntity serverEntity;
    @Shadow @Final
    private int range;
    @Shadow @Final
    private Set<ServerPlayerConnection> seenBy;

    @Shadow
    protected abstract int scaledRange(int range);

    @Shadow
    protected abstract int getEffectiveRange();

    @Shadow
    public abstract void updatePlayers(List<ServerPlayer> players);

    @Shadow
    public abstract void updatePlayer(ServerPlayer player);

    // Distance settings

    @Inject(method = "getEffectiveRange", at = @At("HEAD"), cancellable = true)
    private void flansmodultimateEffectiveRange(CallbackInfoReturnable<Integer> result)
    {
        int effectiveRange = EntityDistancePolicy.trackingRange(entity);
        boolean managed = effectiveRange >= 0;
        if (!managed)
            effectiveRange = range;
        // Keep vanilla's passenger rule, including managed seats and wheels at their parent's range.
        for (Entity passenger : entity.getIndirectPassengers())
        {
            int passengerRange = EntityDistancePolicy.trackingRange(passenger);
            managed |= passengerRange >= 0;
            effectiveRange = Math.max(effectiveRange, passengerRange < 0 ? passenger.getType().clientTrackingRange() * 16 : passengerRange);
        }
        if (managed)
            result.setReturnValue(scaledRange(effectiveRange));
    }

    /** Vanilla's pairing rule without its cap at the server view distance. */
    @Inject(method = "updatePlayer", at = @At("HEAD"), cancellable = true)
    private void flansmodultimateTrackBeyondViewDistance(ServerPlayer player, CallbackInfo callback)
    {
        if (player == entity || !EntityDistancePolicy.tracksBeyondViewDistance(entity) || EntityTrackingPins.isPinned(entity, player))
            return;
        double trackedRange = getEffectiveRange();
        Entity viewer = RemoteDroneViews.viewAnchor(player);
        double dx = viewer.getX() - entity.getX();
        double dz = viewer.getZ() - entity.getZ();
        if (dx * dx + dz * dz <= trackedRange * trackedRange && entity.broadcastToPlayer(player))
        {
            if (seenBy.add(player.connection))
                serverEntity.addPairing(player);
        }
        else if (seenBy.remove(player.connection))
        {
            serverEntity.removePairing(player);
        }
        callback.cancel();
    }

    @Override
    public void flansmodultimateRefreshTracking(List<ServerPlayer> players)
    {
        updatePlayers(players);
    }

    // Remote drone views. A player who flies no drone goes to the original call, which another mod may have redirected to a view of its own.

    @WrapOperation(method = "updatePlayer", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;position()Lnet/minecraft/world/phys/Vec3;"))
    private Vec3 flansmodultimateRemoteViewPosition(ServerPlayer player, Operation<Vec3> original)
    {
        Entity viewer = RemoteDroneViews.viewAnchor(player);
        return viewer == player ? original.call(player) : viewer.position();
    }

    // Pinned entities

    @Inject(method = "updatePlayer", at = @At("HEAD"), cancellable = true)
    private void flansmodultimateKeepPinnedPairing(ServerPlayer player, CallbackInfo callback)
    {
        if (player == entity || !EntityTrackingPins.isPinned(entity, player))
            return;
        if (seenBy.add(player.connection))
            serverEntity.addPairing(player);
        callback.cancel();
    }

    @Override
    public void flansmodultimateUpdatePlayer(ServerPlayer player)
    {
        updatePlayer(player);
    }

    // Windows of ships

    @Override
    public void flansmodultimateAddWatcher(OutsideWatcher watcher)
    {
        if (seenBy.add(watcher))
            watcher.redirect(() ->
            {
                serverEntity.addPairing(watcher.getPlayer());
                // Nobody in a ship is meant to see the health of a boss outside as if they fought it.
                entity.stopSeenByPlayer(watcher.getPlayer());
            });
    }

    @Override
    public void flansmodultimateRemoveWatcher(OutsideWatcher watcher)
    {
        if (seenBy.remove(watcher))
            watcher.redirect(() -> serverEntity.removePairing(watcher.getPlayer()));
    }

    @Inject(method = "updatePlayers", at = @At("TAIL"))
    private void flansmodultimateShowInWindows(List<ServerPlayer> players, CallbackInfo callback)
    {
        OutsideViews.moved(entity);
    }

    /** Vanilla would tell the players of the watchers themselves, who know no such entity. */
    @Inject(method = "broadcastRemoved", at = @At("HEAD"))
    private void flansmodultimateTakeFromWindows(CallbackInfo callback)
    {
        for (ServerPlayerConnection connection : List.copyOf(seenBy))
        {
            if (connection instanceof OutsideWatcher watcher)
                flansmodultimateRemoveWatcher(watcher);
        }
        OutsideViews.left(entity);
    }
}
