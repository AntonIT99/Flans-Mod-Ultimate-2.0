package com.wolffsmod.npcs.mixin;

import com.wolffsmod.npcs.presets.CloneEditor;
import noppes.npcs.controllers.VisibilityController;
import noppes.npcs.entity.EntityNPCInterface;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Keeps a saved clone being edited off the list of NPCs shown and hidden by availability, which would make it appear in the world. */
@Mixin(value = VisibilityController.class, remap = false)
public abstract class VisibilityControllerMixin
{
    @Inject(method = "trackNpc", at = @At("HEAD"), cancellable = true)
    private void wolffsmodnpcsSkipClone(EntityNPCInterface npc, CallbackInfo callback)
    {
        if (CloneEditor.isClone(npc))
            callback.cancel();
    }
}
