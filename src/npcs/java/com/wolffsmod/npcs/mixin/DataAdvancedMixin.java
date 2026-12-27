package com.wolffsmod.npcs.mixin;

import com.wolffsmod.npcs.properties.NpcTypeProperties;
import com.wolffsmod.npcs.services.ServiceJob;
import com.wolffsmod.npcs.services.ServiceKind;
import com.wolffsmod.npcs.services.ServiceRole;
import noppes.npcs.entity.EntityNPCInterface;
import noppes.npcs.entity.data.DataAdvanced;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.nbt.CompoundTag;

/**
 * Keeps inherited sounds out of the saved defaults, and adds this mod's roles and job.
 * <ul>
 * <li>{@code readToNBT}/{@code save}: strip and restore what the NPC's type lends it.</li>
 * <li>{@code setRole}/{@code setJob}: Custom NPCs wraps an id it does not know round to one of its own, so ids of this mod
 * are taken before that. Only those ids are touched; all others stay with Custom NPCs and CNPCPlus-Fix.</li>
 * </ul>
 */
@Mixin(value = DataAdvanced.class, remap = false)
public abstract class DataAdvancedMixin
{
    @Shadow(remap = false)
    private EntityNPCInterface npc;

    @Inject(method = "readToNBT", at = @At("TAIL"))
    private void wolffsmodnpcsLoadedDefaults(CompoundTag tag, CallbackInfo callback)
    {
        NpcTypeProperties.of(npc).loaded(NpcTypeProperties.component(this));
    }

    @Inject(method = "save", at = @At("RETURN"))
    private void wolffsmodnpcsStoredDefaults(CompoundTag tag, CallbackInfoReturnable<CompoundTag> callback)
    {
        NpcTypeProperties.of(npc).saveDefaults(NpcTypeProperties.component(this), callback.getReturnValue());
    }

    @Inject(method = "setRole", at = @At("HEAD"), cancellable = true)
    private void wolffsmodnpcsServiceRole(int id, CallbackInfo callback)
    {
        ServiceKind kind = ServiceKind.role(id);
        if (kind == null)
            return;
        if (!(npc.role instanceof ServiceRole role) || role.kind() != kind)
            npc.role = new ServiceRole(npc, kind);
        callback.cancel();
    }

    @Inject(method = "setJob", at = @At("HEAD"), cancellable = true)
    private void wolffsmodnpcsServiceJob(int id, CallbackInfo callback)
    {
        ServiceKind kind = ServiceKind.job(id);
        if (kind == null)
            return;
        if (!(npc.job instanceof ServiceJob))
        {
            if (npc.job != null && !npc.level().isClientSide)
                npc.job.reset();
            npc.job = new ServiceJob(npc, kind);
        }
        callback.cancel();
    }
}
