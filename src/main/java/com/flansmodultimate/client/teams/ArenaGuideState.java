package com.flansmodultimate.client.teams;

import com.flansmodultimate.common.teams.centre.ArenaGuide;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.world.entity.player.Player;

/** The latest word of the server on the arena an operator is setting up. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ArenaGuideState
{
    /** The server falls silent when the tools are put away, and one late packet should not take the guide off the screen. */
    private static final int MAX_AGE = 3 * ArenaGuide.INTERVAL;

    @Nullable
    private static ArenaGuide.Guide guide;
    private static long received;

    public static void accept(ArenaGuide.Guide latest, long gameTime)
    {
        guide = latest;
        received = gameTime;
    }

    /** The guide for a player who holds one of the tools, or null. */
    @Nullable
    public static ArenaGuide.Guide get(Player player)
    {
        // Another world has another time, so a guide from before the change is out of date in both directions.
        if (guide == null || Math.abs(player.level().getGameTime() - received) > MAX_AGE || !ArenaGuide.isToolHeld(player))
            return null;
        return guide;
    }

    public static void clear()
    {
        guide = null;
    }
}
