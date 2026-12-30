package com.flansmodultimate.client.creative;

import net.minecraft.world.item.CreativeModeTab;

/** What the mod needs from the creative inventory screen, which a mixin provides. */
public interface CreativeTabScreen
{
    CreativeModeTab flansmodultimateSelectedTab();

    /** How far the items are scrolled, from 0 at the top to 1 at the bottom. */
    float flansmodultimateScroll();

    String flansmodultimateSearchText();

    /** Lists the items of the tab again, or what the search finds of them. */
    void flansmodultimateRefreshItems();

    /** Empties the search box and lists the items of the tab again. */
    void flansmodultimateResetItems();
}
