package com.wolffsmod.npcs.sim;

import noppes.npcs.entity.EntityNPCInterface;

/** The ground under an NPC's start position. Custom NPCs' own start height lies a block above it. */
public interface NpcStartGround
{
    /** @return the height at which the NPC stands at its start position; its chunk has to be loaded */
    double wolffsmodnpcsStartGround();

    static double of(EntityNPCInterface npc)
    {
        return ((NpcStartGround) npc).wolffsmodnpcsStartGround();
    }
}
