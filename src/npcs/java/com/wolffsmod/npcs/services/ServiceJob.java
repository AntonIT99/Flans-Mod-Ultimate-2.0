package com.wolffsmod.npcs.services;

import lombok.Getter;
import noppes.npcs.entity.EntityNPCInterface;
import noppes.npcs.roles.JobInterface;

import net.minecraft.nbt.CompoundTag;

/** A Custom NPCs job of this mod. It keeps the builder's settings; {@link NpcServices#tick} does the work. */
@Getter
public final class ServiceJob extends JobInterface
{
    private final ServiceSettings settings;
    /** The caller's own state, which no save needs. */
    private final ReinforcementCall call = new ReinforcementCall();

    public ServiceJob(EntityNPCInterface npc, ServiceKind kind)
    {
        super(npc);
        settings = new ServiceSettings(kind);
    }

    @Override
    public int getType()
    {
        return settings.getKind().getId();
    }

    @Override
    public CompoundTag save(CompoundTag compound)
    {
        return settings.save(compound);
    }

    @Override
    public void load(CompoundTag compound)
    {
        settings.load(compound);
    }

    @Override
    public void reset()
    {
        call.reset();
    }
}
