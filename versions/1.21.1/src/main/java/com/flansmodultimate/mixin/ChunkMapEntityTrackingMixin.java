package com.flansmodultimate.mixin;

import com.flansmodultimate.common.driveables.RemoteDroneViews;
import com.flansmodultimate.common.entity.EntityDistancePolicy;
import com.flansmodultimate.common.entity.EntityPairingUpdate;
import com.flansmodultimate.common.entity.EntityTrackingRefresh;
import com.flansmodultimate.common.outside.OutsideWatcher;
import com.flansmodultimate.common.world.VoidChunks;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ImposterProtoChunk;
import net.minecraft.world.level.entity.EntityAccess;

import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ByteMap;

/**
 * Hooks into the vanilla chunk map: its entity trackers, the view of remote pilots and the saving of chunks.
 *
 * <ul>
 * <li>Reevaluates every pairing after the distance settings change.</li>
 * <li>Pairs or unpairs one entity with one player at once, for pinned entities.</li>
 * <li>Does the same for those who watch it from the rooms of a ship (see {@link OutsideWatcher}).</li>
 * <li>Sends a remote drone pilot the chunks around the drone they fly, centring their chunk cache and tickets on it
 * (see {@link RemoteDroneViews}).</li>
 * <li>Does not write untouched chunks of empty dimensions to the disk (see {@link VoidChunks}).</li>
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
    @Shadow @Final
    private Long2ByteMap chunkTypeCache;
    /** What the target notes for a chunk of which the disk has nothing, or nothing finished. */
    @Unique
    private static final byte FLANSMODULTIMATE_NOT_STORED = -1;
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

    // Void chunks

    @Inject(method = "save(Lnet/minecraft/world/level/chunk/ChunkAccess;)Z", cancellable = true,
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/chunk/ChunkAccess;setUnsaved(Z)V", shift = At.Shift.AFTER))
    private void flansmodultimateLeaveVoidUnsaved(ChunkAccess chunk, CallbackInfoReturnable<Boolean> callback)
    {
        // Only where the disk surely has no full chunk to replace: a cleared one has to be saved, or its blocks would come back.
        if (chunkTypeCache.get(chunk.getPos().toLong()) == FLANSMODULTIMATE_NOT_STORED && VoidChunks.isUntouched(level, chunk) && !flansmodultimateHasForeignData(chunk))
            callback.setReturnValue(false);
    }

    /** Whether another mod has attached something to the chunk that may want to be saved. */
    @Unique
    private static boolean flansmodultimateHasForeignData(ChunkAccess chunk)
    {
        ChunkAccess real = chunk instanceof ImposterProtoChunk standIn ? standIn.getWrapped() : chunk;
        return real.hasAttachments();
    }

    @Override
    public void flansmodultimateUpdatePairing(Entity entity, ServerPlayer player)
    {
        if (entityMap.get(entity.getId()) instanceof EntityTrackingRefresh tracker)
            tracker.flansmodultimateUpdatePlayer(player);
    }

    // Windows of ships

    @Override
    public boolean flansmodultimateWatch(Entity entity, OutsideWatcher watcher)
    {
        if (!(entityMap.get(entity.getId()) instanceof EntityTrackingRefresh tracker))
            return false;
        tracker.flansmodultimateAddWatcher(watcher);
        return true;
    }

    @Override
    public void flansmodultimateUnwatch(Entity entity, OutsideWatcher watcher)
    {
        if (entityMap.get(entity.getId()) instanceof EntityTrackingRefresh tracker)
            tracker.flansmodultimateRemoveWatcher(watcher);
    }
}
