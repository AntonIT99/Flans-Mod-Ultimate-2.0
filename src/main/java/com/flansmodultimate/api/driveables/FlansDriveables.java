/*
 * Copyright (c) 2026 Wolff (AntonIT99)
 * SPDX-License-Identifier: MIT
 * See LICENSE-API at the root of the Flan's Mod Ultimate repository.
 */
package com.flansmodultimate.api.driveables;

import com.flansmodultimate.common.driveables.EnumDriveablePart;
import com.flansmodultimate.common.driveables.TroopHold;
import com.flansmodultimate.common.driveables.weapons.SparedAmmunition;
import com.flansmodultimate.common.entity.Driveable;
import com.flansmodultimate.common.entity.EvilCrew;
import com.flansmodultimate.common.entity.DriveableSeatSupport;
import com.flansmodultimate.config.ModCommonConfig;
import org.jetbrains.annotations.ApiStatus;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

import java.util.Optional;
import java.util.function.BiPredicate;
import java.util.function.Predicate;

/** Reads who is in charge of a driveable, for addons that answer for what it does. */
@ApiStatus.Experimental
public final class FlansDriveables
{
    private FlansDriveables()
    {}

    /**
     * Who drives the driveable, and so answers for the rounds its weapons fire and for what it runs into. A driveable's
     * seats are entities of their own rather than passengers of it, so its occupants cannot be read off its passenger list.
     *
     * @param entity
     *            any entity; one that is no driveable has no driver
     * @return the occupant of the driveable's controlling seat, or empty for an empty seat or another entity
     */
    public static Optional<LivingEntity> getDriver(Entity entity)
    {
        return DriveableSeatSupport.driver(entity);
    }

    /**
     * Whether the occupant of a seat dies when a part is destroyed, as on a driveable: those seated inside a turret die
     * with it. The main turret holds every seat that turns with it; a numbered turret only the seats in itself.
     *
     * @param mount
     *            the seat
     * @param destroyedPart
     *            short name of the part just destroyed
     * @return whether the seat's occupant dies with that part
     */
    public static boolean diesWithPart(WeaponMount mount, String destroyedPart)
    {
        return EnumDriveablePart.isSeatInTurret(EnumDriveablePart.getPart(mount.part()), EnumDriveablePart.getPart(destroyedPart));
    }

    /**
     * Whether an entity belongs to an evil machine (see {@link IDriveableType#isEvil()}): the machine itself, one of its
     * seats, or its hidden AI crew riding them. Either side.
     *
     * @param entity
     *            any entity
     * @return whether it is or rides an evil machine
     */
    public static boolean isEvil(Entity entity)
    {
        return EvilCrew.isEvil(entity);
    }

    /**
     * Has evil machines spare entities the rule accepts: they neither aim at them nor count them as targets. For example
     * the creatures of a faction that sides with them. Server thread; register once while the mod loads.
     *
     * @param rule
     *            accepts the entities to spare
     */
    public static void addEvilSparedRule(Predicate<Entity> rule)
    {
        EvilCrew.addSparedRule(rule);
    }

    /**
     * Lets entities the rule accepts board the troop hold of a driveable the given player drives, when the player holds
     * the recall key near its deployment point, besides that player's own bot soldiers. For example the NPCs following
     * that player. Server thread; register once while the mod loads.
     *
     * @param rule
     *            given the entity and the driving player, whether the entity may board
     */
    public static void addTroopBoardingRule(BiPredicate<LivingEntity, Player> rule)
    {
        TroopHold.registerBoardingRule(rule);
    }

    /**
     * Lets entities the rule accepts fire a driveable's weapons without using their ammunition up, as a player in creative
     * mode does: the driver's banks, the gun of the seat they man and the guns in a mecha's hands. The rounds still have
     * to be loaded; they are only not taken off the stack, so an empty weapon stays empty. Server thread; register once
     * while the mod loads.
     *
     * @param rule
     *            given whoever fires, whether the rounds they fire stay in the driveable
     */
    public static void addSparedAmmunitionRule(Predicate<LivingEntity> rule)
    {
        SparedAmmunition.register(rule);
    }

    /**
     * How many more soldiers a driveable's troop hold takes. A placed transport's hold starts full of soldiers it only
     * counts until they are deployed, so its hold seats can be free while the hold itself is full. Server thread.
     *
     * @param entity
     *            any entity
     * @return the room left in the hold of a driveable; 0 for one without a hold or any other entity
     */
    public static int getFreeTroopRoom(Entity entity)
    {
        return entity instanceof Driveable driveable ? TroopHold.freeRoom(driveable) : 0;
    }

    /**
     * Whether an occupied passenger gun stays in use while the part its seat sits in is destroyed, as the server's
     * {@code gunsInDestroyedPartsWork} setting says. A destroyed seat can still not be newly occupied.
     */
    public static boolean gunsInDestroyedPartsWork()
    {
        return ModCommonConfig.gunsInDestroyedPartsWork();
    }
}
