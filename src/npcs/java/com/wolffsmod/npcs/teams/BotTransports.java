package com.wolffsmod.npcs.teams;

import com.flansmodultimate.api.FlansModApi;
import com.flansmodultimate.api.driveables.IDriveableType;
import com.flansmodultimate.api.entity.FlansEntityTypes;
import com.flansmodultimate.api.equipment.FlansEquipment;
import com.flansmodultimate.api.teams.ITeam;
import com.wolffsmod.npcs.NpcsMod;
import com.wolffsmod.npcs.crew.CrewHold;
import com.wolffsmod.npcs.model.FlanModelEntity;
import com.wolffsmod.npcs.sim.NpcJetpacks;
import com.wolffsmod.npcs.sim.NpcModels;
import com.wolffsmod.npcs.sim.NpcParachutes;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import noppes.npcs.entity.EntityNPCInterface;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import java.util.*;
import java.util.random.RandomGenerator;

/**
 * Vehicles that bring soldiers to the front and the wrecks destroyed vehicles leave. A transport takes the squad of its
 * vehicle entry on board when it spawns, heads for an objective as infantry would, and puts the squad down once it gets
 * there: beside it on the ground, or at the deployment point of its troop hold, or by parachute from the air. A troop
 * transport whose entry names no squad carries a hold full of soldiers of the bot type its definition names. Server thread.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class BotTransports
{
    static final String NBT_WRECK_ROUND = "wolffsmodnpcs_wreck_round";
    /**
     * The cargo of a troop transport whose entry names no squad: a hold full of soldiers of its definition's bot type. No
     * squad template can be named so, since template names hold no '#'.
     */
    static final String TROOP_CARGO = "#troops";

    /** Blocks beyond its task's radius within which a ground transport unloads. */
    private static final double GROUND_DROP_MARGIN = 16D;
    /** Blocks beyond its task's radius, across the ground, within which an aircraft drops its squad. */
    private static final double AIR_DROP_MARGIN = 32D;
    /** Blocks above the ground an aircraft must be for its squad to jump; lower, it lands them like a truck. */
    private static final double JUMP_HEIGHT = 8D;
    /** Blocks around a ground transport its squad gets out over. */
    private static final double UNLOAD_RADIUS = 6D;
    /** Ticks of slow falling a soldier gets when no parachute tool is loaded. */
    private static final int FALL_TICKS = 30 * 20;
    /** Share of its hit points every part of a wreck keeps. */
    private static final float WRECK_HEALTH = 0.3F;
    /** Places around a destroyed vehicle tried for its wreck when the vehicle's own spot is taken. */
    private static final int WRECK_ATTEMPTS = 16;

    /** Takes the squad a vehicle entry carries on board a transport that just spawned, or else a full troop hold. */
    static void load(BotBattle battle, BotSlot slot, BotSquad squad)
    {
        List<BotSettings.VehicleEntry> vehicles = battle.getSettings().team(slot.getTeam()).getVehicles();
        String carry = slot.getEntry() < vehicles.size() ? vehicles.get(slot.getEntry()).carry() : "";
        squad.setCargo(cargo(SquadTemplates.get().find(carry).isPresent() ? carry : "", troops(slot.getRole()).isPresent()));
    }

    /**
     * @param template
     *            the squad template the vehicle entry carries, empty for none
     * @param troopHold
     *            whether the vehicle's definition has a troop hold that comes full of soldiers
     * @return what the transport carries: the template, else a full troop hold, else nothing
     */
    static String cargo(String template, boolean troopHold)
    {
        if (!template.isEmpty())
            return template;
        return troopHold ? TROOP_CARGO : "";
    }

    /** @return the roster of a full troop hold of a vehicle definition: as many soldiers of its bot type as the hold takes */
    static Optional<List<String>> troops(String vehicle)
    {
        return FlansModApi.getType(vehicle).filter(IDriveableType.class::isInstance).map(IDriveableType.class::cast).filter(type -> type.getTroopCapacity() > 0)
            .flatMap(type -> type.getTroopBotType().map(bot -> Collections.nCopies(type.getTroopCapacity(), bot.getShortName())));
    }

    /** Puts down the squads of the transports that reached their objective. */
    static void unload(ServerLevel level, BotBattle battle, long now, RandomGenerator random)
    {
        for (BotSquad squad : List.copyOf(battle.getSquads().values()))
        {
            Entity vehicle = squad.getCargo().isEmpty() || squad.isDisbanded() ? null : BotCommander.livingMembers(level, battle, squad).stream().findFirst().orElse(null);
            if (vehicle != null && arrived(squad, vehicle))
                putDown(level, battle, squad, vehicle, now, random);
        }
    }

    /** Whether a transport came close enough, across the ground, to its task's target to put its squad down. */
    private static boolean arrived(BotSquad squad, Entity vehicle)
    {
        SquadTask task = squad.getTask();
        if (task == null)
            return false;
        double margin = squad.getRole().flies() ? AIR_DROP_MARGIN : GROUND_DROP_MARGIN;
        double dx = vehicle.getX() - task.target().x;
        double dz = vehicle.getZ() - task.target().z;
        return Math.sqrt(dx * dx + dz * dz) <= task.radius() + margin;
    }

    private static void putDown(ServerLevel level, BotBattle battle, BotSquad transport, Entity vehicle, long now, RandomGenerator random)
    {
        String templateId = transport.getCargo();
        transport.setCargo("");
        Optional<Cargo> carried = Cargo.of(templateId, vehicle);
        Optional<ITeam> team = battle.team(transport.getTeam());
        if (carried.isEmpty() || team.isEmpty())
            return;
        Drop drop = Drop.of(level, vehicle);
        BotSquad cargo = battle.newSquad(transport.getTeam(), BotRole.INFANTRY, BotSlot.Source.CARGO, transport.getEntry(), carried.get().template());
        Set<String> offered = new HashSet<>();
        team.get().getClasses().forEach(playerClass -> offered.add(playerClass.getShortName()));
        List<String> roster = carried.get().roster();
        for (int i = 0; i < roster.size(); i++)
        {
            BotSlot slot = battle.newSlot(transport.getTeam(), BotSlot.Source.CARGO, transport.getEntry());
            // A troop hold's soldiers are of its bot type, which no team offers.
            boolean keep = carried.get().troops() || offered.contains(roster.get(i)) && BotClassLimits.joining(battle, team.get(), 0).hasSlot(roster.get(i));
            slot.setRole(keep ? roster.get(i) : BotPopulation.pickClass(battle, team.get(), battle.getSettings().team(transport.getTeam()), random));
            slot.setSquad(cargo.getId());
            cargo.getSlots().add(slot.getId());
            if (slot.getRole().isEmpty() || !BotPopulation.canAfford(battle, slot))
            {
                slot.setRetired(true);
                continue;
            }
            TeamsBots.spawnAt(level, battle, slot, now, random, drop.spot(i, random)).ifPresent(npc ->
            {
                if (drop.jump())
                    parachute(npc);
            });
        }
        cargo.setTask(transport.getTask());
    }

    /**
     * What a transport puts down.
     *
     * @param template
     *            the squad template the soldiers follow, empty for a troop hold's
     * @param roster
     *            the classes or bot types of the soldiers, in order
     * @param troops
     *            whether they are a troop hold's soldiers of its bot type
     */
    private record Cargo(String template, List<String> roster, boolean troops)
    {
        /** @return what a transport carrying the cargo of that name puts down; empty for an unknown template or a hold without soldiers */
        static Optional<Cargo> of(String cargo, Entity vehicle)
        {
            if (TROOP_CARGO.equals(cargo))
                return troopsOf(vehicle).map(roster -> new Cargo("", roster, true));
            return SquadTemplates.get().find(cargo).map(template -> new Cargo(template.id(), template.roster(), false));
        }

        /** @return the roster of the full troop hold of a transport bot, as {@link #troops(String)} gives it for its definition */
        private static Optional<List<String>> troopsOf(Entity vehicle)
        {
            FlanModelEntity model = NpcModels.flan(vehicle);
            return model == null || model.getInfoType() == null ? Optional.empty() : BotTransports.troops(model.getInfoType().getShortName());
        }
    }

    /**
     * Where a transport puts its soldiers down.
     *
     * @param centre
     *            the deployment point of its troop hold, or else the transport itself
     * @param ramp
     *            whether the soldiers get out at a troop hold's deployment point
     * @param ground
     *            the height of the ground under the centre
     * @param jump
     *            whether the soldiers jump by parachute, the transport being high above the ground
     */
    private record Drop(Vec3 centre, boolean ramp, double ground, boolean jump)
    {
        static Drop of(ServerLevel level, Entity vehicle)
        {
            // Soldiers get out at the ramp or doors of a troop hold, else round the middle of the transport.
            Optional<Vec3> point = deploymentPoint(vehicle);
            Vec3 centre = point.orElse(vehicle.position());
            double ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(centre.x), Mth.floor(centre.z));
            return new Drop(centre, point.isPresent(), ground, vehicle.getY() - ground > JUMP_HEIGHT);
        }

        /** @return where the soldiers of a transport bot's troop hold get out, in the world; empty without one */
        private static Optional<Vec3> deploymentPoint(Entity vehicle)
        {
            return vehicle instanceof EntityNPCInterface npc ? CrewHold.deploymentPoint(npc) : Optional.empty();
        }

        /** @return where the soldier of that place in the roster gets out or jumps */
        Vec3 spot(int index, RandomGenerator random)
        {
            if (jump)
            {
                // Out of the hold's ramp, else from under the belly.
                double below = ramp ? 0D : -3D;
                return centre.add((random.nextDouble() - 0.5D) * 4D, below, (random.nextDouble() - 0.5D) * 4D);
            }
            // The first soldier steps out on the ramp itself; round the middle of a transport, the middle is left to it.
            return BotFormation.spot(new Vec3(centre.x, ground, centre.z), ramp ? index : index + 1, UNLOAD_RADIUS, List.of());
        }
    }

    /** Opens a parachute over a soldier jumping from an aircraft, the one its class carries first; without one in the content packs, it floats down. A jetpack does without. */
    private static void parachute(EntityNPCInterface npc)
    {
        if (!NpcJetpacks.landsSafely(npc) && !NpcParachutes.open(npc) && !FlansEquipment.deployParachute(npc))
            npc.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, FALL_TICKS));
    }

    /** Leaves either a repairable driveable or an inert wreck in the destroyed vehicle bot's paintjob. */
    static void leaveWreck(ServerLevel level, BotSlot slot, Vec3 position, float yaw, int paintjob, Optional<UUID> round)
    {
        boolean repairable = slot.isWreckPending();
        slot.setWreckPending(false);
        FlansModApi.getType(slot.getRole()).ifPresent(type ->
        {
            // Where the vehicle died first, then around it, nearer places before farther ones.
            for (int attempt = 0; attempt <= WRECK_ATTEMPTS; attempt++)
            {
                Vec3 spot = attempt == 0 ? position : wreckSpot(position, attempt);
                Optional<Entity> spawned = repairable
                    ? FlansEntityTypes.spawnDriveable(level, type, spot, yaw, WRECK_HEALTH, paintjob)
                    : FlansEntityTypes.spawnDriveableWreck(level, type, spot, yaw, paintjob);
                if (spawned.isPresent())
                {
                    round.ifPresent(id -> spawned.get().getPersistentData().putUUID(NBT_WRECK_ROUND, id));
                    return;
                }
            }
            NpcsMod.log.debug("No room for the wreck of {} near {}", slot.getRole(), position);
        });
    }

    /** Removes repairable vehicles from an ended round, even if players moved them to another dimension. */
    static void clearRoundWrecks(MinecraftServer server, UUID round)
    {
        for (ServerLevel level : server.getAllLevels())
        {
            List<Entity> removed = new ArrayList<>();
            for (Entity entity : level.getAllEntities())
            {
                CompoundTag data = entity.getPersistentData();
                if (data.hasUUID(NBT_WRECK_ROUND) && round.equals(data.getUUID(NBT_WRECK_ROUND)))
                    removed.add(entity);
            }
            removed.forEach(Entity::discard);
        }
    }

    /** Loaded vehicles from other rounds are removed by the bot sweep, including after chunk reload or server restart. */
    static boolean staleWreck(CompoundTag data, Optional<UUID> runningRound)
    {
        return data.hasUUID(NBT_WRECK_ROUND) && !runningRound.filter(data.getUUID(NBT_WRECK_ROUND)::equals).isPresent();
    }

    /** One of the places around a destroyed vehicle tried for its wreck: eight directions, at two distances. */
    private static Vec3 wreckSpot(Vec3 position, int attempt)
    {
        double angle = (attempt - 1) % 8 * Math.PI / 4D;
        double distance = attempt <= 8 ? 4D : 8D;
        return position.add(Math.cos(angle) * distance, 1D, Math.sin(angle) * distance);
    }
}
