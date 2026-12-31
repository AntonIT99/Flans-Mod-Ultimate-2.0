package com.flansmodultimate.client.gui.centre;

import com.flansmodultimate.api.client.commandcentre.CommandCentreRow;
import org.jetbrains.annotations.Nullable;

import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/** Keeps a long skin list tidy: skins of one origin lie in a submenu, which opens in place of the list. Client only. */
final class SkinMenu
{
    /** What the keys of submenus begin with, which no skin is named. */
    private static final String MARK = "submenu=";
    private static final Component ARROW = Component.literal(">");

    /**
     * Skins of one origin.
     *
     * @param name
     *            tells it from the others
     * @param detail
     *            the line under its title
     */
    record Submenu(String name, Component title, Component detail, List<CommandCentreRow> skins)
    {
        /** The line that opens it, which shows whether the picked skin and the one worn now are in it. */
        private CommandCentreRow row()
        {
            CommandCentreRow row = CommandCentreRow.of(MARK + name, title, detail).selected(skins.stream().anyMatch(CommandCentreRow::selected));
            return skins.stream().filter(skin -> skin.badgeColour() == CommandCentreRow.GOOD).findFirst().map(worn -> row.withBadge(worn.badge(), CommandCentreRow.GOOD))
                .orElse(row.withBadge(ARROW, CommandCentreRow.NEUTRAL));
        }
    }

    /** Name of the open submenu, or null for the list of them all. */
    @Nullable
    private String open;
    /** Where the list of them all was left. */
    private int outerScroll;
    /** The line that leads back, or null where there is nothing to go back to. */
    @Nullable
    private CommandCentreRow back;
    /** The lines made last. */
    private List<Submenu> submenus = List.of();

    /** Goes back to the list of all submenus. */
    void reset()
    {
        open = null;
        outerScroll = 0;
        back = null;
    }

    /** The lines without submenus, such as search results. The open one is there again after them. */
    List<CommandCentreRow> flat(List<CommandCentreRow> rows)
    {
        back = null;
        return rows;
    }

    /**
     * The lines of the open submenu, or of the list of them all.
     *
     * @param loose
     *            skins that are in no submenu
     */
    List<CommandCentreRow> rows(List<CommandCentreRow> loose, List<Submenu> found)
    {
        submenus = found;
        back = null;
        for (Submenu submenu : found)
        {
            if (!submenu.name().equals(open))
                continue;
            back = CommandCentreRow.of(MARK, Component.literal("< ").append(CommonComponents.GUI_BACK), submenu.title());
            return submenu.skins();
        }
        open = null;
        List<CommandCentreRow> rows = new ArrayList<>(loose);
        // Opening a submenu for a single skin would only be a click more.
        found.forEach(submenu -> rows.add(submenu.skins().size() == 1 ? submenu.skins().get(0) : submenu.row()));
        return rows;
    }

    /** The line above the list that leads back, or null. */
    @Nullable
    CommandCentreRow back()
    {
        return back;
    }

    /** Whether a line opens or closes a submenu instead of standing for a skin. */
    static boolean isSubmenu(String key)
    {
        return key.startsWith(MARK);
    }

    /**
     * Opens the submenu of a line, or closes the open one.
     *
     * @param scroll
     *            how far the list is scrolled
     * @return how far the list that takes its place is scrolled
     */
    int click(String key, int scroll)
    {
        String name = key.substring(MARK.length());
        if (name.isEmpty())
        {
            open = null;
            return outerScroll;
        }
        open = name;
        outerScroll = scroll;
        List<CommandCentreRow> skins = submenus.stream().filter(submenu -> submenu.name().equals(name)).findFirst().map(Submenu::skins).orElse(List.of());
        int picked = 0;
        while (picked < skins.size() && !skins.get(picked).selected())
            picked++;
        return picked < skins.size() ? Math.max(0, picked - 1) * CentreList.ROW_HEIGHT : 0;
    }
}
