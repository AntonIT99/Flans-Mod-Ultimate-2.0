package com.flansmodultimate.client.render.hud;

import net.minecraft.ChatFormatting;

/**
 * One entry of the Teams kill feed: who killed whom, with what, and in which team colours.
 * Legacy packs sent the colour glued in front of the name; keeping them apart lets the
 * client look the killer up by name again.
 *
 * @param driveableShortName
 *            the destroyed driveable the victim crewed, or empty when the victim was killed themselves
 */
public record KillMessageData(boolean headshot, String weaponShortName, String killerName, ChatFormatting killerColour, String victimName, ChatFormatting victimColour,
    String driveableShortName)
{
    /** A kill of the victim themselves. */
    public KillMessageData(boolean headshot, String weaponShortName, String killerName, ChatFormatting killerColour, String victimName, ChatFormatting victimColour)
    {
        this(headshot, weaponShortName, killerName, killerColour, victimName, victimColour, "");
    }
}
