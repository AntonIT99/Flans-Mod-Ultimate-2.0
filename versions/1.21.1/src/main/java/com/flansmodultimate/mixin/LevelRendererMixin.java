package com.flansmodultimate.mixin;

import com.flansmodultimate.client.outside.LevelSwitch;
import com.flansmodultimate.client.render.CloudTints;
import com.flansmodultimate.client.render.gpu.GpuModelCache;
import com.flansmodultimate.common.entity.EntityDistancePolicy;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * Hooks into the world renderer.
 *
 * <ul>
 * <li>Draws driveables and their crews in chunks that are not built, which vanilla skips, when their render distance
 * setting reaches beyond the loaded chunks.</li>
 * <li>Tells the GPU model cache when a world render is in progress, which is when it may draw through the buffer source a
 * render mod substitutes.</li>
 * <li>Colours the clouds of dimensions of content packs.</li>
 * <li>Lets it work on the world outside a ship for a moment.</li>
 * </ul>
 */
@SuppressWarnings("AddedMixinMembersNamePattern")
@Mixin(LevelRenderer.class)
public abstract class LevelRendererMixin implements LevelSwitch
{
    @Shadow
    private ClientLevel level;

    /** The entity whose chunk the entity pass is about to check. Render thread only. */
    @Unique
    private Entity flansmodultimateChunkCheckedEntity;

    @WrapOperation(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;blockPosition()Lnet/minecraft/core/BlockPos;"))
    private BlockPos flansmodultimateRememberChunkCheckedEntity(Entity entity, Operation<BlockPos> original)
    {
        flansmodultimateChunkCheckedEntity = entity;
        return original.call(entity);
    }

    @WrapOperation(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/LevelRenderer;isSectionCompiled(Lnet/minecraft/core/BlockPos;)Z"))
    private boolean flansmodultimateDrawDriveablesBeyondChunks(LevelRenderer renderer, BlockPos pos, Operation<Boolean> original)
    {
        Entity entity = flansmodultimateChunkCheckedEntity;
        flansmodultimateChunkCheckedEntity = null;
        return original.call(renderer, pos) || entity != null && EntityDistancePolicy.rendersBeyondChunks(entity);
    }

    // GPU model cache

    @Inject(method = "renderLevel", at = @At("HEAD"))
    private void flansmodultimateBeginLevelPass(CallbackInfo callback)
    {
        GpuModelCache.beginLevelPass();
    }

    @Inject(method = "renderLevel", at = @At("RETURN"))
    private void flansmodultimateEndLevelPass(CallbackInfo callback)
    {
        GpuModelCache.endLevelPass();
    }

    // Clouds

    /** Not required: render mods replace the whole method. */
    @ModifyExpressionValue(method = "renderClouds", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/ClientLevel;getCloudColor(F)Lnet/minecraft/world/phys/Vec3;"), require = 0)
    private Vec3 flansmodultimateTintClouds(Vec3 color)
    {
        return CloudTints.apply(color);
    }

    // World outside a ship

    @Override
    public void flansmodultimateSwitchLevel(ClientLevel other)
    {
        level = other;
    }
}
