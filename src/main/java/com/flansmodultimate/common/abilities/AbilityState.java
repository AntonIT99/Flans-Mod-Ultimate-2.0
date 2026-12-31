package com.flansmodultimate.common.abilities;

import com.flansmodultimate.common.types.PlayerClass;
import lombok.Getter;
import lombok.Setter;
import org.jetbrains.annotations.Nullable;

/** The abilities of a player as far as they are not saved: those of a Teams round on the server, and what the client was told. */
public final class AbilityState
{
    /** Server side: what the player's class granted for the round, which stands in for their own abilities; null outside of one. */
    @Getter @Setter @Nullable
    private AbilityProgress round;
    /** Server side: the class that granted them if the player only tries it, outside of a round; null otherwise. */
    @Getter @Setter @Nullable
    private PlayerClass triedClass;
    /** Server side: whether the player earned points their client was not told about yet. */
    @Getter @Setter
    private boolean pointsChanged;
    /** Client side: the player's abilities as the server last said, with the energy counted along in between. */
    @Getter
    private AbilityProgress shown = new AbilityProgress();
    /** Client side: whether what is shown was granted for a round. */
    @Getter
    private boolean shownRound;

    /** Client side: takes over the server's word. */
    public void show(AbilityProgress progress, boolean inRound)
    {
        shown = progress;
        shownRound = inRound;
    }
}
