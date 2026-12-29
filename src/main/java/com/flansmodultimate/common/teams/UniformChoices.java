package com.flansmodultimate.common.teams;

import com.flansmodultimate.api.teams.ArmourVariant;
import com.flansmodultimate.common.PlayerData;
import com.flansmodultimate.common.eras.EraRestrictions;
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
 * @param selected
 *            the uniform the player wears or is about to wear, with the pieces and attachments chosen for it, or an empty string
 */
public record UniformChoices(List<String> names, List<String> pieces, boolean attachments, String selected)
{
    public static final UniformChoices NONE = new UniformChoices(List.of(), List.of(), false, "");

    static UniformChoices of(PlayerClass playerClass, String issuedSet, String wish, boolean attachments, Predicate<InfoType> allowed)
    {
        List<ArmourVariant> variants = playerClass.getArmourVariants();
        List<String> pieces = playerClass.getArmourOptions().stream().filter(option -> option.isAllowed(allowed)).map(ArmourOption::piece).distinct().toList();
        if (variants.isEmpty() && pieces.isEmpty() && !attachments)
            return NONE;
        String issued = playerClass.chooseUniform("", issuedSet, allowed, null);
        List<String> names = new ArrayList<>();
        if (!variants.isEmpty())
            names.add(issued);
        variants.stream().map(ArmourVariant::name).filter(name -> !name.equals(issued) && playerClass.isUniformAllowed(name, allowed)).forEach(names::add);
        return new UniformChoices(List.copyOf(names), pieces, attachments, playerClass.chooseUniform(attachments ? wish : ArmourVariants.withoutAttachments(wish), issuedSet, allowed, null));
    }

    public static UniformChoices of(ServerPlayer viewer, Team team, PlayerClass playerClass)
    {
        PlayerData data = PlayerData.getInstance(viewer);
        String wish = data.getNewPlayerClass() == playerClass ? data.getNewUniform() : "";
        return of(playerClass, team.getUniform(), wish, ModCommonConfig.classAttachmentChoice(), type -> EraRestrictions.isAllowed(viewer, type));
    }

    public void write(PacketBuffer data)
    {
        writeNames(data, names);
        writeNames(data, pieces);
        data.writeBoolean(attachments);
        data.writeUtf(selected);
    }

    private static void writeNames(PacketBuffer data, List<String> names)
    {
        data.writeVarInt(names.size());
        names.forEach(data::writeUtf);
    }

    public static UniformChoices read(PacketBuffer data)
    {
        return new UniformChoices(readNames(data), readNames(data), data.readBoolean(), data.readUtf());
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
