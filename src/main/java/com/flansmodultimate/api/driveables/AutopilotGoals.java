/*
 * Copyright (c) 2026 Wolff (AntonIT99)
 * SPDX-License-Identifier: MIT
 * See LICENSE-API at the root of the Flan's Mod Ultimate repository.
 */
package com.flansmodultimate.api.driveables;

import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

import java.util.Optional;

/**
 * Says where the autopilot of an aircraft flies when its pilot asks for it, for addons that know more goals than the ground below. All
 * methods are called on the server thread.
 */
@ApiStatus.Experimental
public interface AutopilotGoals
{
    /**
     * What the autopilot key does for an aircraft whose autopilot is off.
     *
     * @param aircraft
     *            the aircraft
     * @param pilot
     *            whoever pressed the key at its controls
     * @param held
     *            whether the key was held for half a second instead of pressed shortly
     * @return the choice, or empty to leave the aircraft to other addons and in the end to a landing on the ground below
     */
    Optional<Choice> choose(Entity aircraft, Player pilot, boolean held);

    /**
     * Where an aircraft that comes to its owner by itself has to fly to from another dimension.
     *
     * @param from
     *            the dimension of the aircraft
     * @param owner
     *            its owner, in a dimension of their own
     * @return where to fly, or empty if this addon knows no way
     */
    default Optional<AutopilotGoal> wayToOwner(ServerLevel from, Player owner)
    {
        return Optional.empty();
    }

    /**
     * Whether anybody belongs to the aircraft who is in none of its seats, such as in rooms of its own. The autopilot flies on
     * for them.
     *
     * @param aircraft
     *            the aircraft
     * @return whether somebody is aboard outside its seats
     */
    default boolean hasCrew(Entity aircraft)
    {
        return false;
    }

    /**
     * Passes a message of the autopilot on to those aboard who are in none of its seats.
     *
     * @param aircraft
     *            the aircraft
     * @param message
     *            the message
     */
    default void tell(Entity aircraft, Component message)
    {}

    /**
     * Called when the autopilot of an aircraft has stopped.
     *
     * @param aircraft
     *            the aircraft
     * @param goal
     *            where it flew to
     * @param end
     *            why it stopped
     */
    default void ended(Entity aircraft, AutopilotGoal goal, AutopilotEnd end)
    {}

    /**
     * What the key does. With neither a goal nor a refusal the addon has done something itself.
     *
     * @param goal
     *            where to fly, or null
     * @param refusal
     *            the reason to show when there is no goal, or null
     * @param note
     *            something the pilot should know about the goal, shown in place of the usual message, or null
     */
    @ApiStatus.Experimental
    record Choice(@Nullable AutopilotGoal goal, @Nullable Component refusal, @Nullable Component note)
    {
        /**
         * Flies to a goal.
         *
         * @param goal
         *            where to fly
         * @return the choice
         */
        public static Choice of(AutopilotGoal goal)
        {
            return new Choice(goal, null, null);
        }

        /**
         * Flies nowhere.
         *
         * @param reason
         *            the reason to show
         * @return the choice
         */
        public static Choice refuse(Component reason)
        {
            return new Choice(null, reason, null);
        }
    }
}
