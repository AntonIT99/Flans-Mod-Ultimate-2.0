package com.wolffsmod.npcs.crew;

import com.flansmodultimate.api.content.IContentType;
import com.flansmodultimate.api.driveables.WeaponMount;
import com.flansmodultimate.api.entity.FlansEntityTypes;
import com.wolffsmod.npcs.sim.NpcVehicleState;
import noppes.npcs.entity.EntityNPCInterface;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Locale;

/** The kind of place a crew member takes in a vehicle NPC, by what its seat offers. */
public enum CrewPost
{
    /** The driver's seat, whose aim turns the main turret. */
    DRIVER,
    /** A seat with a gun of its own. */
    GUNNER,
    /** A seat without a gun. */
    PASSENGER,
    /**
     * A hidden, shielded seat of a troop transport's hold. Only soldiers take it, never players; they hold their fire aboard and
     * get out at the transport's deployment point.
     */
    HOLD;

    /** The posts a crew is chosen for by kind of seat in Teams settings; hold seats share the passengers' choice. */
    public static final List<CrewPost> ROLES = List.of(DRIVER, GUNNER, PASSENGER);

    /** @return the post of a seat by what it offers alone, never {@link #HOLD} */
    public static CrewPost of(WeaponMount mount)
    {
        return of(mount, false);
    }

    /**
     * @param troopHold
     *            whether the seat belongs to the troop hold of its definition
     * @return the post of a seat: a hold seat whatever it offers, else the driver's, a gunner's or a passenger seat
     */
    public static CrewPost of(WeaponMount mount, boolean troopHold)
    {
        if (troopHold)
            return HOLD;
        if (mount.driver())
            return DRIVER;
        return mount.gun().isPresent() ? GUNNER : PASSENGER;
    }

    /**
     * @param model
     *            the definition the seat belongs to, or null when unknown
     * @return the post of a seat of that definition, a hold seat where its troop hold has one
     */
    public static CrewPost of(@Nullable IContentType model, WeaponMount mount)
    {
        return of(mount, model != null && FlansEntityTypes.isTroopHold(model, mount.seat()));
    }

    /** @return the post of a seat of a vehicle NPC's model, as {@link #of(IContentType, WeaponMount)} gives it. Either side. */
    public static CrewPost of(EntityNPCInterface vehicle, WeaponMount mount)
    {
        return of(NpcVehicleState.of(vehicle).crewModel(vehicle), mount);
    }

    /** @return whether crew in the post ride without a gun to man: a passenger or a soldier in the hold */
    public boolean carried()
    {
        return this == PASSENGER || this == HOLD;
    }

    /** @return the post's name as commands and saved settings write it */
    public String id()
    {
        return name().toLowerCase(Locale.ROOT);
    }
}
