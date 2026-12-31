package com.flansmodultimate.client.gui.centre;

import com.flansmodultimate.api.client.commandcentre.CommandCentreRow;
import org.junit.jupiter.api.Test;

import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SkinMenuTest
{
    private final SkinMenu menu = new SkinMenu();

    @Test
    void submenusOpenAndLeadBack()
    {
        List<CommandCentreRow> loose = List.of(skin("own"));
        List<SkinMenu.Submenu> submenus = List.of(submenu("pack", skin("a"), skin("b"), skin("c").selected(true)), submenu("other", skin("d"), skin("e")));

        List<CommandCentreRow> all = menu.rows(loose, submenus);
        assertEquals(List.of("own", "submenu=pack", "submenu=other"), keys(all));
        assertTrue(all.get(1).selected(), "the picked skin is in it");
        assertFalse(all.get(2).selected());
        assertNull(menu.back());

        assertEquals(CentreList.ROW_HEIGHT, menu.click(all.get(1).key(), 5), "scrolled to the picked skin");
        assertEquals(List.of("a", "b", "c"), keys(menu.rows(loose, submenus)));
        CommandCentreRow back = menu.back();
        assertNotNull(back);

        menu.flat(loose);
        assertNull(menu.back(), "search results lead nowhere back");
        assertEquals(List.of("a", "b", "c"), keys(menu.rows(loose, submenus)), "still open after the search");

        assertEquals(5, menu.click(back.key(), 0), "where the list was left");
        assertEquals(3, menu.rows(loose, submenus).size());
    }

    @Test
    void aSingleSkinNeedsNoSubmenuAndAMissingOneIsClosed()
    {
        assertEquals(List.of("a"), keys(menu.rows(List.of(), List.of(submenu("pack", skin("a"))))));

        menu.click("submenu=pack", 0);
        assertEquals(List.of("submenu=other"), keys(menu.rows(List.of(), List.of(submenu("other", skin("d"), skin("e"))))));
        assertNull(menu.back());
    }

    private static CommandCentreRow skin(String key)
    {
        return CommandCentreRow.of(key, Component.literal(key), Component.empty());
    }

    private static SkinMenu.Submenu submenu(String name, CommandCentreRow... skins)
    {
        return new SkinMenu.Submenu(name, Component.literal(name), Component.empty(), new ArrayList<>(List.of(skins)));
    }

    private static List<String> keys(List<CommandCentreRow> rows)
    {
        return rows.stream().map(CommandCentreRow::key).toList();
    }
}
