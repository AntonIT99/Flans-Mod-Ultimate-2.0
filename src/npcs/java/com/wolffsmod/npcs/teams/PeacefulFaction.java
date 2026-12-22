package com.wolffsmod.npcs.teams;

import noppes.npcs.entity.EntityNPCInterface;

import net.minecraft.world.entity.Entity;

/**
 * A faction whose NPCs take no part in fighting, such as civilians, medics or quartermasters: nothing hurts them but damage
 * that ignores invulnerability, such as {@code /kill} and the void, they take no target and no NPC or mob takes one of them.
 */
public interface PeacefulFaction
{
    boolean wolffsmodnpcsPeaceful();

    void wolffsmodnpcsSetPeaceful(boolean peaceful);

    /** @return whether the entity is an NPC of a peaceful faction */
    static boolean of(Entity entity)
    {
        return entity instanceof EntityNPCInterface npc && npc.faction instanceof PeacefulFaction faction && faction.wolffsmodnpcsPeaceful();
    }

    /** @return whether a peaceful faction keeps the attacker from having the target: either is one of its NPCs */
    static boolean keepsApart(Entity attacker, Entity target)
    {
        return of(attacker) || of(target);
    }
}
