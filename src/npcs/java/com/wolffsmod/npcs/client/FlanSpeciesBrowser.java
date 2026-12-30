package com.wolffsmod.npcs.client;

import com.flansmodultimate.api.species.FlansSpecies;
import com.flansmodultimate.api.species.PlayableSpecies;
import com.wolffsmod.npcs.network.ApplySpeciesPacket;
import com.wolffsmod.npcs.network.NpcNetwork;
import com.wolffsmod.npcs.soldier.FlanSoldierSelection;
import com.wolffsmod.npcs.soldier.NpcSpecies;
import com.wolffsmod.npcs.soldier.SoldierCloneNames;
import noppes.npcs.client.gui.model.GuiCreationScreenInterface;
import org.jetbrains.annotations.Nullable;

import net.minecraft.nbt.CompoundTag;

import java.util.*;

/**
 * The "Flan's Species" folder of the Custom NPCs model picker: humans and every species of the content packs, then the skins of
 * one, or the armours that are its body, as for droids. Picking one gives the NPC the human model the species changes, and has the
 * server fill in its health and speed.
 */
@SuppressWarnings("unused") // Reached only from the model picker mixin, which IntelliJ does not follow.
public final class FlanSpeciesBrowser
{
    public static final String LABEL = "Flan's Species";

    private final List<PlayableSpecies> species = FlansSpecies.getAll().stream().sorted(Comparator.comparing(type -> type.displayName().getString(), String.CASE_INSENSITIVE_ORDER)).toList();
    @Nullable
    private PlayableSpecies opened;

    /** @return the rows of the current level, below the back row */
    public List<String> labels()
    {
        if (opened != null)
            return opened.choices().stream().map(choice -> FlansSpecies.getLookName(choice).getString()).toList();
        List<String> labels = new ArrayList<>();
        labels.add(FlansSpecies.getDisplayName(FlansSpecies.HUMAN).getString());
        species.forEach(type -> labels.add(type.displayName().getString()));
        return labels;
    }

    /** @return whether the browser is still inside the folder; false when the back row left it */
    public boolean back()
    {
        boolean inside = opened != null;
        opened = null;
        return inside;
    }

    /**
     * Opens a row of the current level.
     *
     * @param row
     *            index below the back row
     * @return the species picked, or empty after entering one that has several looks
     */
    public Optional<String> open(int row)
    {
        if (row < 0)
            return Optional.empty();
        if (opened != null)
            return row < opened.choices().size() ? Optional.of(opened.choices().get(row)) : Optional.empty();
        if (row == 0)
            return Optional.of(FlansSpecies.HUMAN);
        if (row > species.size())
            return Optional.empty();
        PlayableSpecies picked = species.get(row - 1);
        // A droid is listed even alone, as the row names the armour the NPC is given.
        if (picked.choices().size() == 1 && !picked.worn())
            return Optional.of(picked.choices().get(0));
        opened = picked;
        return Optional.empty();
    }

    /** @return the row of what the NPC is now, or -1 when the level does not list it */
    public int selectedRow(GuiCreationScreenInterface screen)
    {
        String current = FlansSpecies.get(screen.npc);
        if (opened != null)
            return opened.choices().indexOf(current);
        for (int row = 0; row < species.size(); row++)
            if (FlansSpecies.isSameSpecies(species.get(row).name(), current))
                return row + 1;
        return 0;
    }

    /** Makes the NPC being edited a species. */
    public static void choose(GuiCreationScreenInterface screen, String picked)
    {
        CompoundTag before = screen.playerdata.extra;
        // A human keeps its model, which may be one of the other human ones, and its class.
        if (!FlansSpecies.isHuman(picked))
        {
            boolean regenerate = before.getBoolean(SoldierCloneNames.REGENERATE);
            int gender = SoldierCloneNames.selectedGender(before);
            screen.playerdata.setEntity(null);
            screen.playerdata.extra.putBoolean(SoldierCloneNames.REGENERATE, regenerate);
            screen.playerdata.extra.putInt(SoldierCloneNames.GENDER, gender);
        }
        else if (FlanSoldierSelection.read(before).filter(selection -> !FlansSpecies.isHuman(selection.species())).isPresent())
            FlanSoldierSelection.remove(before);
        NpcSpecies.write(screen.playerdata.extra, picked);
        screen.save();
        send(screen, picked);
    }

    static void send(GuiCreationScreenInterface screen, String picked)
    {
        NpcNetwork.sendToServer(new ApplySpeciesPacket(screen.npc.getId(), picked));
    }
}
