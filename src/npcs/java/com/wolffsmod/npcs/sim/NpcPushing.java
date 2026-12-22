package com.wolffsmod.npcs.sim;

import com.wolffsmod.npcs.sim.NpcTuning.Collision;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import noppes.npcs.entity.EntityNPCInterface;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

/**
 * What pushes an NPC aside when they touch, as its collision setting says. An entity that may not push the NPC is still pushed
 * away by it, so players and other NPCs walk round it as round a wall. Both sides of the game ask, the same way: an NPC's
 * vehicle model is known on both.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class NpcPushing
{
    /** @return whether touching the entity moves the NPC */
    public static boolean movedBy(EntityNPCInterface npc, Entity other)
    {
        Collision collision = NpcTuning.of(npc).collision();
        if (collision == Collision.EVERYTHING || collision == Collision.NOTHING)
            return collision == Collision.EVERYTHING;
        if (other instanceof EntityNPCInterface otherNpc)
            return collision.movedBy(true, NpcVehicleState.of(otherNpc).kind() != null, false);
        return collision.movedBy(false, false, other instanceof Player);
    }

    /**
     * @return whether nothing moves the NPC, so that its own look for entities to push only pushes them away, which they do
     * themselves when they look for theirs
     */
    public static boolean movedByNothing(EntityNPCInterface npc)
    {
        return NpcTuning.of(npc).collision() == Collision.NOTHING;
    }
}
