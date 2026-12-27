package com.wolffsmod.npcs.services;

import lombok.Getter;
import org.jetbrains.annotations.Nullable;

import java.util.*;

/**
 * The roles and the job this mod adds to Custom NPCs. Custom NPCs wraps an unknown role around 8 and an unknown job around
 * 12, so the ids are chosen to become "none" in a world opened without this mod.
 */
@Getter
public enum ServiceKind
{
    /** Lends vehicles from a list, on marked parking spots. */
    MOTOR_POOL(10, false, Map.of(ServiceValue.COOLDOWN, 300, ServiceValue.REMOVAL, 10)),
    /** Hires out squads that follow the player. */
    RECRUITER(18, false, Map.of(ServiceValue.COOLDOWN, 60, ServiceValue.CONTRACT, 20, ServiceValue.LIMIT, 8)),
    /** Drives the player to a destination. */
    CHAUFFEUR(26, false, Map.of(ServiceValue.COOLDOWN, 10)),
    /** Repairs, refuels and rearms the player's vehicle. */
    WORKSHOP(34, false, Map.of(ServiceValue.RANGE, 16, ServiceValue.DELAY, 10)),
    /** Hands out the kit of a player class. */
    ARMOURER(42, false, Map.of(ServiceValue.COOLDOWN, 300)),
    /** Shells a spot the player points at. */
    FIRE_SUPPORT(50, false, Map.of(ServiceValue.COOLDOWN, 180, ServiceValue.RANGE, 128, ServiceValue.DELAY, 5, ServiceValue.MIN_DISTANCE, 16)),
    /** Calls a squad to a fight; a job, so it runs by itself. */
    REINFORCEMENTS(12, true, Map.of(ServiceValue.COOLDOWN, 120, ServiceValue.DELAY, 5, ServiceValue.LIMIT, 8, ServiceValue.STAY, 5));

    private final int id;
    private final boolean job;
    private final Map<ServiceValue, Integer> defaults;

    ServiceKind(int id, boolean job, Map<ServiceValue, Integer> own)
    {
        this.id = id;
        this.job = job;
        Map<ServiceValue, Integer> values = new EnumMap<>(ServiceValue.class);
        values.putAll(own);
        if (!job)
            values.put(ServiceValue.CUSTOMERS, 0);
        defaults = Collections.unmodifiableMap(values);
    }

    /** @return the role with this Custom NPCs id, or null for Custom NPCs' own */
    @Nullable
    public static ServiceKind role(int id)
    {
        return find(id, false);
    }

    /** @return the job with this Custom NPCs id, or null for Custom NPCs' own */
    @Nullable
    public static ServiceKind job(int id)
    {
        return find(id, true);
    }

    @Nullable
    private static ServiceKind find(int id, boolean job)
    {
        for (ServiceKind kind : values())
        {
            if (kind.job == job && kind.id == id)
                return kind;
        }
        return null;
    }

    /** @return the kinds that are roles, or those that are jobs, in the order the editor lists them */
    public static List<ServiceKind> all(boolean job)
    {
        return Arrays.stream(values()).filter(kind -> kind.job == job).toList();
    }

    /** Whether a builder sets a list of offers. The workshop's three tasks are fixed, only their prices are set. */
    public boolean fixedOffers()
    {
        return this == WORKSHOP;
    }

    /** Whether the kind uses marked spots: parking spots, the chauffeur's own, or where reinforcements arrive. */
    public boolean usesSpots()
    {
        return this == MOTOR_POOL || this == CHAUFFEUR || this == REINFORCEMENTS;
    }

    public String key()
    {
        return "wolffsmodnpcs.service." + name().toLowerCase(Locale.ROOT);
    }
}
