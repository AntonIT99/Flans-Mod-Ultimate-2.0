package com.wolffsmod.npcs.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.wolffsmod.npcs.presets.CloneFiles;
import noppes.npcs.controllers.ServerCloneController;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.io.File;
import java.io.IOException;
import java.util.Map;
import java.util.function.Function;

/**
 * Saving over a clone.
 *
 * <ul>
 * <li>Replaces the old file in one step. Custom NPCs deletes it first and ignores whether the new one took its place.</li>
 * <li>Replaces the clone held in memory too. Custom NPCs keeps the one it loaded first, so everything that spawns the clone,
 * bots and vehicle crews included, got the old version until the server restarted.</li>
 * </ul>
 *
 * CNPCPlus-Fix replaces the whole method with one that does the same; these hooks then never run.
 */
@Mixin(value = ServerCloneController.class, remap = false)
public abstract class ServerCloneControllerMixin
{
    @WrapOperation(method = "saveClone", at = @At(value = "INVOKE", target = "Ljava/io/File;delete()Z"))
    private boolean wolffsmodnpcsKeepOldUntilReplaced(File old, Operation<Boolean> delete)
    {
        return true;
    }

    // Custom NPCs catches and logs the exception before it touches the clone in memory, so file and memory stay in step.
    @WrapOperation(method = "saveClone", at = @At(value = "INVOKE", target = "Ljava/io/File;renameTo(Ljava/io/File;)Z"))
    private boolean wolffsmodnpcsReplaceFile(File written, File target, Operation<Boolean> rename) throws IOException
    {
        CloneFiles.replace(written.toPath(), target.toPath());
        return true;
    }

    @WrapOperation(method = "saveClone", at = @At(value = "INVOKE", target = "Ljava/util/Map;computeIfAbsent(Ljava/lang/Object;Ljava/util/function/Function;)Ljava/lang/Object;"))
    private Object wolffsmodnpcsReplaceInMemory(Map<Object, Object> clones, Object key, Function<Object, Object> copy, Operation<Object> keepFirst)
    {
        Object saved = copy.apply(key);
        clones.put(key, saved);
        return saved;
    }
}
