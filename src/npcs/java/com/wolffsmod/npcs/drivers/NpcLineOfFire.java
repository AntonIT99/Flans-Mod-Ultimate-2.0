package com.wolffsmod.npcs.drivers;

import com.wolffsmod.npcs.sim.NpcSight;
import noppes.npcs.entity.EntityNPCInterface;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * Whether one weapon of a driveable has a clear line to the NPC's target, looked at every few ticks and at once for another
 * target, as {@link com.wolffsmod.npcs.sim.NpcFiringPosition} does for NPC models. Server thread.
 */
final class NpcLineOfFire
{
    /** Ticks an answer holds. */
    static final int INTERVAL = 5;

    private int targetId;
    private long checkedAt = Long.MIN_VALUE / 2;
    private boolean clear;

    /** @return whether nothing solid stands between the weapon and the middle of the target */
    boolean clear(EntityNPCInterface npc, Vec3 origin, LivingEntity target)
    {
        long now = npc.level().getGameTime();
        if (target.getId() != targetId || now - checkedAt >= INTERVAL || now < checkedAt)
        {
            targetId = target.getId();
            checkedAt = now;
            clear = NpcSight.unobstructed(npc.level(), origin, target.getBoundingBox().getCenter(), npc);
        }
        return clear;
    }
}
