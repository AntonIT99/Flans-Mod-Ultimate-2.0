package com.wolffsmod.npcs.sim;

/** The pause a Custom NPCs spawner job keeps between two waves, which the installed build lacks; added to the job by its mixin. */
public interface SpawnerDelay
{
    /** @return ticks between the end of one wave and the next */
    int wolffsmodnpcsSpawnDelay();

    /** Sets the ticks between the end of one wave and the next; 0 spawns at once. */
    void wolffsmodnpcsSetSpawnDelay(int ticks);
}
