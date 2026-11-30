package com.flansmodultimate.mixin;

import com.flansmodultimate.compat.sable.SableEquipmentTransfer;
import dev.ryanhcode.sable.api.SubLevelAssemblyHelper.AssemblyTransform;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

/** Transfers equipment with its supporting block during Sable assembly and disassembly. */
@Pseudo
@Mixin(targets = "dev.ryanhcode.sable.api.SubLevelAssemblyHelper", remap = false)
public abstract class SubLevelAssemblyHelperMixin
{
    @Inject(method = "moveBlocks", at = @At("HEAD"))
    private static void flansmodultimateMoveDeckEquipment(ServerLevel level, AssemblyTransform transform, Iterable<BlockPos> blocks, CallbackInfo ci)
    {
        SableEquipmentTransfer.move(level, transform, blocks);
    }
}
