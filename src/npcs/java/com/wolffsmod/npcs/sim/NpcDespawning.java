package com.wolffsmod.npcs.sim;

import com.wolffsmod.npcs.sim.NpcTuning.Despawn;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import noppes.npcs.entity.EntityNPCInterface;
import noppes.npcs.roles.RoleCompanion;
import noppes.npcs.roles.RoleFollower;

/**
 * Whether an NPC is removed, as mobs are, once it is far from every player. Custom NPCs removes only the NPCs whose respawn
 * setting is Naturally, which its natural spawns and spawner jobs are given; the despawn setting extends that to any NPC or
 * keeps one, and a follower or companion is kept while it has an owner, whoever made it. Spawner protection still applies.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class NpcDespawning
{
    /** Custom NPCs' respawn setting Naturally: the NPC never respawns and may be despawned. */
    static final int NATURALLY = 4;

    /** @return whether the NPC may be removed once it is far from every player; server thread */
    public static boolean despawns(EntityNPCInterface npc)
    {
        return despawns(NpcTuning.of(npc).despawn(), npc.stats.spawnCycle, hired(npc));
    }

    static boolean despawns(Despawn choice, int spawnCycle, boolean hired)
    {
        if (hired)
            return false;
        return switch (choice)
        {
            case RESPAWN_SETTING -> spawnCycle == NATURALLY;
            case YES -> true;
            case NO -> false;
        };
    }

    /** @return whether a player has hired the NPC as a follower, or owns it as a companion */
    private static boolean hired(EntityNPCInterface npc)
    {
        return npc.role instanceof RoleFollower follower && follower.hasOwner() || npc.role instanceof RoleCompanion companion && companion.hasOwner();
    }
}
