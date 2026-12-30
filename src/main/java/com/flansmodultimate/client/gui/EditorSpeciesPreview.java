package com.flansmodultimate.client.gui;

import com.flansmodultimate.common.species.ClassSpecies;
import com.flansmodultimate.common.species.SpeciesChoice;
import com.flansmodultimate.common.species.SpeciesChoices;
import com.flansmodultimate.common.species.SpeciesSize;
import com.flansmodultimate.common.teams.editor.SpeciesFields;
import com.flansmodultimate.common.types.ArmorType;
import com.flansmodultimate.util.ModUtils;
import com.google.gson.JsonArray;
import org.jetbrains.annotations.Nullable;

import net.minecraft.Util;
import net.minecraft.world.entity.player.Player;

import java.util.List;
import java.util.UUID;

/** Shows the figure of the Teams editor as each species of a class in turn. Client only. */
final class EditorSpeciesPreview
{
    private static final long SHOWN_MILLIS = 2000L;

    private JsonArray source = new JsonArray();
    private ClassSpecies draft = ClassSpecies.NONE;
    @Nullable
    private UUID shown;

    /** The species a class has in the editor. */
    ClassSpecies draft(JsonArray species, String owner)
    {
        if (!source.equals(species))
        {
            source = species.deepCopy();
            draft = SpeciesFields.read(source, owner);
        }
        return draft;
    }

    /** Dresses the figure as the species whose turn it is, once it wears the uniform. */
    SpeciesChoice show(Player figure, ClassSpecies species)
    {
        List<SpeciesChoice> choices = species.getChoices();
        SpeciesChoice choice = choices.isEmpty() ? SpeciesChoice.HUMAN : choices.get((int) (Util.getMillis() / SHOWN_MILLIS % choices.size()));
        if (!figure.getUUID().equals(shown))
            hide();
        shown = figure.getUUID();
        SpeciesChoices.show(shown, choice);
        ArmorType body = choice.findArmor();
        if (body != null)
            ModUtils.getItemStack(body).ifPresent(piece -> figure.setItemSlot(body.getArmorItemType().getSlot(), piece));
        SpeciesSize.fitFigure(figure);
        return choice;
    }

    /** Forgets what the figure was. */
    void hide()
    {
        if (shown != null)
            SpeciesChoices.show(shown, SpeciesChoice.HUMAN);
        shown = null;
    }
}
