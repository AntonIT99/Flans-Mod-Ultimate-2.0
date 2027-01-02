/*
 * Copyright (c) 2026 Wolff (AntonIT99)
 * SPDX-License-Identifier: MIT
 * See LICENSE-API at the root of the Flan's Mod Ultimate repository.
 */
package com.flansmodultimate.api.driveables;

import com.flansmodultimate.common.FlanEntityPermissions;
import com.flansmodultimate.common.driveables.ClosedCrew;
import com.flansmodultimate.common.driveables.DriveableData;
import com.flansmodultimate.common.driveables.EnumDriveablePart;
import com.flansmodultimate.common.driveables.TroopHold;
import com.flansmodultimate.common.driveables.autopilot.FlightControl;
import com.flansmodultimate.common.driveables.autopilot.PilotWatch;
import com.flansmodultimate.common.driveables.physics.HoverFlight;
import com.flansmodultimate.common.driveables.weapons.SparedAmmunition;
import com.flansmodultimate.common.entity.AutopilotFlights;
import com.flansmodultimate.common.entity.Driveable;
import com.flansmodultimate.common.entity.EvilCrew;
import com.flansmodultimate.common.entity.DriveablePickupRules;
import com.flansmodultimate.common.entity.DriveableSeatSupport;
import com.flansmodultimate.common.entity.DriveableSupplies;
import com.flansmodultimate.common.entity.DriveableUseRules;
import com.flansmodultimate.common.entity.HoverManoeuvreSounds;
import com.flansmodultimate.common.entity.Plane;
import com.flansmodultimate.common.entity.Seat;
import com.flansmodultimate.common.entity.Wheel;
import com.flansmodultimate.common.physics.DimensionPhysics;
import com.flansmodultimate.config.ModCommonConfig;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.function.BiConsumer;
import java.util.function.BiPredicate;
import java.util.function.Function;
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
     * Like {@link #addSparedAmmunitionRule}, and an empty weapon also fires its default round for whoever the rule accepts,
     * at the weapon's own cadence and reload. That round exists for the shot alone: it never enters the driveable's
     * inventory, and rounds that are loaded are fired first. Server thread; register once while the mod loads.
     *
     * @param rule
     *            given whoever fires, whether they neither need nor use up ammunition
     */
    public static void addIssuedAmmunitionRule(Predicate<LivingEntity> rule)
    {
        SparedAmmunition.registerIssue(rule);
    }

    /**
     * Keeps players from picking placed driveables up as an item where the rule says so, as for one that is only lent to
     * them. Their blow then harms it like any other. Asked on the server thread; register once while the mod loads.
     *
     * @param rule
     *            given the driveable and the player who strikes it, whether the player may not pick it up
     */
    public static void addPickupRefusalRule(BiPredicate<Entity, Player> rule)
    {
        DriveablePickupRules.refuse(rule);
    }

    /**
     * Has a rule say who may ride, drive, open or pick up driveables, before their lock, their keys and creative mode are
     * looked at. For example a ship whose owner decides who is crew. Asked on the server thread; register once while the
     * mod loads.
     *
     * @param rule
     *            answers for the driveables it knows and is undecided about all others
     */
    public static void addUseRule(DriveableUseRule rule)
    {
        DriveableUseRules.add(rule);
    }

    /**
     * Keeps driveables the rule accepts from being removed after nobody has sat in them for a while, as a server can set
     * for each kind of driveable. Asked on the server thread; register once while the mod loads.
     *
     * @param rule
     *            given a driveable whose time has run out, whether it stays
     */
    public static void addKeepUnusedRule(Predicate<Entity> rule)
    {
        DriveableUseRules.keepUnused(rule);
    }

    /**
     * Tells an addon when a player has picked a placed driveable up as an item. The item is already on its way to the
     * player and the driveable is about to leave the world. Called on the server thread; register once while the mod loads.
     *
     * @param listener
     *            given the driveable and the player who picked it up
     */
    public static void addPickupListener(BiConsumer<Entity, Player> listener)
    {
        DriveableUseRules.onPickedUp(listener);
    }

    /**
     * Tells an addon when an aircraft that can hover begins a manoeuvre: taking off, flying away, approaching or landing. It is told
     * once for each, also for aircraft without a sound for it. Called on the server thread; register once while the mod loads.
     *
     * @param listener
     *            given the aircraft and what it begins
     */
    public static void addManoeuvreListener(BiConsumer<Entity, HoverManoeuvre> listener)
    {
        HoverManoeuvreSounds.addListener(listener);
    }

    /**
     * Says what the dimensions of an addon do to flight, such as a space without gravity and air. The first answer counts, and
     * gravity and drag a server has set for a dimension come before it. Asked on both sides, several times a tick for each
     * driveable and shot, so it should answer quickly, and the same on both. Register once while the mod loads.
     *
     * @param environment
     *            gives the environment of the levels it knows, and null for all others
     */
    public static void addFlightEnvironment(Function<Level, FlightEnvironment> environment)
    {
        DimensionPhysics.register(environment);
    }

    /**
     * Holds a driveable where it is, or lets it go again: held, it does not move, takes no damage and no keys, and nobody gets
     * in or out. It has no speed when it is let go; {@link #setMotion} gives it one. The hold is not saved with the world.
     * Server thread.
     *
     * @param entity
     *            any entity
     * @param held
     *            whether it is held
     * @return whether it is a driveable that is not destroyed, which alone can be held
     */
    public static boolean setHeld(Entity entity, boolean held)
    {
        if (!(entity instanceof Driveable driveable) || driveable.isDead())
            return false;
        driveable.setHeld(held);
        return true;
    }

    /**
     * Whether {@link #setHeld} holds a driveable at the moment. Either side.
     *
     * @param entity
     *            any entity
     * @return whether it is a driveable that is held
     */
    public static boolean isHeld(Entity entity)
    {
        return entity instanceof Driveable driveable && driveable.isHeld();
    }

    /**
     * How a driveable moves at the moment. Server thread.
     *
     * @param entity
     *            any entity
     * @return its speed, attitude and throttle; empty for any other entity
     */
    public static Optional<DriveableMotion> getMotion(Entity entity)
    {
        return entity instanceof Driveable driveable ? Optional.of(driveable.getMotion()) : Optional.empty();
    }

    /**
     * Gives a driveable another speed, attitude and throttle, and lets an aircraft that can hover do so. One that only
     * begins to hover keeps its height, whatever the throttle. A held driveable has to be let go first. Server thread.
     *
     * @param entity
     *            any entity
     * @param motion
     *            how it moves from now on
     * @return whether it is a driveable that is not destroyed
     */
    public static boolean setMotion(Entity entity, DriveableMotion motion)
    {
        if (!(entity instanceof Driveable driveable) || driveable.isDead())
            return false;
        driveable.setMotion(motion);
        return true;
    }

    /**
     * Adds goals the autopilot of an aircraft can have, besides the ground below it. The first addon with an answer counts.
     * Register once while the mod loads.
     *
     * @param goals
     *            answers for the aircraft it knows
     */
    public static void addAutopilotGoals(AutopilotGoals goals)
    {
        AutopilotFlights.addGoals(goals);
    }

    /**
     * Whether an aircraft has an autopilot, as its definition says with {@code HasAutopilot}. Either side.
     *
     * @param entity
     *            any entity
     * @return whether it is such an aircraft
     */
    public static boolean hasAutopilot(Entity entity)
    {
        return entity instanceof Plane plane && plane.hasAutopilot();
    }

    /**
     * Has the autopilot of an aircraft fly somewhere, instead of where it may already be flying. Those aboard are told so. It
     * flies on as long as anybody is aboard, and until one of its pilots touches the controls. Server thread.
     *
     * @param entity
     *            any entity
     * @param goal
     *            where to fly
     * @param note
     *            what to tell those aboard instead of the usual message, or null
     * @param freeFuel
     *            whether the flight takes no fuel, as one that a creative player orders. Who sits at the controls meanwhile does
     *            not matter
     * @return the reason why it cannot, or empty when it does
     */
    public static Optional<Component> startAutopilot(Entity entity, AutopilotGoal goal, @Nullable Component note, boolean freeFuel)
    {
        return AutopilotFlights.start(entity, goal, note, freeFuel);
    }

    /**
     * Whether whoever sent an aircraft on its way did so without using fuel. That holds for a flight of the autopilot and for
     * the hovering after it, until somebody takes the controls. Server thread.
     *
     * @param entity
     *            any entity
     * @return whether its last flight on autopilot was free
     */
    public static boolean isAutopilotFuelFree(Entity entity)
    {
        return entity instanceof Plane plane && plane.isFreeFlight();
    }

    /**
     * Switches the autopilot of an aircraft off. It then hovers. Server thread.
     *
     * @param entity
     *            any entity
     * @return whether an autopilot was flying it
     */
    public static boolean stopAutopilot(Entity entity)
    {
        if (!(entity instanceof Plane plane) || !plane.isAutopilotActive())
            return false;
        plane.endAutopilot(AutopilotEnd.STOPPED);
        return true;
    }

    /**
     * Where the autopilot of an aircraft flies to. Server thread.
     *
     * @param entity
     *            any entity
     * @return the goal, or empty while no autopilot flies it
     */
    public static Optional<AutopilotGoal> getAutopilotGoal(Entity entity)
    {
        return entity instanceof Plane plane ? Optional.ofNullable(plane.getAutopilotGoal()) : Optional.empty();
    }

    /**
     * Whether an autopilot with the goal {@link AutopilotGoal.Turn} has turned the aircraft to its direction. Server thread.
     *
     * @param entity
     *            any entity
     * @param degrees
     *            how far the nose may be off
     * @return whether an autopilot flies the aircraft and its nose points where it should
     */
    public static boolean isAutopilotAligned(Entity entity, double degrees)
    {
        return entity instanceof Plane plane && plane.isAutopilotAligned(degrees);
    }

    /**
     * Gives an addon's own pilot the hand that keeps an aircraft on a wanted attitude and throttle, the one the autopilot
     * flies with.
     *
     * @return a new control for one pilot
     */
    public static IFlightControl createFlightControl()
    {
        return new FlightControl();
    }

    /**
     * The seats of a driveable, in the order of its definition. One just created gets its seats with this call. Server thread.
     *
     * @param entity
     *            any entity
     * @return the seats, each of them an {@link ISeat} to put riders on; empty for any other entity
     */
    public static List<Entity> getSeats(Entity entity)
    {
        return entity instanceof Driveable driveable ? DriveableSeatSupport.seats(driveable) : List.of();
    }

    /**
     * What was paid for a driveable at the vehicle crafting table, its engines included. The item notes it, and it stays
     * with the driveable through placing and picking up. Server side.
     *
     * @param entity
     *            any entity
     * @return copies of the materials; empty for a driveable from creative mode or a command, for one crafted before this
     *         was noted, and for any other entity
     */
    public static List<ItemStack> getMaterialsPaid(Entity entity)
    {
        return entity instanceof Driveable driveable && driveable.getDriveableData() != null ? driveable.getDriveableData().getMaterialsPaid() : List.of();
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

    /**
     * Fills a driveable's fuel tank to the top without using up any item. The hyperdrive of a ship has fuel of its own and
     * gets none. Server thread.
     *
     * @param entity
     *            any entity
     * @return whether fuel was added; false for a full tank, a driveable without one, while driveables need no fuel, for a
     *         wreck and for any other entity. {@code FlansEntityTypes.getFuelShare} says how full it is.
     */
    public static boolean refuel(Entity entity)
    {
        return entity instanceof Driveable driveable && DriveableSupplies.refuel(driveable);
    }

    /**
     * Fills a driveable's fuel tank from a fuel part, such as a jerry can, as far as the can or the tank reaches. An
     * electric driveable takes none. An item of {@link #isHyperdriveFuel hyperdrive fuel} goes into the hyperdrive of a ship
     * instead, if there is room for all of it. Server thread.
     *
     * @param entity
     *            any entity
     * @param fuel
     *            the fuel item, from the holder's inventory; changed only when {@code consume} is set
     * @param consume
     *            whether the fuel is taken out of the item, which is used up once it is empty
     * @return whether fuel was added
     */
    public static boolean refuel(Entity entity, ItemStack fuel, boolean consume)
    {
        return entity instanceof Driveable driveable && DriveableSupplies.refuel(driveable, fuel, consume);
    }

    /**
     * Fills a driveable's fuel tank from a container that is not its own, as its inventory would: from fuel parts and from
     * containers of liquid fuel, which stay behind empty, or from charged items for an electric driveable. A call takes no more
     * than one item or bucket, so call it every tick. Hyperdrive fuel in it goes into the hyperdrive. Server thread.
     *
     * @param entity
     *            any entity; one without a tank takes nothing
     * @param container
     *            what to take the fuel out of
     */
    public static void refuelFrom(Entity entity, Container container)
    {
        if (entity instanceof Driveable driveable)
            DriveableSupplies.refuelFrom(driveable, container);
    }

    /**
     * Whether an item is fuel for driveables that are not electric. Either side.
     *
     * @param stack
     *            any item
     * @return whether it is a fuel part, such as a jerry can, or a container of liquid fuel
     */
    public static boolean isFuel(ItemStack stack)
    {
        return DriveableSupplies.isFuel(stack);
    }

    /**
     * Whether an item is fuel for the hyperdrive of a ship, which its engines cannot burn. Either side.
     *
     * @param stack
     *            any item
     * @return whether it is a part with {@code HyperdriveFuel}
     */
    public static boolean isHyperdriveFuel(ItemStack stack)
    {
        return DriveableSupplies.isHyperdriveFuel(stack);
    }

    /**
     * Whether {@link #refuel(Entity, ItemStack, boolean)} or {@link #loadAmmunition(Entity, ItemStack, boolean)} would put
     * any of an item into a driveable now. Server thread.
     *
     * @param entity
     *            any entity
     * @param supply
     *            a fuel or ammunition item, never changed
     * @return whether it is fuel the tank has room for, or ammunition for a weapon with an empty slot
     */
    public static boolean acceptsSupply(Entity entity, ItemStack supply)
    {
        return entity instanceof Driveable driveable && DriveableSupplies.accepts(driveable, supply);
    }

    /**
     * How full the inventory slots are that feed a driveable's weapons. Server thread.
     *
     * @param entity
     *            any entity
     * @return the share from 0 to 1, or empty for a driveable without weapons to load, a wreck and any other entity
     */
    public static OptionalDouble getAmmunitionShare(Entity entity)
    {
        return entity instanceof Driveable driveable ? DriveableSupplies.ammunitionShare(driveable) : OptionalDouble.empty();
    }

    /**
     * Fills every weapon of a driveable with its default ammunition without using up any item. Rounds of another kind that
     * are loaded already stay where they are. Server thread.
     *
     * @param entity
     *            any entity
     * @return whether anything was loaded
     */
    public static boolean rearm(Entity entity)
    {
        return entity instanceof Driveable driveable && DriveableSupplies.rearm(driveable);
    }

    /**
     * Loads one item of ammunition into the first empty slot of a driveable that feeds a weapon able to fire it. Server
     * thread.
     *
     * @param entity
     *            any entity
     * @param ammunition
     *            the ammunition item, from the holder's inventory; changed only when {@code consume} is set
     * @param consume
     *            whether the item is taken from the stack
     * @return whether it was loaded; false when no weapon takes it or none has an empty slot
     */
    public static boolean loadAmmunition(Entity entity, ItemStack ammunition, boolean consume)
    {
        return entity instanceof Driveable driveable && DriveableSupplies.load(driveable, ammunition, consume);
    }

    /**
     * Sets how full a driveable's fuel tank is, the counterpart of
     * {@link com.flansmodultimate.api.entity.FlansEntityTypes#getFuelShare}. Server thread.
     *
     * @param entity
     *            any entity; one without a tank stays as it is
     * @param share
     *            from 0 for empty to 1 for full
     */
    public static void setFuelShare(Entity entity, float share)
    {
        if (entity instanceof Driveable driveable && driveable.getDriveableData() != null)
            driveable.getDriveableData().setFuelInTank(share * driveable.getDriveableData().getFuelCapacity());
    }

    /**
     * Changes the hyperdrive fuel in what is saved of a driveable, for an addon that saves one to let it go on in another
     * dimension and takes the price of the way out of its tank. Either side.
     *
     * @param saved
     *            what {@link Entity#save} or {@link Entity#saveWithoutId} has written; stays as it is without the data of a driveable
     * @param fuel
     *            in the unit of the definition's {@code HyperdriveTankSize}; a driveable never loads more than its tank holds
     */
    public static void setSavedHyperdriveFuel(CompoundTag saved, float fuel)
    {
        DriveableData.setSavedHyperdriveFuel(saved, fuel);
    }

    /**
     * The inventory of a driveable: its engine, fuel, ammunition and cargo, and the upgrades of a mecha. Server thread.
     *
     * @param entity
     *            any entity
     * @return the inventory itself, so changes count; empty for any other entity and while a driveable is still loading
     */
    public static Optional<Container> getInventory(Entity entity)
    {
        return entity instanceof Driveable driveable ? Optional.ofNullable(driveable.getDriveableData()) : Optional.empty();
    }

    /**
     * Whether the permissions of the server let a player get into driveables, for an addon with a way in of its own. Locks and
     * the rules of {@link #addUseRule} are not asked. Either side; clients always answer yes.
     */
    public static boolean mayEnter(Player player)
    {
        return FlanEntityPermissions.allows(player, FlanEntityPermissions.DRIVEABLE_ENTER);
    }

    /**
     * Whether an entity sits in a driveable behind closed hatches or a canopy, which keep out cold, void and the like. The
     * definition says so with {@code ClosedCrew}; without it armour above the crew or the age of an aircraft decides. Either side.
     */
    public static boolean isInClosedCabin(Entity entity)
    {
        return ClosedCrew.shelters(entity);
    }

    /**
     * Whether an entity is a seat or a wheel, which belong to a driveable and come and go with it. Code that handles all
     * entities in a place should leave these alone. Either side.
     */
    public static boolean isDriveablePart(Entity entity)
    {
        return entity instanceof Seat || entity instanceof Wheel;
    }

    /**
     * Where one walks into an aircraft whose definition has an {@code AccessPoint}, at its present place and attitude. Either side.
     *
     * @param entity
     *            any entity
     * @return the ramp, or empty for an aircraft without one and for any other entity
     */
    public static Optional<AccessRamp> getAccessRamp(Entity entity)
    {
        return entity instanceof Plane plane ? Optional.ofNullable(plane.getAccessRamp()) : Optional.empty();
    }

    /**
     * How far an aircraft that begins to hover still moves until its brakes have stopped it. Either side.
     *
     * @param velocity
     *            its velocity when it begins, in blocks per tick
     * @return the way from there to where it stands still, in blocks
     */
    public static Vec3 getHoverBrakingWay(Vec3 velocity)
    {
        return HoverFlight.brakingWay(velocity);
    }

    /**
     * Begins to watch whether the pilot of an aircraft that something else steers takes over, as they may from the
     * autopilot. Server thread.
     *
     * @param entity
     *            any entity
     * @return a watch for this flight, or empty if the entity is no driveable
     */
    public static Optional<IControlTakeover> watchControls(Entity entity)
    {
        return entity instanceof Driveable driveable ? Optional.of(new PilotWatch(driveable)) : Optional.empty();
    }
}
