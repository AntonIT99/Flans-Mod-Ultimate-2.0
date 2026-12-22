package com.wolffsmod.npcs.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.wolffsmod.npcs.presets.CloneEditor;
import noppes.npcs.containers.ContainerNPCFollowerSetup;
import noppes.npcs.containers.ContainerNPCInv;
import noppes.npcs.containers.ContainerNPCTraderSetup;
import noppes.npcs.containers.ContainerNpcItemGiver;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;

/**
 * Opens the editor's item pages on a saved clone being edited. They look their NPC up in the server's level, which a clone
 * never enters; on clients, {@link ClientLevelMixin} finds it.
 */
@Mixin(value = {ContainerNPCInv.class, ContainerNPCFollowerSetup.class, ContainerNPCTraderSetup.class, ContainerNpcItemGiver.class}, remap = false)
public abstract class NpcEditorContainersMixin
{
    @WrapOperation(method = "<init>", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;getEntity(I)Lnet/minecraft/world/entity/Entity;", remap = true))
    private Entity wolffsmodnpcsFindClone(Level level, int entityId, Operation<Entity> find)
    {
        Entity found = find.call(level, entityId);
        return found == null && !level.isClientSide ? CloneEditor.find(entityId).orElse(null) : found;
    }
}
