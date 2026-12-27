package com.wolffsmod.npcs.teams;

import com.flansmodultimate.api.eras.IEraContext;
import com.flansmodultimate.api.teams.IPlayerClass;
import com.flansmodultimate.api.teams.ITeam;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.util.RandomSource;

import java.util.List;
import java.util.Random;
import java.util.UUID;

/**
 * Which uniform a team's bots wear. A team issued a uniform set always wears it. Otherwise the force's setting decides:
 * one set for all, a set drawn for each squad, or a uniform drawn for each soldier.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class BotUniforms
{
    /** The setting under which every squad draws a uniform set of the team. */
    public static final String PER_SQUAD = "";
    /** The setting under which every soldier draws a uniform of the class; no set's name holds a '#'. */
    public static final String PER_SOLDIER = "#soldier";

    /** @return the team in the set its force is given, whose classes are those that have the set; the team itself without one */
    static ITeam dressed(ITeam team, BotSettings.TeamForce force)
    {
        String setting = force.getUniform();
        if (setting.equals(PER_SQUAD) || setting.equals(PER_SOLDIER) || !team.getUniform().isEmpty())
            return team;
        return team.withUniform(setting).orElse(team);
    }

    /** @return the uniform a soldier made for an order wears, or empty for a class with a single one */
    static String choose(IEraContext context, BotFactory.Order order, IPlayerClass playerClass, RandomSource random)
    {
        return context.chooseUniform(playerClass, "", issued(order.team(), order.force(), order.instance(), order.slot().getSquad()), random);
    }

    /** @return the set a soldier is issued, or empty when the soldier draws from every uniform of the class */
    static String issued(ITeam team, BotSettings.TeamForce force, UUID battle, int squad)
    {
        String own = dressed(team, force).getUniform();
        if (!own.isEmpty() || !force.getUniform().equals(PER_SQUAD))
            return own;
        // Drawn from the squad's id, so its replacements and the crews of its vehicles dress as the squad does.
        List<String> sets = team.getUniforms();
        return sets.isEmpty() ? "" : sets.get(new Random(battle.getLeastSignificantBits() ^ squad * 0x9E3779B97F4A7C15L).nextInt(sets.size()));
    }
}
