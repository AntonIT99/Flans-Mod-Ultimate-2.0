package com.flansmodultimate.mixin;

import com.flansmodultimate.FlansMod;
import com.flansmodultimate.util.TypeReaderUtils;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.FileUtil;
import net.minecraft.Util;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.resources.IoSupplier;

import java.io.InputStream;
import java.nio.file.Path;

/**
 * Hooks into folder resource packs:
 * <ul>
 * <li>Content pack .obj models and animations keep their legacy mixed-case names and are read directly from the pack, so the vanilla invalid path message about them is a false positive.</li>
 * <li>Mods that scan packs themselves, such as Custom NPCs, look those files up by name, and vanilla repeats the message for every pack.</li>
 * </ul>
 */
@Mixin(PathPackResources.class)
public abstract class PathPackResourcesMixin
{
    @Redirect(method = "*", at = @At(value = "INVOKE", target = "Lnet/minecraft/Util;logAndPauseIfInIde(Ljava/lang/String;)V"))
    private static void flansmodultimateRouteInvalidPathMessage(String message)
    {
        if (TypeReaderUtils.isDirectlyReadPackFileMessage(message))
            TypeReaderUtils.logRecoverable(message);
        else
            Util.logAndPauseIfInIde(message);
    }

    /** Answers a lookup vanilla would reject, without its message: {@link #flansmodultimateRouteInvalidPathMessage} noted the file when the pack was listed. */
    @Inject(method = "getResource(Lnet/minecraft/resources/ResourceLocation;Ljava/nio/file/Path;)Lnet/minecraft/server/packs/resources/IoSupplier;", at = @At("HEAD"), cancellable = true)
    private static void flansmodultimateSkipInvalidLookup(ResourceLocation location, Path path, CallbackInfoReturnable<IoSupplier<InputStream>> cir)
    {
        if (location.getNamespace().equals(FlansMod.FLANSMOD_ID) && TypeReaderUtils.isDirectlyReadPackFile(location.toString()) && FileUtil.decomposePath(location.getPath()).result().isEmpty())
            cir.setReturnValue(null);
    }
}
