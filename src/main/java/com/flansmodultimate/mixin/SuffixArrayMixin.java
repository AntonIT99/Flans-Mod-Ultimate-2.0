package com.flansmodultimate.mixin;

import com.flansmodultimate.client.search.PlainTextIndex;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.client.searchtree.SuffixArray;

import java.util.List;

/** Lets the text search of the creative tabs and the recipe book use a {@link PlainTextIndex}, which finds the same without the long sorting before the first search. */
@Mixin(SuffixArray.class)
public abstract class SuffixArrayMixin<T>
{
    @Unique
    private final PlainTextIndex<T> flansmodultimateIndex = new PlainTextIndex<>();

    @Inject(method = "add", at = @At("HEAD"), cancellable = true)
    private void flansmodultimateAddToIndex(T entry, String line, CallbackInfo ci)
    {
        flansmodultimateIndex.add(entry, line);
        ci.cancel();
    }

    @Inject(method = "generate", at = @At("HEAD"), cancellable = true)
    private void flansmodultimateSkipSorting(CallbackInfo ci)
    {
        ci.cancel();
    }

    @Inject(method = "search", at = @At("HEAD"), cancellable = true)
    private void flansmodultimateSearchIndex(String query, CallbackInfoReturnable<List<T>> cir)
    {
        cir.setReturnValue(flansmodultimateIndex.search(query));
    }
}
