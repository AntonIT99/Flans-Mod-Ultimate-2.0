package com.flansmodultimate.common.factions;

import com.flansmodultimate.api.factions.FactionRelation;
import com.flansmodultimate.api.factions.FactionStanding;
import com.flansmodultimate.api.factions.IFlansFaction;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.resources.ResourceLocation;

import java.util.*;

/** What follows from the files, the operators' changes and the allegiances of a player. Pure functions, any thread. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class FactionRules
{
    /** What operators changed in a world. */
    record Changes(Map<FactionPair, FactionRelation> relations, Map<ResourceLocation, Integer> colours, Map<ResourceLocation, Integer> rejoinMinutes)
    {
        static final Changes NONE = new Changes(Map.of(), Map.of(), Map.of());
    }

    /**
     * The factions as they stand now, by id. A relation holds both ways even if only one file names it, and war comes before
     * alliance. Factions no file describes are left out of the relations.
     */
    static SortedMap<ResourceLocation, IFlansFaction> resolve(Collection<Faction> files, Changes changes)
    {
        SortedMap<ResourceLocation, IFlansFaction> resolved = new TreeMap<>();
        for (Faction file : files)
        {
            Set<ResourceLocation> enemies = new TreeSet<>();
            Set<ResourceLocation> allies = new TreeSet<>();
            for (Faction other : files)
            {
                if (other.getId().equals(file.getId()))
                    continue;
                FactionRelation relation = changes.relations().getOrDefault(FactionPair.of(file.getId(), other.getId()), declared(file, other));
                if (relation == FactionRelation.ENEMY)
                    enemies.add(other.getId());
                else if (relation == FactionRelation.ALLIED)
                    allies.add(other.getId());
            }
            resolved.put(file.getId(), new Faction(file.getId(), file.getName(), changes.colours().getOrDefault(file.getId(), file.getColour()),
                changes.rejoinMinutes().getOrDefault(file.getId(), file.getRejoinMinutes()), Collections.unmodifiableSet(enemies), Collections.unmodifiableSet(allies)));
        }
        return Collections.unmodifiableSortedMap(resolved);
    }

    /** How two factions stand toward each other as far as their files say. */
    static FactionRelation declared(IFlansFaction one, IFlansFaction other)
    {
        FactionRelation first = one.getRelation(other.getId());
        FactionRelation second = other.getRelation(one.getId());
        if (first == FactionRelation.ENEMY || second == FactionRelation.ENEMY)
            return FactionRelation.ENEMY;
        return first == FactionRelation.ALLIED || second == FactionRelation.ALLIED ? FactionRelation.ALLIED : FactionRelation.NEUTRAL;
    }

    /** Those of a player's factions that are at war with a faction. */
    static List<ResourceLocation> enemiesOf(IFlansFaction faction, Collection<ResourceLocation> own)
    {
        return own.stream().filter(faction.getEnemies()::contains).toList();
    }

    static FactionStanding standing(IFlansFaction faction, Collection<ResourceLocation> own)
    {
        boolean enemy = !enemiesOf(faction, own).isEmpty();
        if (own.contains(faction.getId()))
            return enemy ? FactionStanding.NEUTRAL : FactionStanding.FRIENDLY;
        if (enemy)
            return FactionStanding.HOSTILE;
        return own.stream().anyMatch(faction.getAllies()::contains) ? FactionStanding.FRIENDLY : FactionStanding.NEUTRAL;
    }

    /** The minutes until a player may join again, rounded up; 0 when they may at once. */
    static long minutesLeft(int rejoinMinutes, OptionalLong ticksSinceLeft)
    {
        long left = ticksSinceLeft.isEmpty() ? 0 : rejoinMinutes * FactionAllegiance.TICKS_PER_MINUTE - ticksSinceLeft.getAsLong();
        return left <= 0 ? 0 : (left + FactionAllegiance.TICKS_PER_MINUTE - 1) / FactionAllegiance.TICKS_PER_MINUTE;
    }
}
