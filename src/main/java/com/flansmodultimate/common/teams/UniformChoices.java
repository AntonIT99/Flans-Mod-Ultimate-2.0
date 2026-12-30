package com.flansmodultimate.common.teams;

import com.flansmodultimate.api.teams.ArmourVariant;
import com.flansmodultimate.common.eras.EraRestrictions;
import com.flansmodultimate.common.species.SpeciesChoice;
import com.flansmodultimate.common.types.ArmourOption;
import com.flansmodultimate.common.types.ArmourVariants;
import com.flansmodultimate.common.types.InfoType;
import com.flansmodultimate.common.types.PlayerClass;
import com.flansmodultimate.common.types.Team;
import com.flansmodultimate.config.ModCommonConfig;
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
 * @param pieces
 *            the pieces of the class's {@link ArmourOption}s an era window leaves open, for whichever uniform
 * @param attachments
 *            whether the server lets players change the attachments of the pieces. What there is to choose from follows from the
 *            class and the piece, see {@link PlayerClass#getAttachmentChoices}
 * @param species
 *            the species a player can pick, as {@link SpeciesChoice#text} writes them. Empty for a class without species, and when the
 *            server leaves them to chance
 * @param selected
 *            the uniform the player last chose for the class, with the pieces, attachments and species chosen for it, or an empty string
 */
public record UniformChoices(List<String> names, List<String> pieces, boolean attachments, List<String> species, String selected)
{
    public static final UniformChoices NONE = new UniformChoices(List.of(), List.of(), false, List.of(), "");

    /** A wish without what the server does not let players choose. */
    static String permitted(String wish)
    {
        return permitted(wish, ModCommonConfig.classAttachmentChoice(), ModCommonConfig.classSpeciesChoice());
    }

    private static String permitted(String wish, boolean attachments, boolean species)
    {
        String permitted = attachments ? wish : ArmourVariants.withoutAttachments(wish);
        return species ? permitted : ArmourVariants.withSpecies(permitted, null);
    }

    static UniformChoices of(PlayerClass playerClass, String issuedSet, String wish, boolean attachments, boolean speciesChoice, Predicate<InfoType> allowed)
    {
        List<ArmourVariant> variants = playerClass.getArmourVariants();
        List<String> pieces = playerClass.getArmourOptions().stream().filter(option -> option.isAllowed(allowed)).map(ArmourOption::piece).distinct().toList();
        List<String> species = speciesChoice ? playerClass.getSpecies().getChoices(allowed).stream().map(SpeciesChoice::text).toList() : List.of();
        if (variants.isEmpty() && pieces.isEmpty() && !attachments && species.isEmpty())
            return NONE;
        String issued = playerClass.chooseUniform("", issuedSet, allowed, null);
        List<String> names = new ArrayList<>();
        if (!variants.isEmpty())
            names.add(issued);
        variants.stream().map(ArmourVariant::name).filter(name -> !name.equals(issued) && playerClass.isUniformAllowed(name, allowed)).forEach(names::add);
        return new UniformChoices(List.copyOf(names), pieces, attachments, species, playerClass.chooseUniform(permitted(wish, attachments, speciesChoice), issuedSet, allowed, null));
    }

    public static UniformChoices of(ServerPlayer viewer, Team team, PlayerClass playerClass)
    {
        String wish = TeamsManager.getInstance().getStats(viewer).getUniform(playerClass.getShortName());
        return of(playerClass, team.getUniform(), wish, ModCommonConfig.classAttachmentChoice(), ModCommonConfig.classSpeciesChoice(), type -> EraRestrictions.isAllowed(viewer, type));
    }

    public void write(PacketBuffer data)
    {
        writeNames(data, names);
        writeNames(data, pieces);
        data.writeBoolean(attachments);
        writeNames(data, species);
        data.writeUtf(selected);
    }

    private static void writeNames(PacketBuffer data, List<String> names)
    {
        data.writeVarInt(names.size());
        names.forEach(data::writeUtf);
    }

    public static UniformChoices read(PacketBuffer data)
    {
        return new UniformChoices(readNames(data), readNames(data), data.readBoolean(), readNames(data), data.readUtf());
    }

    private static List<String> readNames(PacketBuffer data)
    {
        int count = data.readVarInt();
        List<String> names = new ArrayList<>();
        for (int i = 0; i < count; i++)
            names.add(data.readUtf());
        return List.copyOf(names);
    }
}
