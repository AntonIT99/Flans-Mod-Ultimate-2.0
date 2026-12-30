package com.flansmodultimate.client.tutorial;

import com.flansmodultimate.common.teams.centre.ArenaGuide;
import org.jetbrains.annotations.Nullable;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

import static com.flansmodultimate.client.tutorial.TutorialHint.*;

/** A chapter of the handbook: the tutorial cards about one subject, in the order they are best read. */
public enum HandbookTopic
{
    GUNS(GUN_HELD, NO_AMMO, LOCK_ON, DEPLOYABLE_GUN_HELD, DEPLOYED_GUN),
    WORKSHOP(ATTACHMENT_HELD, GUN_MODIFICATION, AMMO_BENCH),
    VEHICLES(VEHICLE_HELD, VEHICLE_PLACED, GROUND_VEHICLE_ENTERED, SHIP_ENTERED, MECHA_ENTERED, VEHICLE_STUCK, VEHICLE_DAMAGED),
    AIRCRAFT(PLANE_ENTERED, HELICOPTER_ENTERED, INCOMING_MISSILE),
    TEAMS(TEAMS_JOIN, ROUND_DEATHMATCH, ROUND_TEAM_DEATHMATCH, ROUND_FLAG, ROUND_DOMINATION, ROUND_CONQUEST, ROUND_ASSAULT, ROUND_ZOMBIES, CAPTURE_POINT, ROUND_RESPAWN),
    /** The steps of setting up an arena, which are not hints of their own. */
    ARENA;

    private final List<TutorialHint> hints;

    HandbookTopic(TutorialHint... hints)
    {
        this.hints = List.of(hints);
    }

    public List<TutorialHint> getHints()
    {
        return hints;
    }

    public Component getTitle()
    {
        return Component.translatable("gui.flansmodultimate.handbook.topic." + name().toLowerCase(Locale.ROOT));
    }

    /**
     * The cards of the chapter, with everything they can say.
     *
     * @param player
     *            whose commands are named, or null outside a world
     */
    public List<TutorialCard> cards(@Nullable LocalPlayer player)
    {
        if (this == ARENA)
            return Stream.of(ArenaGuide.Step.values()).map(TutorialCard::create).toList();
        return hints.stream().map(hint -> TutorialCard.create(hint, TutorialSituation.GENERAL, player)).toList();
    }
}
