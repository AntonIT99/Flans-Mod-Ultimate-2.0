package com.wolffsmod.npcs.soldier;

import com.flansmodultimate.api.FlansModApi;
import com.flansmodultimate.api.entity.IBotType;
import com.flansmodultimate.api.species.FlansSpecies;
import com.flansmodultimate.api.teams.IPlayerClass;
import com.flansmodultimate.api.teams.ITeam;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.Nullable;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * The Flan's team and class a builder picked for an NPC in the model picker. It only records the choice the look came
 * from: the NPC's equipment changes when the builder asks for the class loadout, never because a class is selected.
 * A content-pack bot type stands in for a class without a team; its names carry {@link #BOT_TEAM} as the team.
 *
 * @param team
 *            the team itself, never one issued a uniform set: the uniform belongs to the soldier
 * @param uniform
 *            the name of the armour variant worn, or an empty string for a class with a single uniform
 */
public record FlanSoldierSelection(@Nullable ITeam team, IPlayerClass playerClass, int skin, String uniform)
{
    /** Keys in the model's extra data, which Custom NPCs saves and synchronizes with the selected model and presets. */
    public static final String TEAM_KEY = "WolffsModSoldierTeam";
    public static final String CLASS_KEY = "WolffsModSoldierClass";
    public static final String SKIN_KEY = "WolffsModSoldierSkin";
    /** The team name a bot type is saved and sent with, which no content-pack team can take: short names hold no '#'. */
    public static final String BOT_TEAM = "#bots";
    /** Stands between the class and its uniform in the saved name, as in Flan's own class references. */
    private static final char UNIFORM_SEPARATOR = '#';

    public FlanSoldierSelection(ITeam team, IPlayerClass playerClass)
    {
        this(team, playerClass, 0);
    }

    /** The class in its usual uniform. */
    public FlanSoldierSelection(@Nullable ITeam team, IPlayerClass playerClass, int skin)
    {
        this(team, playerClass, skin, "");
    }

    public FlanSoldierSelection
    {
        if (skin < 0 || skin >= playerClass.getSkinOverrideVariants().size())
            skin = 0;
        // A blank or unknown uniform becomes the usual one, so that two selections of the same look are equal.
        uniform = playerClass.getArmourVariants().isEmpty() && uniform.isEmpty() ? "" : playerClass.chooseUniform(uniform, "", null);
    }

    public FlanSoldierSelection withSkin(int variant)
    {
        return new FlanSoldierSelection(team, playerClass, variant, uniform);
    }

    public FlanSoldierSelection withUniform(String variant)
    {
        return new FlanSoldierSelection(team, playerClass, skin, variant);
    }

    /**
     * The species of the soldier, as {@link FlansSpecies} writes it: the one its uniform names, or the only one of its class.
     *
     * @return the species, or an empty string when the class names none or leaves the choice between several open
     */
    public String species()
    {
        String named = FlansSpecies.ofUniform(uniform);
        List<String> choices = playerClass.getSpeciesChoices();
        return named.isEmpty() && choices.size() == 1 ? choices.get(0) : named;
    }

    /** @param species one of the class, or an empty string to leave it open */
    public FlanSoldierSelection withSpecies(String species)
    {
        return withUniform(FlansSpecies.withSpecies(uniform, species));
    }

    /** @return the selection with a species drawn from those of its class, unless it names one already or the class has none */
    public FlanSoldierSelection drawSpecies(RandomSource random)
    {
        if (playerClass.getSpeciesChoices().isEmpty() || !FlansSpecies.ofUniform(uniform).isEmpty())
            return this;
        String only = species();
        return withSpecies(only.isEmpty() ? FlansSpecies.ofUniform(playerClass.chooseUniform(uniform, "", random)) : only);
    }

    /** @return whether the soldier wears a class skin; those are painted for humans */
    public boolean wearsClassSkin()
    {
        return !playerClass.getSkinOverrideVariants().isEmpty() && FlansSpecies.isHuman(species());
    }

    /** @return the selection saved in the model's extra data, or empty without one or when its team or class is not loaded */
    public static Optional<FlanSoldierSelection> read(CompoundTag extra)
    {
        return resolve(extra.getString(TEAM_KEY), extra.getString(CLASS_KEY)).map(selection -> selection.withSkin(extra.getInt(SKIN_KEY)));
    }

    /**
     * @param team
     *            a team's short name, {@link #BOT_TEAM}, or an empty string
     * @param playerClass
     *            a class as {@link #classKey()} names it, or an old name of it
     * @return the class of that name in that team; a class the team does not offer is not a selection
     */
    public static Optional<FlanSoldierSelection> resolve(String team, String playerClass)
    {
        if (playerClass.isEmpty())
            return Optional.empty();
        if (BOT_TEAM.equals(team))
            return FlansModApi.getBotType(playerClass).map(bot -> new FlanSoldierSelection(null, bot));
        if (team.isEmpty())
            return FlansModApi.getPlayerClass(playerClass).map(found -> new FlanSoldierSelection(null, found, 0, FlansModApi.getUniform(playerClass)));
        return FlansModApi.getTeam(team).flatMap(found -> resolve(found, playerClass));
    }

    /** The class says what is worn; only without a word from it does the uniform of the team count. */
    private static Optional<FlanSoldierSelection> resolve(ITeam issued, String playerClass)
    {
        String name = ContentNames.playerClass(playerClass);
        String uniform = StringUtils.defaultIfBlank(FlansModApi.getUniform(playerClass), issued.getUniform());
        ITeam team = issued.getBase();
        return team.getClasses().stream().filter(candidate -> candidate.getShortName().equals(name)).findFirst().map(candidate -> new FlanSoldierSelection(team, candidate, 0, uniform));
    }

    /** @return the team name the selection is saved and sent with: the team's, {@link #BOT_TEAM} for a bot type, or empty */
    public String teamKey()
    {
        if (team != null)
            return team.getShortName();
        return playerClass instanceof IBotType ? BOT_TEAM : "";
    }

    /** @return the class name the selection is saved and sent with, followed by its uniform when there is a choice */
    public String classKey()
    {
        return uniform.isEmpty() ? playerClass.getShortName() : playerClass.getShortName() + UNIFORM_SEPARATOR + uniform.toLowerCase(Locale.ROOT);
    }

    public void write(CompoundTag extra)
    {
        extra.putString(TEAM_KEY, teamKey());
        extra.putString(CLASS_KEY, classKey());
        extra.putInt(SKIN_KEY, skin);
    }

    /** Forgets the class an NPC was dressed as. */
    public static void remove(CompoundTag extra)
    {
        extra.remove(TEAM_KEY);
        extra.remove(CLASS_KEY);
        extra.remove(SKIN_KEY);
    }
}
