package com.flansmodultimate.mixin;

import com.flansmodultimate.client.model.SkylineStitcher;
import com.flansmodultimate.util.FlansLog;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.renderer.texture.Stitcher;

import java.util.ArrayList;
import java.util.List;

/**
 * Hooks for {@link Stitcher}.
 * <ul>
 * <li>Atlas packing: places sprites with {@link SkylineStitcher}, which packs the item icon atlas of a large pack set in
 * a fraction of the vanilla time. When it cannot fit the sprites, vanilla stitches them or reports the failure.</li>
 * </ul>
 */
@Mixin(Stitcher.class)
@SuppressWarnings("FieldCanBeLocal") // Shadowed fields are read by the injected code only.
public abstract class StitcherMixin<T extends Stitcher.Entry>
{
    @Shadow
    @Final
    private int mipLevel;
    @Shadow
    @Final
    private int maxWidth;
    @Shadow
    @Final
    private int maxHeight;
    @Shadow
    private int storageX;
    @Shadow
    private int storageY;
    @Unique
    private final List<T> flansmodultimateSprites = new ArrayList<>();
    @Unique
    @Nullable
    private SkylineStitcher.Layout<T> flansmodultimateLayout;

    @Inject(method = "registerSprite", at = @At("HEAD"))
    private void flansmodultimateTrackSprite(T entry, CallbackInfo ci)
    {
        flansmodultimateSprites.add(entry);
    }

    @Inject(method = "stitch", at = @At("HEAD"), cancellable = true)
    private void flansmodultimateStitchSkyline(CallbackInfo ci)
    {
        long start = System.nanoTime();
        SkylineStitcher.Layout<T> layout = SkylineStitcher.stitch(flansmodultimateSprites, mipLevel, maxWidth, maxHeight);
        if (layout == null)
            return;

        flansmodultimateLayout = layout;
        storageX = layout.width();
        storageY = layout.height();
        FlansLog.log.debug("Skyline stitcher: {} sprite(s) into {}x{} in {} ms", flansmodultimateSprites.size(), layout.width(), layout.height(), (System.nanoTime() - start) / 1_000_000);
        ci.cancel();
    }

    @Inject(method = "gatherSprites", at = @At("HEAD"), cancellable = true)
    private void flansmodultimateGatherSkyline(Stitcher.SpriteLoader<T> loader, CallbackInfo ci)
    {
        if (flansmodultimateLayout == null)
            return;

        for (SkylineStitcher.Placement<T> placement : flansmodultimateLayout.placements())
            loader.load(placement.entry(), placement.x(), placement.y());
        ci.cancel();
    }
}
