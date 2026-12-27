package com.wolffsmod.npcs.services;

import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * What a player is shown on using a service NPC.
 *
 * @param title
 *            the service
 * @param hint
 *            a line under it: how the service works, or why it is closed for now
 * @param rows
 *            what can be chosen
 */
public record ServiceMenu(Component title, Component hint, List<Row> rows)
{
    /** Most rows a menu ever has; a packet with more is refused. */
    public static final int MAX_ROWS = 64;

    /**
     * @param action
     *            sent back when it is chosen
     * @param label
     *            what the button says
     * @param price
     *            what is written beside it, empty for nothing
     * @param tooltip
     *            the explanation, or why it cannot be chosen
     * @param enabled
     *            whether it can be chosen now
     */
    public record Row(int action, Component label, Component price, Component tooltip, boolean enabled)
    {}
}
