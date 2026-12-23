package com.wolffsmod.npcs.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.wolffsmod.npcs.presets.CloneFiles;
import noppes.npcs.controllers.ServerCloneController;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.io.File;
import java.io.IOException;

/**
 * Saving over a clone replaces the old file in one step. Custom NPCs deletes it first and ignores whether the new one took
 * its place. The NeoForge 1.21.1 build reads the file for every spawn; the newer Forge build also holds clones in memory, which
 * its branch keeps up to date here.
 *
 * <p>
 * CNPCPlus-Fix may replace the whole method; these hooks then never run.
 * </p>
 */
@Mixin(value = ServerCloneController.class, remap = false)
public abstract class ServerCloneControllerMixin
{
    @WrapOperation(method = "saveClone", at = @At(value = "INVOKE", target = "Ljava/io/File;delete()Z"))
    private boolean wolffsmodnpcsKeepOldUntilReplaced(File old, Operation<Boolean> delete)
    {
        return true;
    }

    // Custom NPCs catches and logs the exception, and the old clone stays.
    @WrapOperation(method = "saveClone", at = @At(value = "INVOKE", target = "Ljava/io/File;renameTo(Ljava/io/File;)Z"))
    private boolean wolffsmodnpcsReplaceFile(File written, File target, Operation<Boolean> rename) throws IOException
    {
        CloneFiles.replace(written.toPath(), target.toPath());
        return true;
    }
}
