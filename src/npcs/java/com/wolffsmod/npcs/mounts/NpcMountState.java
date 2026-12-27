package com.wolffsmod.npcs.mounts;

import lombok.Getter;
import lombok.Setter;
import org.jetbrains.annotations.Nullable;

import net.minecraft.world.phys.Vec3;

/** What a mounted NPC remembers of its horse between ticks. One per NPC, server side, not saved. */
@Getter
@Setter
public final class NpcMountState
{
    /** Game time from which an NPC without a horse gets one, or {@link Long#MIN_VALUE} while that is not worked out. */
    private long dueAt = Long.MIN_VALUE;
    /** Game time until which the NPC stays on foot, where its horse could not go on. */
    private long afootUntil = Long.MIN_VALUE;
    /** Share of a gallop the horse goes at in a fight. */
    private double pace = 1D;
    /** Where the horse was when its progress was last looked at. */
    @Nullable
    private Vec3 lastPosition;
    /** Looks in a row that found the horse no farther on a path that does not reach its goal. */
    private int stalled;
}
