package com.wolffsmod.npcs.soldier;

import com.flansmodultimate.api.FlansModApi;
import com.flansmodultimate.api.entity.IBotType;
import com.flansmodultimate.api.teams.IPlayerClass;
import com.flansmodultimate.api.teams.ITeam;
import org.jetbrains.annotations.Nullable;

import net.minecraft.nbt.CompoundTag;

import java.util.Optional;

/**
 * The Flan's team and class a builder picked for an NPC in the model picker. It only records the choice the look came
 * from: the NPC's equipment changes when the builder asks for the class loadout, never because a class is selected.
 * A content-pack bot type stands in for a class without a team; its names carry {@link #BOT_TEAM} as the team.
 */
public record FlanSoldierSelection(@Nullable ITeam team, IPlayerClass playerClass, int skin)
{
    /** Keys in the model's extra data, which Custom NPCs saves and synchronizes with the selected model and presets. */
    public static final String TEAM_KEY = "WolffsModSoldierTeam";
    public static final String CLASS_KEY = "WolffsModSoldierClass";
    public static final String SKIN_KEY = "WolffsModSoldierSkin";
    /** The team name a bot type is saved and sent with, which no content-pack team can take: short names hold no '#'. */
    public static final String BOT_TEAM = "#bots";

    public FlanSoldierSelection(ITeam team, IPlayerClass playerClass)
    {
        this(team, playerClass, 0);
    }

    public FlanSoldierSelection
    {
        if (skin < 0 || skin >= playerClass.getSkinOverrideVariants().size())
            skin = 0;
    }

    /** @return the selection saved in the model's extra data, or empty without one or when its team or class is not loaded */
    public static Optional<FlanSoldierSelection> read(CompoundTag extra)
    {
        return resolve(extra.getString(TEAM_KEY), extra.getString(CLASS_KEY)).map(selection -> new FlanSoldierSelection(selection.team(), selection.playerClass(), extra.getInt(SKIN_KEY)));
    }

    /** @return the class of that name in that team; a class the team does not offer is not a selection */
    public static Optional<FlanSoldierSelection> resolve(String team, String playerClass)
    {
        if (playerClass.isEmpty())
            return Optional.empty();
        if (BOT_TEAM.equals(team))
            return FlansModApi.getBotType(playerClass).map(bot -> new FlanSoldierSelection(null, bot));
        if (team.isEmpty())
            return FlansModApi.getPlayerClass(playerClass).map(found -> new FlanSoldierSelection(null, found));
        return FlansModApi.getTeam(team)
            .flatMap(found -> found.getClasses().stream().filter(candidate -> candidate.getShortName().equals(playerClass)).findFirst().map(candidate -> new FlanSoldierSelection(found, candidate)));
    }

    /** @return the team name the selection is saved and sent with: the team's, {@link #BOT_TEAM} for a bot type, or empty */
    public String teamKey()
    {
        if (team != null)
            return team.getShortName();
        return playerClass instanceof IBotType ? BOT_TEAM : "";
    }

    public void write(CompoundTag extra)
    {
        extra.putString(TEAM_KEY, teamKey());
        extra.putString(CLASS_KEY, playerClass.getShortName());
        extra.putInt(SKIN_KEY, skin);
    }
}
