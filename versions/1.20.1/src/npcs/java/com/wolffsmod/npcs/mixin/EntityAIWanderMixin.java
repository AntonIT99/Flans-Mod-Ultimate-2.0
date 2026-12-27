package com.wolffsmod.npcs.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.wolffsmod.npcs.drivers.NpcDrivers;
import com.wolffsmod.npcs.mounts.NpcMounts;
import noppes.npcs.ai.EntityAIWander;
import noppes.npcs.entity.EntityNPCInterface;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Custom NPCs' goal for wandering NPCs.
 *
 * <ul>
 * <li>An NPC at the wheel of a vehicle, mecha or ship wanders with it. Custom NPCs lets no rider wander, which left a
 * wandering NPC that had got into a driveable sitting in it until an enemy came by.</li>
 * <li>At the wheel it does not drive up to another NPC for a chat, as wandering on foot may.</li>
 * </ul>
 */
@Mixin(value = EntityAIWander.class, remap = false)
@SuppressWarnings("UnresolvedMixinReference") // Custom NPCs is SRG-named in production and Mojang-named in development.
public abstract class EntityAIWanderMixin
{
    @Shadow
    private EntityNPCInterface entity;

    @WrapOperation(method = {"canUse", "m_8036_"}, at = @At(value = "INVOKE", target = "Lnoppes/npcs/entity/EntityNPCInterface;isPassenger()Z", remap = true))
    private boolean wolffsmodnpcsWanderAtTheWheel(EntityNPCInterface npc, Operation<Boolean> riding)
    {
        return riding.call(npc) && !NpcDrivers.drivesErrands(npc) && !NpcMounts.mounted(npc);
    }

    @WrapOperation(method = {"canUse", "m_8036_"}, at = @At(value = "INVOKE", target = "Lnoppes/npcs/ai/EntityAIWander;getNearbyNPC()Lnoppes/npcs/entity/EntityNPCInterface;"))
    private EntityNPCInterface wolffsmodnpcsNoChatAtTheWheel(EntityAIWander goal, Operation<EntityNPCInterface> nearby)
    {
        return NpcDrivers.drivesErrands(entity) ? null : nearby.call(goal);
    }
}
