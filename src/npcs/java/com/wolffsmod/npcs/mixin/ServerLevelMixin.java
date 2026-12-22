package com.wolffsmod.npcs.mixin;

import com.wolffsmod.npcs.presets.CloneEditor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;

/**
 * Finds a saved clone open in an editor by its entity id, although it never enters the world. The editor's item pages look
 * their NPC up that way, and so do the checks CNPC-plus-Fix puts before them. {@link ClientLevelMixin} does the same on clients.
 */
@Mixin(ServerLevel.class)
public abstract class ServerLevelMixin
{
    @Inject(method = "getEntity(I)Lnet/minecraft/world/entity/Entity;", at = @At("RETURN"), cancellable = true)
    private void wolffsmodnpcsFindEditedClone(int entityId, CallbackInfoReturnable<Entity> callback)
    {
        // Clones are opened and closed on the server's thread; a search on another thread is not the editor's.
        if (callback.getReturnValue() == null && ((ServerLevel) (Object) this).getServer().isSameThread())
            CloneEditor.find(entityId).ifPresent(callback::setReturnValue);
    }
}
