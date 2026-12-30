package com.flansmodultimate.client.tutorial;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Locale;

/** A hint a player gets once, the first time its situation arises. Of several that apply, the first one here is shown first. */
@RequiredArgsConstructor
public enum TutorialHint
{
    VEHICLE_STUCK(true),
    VEHICLE_DAMAGED(true),
    GROUND_VEHICLE_ENTERED(true),
    SHIP_ENTERED(true),
    PLANE_ENTERED(true),
    HELICOPTER_ENTERED(true),
    MECHA_ENTERED(true),
    DEPLOYED_GUN(true),
    VEHICLE_PLACED(false),
    DEPLOYABLE_GUN_HELD(true),
    VEHICLE_HELD(false),
    GUN_HELD(true),
    NO_AMMO(false);

    /** Whether the hint also helps in a running Teams round, where nobody crafts or places vehicles. */
    @Getter
    private final boolean shownInRounds;

    /** Whether the player needs this hint right away, so that it takes the place of a card that has been readable for a while. */
    public boolean isUrgent()
    {
        return this == VEHICLE_STUCK || this == VEHICLE_DAMAGED;
    }

    /** The name in the lang files and in the file of the hints already seen. */
    public String id()
    {
        return name().toLowerCase(Locale.ROOT);
    }
}
