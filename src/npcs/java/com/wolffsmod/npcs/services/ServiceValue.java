package com.wolffsmod.npcs.services;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Locale;

/** A number a builder sets on a service NPC. Its default depends on the {@link ServiceKind} that uses it. */
@Getter
@RequiredArgsConstructor
public enum ServiceValue
{
    /** 0 serves everyone whose faction is not hostile, 1 only players the NPC's faction is friendly to. */
    CUSTOMERS(0, 1),
    /** Seconds before the same player is served again, or before the next squad is called. */
    COOLDOWN(0, 86400),
    /** Minutes a lent vehicle stands empty with no player near before it is removed. */
    REMOVAL(1, 1440),
    /** Minutes hired soldiers stay; 0 is until they are sent home. */
    CONTRACT(0, 1440),
    /** Hired soldiers of one player, or living reinforcements of one caller. */
    LIMIT(1, 32),
    /** Blocks the service reaches. */
    RANGE(4, 512),
    /** Seconds between the order and its effect. */
    DELAY(1, 120),
    /** Blocks around the NPC that are never shelled. */
    MIN_DISTANCE(0, 256),
    /** Minutes reinforcements stay; 0 is forever. */
    STAY(0, 1440);

    private final int min;
    private final int max;

    public int clamp(int value)
    {
        return Math.max(min, Math.min(max, value));
    }

    public String key()
    {
        return "wolffsmodnpcs.service.value." + name().toLowerCase(Locale.ROOT);
    }
}
