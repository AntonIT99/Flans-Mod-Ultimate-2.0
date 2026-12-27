package com.flansmodultimate.common.guns;

import com.flansmodultimate.common.entity.ThrownGun;
import com.flansmodultimate.config.ModCommonConfig;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.server.level.ServerLevel;

import java.util.*;
import java.util.function.Predicate;

/**
 * Limits how many thrown weapons stick in the ground of one dimension, so that a large battle does not litter it.
 * Weapons in unloaded chunks do not count. Server thread only.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class StuckThrownGuns
{
    private static final Comparator<ThrownGun> OLDEST_FIRST = Comparator.comparingInt(ThrownGun::getTicksStuck).reversed().thenComparingInt(ThrownGun::getId);
    private static final Map<ServerLevel, StuckThrownGuns> LEVELS = new WeakHashMap<>();

    /** Held weakly, so that neither an unloaded weapon nor a closed level is kept alive. */
    private final Set<ThrownGun> guns = Collections.newSetFromMap(new WeakHashMap<>());
    private long lastCheck = Long.MIN_VALUE;

    /** Called by each stuck weapon every tick; the limit is applied once per tick and may remove the calling weapon. */
    public static void tick(ServerLevel level, ThrownGun gun)
    {
        StuckThrownGuns stuck = LEVELS.computeIfAbsent(level, key -> new StuckThrownGuns());
        stuck.guns.add(gun);
        long time = level.getGameTime();
        if (time == stuck.lastCheck)
            return;
        stuck.lastCheck = time;
        stuck.guns.removeIf(other -> !other.isStuck());
        excess(stuck.guns, ModCommonConfig.MAX_STUCK_THROWN_GUNS.get(), ThrownGun::isRecoverable, OLDEST_FIRST).forEach(ThrownGun::discard);
    }

    /**
     * @param limit
     *            how many may stay, 0 for any number
     * @return the weapons to remove: the first in order of those nobody can pick up. Recoverable weapons count towards the
     *         limit but always stay, even beyond it.
     */
    static <T> List<T> excess(Collection<T> stuck, int limit, Predicate<T> recoverable, Comparator<T> order)
    {
        if (limit <= 0 || stuck.size() <= limit)
            return List.of();
        return stuck.stream().filter(recoverable.negate()).sorted(order).limit((long) stuck.size() - limit).toList();
    }
}
