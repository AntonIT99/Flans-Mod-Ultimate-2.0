package com.wolffsmod.npcs.client;

import com.flansmodultimate.api.client.species.FlansSpeciesRender;
import com.flansmodultimate.api.species.FlansSpecies;
import com.flansmodultimate.api.species.PlayableSpecies;
import com.wolffsmod.npcs.network.ApplySpeciesPacket;
import com.wolffsmod.npcs.network.NpcNetwork;
import com.wolffsmod.npcs.soldier.FlanSoldierSelection;
import com.wolffsmod.npcs.soldier.NpcSpecies;
import com.wolffsmod.npcs.soldier.SoldierCloneNames;
import noppes.npcs.client.gui.model.GuiCreationScreenInterface;
import org.jetbrains.annotations.Nullable;

import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;

import java.util.*;

/**
 * The "Flan's Species" folder of the Custom NPCs model picker: humans and every species of the content packs, then the skins of
 * one, or the armours that are its body, as for droids, and a row that opens the screen for hair, clothes and the like. Picking a
 * skin draws those at random. Either gives the NPC the human model the species changes, and has the
 * server fill in its health and speed.
 */
@SuppressWarnings("unused") // Reached only from the model picker mixin, which IntelliJ does not follow.
public final class FlanSpeciesBrowser
{
    public static final String LABEL = "Flan's Species";

    private final List<PlayableSpecies> species = FlansSpecies.getAll().stream().sorted(Comparator.comparing(type -> type.displayName().getString(), String.CASE_INSENSITIVE_ORDER)).toList();
    @Nullable
    private PlayableSpecies opened;
    /** What the last click picked, until the list is redrawn for it: a droid's armour arrives from the server only after that. */
    @Nullable
    private String picked;

    /** @return the rows of the current level, below the back row */
    public List<String> labels()
    {
        if (opened != null)
        {
            List<String> looks = new ArrayList<>();
            if (customizable())
                looks.add(Component.translatable("gui.flansmodultimate.species.customize").getString());
            opened.choices().forEach(choice -> looks.add(FlansSpecies.getLookName(choice).getString()));
            return looks;
        }
        List<String> labels = new ArrayList<>();
        labels.add(FlansSpecies.getDisplayName(FlansSpecies.HUMAN).getString());
        species.forEach(type -> labels.add(type.displayName().getString()));
        return labels;
    }

    /** Whether the first row of the opened species makes a look of one's own. */
    private boolean customizable()
    {
        return opened != null && !opened.worn() && FlansSpeciesRender.hasLookOptions(opened.name());
    }

    /**
     * Opens the screen that makes a look, when that is what the row is for. It starts with what the NPC looks like.
     *
     * @param row
     *            index below the back row
     * @return whether the row was that one
     */
    public boolean customize(int row, GuiCreationScreenInterface screen)
    {
        if (row != 0 || !customizable())
            return false;
        String current = FlansSpecies.get(screen.npc);
        // A human with a skin of their own has nothing to paint on.
        boolean same = FlansSpecies.isSameSpecies(opened.name(), current) && !FlansSpecies.isHuman(current);
        String shown = same ? current : drawn(screen, opened.choices().get(0));
        Minecraft.getInstance().setScreen(FlansSpeciesRender.createLookScreen(screen, shown, made -> choose(screen, made)));
        return true;
    }

    /** A skin with everything else about the look drawn at random, for the gender the soldier names of the NPC have. */
    public static String drawn(GuiCreationScreenInterface screen, String choice)
    {
        return FlansSpecies.withRandomLook(choice, SoldierCloneNames.selectedGender(screen.playerdata.extra) == 2, screen.npc.getRandom());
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
        picked = pick(row);
        return Optional.ofNullable(picked);
    }

    @Nullable
    private String pick(int row)
    {
        if (row < 0)
            return null;
        if (opened != null)
        {
            int look = customizable() ? row - 1 : row;
            return look >= 0 && look < opened.choices().size() ? opened.choices().get(look) : null;
        }
        if (row == 0)
            return FlansSpecies.HUMAN;
        if (row > species.size())
            return null;
        PlayableSpecies entered = species.get(row - 1);
        // A droid is listed even alone, as the row names the armour the NPC is given.
        if (entered.choices().size() == 1 && !entered.worn() && !FlansSpeciesRender.hasLookOptions(entered.name()))
            return entered.choices().get(0);
        opened = entered;
        return null;
    }

    /** @return the row of what the NPC is now, or was just made, or -1 when the level does not list it */
    public int selectedRow(GuiCreationScreenInterface screen)
    {
        String current = picked == null ? FlansSpecies.get(screen.npc) : picked;
        picked = null;
        if (opened != null)
        {
            for (int look = 0; look < opened.choices().size(); look++)
                if (current.equals(opened.choices().get(look)) || current.startsWith(opened.choices().get(look) + '/'))
                    return customizable() ? look + 1 : look;
            return -1;
        }
        // Humans are listed twice: with their own skin, and with one of a content pack.
        if (FlansSpecies.isHuman(current))
            return 0;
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
