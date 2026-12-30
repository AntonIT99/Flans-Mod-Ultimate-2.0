package com.wolffsmod.npcs.crew;

import com.flansmodultimate.api.content.IContentType;
import com.flansmodultimate.api.driveables.FlansDriveables;
import com.flansmodultimate.api.driveables.WeaponMount;
import com.flansmodultimate.api.equipment.FlansEquipment;
import com.flansmodultimate.api.equipment.FlansMelee;
import com.flansmodultimate.api.teams.FlansTeams;
import com.wolffsmod.npcs.NpcsMod;
import com.wolffsmod.npcs.combat.NpcWeaponOptions.Feature;
import com.wolffsmod.npcs.combat.NpcWeaponSettings;
import com.wolffsmod.npcs.drivers.NpcDrivers;
import com.wolffsmod.npcs.drivers.NpcSeatPriority;
import com.wolffsmod.npcs.model.NpcSkins;
import com.wolffsmod.npcs.names.NpcDisplayNames;
import com.wolffsmod.npcs.platform.NpcPlatform;
import com.wolffsmod.npcs.properties.NpcPresentation;
import com.wolffsmod.npcs.sim.NpcJetpacks;
import com.wolffsmod.npcs.sim.NpcParachutes;
import com.wolffsmod.npcs.sim.NpcVehicleState;
import com.wolffsmod.npcs.soldier.FlanSoldierLoadout;
import com.wolffsmod.npcs.soldier.FlanSoldierSelection;
import com.wolffsmod.npcs.soldier.NpcSpecies;
import com.wolffsmod.npcs.teams.FriendlyFire;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import noppes.npcs.CustomEntities;
import noppes.npcs.api.NpcAPI;
import noppes.npcs.api.entity.IEntity;
import noppes.npcs.entity.EntityCustomNpc;
import noppes.npcs.entity.EntityNPCInterface;
import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import java.util.*;

/**
 * Crews of vehicle NPCs: NPCs riding a vehicle, plane or mecha NPC in the seats of its model. Crew members sit where the
 * model's seats are and face along their seat; the vehicle drives and fires by itself, so its driver and gunners hold
 * their own fire, and passengers fight with their weapons only when the vehicle allows it. Crew may be shielded while
 * aboard, in which case attackers aiming at them aim at the vehicle instead. When the vehicle is destroyed its crew get
 * out, die or vanish as it says, and a vehicle that is deleted takes its crew with it.
 *
 * <p>
 * A crew member keeps its seat in synchronized entity data, so both sides seat it alike. A rider without a seat of its
 * own, such as one put on with Custom NPCs' mounter, takes the first free seat, the driver's first. A player on the
 * vehicle's side gets into the empty seat they click, or a free gunner's seat, else a passenger seat, else the driver's seat when using its body, moves to the next free seat with
 * the seat key, mans the gun of a gunner's seat, and gets out when the vehicle is destroyed or they log out. Server
 * thread unless a method says otherwise.
 * </p>
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class NpcCrew
{
    public static final int NO_SEAT = -1;
    /** Rank of a seat a rider never takes. */
    static final int NEVER = Integer.MAX_VALUE;
    /** Custom NPCs' respawn setting for an NPC that stays dead. */
    private static final int STAYS_DEAD = 3;
    /** Custom NPCs' moving type (not its navigation type) for an NPC that stands where it is when idle. */
    private static final int STANDING = 0;
    /** Ticks between checks whether a vehicle that crews itself needs a crew. */
    private static final int AUTO_INTERVAL = 10;
    /** Degrees a seated crew member may turn its head away from where its seat faces. */
    private static final float HEAD_TURN = 75F;
    /** Blocks beyond the side of the vehicle at which a crew member bails out. */
    private static final double BAIL_OUT_MARGIN = 1.5D;
    /** Blocks above the ground from which crew bail out by parachute rather than climbing down. */
    private static final double JUMP_HEIGHT = 4D;
    /** Ticks of slow falling a crew member gets when no parachute tool is loaded. */
    private static final int FALL_TICKS = 30 * 20;

    /** A seat of a vehicle's model, with the post it is. */
    public record Seat(WeaponMount mount, CrewPost post)
    {
        public int index()
        {
            return mount.seat();
        }
    }

    /** Makes the NPC that takes a seat, already in the level; empty leaves the seat empty. */
    @FunctionalInterface
    public interface Recruiter
    {
        Optional<EntityNPCInterface> recruit(ServerLevel level, EntityNPCInterface vehicle, Seat seat);
    }

    // Seats, either side

    /** @return the seats of the vehicle's model in seat order; none for an NPC that is no vehicle, plane or mecha */
    public static List<Seat> seats(EntityNPCInterface vehicle)
    {
        NpcVehicleState state = NpcVehicleState.of(vehicle);
        IContentType model = state.crewModel(vehicle);
        return state.crewSeats(vehicle).stream().map(mount -> new Seat(mount, CrewPost.of(model, mount))).toList();
    }

    /** @return the seat a crew member was given, or -1 */
    public static int seat(Entity entity)
    {
        return entity instanceof NpcCrewHolder holder ? holder.wolffsmodnpcsCrewSeat() : NO_SEAT;
    }

    /**
     * @return the seat a rider of the vehicle sits in: the one it was given or moved to, unless an earlier rider holds it,
     *         or else the first seat no rider holds that it may take, the driver's first, in the order the riders got on. A
     *         player takes a gunner's seat before a passenger seat, and the driver's seat last, but never a seat of the troop
     *         hold, which anyone else takes last.
     */
    public static Optional<WeaponMount> seatOf(EntityNPCInterface vehicle, Entity rider)
    {
        return Optional.ofNullable(seating(vehicle).get(rider));
    }

    /**
     * @return the seat each rider of the vehicle sits in, as {@link #seatOf} gives it, worked out for all of them at once;
     *         riders without a seat are left out
     */
    public static Map<Entity, WeaponMount> seating(EntityNPCInterface vehicle)
    {
        NpcVehicleState state = NpcVehicleState.of(vehicle);
        List<WeaponMount> mounts = state.crewSeats(vehicle);
        IContentType model = state.crewModel(vehicle);
        List<Entity> passengers = vehicle.getPassengers();
        if (mounts.isEmpty() || passengers.isEmpty())
            return Map.of();
        int[] held = new int[passengers.size()];
        Map<Integer, Entity> claimed = new HashMap<>();
        for (int index = 0; index < passengers.size(); index++)
        {
            held[index] = held(vehicle, passengers.get(index));
            if (mount(mounts, held[index]) != null)
                claimed.putIfAbsent(held[index], passengers.get(index));
        }
        Map<Entity, WeaponMount> seating = new HashMap<>();
        List<WeaponMount> free = new ArrayList<>(mounts.stream().filter(mount -> !claimed.containsKey(mount.seat()) && !seatDestroyed(vehicle, mount)).toList());
        for (int index = 0; index < passengers.size(); index++)
        {
            Entity passenger = passengers.get(index);
            if (claimed.get(held[index]) == passenger)
            {
                seating.put(passenger, mount(mounts, held[index]));
                continue;
            }
            WeaponMount next = free.stream().filter(mount -> rank(passenger, CrewPost.of(model, mount)) < NEVER)
                .min(Comparator.comparingInt(mount -> rank(passenger, CrewPost.of(model, mount)))).orElse(null);
            if (next != null)
            {
                free.remove(next);
                seating.put(passenger, next);
            }
        }
        return seating;
    }

    /** @return the seat a rider holds: a crew member's own, or the one a rider without one moved to; else -1 */
    private static int held(EntityNPCInterface vehicle, Entity rider)
    {
        int seat = seat(rider);
        if (seat >= 0 || !(vehicle instanceof NpcCrewHolder holder))
            return seat;
        CompoundTag seats = holder.wolffsmodnpcsRiderSeats();
        String id = rider.getStringUUID();
        return seats.contains(id, Tag.TAG_INT) ? seats.getInt(id) : NO_SEAT;
    }

    /**
     * Moves a player riding the vehicle to its next free seat after theirs, in seat order and wrapping round, as the seat
     * key does in a Flan's driveable. The vehicle still drives itself when the player sits in its driver's seat. Every other rider
     * without a crew seat keeps the seat it sits in. Server side.
     *
     * @return whether the player changed seats
     */
    public static boolean changeSeat(EntityNPCInterface vehicle, Player player)
    {
        if (player.getVehicle() != vehicle || !(vehicle instanceof NpcCrewHolder holder) || !vehicle.isAlive() || vehicle.isKilled())
            return false;
        List<WeaponMount> mounts = NpcVehicleState.of(vehicle).crewSeats(vehicle);
        WeaponMount current = seatOf(vehicle, player).orElse(null);
        if (current == null)
            return false;
        int from = mounts.indexOf(current);
        for (int step = 1; step < mounts.size(); step++)
        {
            WeaponMount next = mounts.get((from + step) % mounts.size());
            if (!makeRoom(vehicle, player, next.seat()))
                continue;
            // Pin every rider without a crew seat where it sits, so that none slides into the seat the player leaves.
            CompoundTag seats = new CompoundTag();
            pinRiders(vehicle, seats);
            seats.putInt(player.getStringUUID(), next.seat());
            holder.wolffsmodnpcsRiderSeats(seats);
            return true;
        }
        return false;
    }

    /** Moves a model's crew member to another free seat, or gets them safely out for an allied player. Server thread. */
    public static boolean yieldSeat(EntityNPCInterface vehicle, EntityNPCInterface member)
    {
        if (member.getVehicle() != vehicle || !(member instanceof NpcCrewHolder holder))
            return false;
        WeaponMount replacement = NpcVehicleState.of(vehicle).crewSeats(vehicle).stream().filter(mount -> !occupied(vehicle, mount.seat()) && !seatDestroyed(vehicle, mount))
            .min(Comparator.comparingInt(mount -> yieldRank(CrewPost.of(vehicle, mount)))).orElse(null);
        if (replacement == null)
            bailOut(vehicle, member);
        else
            holder.wolffsmodnpcsCrewSeat(replacement.seat());
        return true;
    }

    /** @return how readily a crew member making way takes another seat, lowest first: a passenger seat, then any but the hold's, the hold's last */
    static int yieldRank(CrewPost post)
    {
        return switch (post)
        {
            case PASSENGER -> 0;
            case DRIVER, GUNNER -> 1;
            case HOLD -> 2;
        };
    }

    private static boolean availableTo(EntityNPCInterface vehicle, Player player, int seat)
    {
        if (!seatOpen(vehicle, seat) || holdSeat(vehicle, seat))
            return false;
        Entity occupant = seating(vehicle).entrySet().stream().filter(entry -> entry.getValue().seat() == seat).map(Map.Entry::getKey).findFirst().orElse(null);
        return occupant == null || occupant == player || occupant instanceof EntityNPCInterface npc && NpcSeatPriority.mayYield(npc, player, false);
    }

    private static boolean makeRoom(EntityNPCInterface vehicle, Player player, int seat)
    {
        if (!seatOpen(vehicle, seat) || holdSeat(vehicle, seat))
            return false;
        Entity occupant = seating(vehicle).entrySet().stream().filter(entry -> entry.getValue().seat() == seat).map(Map.Entry::getKey).findFirst().orElse(null);
        return occupant == null || occupant == player || occupant instanceof EntityNPCInterface npc && NpcSeatPriority.giveWay(npc, player, false);
    }

    /** @return whether a seat of the vehicle belongs to its troop hold, which players never take */
    private static boolean holdSeat(EntityNPCInterface vehicle, int seat)
    {
        WeaponMount mount = mount(NpcVehicleState.of(vehicle).crewSeats(vehicle), seat);
        return mount != null && CrewPost.of(vehicle, mount) == CrewPost.HOLD;
    }

    /**
     * @return how readily a rider without a seat of its own takes a seat of a post, lowest first: a player takes a gunner's
     *         seat before a passenger seat and the driver's last, and never one of the hold ({@link #NEVER}); anyone else
     *         takes any seat alike but those of the hold, which it takes last
     */
    static int rank(Entity rider, CrewPost post)
    {
        if (!(rider instanceof Player))
            return post == CrewPost.HOLD ? 1 : 0;
        return switch (post)
        {
            case DRIVER -> 2;
            case GUNNER -> 0;
            case PASSENGER -> 1;
            case HOLD -> NEVER;
        };
    }

    /** @return the seat whose gun a player mans: the gunner's seat they sit in on a vehicle NPC. Either side. */
    public static Optional<WeaponMount> mannedGun(Player player)
    {
        if (!(player.getVehicle() instanceof EntityNPCInterface vehicle))
            return Optional.empty();
        return seatOf(vehicle, player).filter(mount -> CrewPost.of(mount) == CrewPost.GUNNER);
    }

    @Nullable
    private static WeaponMount mount(List<WeaponMount> mounts, int seat)
    {
        for (WeaponMount mount : mounts)
            if (mount.seat() == seat)
                return mount;
        return null;
    }

    /** @return the vehicle an NPC crews, when it rides one in a seat it was given */
    public static Optional<EntityNPCInterface> vehicleOf(Entity entity)
    {
        if (seat(entity) < 0 || !(entity.getVehicle() instanceof EntityNPCInterface vehicle) || NpcVehicleState.of(vehicle).crewSeats(vehicle).isEmpty())
            return Optional.empty();
        return Optional.of(vehicle);
    }

    /** Rendering policy for all NPC-vehicle riders; explicit hidden-crew choices still apply only to assigned crew. */
    public static boolean hiddenAboard(Entity entity)
    {
        if (!(entity.getVehicle() instanceof EntityNPCInterface vehicle))
            return false;
        return seatOf(vehicle, entity).map(mount ->
        {
            var model = com.wolffsmod.npcs.sim.NpcModels.flan(vehicle);
            if (seat(entity) >= 0 && !NpcCrewSettings.of(vehicle).isSeatVisible(mount.seat()))
                return true;
            if (model == null)
                return false;
            var options = ((NpcWeaponSettings) vehicle.stats).wolffsmodnpcsWeaponOptions();
            boolean doorsOpen = options.enabled(Feature.ANIMATED_MODEL) && options.enabled(Feature.DOORS_OPEN);
            return com.flansmodultimate.api.entity.FlansEntityTypes.hidesOccupants(model.getInfoType(), doorsOpen, mount.seat());
        }).orElse(false);
    }

    /**
     * @param seating
     *            the seats the vehicle's riders sit in, as {@link #seating} gives them
     * @return the living crew member sitting in a seat of the vehicle
     */
    public static Optional<EntityNPCInterface> occupant(Map<Entity, WeaponMount> seating, int seat)
    {
        for (Map.Entry<Entity, WeaponMount> seated : seating.entrySet())
        {
            if (seated.getValue().seat() == seat && seated.getKey() instanceof EntityNPCInterface member && seat(member) >= 0 && member.isAlive() && !member.isKilled())
                return Optional.of(member);
        }
        return Optional.empty();
    }

    /**
     * @return whether the vehicle has room for another rider, for a player any free seat including the driver's; empty for
     *         an NPC without seats, which takes one rider
     */
    public static Optional<Boolean> canCarry(EntityNPCInterface vehicle, Entity rider)
    {
        List<WeaponMount> mounts = NpcVehicleState.of(vehicle).crewSeats(vehicle);
        if (mounts.isEmpty())
            return Optional.empty();
        if (rider instanceof Player player)
            return Optional.of(mounts.stream().anyMatch(mount -> availableTo(vehicle, player, mount.seat())));
        return Optional.of(vehicle.getPassengers().size() < mounts.size());
    }

    /**
     * Seats a player in the empty seat they click on a vehicle that is on their side, without sneaking. Using the body
     * instead takes a free gunner's, passenger or driver's seat, in that order.
     * Server side.
     *
     * @return whether the player got on; otherwise the vehicle answers them as any NPC would
     */
    public static boolean carry(EntityNPCInterface vehicle, Player player)
    {
        if (player.isSecondaryUseActive() || player.isSpectator() || player.getVehicle() == vehicle || !vehicle.isAlive() || vehicle.isKilled() || !NpcDrivers.ally(vehicle, player)
            || !canCarry(vehicle, player).orElse(false))
            return false;
        NpcSeatInteraction.Hit clicked = NpcSeatInteraction.pick(vehicle, player).orElse(null);
        if (clicked != null && !(vehicle instanceof NpcCrewHolder))
            return false;
        WeaponMount requested = clicked == null ? preferredSeat(vehicle, player) : clicked.mount();
        if (requested == null || !makeRoom(vehicle, player, requested.seat()))
            return false;
        player.stopRiding();
        CompoundTag seats = null;
        if (vehicle instanceof NpcCrewHolder holder)
        {
            seats = holder.wolffsmodnpcsRiderSeats().copy();
            pinRiders(vehicle, seats);
            seats.putInt(player.getStringUUID(), requested.seat());
        }
        if (!player.startRiding(vehicle, true))
            return false;
        if (vehicle instanceof NpcCrewHolder holder)
            holder.wolffsmodnpcsRiderSeats(seats);
        return true;
    }

    @Nullable
    private static WeaponMount preferredSeat(EntityNPCInterface vehicle, Player player)
    {
        return NpcVehicleState.of(vehicle).crewSeats(vehicle).stream().filter(mount -> availableTo(vehicle, player, mount.seat()))
            .min(Comparator.comparingInt(mount -> rank(player, CrewPost.of(vehicle, mount)))).orElse(null);
    }

    /** Keeps riders without an assigned crew seat at their current positions before another rider chooses a seat. */
    private static void pinRiders(EntityNPCInterface vehicle, CompoundTag seats)
    {
        for (Entity passenger : vehicle.getPassengers())
            if (seat(passenger) < 0)
                seatOf(vehicle, passenger).ifPresent(mount -> seats.putInt(passenger.getStringUUID(), mount.seat()));
    }

    /**
     * Puts a player leaving the server off the vehicle NPC they ride. A mount whose only player rider logs out would
     * otherwise leave the world with its whole crew, saved with that player, until they come back. Server side, before the
     * player is saved.
     */
    public static void loggingOut(Player player)
    {
        if (player.getVehicle() instanceof EntityNPCInterface vehicle && !NpcVehicleState.of(vehicle).crewSeats(vehicle).isEmpty())
            player.stopRiding();
    }

    /**
     * Puts a rider in its seat and turns a crew member to face along it. Either side.
     *
     * @return whether the rider was placed; otherwise it rides as on any mob
     */
    public static boolean positionRider(EntityNPCInterface vehicle, Entity passenger, Entity.MoveFunction move)
    {
        boolean crew = seat(passenger) >= 0;
        // A player always sits in the seat they got into.
        if (!crew && !(passenger instanceof Player) && !((NpcWeaponSettings) vehicle.stats).wolffsmodnpcsWeaponOptions().enabled(Feature.RIDER_AT_SEAT))
            return false;
        NpcVehicleState state = NpcVehicleState.of(vehicle);
        Optional<WeaponMount> seat = seatOf(vehicle, passenger);
        Optional<Vec3> offset = seat.flatMap(mount -> state.seatOffset(vehicle, mount));
        if (offset.isEmpty())
            return false;
        Vec3 at = offset.get().add(NpcPlatform.riderOffset(passenger, vehicle));
        move.accept(passenger, vehicle.getX() + at.x, vehicle.getY() + at.y, vehicle.getZ() + at.z);
        if (crew && passenger instanceof LivingEntity living)
        {
            if (CrewPost.of(seat.get()) == CrewPost.DRIVER)
            {
                // The driver looks where the vehicle looks, so it appears to steer it
                face(living, state.seatFrameYaw(seat.get()), vehicle.getYHeadRot());
                living.setXRot(vehicle.getXRot());
            }
            else if (seat.get().gun().isPresent())
            {
                // A gunner looks along its gun, as a player manning it does
                face(living, state.seatBodyYaw(seat.get()), state.seatFacing(seat.get()));
                living.setXRot(state.seatAim(seat.get().seat()).pitch());
            }
            else
                face(living, state.seatBodyYaw(seat.get()), living.getYHeadRot());
        }
        return true;
    }

    private static void face(LivingEntity crew, float facing, float look)
    {
        float body = crew.yBodyRot + Mth.wrapDegrees(facing - crew.yBodyRot);
        crew.setYBodyRot(body);
        float head = body + Mth.clamp(Mth.wrapDegrees(look - body), -HEAD_TURN, HEAD_TURN);
        crew.setYHeadRot(head);
        crew.setYRot(head);
    }

    // Conduct aboard

    /**
     * Whether a crew member leaves the fighting to its vehicle: a driver or gunner, a soldier in the hold, or a passenger the
     * vehicle keeps quiet.
     */
    public static boolean holdsFire(Entity entity)
    {
        Optional<EntityNPCInterface> vehicle = vehicleOf(entity);
        if (vehicle.isEmpty())
            return false;
        boolean passenger = seatOf(vehicle.get(), entity).map(mount -> CrewPost.of(vehicle.get(), mount) == CrewPost.PASSENGER).orElse(false);
        return !passenger || !NpcCrewSettings.of(vehicle.get()).isPassengersFire();
    }

    /**
     * @return the vehicle a shielded crew member rides, which attackers aim at instead: one whose crew are shielded, or any
     *         for a soldier in its hold; empty for anyone else
     */
    public static Optional<EntityNPCInterface> shieldingVehicle(@Nullable Entity entity)
    {
        return entity == null
            ? Optional.empty()
            : vehicleOf(entity).filter(vehicle -> vehicle.isAlive() && !vehicle.isKilled() && (NpcCrewSettings.of(vehicle).isProtectedCrew() || inHold(vehicle, entity)));
    }

    /** @return whether a rider of the vehicle sits in a seat of its troop hold. Either side. */
    public static boolean inHold(EntityNPCInterface vehicle, Entity rider)
    {
        return seatOf(vehicle, rider).map(mount -> CrewPost.of(vehicle, mount) == CrewPost.HOLD).orElse(false);
    }

    /** Whether a crew member takes no harm from a hit: it is shielded and the hit is not one that ignores invulnerability. */
    public static boolean shielded(Entity entity, DamageSource source)
    {
        return !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) && shieldingVehicle(entity).isPresent();
    }

    /** Protected crew forward melee to their vehicle, whose own threshold and resistances decide the result. */
    public static boolean shielded(Entity entity, DamageSource source, float amount)
    {
        if (!shielded(entity, source))
            return false;
        if (FlansMelee.isMelee(source) && source.getEntity() != entity)
            shieldingVehicle(entity).ifPresent(vehicle -> vehicle.hurt(source, amount));
        return true;
    }

    /**
     * @return whom an NPC targets when asked to target someone: nobody while it holds its fire as crew, and the vehicle of a
     *         shielded crew member rather than the crew member, and the rider of a class horse rather than the horse
     */
    @Nullable
    public static LivingEntity target(EntityNPCInterface npc, @Nullable LivingEntity asked)
    {
        if (asked == null || npc.level().isClientSide)
            return asked;
        if (holdsFire(npc))
            return null;
        LivingEntity target = FlansTeams.getJudged(asked);
        // Whoever goes for animals goes for the rider of a class horse instead, unless that is a friend.
        if (target != asked && (target == npc || FriendlyFire.areFriends(target, npc)))
            return null;
        EntityNPCInterface vehicle = shieldingVehicle(target).orElse(null);
        return vehicle == null || vehicle == npc || vehicle.hasPassenger(npc) ? target : vehicle;
    }

    // Crewing

    /**
     * Fills the empty seats of a vehicle with what the recruiter makes, seat by seat in seat order. A recruit that cannot
     * get on is removed again.
     *
     * @return how many crew members got on
     */
    public static int fill(ServerLevel level, EntityNPCInterface vehicle, Recruiter recruiter)
    {
        if (!vehicle.isAlive() || vehicle.isKilled())
            return 0;
        int boarded = 0;
        for (Seat seat : seats(vehicle))
        {
            EntityNPCInterface recruit = occupied(vehicle, seat.index()) || !seatOpen(vehicle, seat.index()) ? null : recruiter.recruit(level, vehicle, seat).orElse(null);
            if (recruit != null && board(vehicle, recruit, seat.index()))
                boarded++;
            else if (recruit != null)
                recruit.delete();
        }
        return boarded;
    }

    /** @return whether any rider, including a player, occupies this model seat; either side */
    public static boolean occupied(EntityNPCInterface vehicle, int seat)
    {
        return occupied(seating(vehicle), seat);
    }

    /**
     * @param seating
     *            the seats the vehicle's riders sit in, as {@link #seating} gives them
     * @return whether any rider, including a player, occupies this model seat
     */
    public static boolean occupied(Map<Entity, WeaponMount> seating, int seat)
    {
        return seating.values().stream().anyMatch(mount -> mount.seat() == seat);
    }

    /** Seats an NPC that is already in the level as crew in a seat of the vehicle. */
    public static boolean board(EntityNPCInterface vehicle, EntityNPCInterface crew, int seat)
    {
        if (!seatOpen(vehicle, seat))
            return false;
        NpcCrewHolder holder = (NpcCrewHolder) crew;
        holder.wolffsmodnpcsCrewSeat(seat);
        crew.moveTo(vehicle.getX(), vehicle.getY(), vehicle.getZ(), vehicle.getYRot(), 0F);
        if (crew.startRiding(vehicle, true))
            return true;
        holder.wolffsmodnpcsCrewSeat(NO_SEAT);
        return false;
    }

    /**
     * Removes the crew members aboard a vehicle.
     *
     * @return how many were removed
     */
    public static int dismiss(EntityNPCInterface vehicle)
    {
        List<EntityNPCInterface> crew = crew(vehicle);
        crew.forEach(EntityNPCInterface::delete);
        return crew.size();
    }

    /** @return the NPCs aboard the vehicle in seats they were given */
    public static List<EntityNPCInterface> crew(EntityNPCInterface vehicle)
    {
        List<EntityNPCInterface> crew = new ArrayList<>();
        for (Entity passenger : vehicle.getPassengers())
            if (passenger instanceof EntityNPCInterface npc && seat(npc) >= 0)
                crew.add(npc);
        return crew;
    }

    /** Crews a vehicle that crews itself, once each time it spawns or comes back. Runs on the vehicle's server tick. */
    public static void tick(EntityNPCInterface vehicle)
    {
        if (vehicle.tickCount % AUTO_INTERVAL != 0 || !(vehicle.level() instanceof ServerLevel level) || vehicle.isKilled() || !vehicle.isAlive())
            return;
        NpcCrewSettings settings = NpcCrewSettings.of(vehicle);
        NpcCrewHolder holder = (NpcCrewHolder) vehicle;
        if (!settings.isAutoCrew() || vehicle.getUUID().equals(holder.wolffsmodnpcsCrewedAs()) || seats(vehicle).isEmpty()
            || !settings.namesAnyone(CrewHold.seats(vehicle), CrewHold.defaultSource(vehicle)))
            return;
        holder.wolffsmodnpcsCrewedAs(vehicle.getUUID());
        fill(level, vehicle, recruiter(settings));
    }

    /** @return the recruiter that makes crew from the vehicle's own settings, and soldiers of its hold's bot type for hold seats left unchosen */
    public static Recruiter recruiter(NpcCrewSettings settings)
    {
        return (level, vehicle, seat) -> recruit(level, vehicle,
            settings.source(seat.index(), seat.post(), seat.post() == CrewPost.HOLD ? CrewHold.defaultSource(vehicle) : CrewSource.NONE));
    }

    /** Makes a crew member from a source beside the vehicle, of the vehicle's faction and staying dead once killed. */
    public static Optional<EntityNPCInterface> recruit(ServerLevel level, EntityNPCInterface vehicle, CrewSource source)
    {
        EntityNPCInterface npc = switch (source.kind())
        {
            case NONE -> null;
            case CLONE -> fromClone(level, vehicle.position(), source);
            case CLASS -> fromClass(level, vehicle.position(), source);
        };
        if (npc == null)
            return Optional.empty();
        npc.setFaction(vehicle.faction.id);
        npc.stats.spawnCycle = STAYS_DEAD;
        npc.ais.returnToStart = false;
        npc.ais.setMovingType(STANDING);
        npc.ais.setStartPos(vehicle.blockPosition());
        npc.updateClient = true;
        npc.updateAI = true;
        return Optional.of(npc);
    }

    @Nullable
    private static EntityNPCInterface fromClone(ServerLevel level, Vec3 position, CrewSource source)
    {
        if (!source.names())
            return null;
        try
        {
            IEntity<?> spawned = NpcAPI.Instance().getClones().spawn(position.x, position.y, position.z, source.cloneTab(), source.cloneName(), NpcAPI.Instance().getIWorld(level));
            if (spawned != null && spawned.getMCEntity() instanceof EntityNPCInterface npc)
                return npc;
            if (spawned != null)
                spawned.getMCEntity().discard();
        }
        // Custom NPCs throws for a clone that does not exist.
        catch (RuntimeException e)
        {
            NpcsMod.log.warn("Cannot spawn clone {} of tab {} as vehicle crew: {}", source.cloneName(), source.cloneTab(), e.getMessage());
        }
        return null;
    }

    @Nullable
    private static EntityNPCInterface fromClass(ServerLevel level, Vec3 position, CrewSource source)
    {
        var available = source.classes().stream().filter(name -> FlanSoldierSelection.resolve(source.team(), name).isPresent()).toList();
        String playerClass = source.chooseClass(available, level.random);
        FlanSoldierSelection selection = FlanSoldierSelection.resolve(source.team(), playerClass).orElse(null);
        if (selection == null)
        {
            NpcsMod.log.warn("Cannot crew a vehicle with unknown class {} of team {}", source.playerClass(), source.team());
            return null;
        }
        selection = source.dress(selection.withSkin(source.chooseSkin(selection.playerClass().getSkinOverrideVariants().size(), level.random)), level.random);
        EntityCustomNpc npc = new EntityCustomNpc(CustomEntities.entityCustomNpc, level);
        NpcPresentation.of(npc).setBloodEffects(true);
        npc.moveTo(position.x, position.y, position.z, 0F, 0F);
        selection = FlanSoldierLoadout.apply(npc, selection);
        NpcSpecies.fillStatistics(npc);
        // Only clients know the class skin and whether it needs the 64x32 model, so each client puts it on.
        if (selection.wearsClassSkin())
        {
            selection.write(npc.modelData.extra);
            NpcSkins.markClassSkin(npc);
        }
        NpcDisplayNames.bindName(npc.display, selection.playerClass());
        level.addFreshEntity(npc);
        npc.setHealth(npc.getMaxHealth());
        return npc;
    }

    // The vehicle's end

    /**
     * Gets the crew out of a crippled aircraft going down, while there is still height to jump, when its settings have the
     * crew bail out of a vehicle that is destroyed. Those who stay ride it in.
     */
    public static void abandonFalling(EntityNPCInterface vehicle)
    {
        if (vehicle.level().isClientSide || NpcCrewSettings.of(vehicle).getDestroyed() != NpcCrewSettings.Destroyed.BAIL_OUT)
            return;
        crew(vehicle).stream().filter(member -> member.isAlive() && !member.isKilled()).forEach(member -> bailOut(vehicle, member, false));
    }

    /**
     * Drops the crew who carry a parachute or wear a jetpack out of an aircraft too badly damaged to be brought home, while it still flies:
     * they jump at once rather than riding a lost aircraft down. Those without a parachute stay aboard, as they have nothing
     * to jump with; they leave with everyone else once it is actually going down.
     */
    public static void abandonFailing(EntityNPCInterface vehicle)
    {
        if (vehicle.level().isClientSide || NpcCrewSettings.of(vehicle).getDestroyed() != NpcCrewSettings.Destroyed.BAIL_OUT)
            return;
        crew(vehicle).stream().filter(member -> member.isAlive() && !member.isKilled() && (NpcParachutes.carries(member) || NpcJetpacks.landsSafely(member))).forEach(member -> bailOut(vehicle, member, false));
    }

    /** Deals with the crew of a vehicle that has just been destroyed, as its settings say. Runs as it dies. */
    public static void destroyed(EntityNPCInterface vehicle)
    {
        ((NpcCrewHolder) vehicle).wolffsmodnpcsCrewedAs(null);
        // Nobody rides on in a wreck, which may stay where it fell.
        vehicle.getPassengers().stream().filter(Player.class::isInstance).toList().forEach(Entity::stopRiding);
        List<EntityNPCInterface> crew = crew(vehicle);
        if (crew.isEmpty())
            return;
        switch (NpcCrewSettings.of(vehicle).getDestroyed())
        {
            case BAIL_OUT -> crew.forEach(member -> bailOut(vehicle, member, false));
            case DIE -> crew.forEach(LivingEntity::kill);
            case VANISH -> crew.forEach(EntityNPCInterface::delete);
        }
    }

    /**
     * Kills everyone seated inside a part of the vehicle that has just been destroyed, the driver included: those in a
     * turret die with it, as in a Flan's driveable.
     */
    public static void partDestroyed(EntityNPCInterface vehicle, String part)
    {
        if (vehicle.level().isClientSide)
            return;
        List<Entity> inside = seating(vehicle).entrySet().stream().filter(entry -> FlansDriveables.diesWithPart(entry.getValue(), part)).map(Map.Entry::getKey).toList();
        for (Entity rider : inside)
        {
            // Crew may be shielded by their vehicle, which only a kill gets past.
            if (rider instanceof EntityNPCInterface member && seat(member) >= 0)
                member.kill();
            else
            {
                rider.stopRiding();
                rider.hurt(rider.damageSources().generic(), Float.MAX_VALUE);
            }
        }
    }

    /**
     * Gets riders out of seats whose part is destroyed, as a Flan's driveable throws them out: crew bail out, anyone else
     * just gets off. A gunner keeps a passenger gun when the server lets guns in destroyed parts work.
     */
    public static void leaveDestroyedSeats(EntityNPCInterface vehicle)
    {
        if (vehicle.level().isClientSide)
            return;
        List<Entity> leaving = seating(vehicle).entrySet().stream().filter(entry -> seatDestroyed(vehicle, entry.getValue()) && !keepsGun(entry.getValue())).map(Map.Entry::getKey)
            .toList();
        for (Entity rider : leaving)
        {
            if (rider instanceof EntityNPCInterface member && seat(member) >= 0)
                bailOut(vehicle, member);
            else
                rider.stopRiding();
        }
    }

    /** @return whether the part the seat sits in is destroyed, so that nobody may take the seat; either side */
    public static boolean seatDestroyed(EntityNPCInterface vehicle, WeaponMount mount)
    {
        return NpcVehicleState.of(vehicle).getParts().body().flatMap(body -> body.getPart(mount.part())).map(part -> part.enabled() && part.destroyed()).orElse(false);
    }

    /** @return whether the one sitting behind the seat's gun may use it: its part stands, or the server lets guns in destroyed parts work */
    public static boolean gunUsable(EntityNPCInterface vehicle, WeaponMount mount)
    {
        return !seatDestroyed(vehicle, mount) || keepsGun(mount);
    }

    /** Whether an occupant stays behind the seat's passenger gun though the seat's part is destroyed. */
    private static boolean keepsGun(WeaponMount mount)
    {
        return !mount.driver() && mount.gun().isPresent() && FlansDriveables.gunsInDestroyedPartsWork();
    }

    /** @return whether a seat may be newly taken: it exists and its part is not destroyed */
    private static boolean seatOpen(EntityNPCInterface vehicle, int seat)
    {
        WeaponMount mount = mount(NpcVehicleState.of(vehicle).crewSeats(vehicle), seat);
        return mount != null && !seatDestroyed(vehicle, mount);
    }

    /** Takes the crew of a vehicle that is deleted, rather than killed, with it. */
    public static void deleted(EntityNPCInterface vehicle)
    {
        if (!vehicle.level().isClientSide)
            crew(vehicle).stream().filter(member -> !member.isRemoved()).forEach(EntityNPCInterface::delete);
    }

    /**
     * Gets a crew member out beside the vehicle, on the side its seat is, or at the deployment point from a seat of the troop
     * hold, or by parachute from an aircraft in the air: one it carries, else the first the content packs load; without any,
     * it floats down.
     */
    static void bailOut(EntityNPCInterface vehicle, EntityNPCInterface crew)
    {
        bailOut(vehicle, crew, true);
    }

    /** Emergency exits use carried parachutes only; planned exits retain their existing fallback equipment. */
    private static void bailOut(EntityNPCInterface vehicle, EntityNPCInterface crew, boolean fallback)
    {
        NpcVehicleState state = NpcVehicleState.of(vehicle);
        Vec3 seat = seatOf(vehicle, crew).flatMap(mount -> state.seatOffset(vehicle, mount)).orElse(Vec3.ZERO);
        // Soldiers in the hold get out by its ramp or doors rather than over the side.
        Vec3 ramp = inHold(vehicle, crew) ? CrewHold.deploymentPoint(vehicle).orElse(null) : null;
        crew.stopRiding();
        ((NpcCrewHolder) crew).wolffsmodnpcsCrewSeat(NO_SEAT);
        Vec3 side = new Vec3(seat.x, 0D, seat.z);
        if (side.lengthSqr() < 1.0E-4D)
            side = Vec3.directionFromRotation(0F, state.getHullYaw() + 90F);
        Vec3 spot = ramp == null ? vehicle.position().add(side.normalize().scale(state.reach(vehicle) + BAIL_OUT_MARGIN)) : ramp;
        double ground = vehicle.level().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(spot.x), Mth.floor(spot.z));
        boolean jump = vehicle.getY() - ground > JUMP_HEIGHT;
        double jumpHeight = ramp == null ? vehicle.getY() + seat.y : ramp.y;
        crew.teleportTo(spot.x, jump ? jumpHeight : Math.max(ground, vehicle.getY()), spot.z);
        if (jump && !NpcJetpacks.landsSafely(crew) && !NpcParachutes.open(crew) && fallback && !FlansEquipment.deployParachute(crew))
            crew.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, FALL_TICKS));
        crew.ais.setStartPos(BlockPos.containing(spot.x, ground, spot.z));
    }
}
