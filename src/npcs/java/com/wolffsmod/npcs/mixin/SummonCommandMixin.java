package com.wolffsmod.npcs.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.wolffsmod.npcs.teams.NpcCreationFactions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.Holder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.commands.SummonCommand;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.Vec3;

/** Gives NPCs summoned by a player, including passengers, that player's faction override before adding them to the world. */
@Mixin(SummonCommand.class)
@SuppressWarnings("java:S1118") // This class contains static mixin hooks, not a standalone utility.
public abstract class SummonCommandMixin
{
    @SuppressWarnings("java:S107") // The hook takes the call and the arguments of createEntity.
    @WrapOperation(method = "createEntity", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerLevel;tryAddFreshEntityWithPassengers(Lnet/minecraft/world/entity/Entity;)Z"))
    private static boolean wolffsmodnpcsAssignSummonedFaction(ServerLevel level, Entity entity, Operation<Boolean> original, CommandSourceStack source, Holder.Reference<EntityType<?>> type,
        Vec3 position, CompoundTag tag, boolean randomizeProperties)
    {
        NpcCreationFactions.applyCommand(source, entity);
        return original.call(level, entity);
    }
}
