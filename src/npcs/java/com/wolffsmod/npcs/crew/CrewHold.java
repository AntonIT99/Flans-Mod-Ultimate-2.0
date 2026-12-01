package com.wolffsmod.npcs.crew;

import com.flansmodultimate.api.content.IContentType;
import com.flansmodultimate.api.driveables.IDriveableType;
import com.flansmodultimate.api.entity.FlansEntityTypes;
import com.flansmodultimate.api.entity.IBotType;
import com.wolffsmod.npcs.model.FlanModelEntity;
import com.wolffsmod.npcs.sim.NpcModels;
import com.wolffsmod.npcs.sim.NpcVehicleState;
import com.wolffsmod.npcs.soldier.FlanSoldierSelection;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import noppes.npcs.entity.EntityNPCInterface;
import org.jetbrains.annotations.Nullable;

import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Optional;

/**
 * The troop hold of a vehicle NPC drawn as a troop transport: the hidden, shielded seats its definition adds after the
 * authored ones, the soldiers that crew them unless the builder chose others, and the deployment point they get in and
 * out at. Either side unless a method says otherwise.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class CrewHold
{
    /**
     * @param model
     *            the definition a vehicle NPC is drawn as, or null
     * @return who crews the hold seats when the builder chose nobody for them: a new soldier with the loadout of the bot type
     *         the transport's hold comes full of, with a random skin; {@link CrewSource#NONE} for a definition without one
     */
    public static CrewSource defaultSource(@Nullable IContentType model)
    {
        if (!(model instanceof IDriveableType driveable) || driveable.getTroopCapacity() <= 0)
            return CrewSource.NONE;
        return driveable.getTroopBotType().map(CrewHold::soldiersOf).orElse(CrewSource.NONE);
    }

    /** @return the source that crews with new soldiers of a bot type, looked up as bot types are by their own team name */
    public static CrewSource soldiersOf(IBotType bot)
    {
        return new CrewSource(CrewSource.Kind.CLASS, 1, "", FlanSoldierSelection.BOT_TEAM, bot.getShortName(), CrewSource.RANDOM_SKIN);
    }

    /** @return who crews the vehicle's hold seats when the builder chose nobody for them, as {@link #defaultSource(IContentType)} says */
    public static CrewSource defaultSource(EntityNPCInterface vehicle)
    {
        return defaultSource(NpcVehicleState.of(vehicle).crewModel(vehicle));
    }

    /** @return the seat numbers of the vehicle's hold, in seat order; none for a vehicle without one */
    public static List<Integer> seats(EntityNPCInterface vehicle)
    {
        return NpcCrew.seats(vehicle).stream().filter(seat -> seat.post() == CrewPost.HOLD).map(NpcCrew.Seat::index).toList();
    }

    /**
     * @return where the vehicle's soldiers get in and out, in the world, as its hull and attitude stand now; empty for a
     *         vehicle NPC whose model has no troop hold
     */
    public static Optional<Vec3> deploymentPoint(EntityNPCInterface vehicle)
    {
        FlanModelEntity model = NpcModels.flan(vehicle);
        IContentType type = model == null ? null : model.getInfoType();
        if (type == null)
            return Optional.empty();
        return FlansEntityTypes.getTroopDeploymentPoint(type).map(point -> NpcModels.world(vehicle, model, point, NpcVehicleState.of(vehicle).getHullYaw()));
    }
}
