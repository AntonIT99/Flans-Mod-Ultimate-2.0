package com.wolffsmod.npcs.sim;

import net.minecraft.world.entity.Entity;

import javax.annotation.Nullable;

/** Server-only, unsaved protection. Allow gaps between job checks without making abandoned clones persistent. */
public interface SpawnerProtection
{
    void wolffsmodnpcsProtectUntil(long tick);

    long wolffsmodnpcsProtectedUntil();

    static void renew(@Nullable Entity spawned)
    {
        if (spawned instanceof SpawnerProtection npc && !spawned.level().isClientSide)
            npc.wolffsmodnpcsProtectUntil(spawned.level().getGameTime() + 100L);
    }

    static boolean active(Entity entity)
    {
        return entity instanceof SpawnerProtection npc && npc.wolffsmodnpcsProtectedUntil() > entity.level().getGameTime();
    }
}
