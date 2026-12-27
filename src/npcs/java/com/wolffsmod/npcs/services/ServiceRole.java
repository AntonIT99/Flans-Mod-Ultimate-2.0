package com.wolffsmod.npcs.services;

import lombok.Getter;
import noppes.npcs.entity.EntityNPCInterface;
import noppes.npcs.roles.RoleInterface;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

/** A Custom NPCs role of this mod: it keeps the builder's settings and opens the service's menu for a player who uses the NPC. */
@Getter
public final class ServiceRole extends RoleInterface
{
    private final ServiceSettings settings;

    public ServiceRole(EntityNPCInterface npc, ServiceKind kind)
    {
        super(npc);
        settings = new ServiceSettings(kind);
    }

    public ServiceKind kind()
    {
        return settings.getKind();
    }

    @Override
    public int getType()
    {
        return kind().getId();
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
    public void interact(Player player)
    {
        if (player instanceof ServerPlayer customer)
            NpcServices.open(npc, this, customer);
    }
}
