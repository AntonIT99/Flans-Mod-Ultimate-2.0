package com.wolffsmod.npcs.drivers;

import com.flansmodultimate.api.content.IContentType;
import com.flansmodultimate.api.driveables.*;
import com.flansmodultimate.api.entity.FlansEntityTypes;
import com.flansmodultimate.api.equipment.FlansEquipment;
import com.flansmodultimate.api.teams.FlansTeams;
import com.flansmodultimate.api.teams.ITeam;
import com.wolffsmod.npcs.NpcsMod;
import com.wolffsmod.npcs.combat.NpcEquipment;
import com.wolffsmod.npcs.combat.NpcWeaponOptions.Feature;
import com.wolffsmod.npcs.crew.NpcCrew;
import com.wolffsmod.npcs.services.NpcServices;
import com.wolffsmod.npcs.sim.*;
import com.wolffsmod.npcs.sim.NpcTuning.Claim;
import com.wolffsmod.npcs.sim.NpcTuning.Value;
import com.wolffsmod.npcs.teams.BotDriveables;
import com.wolffsmod.npcs.teams.SquadTransports;
import com.wolffsmod.npcs.teams.BotTag;
import com.wolffsmod.npcs.teams.EvilMachines;
import com.wolffsmod.npcs.teams.FactionRelations;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import noppes.npcs.entity.EntityNPCInterface;
import org.jetbrains.annotations.Nullable;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import java.util.*;

/**
 * NPCs that drive Flan's driveables, a switch of each NPC. Such an NPC walks to the free driver seat of a vehicle, mecha
 * or aircraft nearby that no enemy of it rides, gets in, and drives or flies it wherever it would otherwise walk. It
 * fights with the driveable's weapons rather than its own, and gets out again when its switch is turned off or the
 * driveable stays stuck, by parachute from high in the air, as it does from an aircraft about to be lost, which its gunners
 * and passengers leave with it. Aircraft that
 * fly freely in six degrees and ships built on planes are left to players. An NPC drawn as a Flan model is a vehicle itself
 * and drives no other, and a crew member keeps its seat. Server thread.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class NpcDrivers
{
    /** Ticks between searches for a driveable to board. */
    static final int SEARCH_INTERVAL = 20;
    /** Ticks an NPC that got out waits before it boards again. */
    private static final int BOARD_COOLDOWN = 100;
    /** Ticks an NPC leaves a driveable alone that it could not reach or gave up on. */
    private static final int REFUSAL_TICKS = 1200;
    /** Blocks around a driveable within which its seats are looked for. */
    private static final double SEAT_SEARCH = 8D;
    /** Blocks from a driveable's body, or from its driver seat, within which an NPC gets in. */
    private static final double BODY_REACH = 1.5D;
    private static final double SEAT_REACH = 2.5D;
    /** Blocks above the ground from which an NPC getting out opens a parachute, and ticks it floats down without one. */
    private static final double JUMP_HEIGHT = 4D;
    private static final int FALL_TICKS = 30 * 20;
    /** Share of its hit points under which a driveable is about to be lost: none boards it, and an aircraft's crew bail out. */
    public static final double BAIL_OUT_HEALTH = 0.2D;
    /** Speed under which a driveable on the ground has stopped, in blocks a tick. */
    private static final double STOPPED = 0.05D;
    /**
     * Widest path, in blocks, searched for a ground vehicle or mecha: as wide as most tanks, so that their path does not
     * lead them through gaps their hull cannot pass. A wider one costs too much to search.
     */
    private static final int MAX_PATH_WIDTH = 5;
    /** Widest path searched for a ship, whose long searches over open water a wider one makes too costly, and highest path searched for any driveable. */
    private static final int MAX_PATH_SIZE = 3;

    private static final Map<Level, SeatReservations> RESERVATIONS = new WeakHashMap<>();

    /** Blocks wide and high a path has to be to take a driveable along it. */
    public record PathSize(int width, int height)
    {}

    /**
     * Lets NPCs following a player board the troop hold of a driveable that player drives with the recall key, and NPCs told
     * to spare a driveable's ammunition fire its weapons without using it up, empty ones included. While the mod loads.
     */
    public static void register()
    {
        FlansDriveables.addTroopBoardingRule(DriveableCrew::boardsHold);
        FlansDriveables.addIssuedAmmunitionRule(user -> user instanceof EntityNPCInterface npc && NpcEquipment.enabled(npc, Feature.SPARE_VEHICLE_AMMO));
    }

    public static boolean enabled(EntityNPCInterface npc)
    {
        return NpcEquipment.enabled(npc, Feature.DRIVE_DRIVEABLES) || NpcServices.driving(npc);
    }

    /** Whether the NPC operates a real driveable's controls, rather than riding as crew. Server thread. */
    public static boolean isDriver(EntityNPCInterface npc)
    {
        return drivenSeat(npc).filter(seat -> BotDriveables.mayUse(npc, seat)).isPresent() && enabled(npc);
    }

    /**
     * Whether the NPC is at the wheel of a driveable that takes it on its own errands, as its legs would on foot: wandering,
     * back into its range, and back to its post after a fight. A vehicle, a mecha and a ship do; an aircraft is flown by
     * its pilot's own patrol. Server thread.
     */
    public static boolean drivesErrands(EntityNPCInterface npc)
    {
        return !npc.level().isClientSide && isDriver(npc) && drivenSeat(npc).filter(seat -> !aircraft(seat)).isPresent();
    }

    private static SeatReservations reservations(EntityNPCInterface npc)
    {
        return RESERVATIONS.computeIfAbsent(npc.level(), ignored -> new SeatReservations());
    }

    static boolean available(EntityNPCInterface npc, Entity seat)
    {
        return reservations(npc).available(seat.getUUID(), npc.getUUID(), npc.level().getGameTime());
    }

    @SuppressWarnings("BooleanMethodIsAlwaysInverted") // A successful reservation is the natural contract.
    static boolean reserve(EntityNPCInterface npc, Entity seat)
    {
        return reservations(npc).reserve(seat.getUUID(), npc.getUUID(), npc.level().getGameTime());
    }

    static void releaseReservation(EntityNPCInterface npc)
    {
        reservations(npc).release(npc.getUUID());
    }

    /** The seat occupied or reserved by this NPC, for squad recruitment. Server thread. */
    public static Optional<ISeat> assignedSeat(EntityNPCInterface npc)
    {
        Entity seat = npc.getVehicle();
        if (seat == null && npc.level() instanceof ServerLevel level)
            seat = reservations(npc).seatOf(npc.getUUID(), level.getGameTime()).map(level::getEntity).orElse(null);
        return seat instanceof ISeat found ? Optional.of(found) : Optional.empty();
    }

    /** Orders a soldier into an eligible crew seat, respecting ownership and battle switches. Server thread. */
    public static boolean boardOnOrder(EntityNPCInterface npc, Entity seat)
    {
        return mayBoard(npc) && seat instanceof ISeat candidate && DriveableCrew.crewable(npc, candidate, npc.level().getGameTime()) && board(npc, seat);
    }

    /** Whether a squad may use this physical vehicle under its configured ownership and lock policy. */
    public static boolean transportPermitted(EntityNPCInterface npc, Entity vehicle)
    {
        return enabled(npc) && permitted(npc, vehicle) && BotDriveables.allowedPassenger(npc);
    }

    /** Renews a passenger or troop hold seat lease for a squad pickup, shared with ordinary automatic boarding. */
    public static boolean reserveTransportSeat(EntityNPCInterface npc, Entity entity)
    {
        return !npc.level().isClientSide && npc.isAlive() && !npc.isKilled() && !npc.isPassenger() && entity instanceof ISeat seat && !seat.isDriverSeat()
            && (seat.isTroopHold() || seat.getGunType().isEmpty()) && seat.getRiddenByEntity() == null && seat.getDriveable() != null && transportPermitted(npc, seat.getDriveable()) && reserve(npc, entity);
    }

    /** Releases a pickup lease without affecting the soldier's identity or inventory. */
    public static void releaseTransportSeat(EntityNPCInterface npc)
    {
        releaseReservation(npc);
    }

    /** Boards a reserved passenger seat once the squad controller has brought the soldier to the hull. */
    public static boolean boardTransport(EntityNPCInterface npc, Entity entity)
    {
        return reserveTransportSeat(npc, entity) && board(npc, entity);
    }

    /** Puts an NPC straight at the wheel of a ground vehicle that is its own, wherever it stands. @return whether it sits there. Server thread. */
    public static boolean takeWheel(EntityNPCInterface npc, Entity driveable)
    {
        Entity wheel = seatsOf(driveable).stream().filter(entity -> entity instanceof ISeat seat && seat.isDriverSeat() && seat.getRiddenByEntity() == null && drivable(seat)).findFirst().orElse(null);
        npc.stopRiding();
        return wheel != null && board(npc, wheel);
    }

    /** Gets a soldier out and prevents immediate automatic reboarding. Server thread. */
    public static void disembark(EntityNPCInterface npc)
    {
        leave(npc, true);
    }

    /** Whether the NPC may board a driveable now: its switch is on, it is alive and on foot, and it is a soldier rather than a vehicle or crew. */
    static boolean mayBoard(EntityNPCInterface npc)
    {
        return !npc.level().isClientSide && npc.isAlive() && !npc.isKilled() && !npc.isPassenger() && enabled(npc) && NpcModels.flan(npc) == null && NpcCrew.seat(npc) < 0
            && !SquadTransports.manages(npc) && !NpcServices.chauffeur(npc);
    }

    /** @return the driver seat of a driveable NPCs drive that the NPC sits in */
    static Optional<ISeat> drivenSeat(EntityNPCInterface npc)
    {
        return npc.getVehicle() instanceof ISeat seat && seat.isDriverSeat() && seat.getDriveable() != null && drivable(seat) ? Optional.of(seat) : Optional.empty();
    }

    /**
     * @return how wide and high the path of an NPC at the wheel of a vehicle or mecha has to be for the driveable to fit
     *         along it; empty while the NPC walks, crews or flies
     */
    public static Optional<PathSize> pathSize(Mob mob)
    {
        if (!(mob instanceof EntityNPCInterface npc) || npc.level().isClientSide || !enabled(npc))
            return Optional.empty();
        return drivenSeat(npc).filter(seat -> !aircraft(seat)).map(seat ->
        {
            Entity driveable = seat.getDriveable();
            boolean ship = seat.getDriveableType().map(IDriveableType::isShip).orElse(false);
            return new PathSize(pathWidth(hullWidth(driveable), ship), pathSize(driveable.getBbHeight()));
        });
    }

    /**
     * @return the definition of the ground vehicle the NPC sits at the wheel of, whose engine and running gear decide what
     *         grades and soft ground cost its path; empty while it walks or crews, and for a ship, an aircraft or a mecha
     */
    public static Optional<IContentType> drivenGroundVehicle(EntityNPCInterface npc)
    {
        if (npc.level().isClientSide || !enabled(npc))
            return Optional.empty();
        return drivenSeat(npc).flatMap(ISeat::getDriveableType).filter(type -> type.getDriveableKind() == DriveableKind.VEHICLE && !type.isShip()).map(IContentType.class::cast);
    }

    /**
     * @return blocks across the driveable's hull from side to side, so that a jeep or a light tank is pathed through
     *         streets a heavy tank does not fit; its entity box, which is as wide as the hull is long, where its definition
     *         has no hull shapes
     */
    static double hullWidth(Entity driveable)
    {
        return FlansEntityTypes.getDriveableType(driveable).flatMap(FlansEntityTypes::getHullFootprint).map(HullFootprint::width).orElse((double) driveable.getBbWidth());
    }

    /** @return blocks of path that a driveable so many blocks high needs, counted as vanilla does for a mob, within the bounds searched */
    static int pathSize(double size)
    {
        return Mth.clamp(Mth.floor(size + 1D), 1, MAX_PATH_SIZE);
    }

    /** @return blocks of path that a driveable so many blocks across needs, counted as vanilla does for a mob, within the bounds searched */
    static int pathWidth(double size, boolean ship)
    {
        return Mth.clamp(Mth.floor(size + 1D), 1, ship ? MAX_PATH_SIZE : MAX_PATH_WIDTH);
    }

    /**
     * Whether the NPC leaves its own weapons be because it drives or mans a seat gun: the driveable's weapons are what it
     * fights with.
     */
    public static boolean holdsFire(Entity entity)
    {
        return entity instanceof EntityNPCInterface npc && !npc.level().isClientSide
            && (npc.getVehicle() instanceof IEmplacement || enabled(npc) && drivenSeat(npc).isPresent() || DriveableCrew.mansGun(npc));
    }

    /**
     * Whether the NPC rides a mount that keeps its rider on its feet, such as a deployed gun. Custom NPCs otherwise seats
     * every rider: it shrinks the box to 77% and draws the body half a block lower, below where a player operator stands.
     */
    public static boolean standsWhileRiding(EntityNPCInterface npc)
    {
        Entity vehicle = npc.getVehicle();
        return vehicle != null && !vehicle.shouldRiderSit() && npc.currentAnimation != noppes.npcs.api.constants.AnimationType.SIT && !npc.isSleeping();
    }

    /** Drives for an NPC at the wheel, or gets it out once its switch is turned off. Runs on the NPC's server tick. */
    public static void tick(EntityNPCInterface npc)
    {
        NpcDriver driver = NpcDriver.of(npc);
        ISeat seat = drivenSeat(npc).orElse(null);
        Entity driveable = seat == null ? null : seat.getDriveable();
        ISeat crewed = seat == null ? DriveableCrew.crewSeat(npc).orElse(null) : null;
        if (crewed != null && crewed.getDriveable() != null && npc.isAlive() && !npc.isKilled())
            crew(npc, crewed, crewed.getDriveable(), driver);
        else if (seat == null || driveable == null || !npc.isAlive() || npc.isKilled())
            stopped(npc, driver);
        else if (!enabled(npc) || !BotDriveables.mayUse(npc, seat))
            switchedOff(npc, seat, driveable, driver);
        else if (!operate(npc, seat, driveable, driver))
            leave(npc, true);
    }

    /** Crews a seat that is no driver's: gets out once the switch is off or the NPC has no reason left to stay aboard. */
    private static void crew(EntityNPCInterface npc, ISeat seat, Entity driveable, NpcDriver driver)
    {
        if (!enabled(npc) || !DriveableCrew.tick(npc, seat, driveable, driver))
        {
            seat.setAutomatedTriggers(false, false);
            leave(npc, false);
        }
    }

    /** Forgets driving once the NPC no longer sits at the controls; thrown out of an aircraft that broke up, it opens its parachute. */
    private static void stopped(EntityNPCInterface npc, NpcDriver driver)
    {
        if (!driver.isDriving())
            return;
        if (npc.isAlive() && !npc.isPassenger())
            descend(npc);
        driver.stopDriving();
        driver.setBoardAfter(npc.level().getGameTime() + BOARD_COOLDOWN);
    }

    /** It gets out of a driveable it got into by itself; one it was put in, it only stops driving. */
    private static void switchedOff(EntityNPCInterface npc, ISeat seat, Entity driveable, NpcDriver driver)
    {
        if (driveable.getUUID().equals(driver.getBoarded()))
            leave(npc, false);
        else if (driver.isDriving())
            release(seat, driver);
    }

    /**
     * Drives or flies for one tick.
     *
     * @return whether the NPC keeps the driveable: false once it gives it up, stuck, or bails out of an aircraft about to be
     *         lost while there is height to open a parachute
     */
    private static boolean operate(EntityNPCInterface npc, ISeat seat, Entity driveable, NpcDriver driver)
    {
        Optional<Vec3> heading = seat.getDriveDirection();
        IDriveableType type = seat.getDriveableType().orElse(null);
        if (heading.isEmpty() || type == null)
            return true;
        // One whose tank has run dry is given up once it stands on the ground; an aircraft glides in to land first.
        if (dry(driveable) && FlansEntityTypes.isGrounded(driveable))
            return false;
        if (type.getDriveableKind() != DriveableKind.PLANE)
            return driver.drive(npc, seat, driveable, heading.get(), type.getDriveableKind() == DriveableKind.MECHA, type.isTracked());
        boolean bailOut = failing(driveable) && height(npc) > JUMP_HEIGHT;
        // An aircraft brought down short of fuel is left where it came to a stop.
        boolean stranded = shortOfFuel(npc, driveable) && FlansEntityTypes.isGrounded(driveable) && driveable.getDeltaMovement().horizontalDistance() < STOPPED;
        return !bailOut && !stranded && driver.fly(npc, seat, driveable, FlansEntityTypes.getAircraftMode(driveable).orElse(AircraftMode.FIXED_WING));
    }

    private static void release(ISeat seat, NpcDriver driver)
    {
        seat.setAutomatedDriving(EnumSet.noneOf(DriveControl.class));
        seat.setAutomatedTriggers(false, false);
        driver.stopDriving();
    }

    /** Releases a player's requested seat, moving to a free gunner, passenger or else troop hold seat, or safely dismounting. Server thread. */
    static boolean yieldSeat(EntityNPCInterface npc)
    {
        if (!(npc.getVehicle() instanceof ISeat current) || current.getDriveable() == null)
            return false;
        Entity driveable = current.getDriveable();
        NpcDriver driver = NpcDriver.of(npc);
        release(current, driver);
        List<Entity> alternatives = seatsOf(driveable).stream()
            .filter(entity -> entity.isAlive() && entity != npc.getVehicle() && entity instanceof ISeat seat && !seat.isDriverSeat() && seat.getRiddenByEntity() == null)
            .sorted(Comparator.comparingInt(entity -> DriveableCrew.seatOrder((ISeat) entity))).toList();
        npc.stopRiding();
        boolean reseated = alternatives.stream().anyMatch(entity -> npc.startRiding(entity, true));
        long now = npc.level().getGameTime();
        driver.refuse(driveable.getUUID(), now + REFUSAL_TICKS);
        driver.setBoardAfter(now + BOARD_COOLDOWN);
        driver.setBoarded(reseated ? driveable.getUUID() : null);
        if (!reseated)
            descend(npc);
        return true;
    }

    /**
     * Gets the NPC out of the driveable it drives; the driveable lets go of the controls once its driver is gone.
     *
     * @param gaveUp
     *            whether it gives the driveable up, which it then leaves alone for a while
     */
    private static void leave(EntityNPCInterface npc, boolean gaveUp)
    {
        NpcDriver driver = NpcDriver.of(npc);
        long now = npc.level().getGameTime();
        Entity driveable = npc.getVehicle() instanceof ISeat seat ? seat.getDriveable() : null;
        if (gaveUp && driveable != null)
            driver.refuse(driveable.getUUID(), now + REFUSAL_TICKS);
        if (driveable != null)
            note(npc, gaveUp ? "gives up" : "gets out of", driveable);
        releaseReservation(npc);
        npc.stopRiding();
        descend(npc);
        driver.stopDriving();
        driver.setBoarded(null);
        driver.setBoardAfter(now + BOARD_COOLDOWN);
    }

    /** Opens a parachute over an NPC that got out high above the ground, its own first; without a parachute tool, it floats down. A jetpack does without. */
    private static void descend(EntityNPCInterface npc)
    {
        if (height(npc) > JUMP_HEIGHT && !NpcJetpacks.landsSafely(npc) && !NpcParachutes.open(npc) && !FlansEquipment.deployParachute(npc))
            npc.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, FALL_TICKS));
    }

    /** @return blocks the entity is above the ground under it */
    static double height(Entity entity)
    {
        return entity.getY() - entity.level().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, entity.getBlockX(), entity.getBlockZ());
    }

    /** Whether a driveable needs fuel and has too little left for the NPC to fly on. */
    private static boolean shortOfFuel(EntityNPCInterface npc, Entity driveable)
    {
        return NpcPilot.Settings.of(npc).shortOfFuel(FlansEntityTypes.getFuelShare(driveable).orElse(1D));
    }

    /** Whether a driveable needs fuel and its tank has run dry. */
    private static boolean dry(Entity driveable)
    {
        return FlansEntityTypes.getFuelShare(driveable).orElse(1D) <= 0D;
    }

    /** Whether a driveable has so few hit points left that it is about to be lost. */
    static boolean failing(Entity driveable)
    {
        // An aircraft that has lost a wing, its tail or its rotor is lost however many hit points it has left.
        return FlansEntityTypes.getHealthShare(driveable).orElse(1D) < BAIL_OUT_HEALTH || FlansAircraftCrashes.crashMode(driveable).map(CrashMode::falling).orElse(false);
    }

    /**
     * @return whether whoever rides the seat gets out now: an aircraft about to be lost, with height left under it to open a
     *         parachute. Its pilot leaves by the same rule, so that a crippled aircraft is emptied while there is still time
     *         rather than carrying its gunners and passengers into the crash.
     */
    static boolean abandons(EntityNPCInterface npc, ISeat seat, Entity driveable)
    {
        return seat.getDriveableType().map(type -> type.getDriveableKind() == DriveableKind.PLANE).orElse(false) && failing(driveable) && height(npc) > JUMP_HEIGHT;
    }

    // Boarding

    /**
     * @return the seat, within the NPC's boarding range, it gets into: for an NPC that follows a player, a seat of the
     *         driveable its owner rides first; bots next prefer compatible crew seats. Otherwise it takes the nearest
     *         available driver seat, or a gun seat of one an ally drives
     */
    static Optional<Entity> findSeat(EntityNPCInterface npc)
    {
        long now = npc.level().getGameTime();
        double range = NpcTuning.of(npc).get(Value.BOARD_RANGE);
        if (npc.getOwner() != null)
        {
            Optional<Entity> owners = DriveableCrew.findSeat(npc, range, now);
            // A hired soldier goes where its player goes: it takes no vehicle of its own, such as one lent to somebody else.
            if (owners.isPresent() || NpcServices.hired(npc))
                return owners;
        }
        if (BotTag.isBot(npc))
        {
            Optional<Entity> crew = DriveableCrew.findSeat(npc, range, now);
            if (crew.isPresent())
                return crew;
        }
        Optional<Entity> wheel = npc.level()
            .getEntities(npc, npc.getBoundingBox().inflate(range), entity -> entity instanceof ISeat seat && boardable(npc, seat, now) && BotDriveables.mayRecruit(npc, seat) && available(npc, entity))
            .stream().min(Comparator.comparingDouble(npc::distanceToSqr));
        return wheel.isPresent() || npc.getOwner() != null ? wheel : DriveableCrew.findSeat(npc, range, now);
    }

    /** Whether the NPC may get into the seat, at the wheel or as crew. */
    static boolean mayTakeSeat(EntityNPCInterface npc, ISeat seat, long now)
    {
        return BotDriveables.mayRecruit(npc, seat) && (boardable(npc, seat, now) || DriveableCrew.crewable(npc, seat, now));
    }

    /**
     * Whether the NPC may take the seat: the free driver seat of a driveable NPCs drive, that is neither a wreck nor about
     * to be lost, that has fuel when it needs some, enough to fly on for an aircraft, that its choice of driveables allows, that it did not give up on,
     * that no enemy of it rides and that no service lent to somebody else.
     */
    static boolean boardable(EntityNPCInterface npc, ISeat seat, long now)
    {
        Entity driveable = seat.getDriveable();
        return seat.isDriverSeat() && seat.getRiddenByEntity() == null && driveable != null && driveable.isAlive() && !FlansEntityTypes.isWreck(driveable) && drivable(seat) && !dry(driveable)
            && !(aircraft(seat) && shortOfFuel(npc, driveable)) && permitted(npc, driveable) && BotDriveables.mayUse(npc, seat) && !NpcDriver.of(npc).refuses(driveable.getUUID(), now)
            && !NpcServices.lentToOthers(npc, driveable);
    }

    static boolean permitted(EntityNPCInterface npc, Entity driveable)
    {
        return !failing(driveable) && mayTake(npc, driveable) && noEnemyAboard(npc, driveable);
    }

    /** Whether the NPC may take the driveable by who owns it and whether it is locked, as its choice of driveables says. */
    private static boolean mayTake(EntityNPCInterface npc, Entity driveable)
    {
        Optional<UUID> owner = FlansEntityTypes.getOwner(driveable);
        return mayTake(NpcTuning.of(npc).claim(), FlansEntityTypes.isLocked(driveable), owner.isPresent(), owner.map(id -> ownerAllows(npc, id)).orElse(false));
    }

    /**
     * The rule alone: a driveable locked with a key is never taken; otherwise it is taken as the choice says, from what is
     * known of its owner.
     *
     * @param owned
     *            whether a player owns it
     * @param ownerAllows
     *            whether its owner is about and no enemy of the NPC
     */
    static boolean mayTake(Claim claim, boolean locked, boolean owned, boolean ownerAllows)
    {
        if (locked)
            return false;
        return switch (claim)
        {
            case ANY -> true;
            case UNOWNED -> !owned;
            case ALLIED -> !owned || ownerAllows;
        };
    }

    /**
     * Whether the player who owns a driveable lets the NPC have it: they are about and no enemy of it. An owner on its side
     * always does, and so does one its faction is merely neutral to, who placed it where the NPC stands. A battle bot fights
     * for its team alone, so a player on no team, such as whoever set the battle up, is no enemy of it whatever its faction
     * thinks of them. An owner who is not about cannot be asked: their driveable is left alone.
     */
    private static boolean ownerAllows(EntityNPCInterface npc, UUID owner)
    {
        Player player = npc.level().getPlayerByUUID(owner);
        if (player == null)
            return false;
        if (ally(npc, player) || BotTag.isBot(npc) && FlansTeams.getTeam(player).isEmpty())
            return true;
        return !hostile(npc, player);
    }

    /**
     * Whether another entity is on the NPC's side: the player it follows, one on its Teams team or one its faction is
     * friendly to, or an NPC of its faction, of a faction allied with it, or of its Teams team.
     */
    public static boolean ally(EntityNPCInterface npc, Entity other)
    {
        if (other == npc.getOwner())
            return true;
        Optional<ITeam> team = FlansTeams.getTeam(other);
        Optional<ITeam> own = FlansTeams.getTeam(npc);
        if (team.isPresent() && own.isPresent())
            return FlansTeams.getRunningRound().map(round -> round.getRound().areTeamsAllied(own.get(), team.get())).orElse(own.equals(team));
        if (other instanceof Player player)
            return npc.faction.isFriendlyToPlayer(player);
        return other instanceof EntityNPCInterface fellow && (fellow.faction.id == npc.faction.id || FactionRelations.allied(npc.faction, fellow.faction));
    }

    /** @return who sits in the driveable's driver seat, or null */
    @Nullable
    static Entity driverOf(Entity driveable)
    {
        for (Entity entity : seatsOf(driveable))
        {
            if (((ISeat) entity).isDriverSeat())
                return ((ISeat) entity).getRiddenByEntity();
        }
        return null;
    }

    /** @return the seat entities of a driveable */
    private static List<Entity> seatsOf(Entity driveable)
    {
        return driveable.level().getEntities(driveable, driveable.getBoundingBox().inflate(SEAT_SEARCH), candidate -> candidate instanceof ISeat seat && seat.getDriveable() == driveable);
    }

    /** Whether the NPC is close enough to the seat's driveable to get in. */
    static boolean withinReach(EntityNPCInterface npc, Entity seat)
    {
        Entity driveable = ((ISeat) seat).getDriveable();
        return npc.distanceTo(seat) <= SEAT_REACH || driveable != null && npc.getBoundingBox().inflate(BODY_REACH).intersects(driveable.getBoundingBox());
    }

    /** Gets the NPC in at the wheel. @return whether it got in */
    static boolean board(EntityNPCInterface npc, Entity seat)
    {
        Entity driveable = ((ISeat) seat).getDriveable();
        if (driveable == null || !npc.startRiding(seat))
            return false;
        releaseReservation(npc);
        NpcDriver.of(npc).setBoarded(driveable.getUUID());
        note(npc, "gets into", driveable);
        return true;
    }

    /** Leaves a driveable alone for a while, one the NPC could not reach or get into. */
    static void refuse(EntityNPCInterface npc, @Nullable Entity seat)
    {
        Entity driveable = seat instanceof ISeat driverSeat ? driverSeat.getDriveable() : null;
        if (driveable == null)
            return;
        NpcDriver.of(npc).refuse(driveable.getUUID(), npc.level().getGameTime() + REFUSAL_TICKS);
        note(npc, "cannot reach", driveable);
    }

    /** Tells the server log what an NPC with the movement debug switch did with a driveable. */
    private static void note(EntityNPCInterface npc, String what, Entity driveable)
    {
        if (NpcEquipment.enabled(npc, Feature.PATH_DEBUG) && NpcsMod.log.isInfoEnabled())
            NpcsMod.log.info("NPC {} id={} {} {} at {}", npc.getName().getString(), npc.getId(), what, driveable.getName().getString(), driveable.blockPosition().toShortString());
    }

    private static boolean aircraft(ISeat seat)
    {
        return seat.getDriveableType().map(type -> type.getDriveableKind() == DriveableKind.PLANE).orElse(false);
    }

    /** Whether NPCs drive the seat's driveable: any but an aircraft that flies freely in six degrees and a ship built on a plane. */
    private static boolean drivable(ISeat seat)
    {
        IDriveableType type = seat.getDriveableType().orElse(null);
        Entity driveable = seat.getDriveable();
        if (type == null || driveable == null)
            return false;
        if (type.getDriveableKind() != DriveableKind.PLANE)
            return true;
        return !type.isShip() && FlansEntityTypes.getAircraftMode(driveable).map(mode -> mode != AircraftMode.SIX_DOF).orElse(false);
    }

    static boolean noEnemyAboard(EntityNPCInterface npc, Entity driveable)
    {
        for (Entity entity : seatsOf(driveable))
        {
            Entity rider = ((ISeat) entity).getRiddenByEntity();
            if (rider != null && hostile(npc, rider))
                return false;
        }
        return true;
    }

    /**
     * Whether the NPC and another entity are enemies, by the NPC's faction or the other NPC's, because it is a monster, or
     * because it is an evil machine or its crew, whom only the aggressive faction sides with.
     */
    public static boolean hostile(EntityNPCInterface npc, Entity other)
    {
        if (FlansTeams.getTeam(npc).isPresent() && FlansTeams.getTeam(other).isPresent())
            return FlansTeams.areEnemies(npc, other);
        Optional<Boolean> evil = EvilMachines.hostile(npc, other);
        if (evil.isPresent())
            return evil.get();
        if (other == npc.getTarget())
            return true;
        if (other instanceof Player player)
            return npc.faction.isAggressiveToPlayer(player);
        if (other instanceof EntityNPCInterface rival)
            return npc.faction.isAggressiveToNpc(rival) || rival.faction.isAggressiveToNpc(npc);
        return other instanceof Enemy;
    }
}
