/*
 * Copyright (c) 2026 Wolff (AntonIT99)
 * SPDX-License-Identifier: MIT
 * See LICENSE-API at the root of the Flan's Mod Ultimate repository.
 */
package com.flansmodultimate.api.driveables;

import com.flansmodultimate.api.content.IContentType;
import com.flansmodultimate.api.equipment.MechaMeleeProperties;
import com.flansmodultimate.api.equipment.WeaponBallistics;
import com.flansmodultimate.api.projectiles.AmmunitionArmor;
import com.flansmodultimate.api.projectiles.DetonationRadii;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.Optional;
import java.util.OptionalDouble;
import java.util.Set;

/**
 * A seat of a driveable: the driver's position or a passenger's, possibly manning a gun.
 *
 * <p>
 * The gun state is synchronised to clients, so it can be read on both sides.
 * </p>
 */
@ApiStatus.Experimental
@ApiStatus.NonExtendable
public interface ISeat
{
    /**
     * @return the index of the seat in its driveable's definition, 0 being the driver's by default
     */
    int getSeatIndex();

    boolean isDriverSeat();

    /**
     * @return whether the seat is one of the hidden, shielded seats of a troop hold (see
     *         {@link IDriveableType#getTroopCapacity()}): players never take it, and its rider gets out at the driveable's
     *         deployment point. Either side.
     */
    default boolean isTroopHold()
    {
        return false;
    }

    /**
     * @return the entity sitting in this seat, if any
     */
    @Nullable
    Entity getRiddenByEntity();

    /**
     * @return the driveable entity this seat belongs to, or null before the seat is bound to it
     */
    @Nullable
    Entity getDriveable();

    /**
     * @return the definition of the driveable this seat belongs to
     */
    Optional<IDriveableType> getDriveableType();

    /**
     * @return where the seat aims, in degrees relative to the driveable
     */
    float getAimYaw();

    /**
     * @return where the seat aims, in degrees relative to the driveable
     */
    float getAimPitch();

    /**
     * @return the gun this seat mans, if any
     */
    Optional<IContentType> getGunType();

    /**
     * @return the rounds left in the seat gun's current magazine
     */
    int getGunRounds();

    int getGunMagazineSize();

    /**
     * @return the ticks left before the seat gun has reloaded, 0 when it is not reloading
     */
    int getGunReloadTicks();

    /**
     * @return the name of the ammunition the seat gun is loaded with, empty when it has none
     */
    Component getGunAmmoName();

    /**
     * @return where the seat gun's first barrel fires from now, in world coordinates; empty when the seat mounts no
     *         gun of its own. Server side.
     */
    Optional<Vec3> getGunOrigin();

    /**
     * @return the unit world direction the seat gun fires along now; empty when the seat mounts no gun of its own.
     *         Server side.
     */
    Optional<Vec3> getGunDirection();

    /**
     * Turns the seat for a non-player occupant, such as an NPC gunner, the way a player's input would: at the seat's
     * aiming speed, within its traverse and elevation limits. The driver's aim turns the driveable's turret, or a
     * mecha's torso, as a player driver's does. Call it once per tick while the occupant aims; turning that a call cannot
     * finish carries on from the next call. A player's own input always wins: the call is refused while a player sits
     * in the seat. Server thread.
     *
     * @param yaw
     *            the aim to turn towards, in degrees relative to the driveable, as {@link #getAimYaw()}
     * @param pitch
     *            the aim to turn towards, in degrees relative to the driveable, as {@link #getAimPitch()}
     * @return whether the seat took the request: it is on the server, part of a driveable, and occupied by a living
     *         entity that is not a player
     */
    boolean setAutomatedAim(float yaw, float pitch);

    /**
     * Turns the seat so its gun points at a world position, under the conditions of {@link #setAutomatedAim}. A driver
     * without a gun of its own points the driveable's primary weapon, or else its secondary one; see
     * {@link #getDriverWeaponOrigin}. The seat aims straight at the position; leading a moving target or dropping for
     * range is up to the caller.
     *
     * @param target
     *            the world position to point at
     * @return whether the seat took the request; false as well when the seat has no gun to point
     */
    boolean aimAt(Vec3 target);

    /**
     * Aim from the selected driver weapon or tool origin. Server side.
     *
     * @param secondary
     *            whether to use the secondary trigger's origin
     * @param target
     *            world position to aim at
     * @return whether the seat accepted the aim
     */
    default boolean aimDriverWeapon(boolean secondary, Vec3 target)
    {
        return aimAt(target);
    }

    /**
     * Holds or releases the seat's triggers for a non-player occupant, under the conditions of
     * {@link #setAutomatedAim}. The seat gun fires on the primary trigger at its own cadence and fire mode for as long
     * as it is held, and only with ammunition in the driveable; the driver's triggers fire the driveable's primary and
     * secondary weapons, as a player driver's do. A semi-automatic weapon fires once each time its trigger is pressed.
     * The triggers stay as set until changed, and are released when the occupant leaves. Server thread.
     *
     * @param primary
     *            whether the primary trigger is held
     * @param secondary
     *            whether the secondary trigger is held
     * @return whether the seat took the request
     */
    boolean setAutomatedTriggers(boolean primary, boolean secondary);

    /**
     * Holds the movement controls of the driveable for a non-player occupant of the seat that controls its movement,
     * normally the driver's, as a player holding the keys of the same name would: the engine starts, fuel is used and
     * damage limits the driveable as for a player. Controls left out are released. The controls stay as set until
     * changed, and are released when the occupant leaves. Steering towards a place, or out of trouble, is up to the
     * caller; {@link #getDriveDirection()} tells where the driveable heads. Server thread.
     *
     * @param controls
     *            the controls held from now on
     * @return whether the seat took the request: it is on the server, controls the movement of a driveable that is not
     *         a wreck, and is occupied by a living entity that is not a player
     */
    boolean setAutomatedDriving(Set<DriveControl> controls);

    /**
     * @return the horizontal world direction, of unit length, in which {@link DriveControl#FORWARD} moves the driveable
     *         now: where a vehicle's hull or a plane's nose points, or where a mecha's torso faces, which its driver's
     *         aim turns. {@link DriveControl#RIGHT} steers a vehicle or plane towards the right of it and steps a mecha
     *         that way. Empty for a seat that does not control the driveable's movement. Server side.
     */
    Optional<Vec3> getDriveDirection();

    /**
     * @param secondary
     *            whether to describe the weapon of the secondary trigger rather than the primary one
     * @return where the driveable's weapon that the driver's trigger fires shoots from now, in world coordinates: the
     *         first shoot point of that weapon, the mecha hand holding a gun, or the operator's eyes for a mecha tool.
     *         Empty for a seat that does not control the driveable or has no such weapon or tool. Server side.
     */
    Optional<Vec3> getDriverWeaponOrigin(boolean secondary);

    /**
     * @param secondary
     *            whether to inspect the secondary trigger (right mecha arm)
     * @return sword statistics including effective reach in blocks, or empty without an intact melee arm; server thread
     */
    default Optional<MechaMeleeProperties> getDriverMeleeProperties(boolean secondary)
    {
        return Optional.empty();
    }

    /**
     * @param secondary
     *            whether to inspect the secondary trigger (right mecha arm)
     * @return mining reach in blocks, or empty without an intact mining arm; server thread
     */
    default OptionalDouble getDriverMiningReach(boolean secondary)
    {
        return OptionalDouble.empty();
    }

    /**
     * @param secondary
     *            whether to inspect the secondary driver trigger
     * @param position
     *            loaded block to inspect, in world coordinates
     * @return whether an intact mining arm can clear this block under the server's breaking rules; server thread.
     *         Actual removal still checks protection events.
     */
    default boolean canDriverMineBlock(boolean secondary, BlockPos position)
    {
        return false;
    }

    /**
     * @param position
     *            world position of the block being cleared
     * @return completed mining fraction, from 0 to 1, or zero when this block is not being mined; server thread
     */
    default double getDriverMiningProgress(BlockPos position)
    {
        return 0D;
    }

    /** @return whether this movement controller has a working mecha rocket pack; server thread, fuel still limits thrust */
    default boolean hasDriverRocketPack()
    {
        return false;
    }

    /**
     * @param secondary
     *            whether to inspect the secondary driver trigger
     * @return fire-mode trigger behaviour and active burst state; server thread
     */
    default WeaponTriggerState getDriverTriggerState(boolean secondary)
    {
        return new WeaponTriggerState(WeaponTriggerState.Mode.HELD, false);
    }

    /**
     * @param secondary
     *            whether to describe the weapon of the secondary trigger rather than the primary one
     * @return the unit world direction the driveable's weapon that the driver's trigger fires shoots along now; empty
     *         when {@link #getDriverWeaponOrigin} is. Server side.
     */
    Optional<Vec3> getDriverWeaponDirection(boolean secondary);

    /**
     * @param secondary
     *            whether to describe the weapon of the secondary trigger rather than the primary one
     * @return how what the driveable's weapon of the driver's trigger has loaded now flies, to lead a target and allow
     *         for the drop; empty for a seat that does not control the driveable, for a weapon with nothing loaded, and
     *         for a mecha's hand guns. Server side.
     */
    Optional<WeaponBallistics> getDriverWeaponBallistics(boolean secondary);

    /**
     * @param secondary
     *            whether to inspect the secondary driver trigger
     * @return the next loaded round's armour performance, including weapon/platform overrides, or empty when unknown. Server thread.
     */
    default Optional<AmmunitionArmor> getDriverWeaponArmor(boolean secondary)
    {
        return Optional.empty();
    }

    /**
     * @return whether the seat has weapons to fire, the driver's or its own gun, and not one of them has a round for its
     *         occupant; false for a seat without weapons and for a wreck. Server thread.
     */
    default boolean isOutOfAmmunition()
    {
        return false;
    }

    /** @return the seat gun's next loaded round's armour performance, or empty when unknown. Server thread. */
    default Optional<AmmunitionArmor> getGunArmor()
    {
        return Optional.empty();
    }

    /**
     * Reads how far round its point of detonation the round the driveable's weapon of the driver's trigger has loaded
     * now reaches, so that a driver can keep its driveable clear of its own blast.
     *
     * @param secondary
     *            whether to describe the weapon of the secondary trigger rather than the primary one
     * @return the radii of that round, empty wherever {@link #getDriverWeaponBallistics} is. Server side.
     */
    Optional<DetonationRadii> getDriverWeaponDetonation(boolean secondary);

    /**
     * Whether the driveable's weapon of the driver's trigger points along the hull rather than with the turret: a bow
     * torpedo tube or a fixed forward gun, which only bears once the whole driveable is turned onto the target. A bank
     * that turns with the turret, and one the driveable does not have, do not.
     *
     * @param secondary
     *            whether to describe the weapon of the secondary trigger rather than the primary one
     * @return whether aiming the seat leaves that weapon pointing where the hull does. Either side after content loading.
     */
    boolean isDriverWeaponHullFixed(boolean secondary);
}
