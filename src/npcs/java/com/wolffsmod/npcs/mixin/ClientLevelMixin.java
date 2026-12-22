package com.wolffsmod.npcs.mixin;

import com.wolffsmod.npcs.client.CloneEditing;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;

/**
 * Finds the saved clone the player is editing by its entity id, although it is not in the world. The editor's packets, Custom
 * NPCs' and the module's, name their NPC that way.
 */
@Mixin(ClientLevel.class)
public abstract class ClientLevelMixin
{
    @Inject(method = "getEntity(I)Lnet/minecraft/world/entity/Entity;", at = @At("RETURN"), cancellable = true)
    private void wolffsmodnpcsFindEditedClone(int entityId, CallbackInfoReturnable<Entity> callback)
    {
        if (callback.getReturnValue() != null)
            return;
        Entity clone = CloneEditing.find(entityId);
        if (clone != null)
            callback.setReturnValue(clone);
    }
}
