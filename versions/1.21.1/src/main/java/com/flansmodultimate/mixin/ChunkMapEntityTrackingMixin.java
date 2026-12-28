package com.flansmodultimate.mixin;

import com.flansmodultimate.common.driveables.RemoteDroneViews;
import com.flansmodultimate.common.entity.EntityDistancePolicy;
import com.flansmodultimate.common.entity.EntityPairingUpdate;
import com.flansmodultimate.common.entity.EntityTrackingRefresh;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.entity.EntityAccess;

import it.unimi.dsi.fastutil.ints.Int2ObjectMap;

/**
 * Hooks into the vanilla chunk map's entity trackers.
 *
 * <ul>
 * <li>Reevaluates every pairing after the distance settings change.</li>
 * <li>Pairs or unpairs one entity with one player at once, for pinned entities.</li>
 * <li>Sends a remote drone pilot the chunks around the drone they fly, centring their chunk cache and tickets on it
 * (see {@link RemoteDroneViews}).</li>
 * </ul>
 */
@SuppressWarnings("AddedMixinMembersNamePattern")
@Mixin(ChunkMap.class)
public abstract class ChunkMapEntityTrackingMixin implements EntityPairingUpdate
{
    @Shadow @Final @SuppressWarnings("MismatchedCollectionQueryUpdate") // Shadowed target map, populated by the target.
    private Int2ObjectMap<?> entityMap;
    @Shadow @Final
    ServerLevel level;
    @Unique
    private long flansmodultimateDistanceRevision = -1L;

    @Inject(method = "tick()V", at = @At("HEAD"))
    private void flansmodultimateRefreshDistances(CallbackInfo callback)
    {
        long revision = EntityDistancePolicy.trackingRevision();
        if (flansmodultimateDistanceRevision == revision)
            return;
        flansmodultimateDistanceRevision = revision;
        for (Object tracker : entityMap.values())
            ((EntityTrackingRefresh) tracker).flansmodultimateRefreshTracking(level.players());
    }

    // Remote drone views. A player who flies no drone goes to the original call, which another mod may have redirected to a view of its own.

    @WrapOperation(method = {"move", "updatePlayerPos", "updatePlayerStatus"},
        at = @At(value = "INVOKE", target = "Lnet/minecraft/core/SectionPos;of(Lnet/minecraft/world/level/entity/EntityAccess;)Lnet/minecraft/core/SectionPos;"))
    private SectionPos flansmodultimateRemoteViewSection(EntityAccess entity, Operation<SectionPos> original)
    {
        return original.call(entity instanceof ServerPlayer player ? RemoteDroneViews.viewAnchor(player) : entity);
    }

    @WrapOperation(method = "updateChunkTracking", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;chunkPosition()Lnet/minecraft/world/level/ChunkPos;"))
    private ChunkPos flansmodultimateRemoteViewChunk(ServerPlayer player, Operation<ChunkPos> original)
    {
        Entity viewer = RemoteDroneViews.viewAnchor(player);
        return viewer == player ? original.call(player) : viewer.chunkPosition();
    }

    @Override
    public void flansmodultimateUpdatePairing(Entity entity, ServerPlayer player)
    {
        if (entityMap.get(entity.getId()) instanceof EntityTrackingRefresh tracker)
            tracker.flansmodultimateUpdatePlayer(player);
    }
}
