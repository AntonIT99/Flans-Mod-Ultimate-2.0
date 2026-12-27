package com.flansmodultimate.common.teams;

import com.flansmodultimate.api.teams.ArmourVariant;
import com.flansmodultimate.common.PlayerData;
import com.flansmodultimate.common.eras.EraRestrictions;
import com.flansmodultimate.common.types.InfoType;
import com.flansmodultimate.common.types.PlayerClass;
import com.flansmodultimate.common.types.Team;
import com.flansmodultimate.platform.network.PacketBuffer;

import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * The uniforms a player can pick for one class in the class menu.
 *
 * @param names
 *            the variants an era window leaves open; the first is the one the player's team is issued. Empty for a
 *            class without variants
 * @param selected
 *            the one of them the player wears or is about to wear, or an empty string
 */
public record UniformChoices(List<String> names, String selected)
{
    public static final UniformChoices NONE = new UniformChoices(List.of(), "");

    static UniformChoices of(PlayerClass playerClass, String issuedSet, String wish, Predicate<InfoType> allowed)
    {
        List<ArmourVariant> variants = playerClass.getArmourVariants();
        if (variants.isEmpty())
            return NONE;
        String issued = playerClass.chooseUniform("", issuedSet, allowed, null);
        List<String> names = new ArrayList<>();
        names.add(issued);
        variants.stream().map(ArmourVariant::name).filter(name -> !name.equals(issued) && playerClass.isUniformAllowed(name, allowed)).forEach(names::add);
        return new UniformChoices(List.copyOf(names), playerClass.chooseUniform(wish, issuedSet, allowed, null));
    }

    public static UniformChoices of(ServerPlayer viewer, Team team, PlayerClass playerClass)
    {
        PlayerData data = PlayerData.getInstance(viewer);
        String wish = data.getNewPlayerClass() == playerClass ? data.getNewUniform() : "";
        return of(playerClass, team.getUniform(), wish, type -> EraRestrictions.isAllowed(viewer, type));
    }

    public void write(PacketBuffer data)
    {
        data.writeVarInt(names.size());
        names.forEach(data::writeUtf);
        data.writeUtf(selected);
    }

    public static UniformChoices read(PacketBuffer data)
    {
        int count = data.readVarInt();
        List<String> names = new ArrayList<>();
        for (int i = 0; i < count; i++)
            names.add(data.readUtf());
        return new UniformChoices(List.copyOf(names), data.readUtf());
    }
}
