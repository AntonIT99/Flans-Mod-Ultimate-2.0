package com.flansmodultimate.mixin;

import com.flansmodultimate.client.model.ItemIconAtlas;
import com.flansmodultimate.client.model.ItemIconAtlasFit;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.SpriteLoader;
import net.minecraft.resources.ResourceLocation;

import java.util.List;
import java.util.concurrent.Executor;

/**
 * Hooks for {@link SpriteLoader}.
 * <ul>
 * <li>Item icon atlas: stitches it without mipmaps, which item render types never sample.</li>
 * <li>Item icon atlas: scales its icons down until they fit the graphics card's texture size and video memory, instead of
 * crashing the stitch.</li>
 * </ul>
 */
@Mixin(SpriteLoader.class)
public abstract class SpriteLoaderMixin
{
    @Shadow
    @Final
    private ResourceLocation location;

    @Shadow
    @Final
    private int maxSupportedTextureSize;

    // The four-argument overload delegates here, as does every atlas of the AtlasSet.
    @ModifyVariable(method = "loadAndStitch(Lnet/minecraft/server/packs/resources/ResourceManager;Lnet/minecraft/resources/ResourceLocation;ILjava/util/concurrent/Executor;Ljava/util/Collection;)Ljava/util/concurrent/CompletableFuture;",
        at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private int flansmodultimateItemIconMipLevel(int mipLevel)
    {
        return ItemIconAtlas.mipLevel(location, mipLevel);
    }

    // The cast of this to its target class is how a mixin calls its target, which the IDE cannot follow.
    @SuppressWarnings("DataFlowIssue")
    @Inject(method = "stitch", at = @At("HEAD"), cancellable = true)
    private void flansmodultimateFitItemIconAtlas(List<SpriteContents> contents, int mipLevel, Executor executor, CallbackInfoReturnable<SpriteLoader.Preparations> cir)
    {
        // The fitted attempts call stitch again and then take the vanilla path.
        if (ItemIconAtlas.ATLAS.equals(location) && !ItemIconAtlasFit.isStitching())
        {
            SpriteLoader loader = (SpriteLoader) (Object) this;
            cir.setReturnValue(ItemIconAtlasFit.stitch(contents, maxSupportedTextureSize, ItemIconAtlas.videoMemoryBudget(), executor, attempt -> loader.stitch(attempt, mipLevel, executor)));
        }
    }
}
