package com.wolffsmod.npcs.sim;

import com.wolffsmod.npcs.platform.CustomNpcsPlatform;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import noppes.npcs.entity.EntityNPCInterface;

/**
 * Tells whether anything takes notice of an NPC touching others. Every four ticks Custom NPCs searches the surroundings of
 * each NPC and raises one event per neighbour, for scripts and addons only, so without either the whole search is wasted.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class NpcCollisions
{
    /** How long an answer about addons holds; they register while the game starts, so a late one waits a second at most. */
    private static final long RECHECK_NANOS = 1_000_000_000L;

    private static boolean checked;
    private static boolean listened;
    private static long checkedAt;

    /** @return whether the NPC runs scripts or an addon listens to NPC collisions; server thread */
    public static boolean observed(EntityNPCInterface npc)
    {
        return npc.script.isEnabled() || addonListens(npc);
    }

    private static boolean addonListens(EntityNPCInterface npc)
    {
        long now = System.nanoTime();
        if (!checked || now - checkedAt >= RECHECK_NANOS)
        {
            checked = true;
            checkedAt = now;
            listened = CustomNpcsPlatform.listensToCollisions(npc);
        }
        return listened;
    }
}
