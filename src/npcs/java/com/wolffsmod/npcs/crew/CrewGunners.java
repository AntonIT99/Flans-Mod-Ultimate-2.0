package com.wolffsmod.npcs.crew;

import com.flansmodultimate.api.content.IContentType;
import com.flansmodultimate.api.driveables.*;
import com.flansmodultimate.api.entity.FlansEntityTypes;
import com.flansmodultimate.api.equipment.FlansEquipment;
import com.flansmodultimate.api.projectiles.*;
import com.wolffsmod.npcs.combat.*;
import com.wolffsmod.npcs.combat.NpcWeaponOptions.Feature;
import com.wolffsmod.npcs.model.FlanModelEntity;
import com.wolffsmod.npcs.sim.*;
import com.wolffsmod.npcs.tactics.NpcVehicleThreats;
import noppes.npcs.ai.selector.NPCAttackSelector;
import noppes.npcs.entity.EntityNPCInterface;
import org.jetbrains.annotations.Nullable;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.*;

/**
 * The seat guns of a vehicle NPC that its crew man, or that aim and fire by themselves in seats nobody sits in, as the
 * vehicle's switches say. While the vehicle fights, each gun picks its own target within its own arc, whatever the turret
 * and the other guns fire at: the nearest enemy of the vehicle it can reach. A gun fires once it has turned onto its
 * target within its limits, the target is within the vehicle's firing range and nothing solid stands in the way. It
 * selects compatible ammunition from the vehicle, then the gunner, then the gun's default, without using any up, and
 * waits out the gun's reload after each item of ammunition, as a crewed driveable's seat gun does. The crew member is the
 * shooter, so its hits are credited to it; an unmanned gun's are credited to the vehicle.
 *
 * <p>
 * A player in a gunner's seat mans its gun instead: it turns, at its own speed and within its limits, toward where they
 * look, and fires along its barrel while they hold the attack button, whether or not the vehicle fights, with the same
 * ammunition and cadence, credited to them. Server thread; one instance per vehicle NPC.
 * </p>
 */
public final class CrewGunners
{
    /** Ticks between checks whether the line of fire of a gun is clear. */
    private static final int SIGHT_INTERVAL = 5;
    /** Ticks between looks for what a gun fires at. */
    private static final int TARGET_INTERVAL = 10;
    /** Most enemies, nearest first, whose line of fire one look for a gun's target checks. */
    private static final int MAX_CANDIDATES = 6;
    /** Degrees a wanted aim may lie beyond the seat's limits and still count as within the gun's arc. */
    private static final float ARC_SLACK = 1F;
    /** Most shots one gun fires in a tick, however short its cadence. */
    private static final int MAX_SHOTS_PER_TICK = 8;
    /** Pause, in ticks, of a gun whose definition states none. */
    private static final double MIN_SHOT_DELAY = 1D;
    /** Ticks between looks at how a gun's round flies, and at what it fires and how it reloads. */
    private static final int BALLISTICS_INTERVAL = 20;
    private static final int SUPPLY_INTERVAL = 20;
    /** Aircraft first for a fighter's guns, then by threat, by what the ammunition is made for, and by distance. */
    private static final Comparator<Candidate> TARGET_ORDER = Comparator.comparingInt(Candidate::air).thenComparingInt(Candidate::threat).thenComparingInt(Candidate::armour)
        .thenComparingDouble(Candidate::distance);

    private final Map<Integer, Gun> guns = new HashMap<>();
    /** The players who hold the trigger of the gun they man. */
    private final Set<UUID> triggers = new HashSet<>();

    /**
     * What the vehicle's guns fire at this tick, and with what.
     *
     * @param target
     *            the vehicle's own target, if it has one
     */
    private record Context(EntityNPCInterface vehicle, IContentType definition, FlanModelEntity model, @Nullable LivingEntity target, NpcVehicleState state, NpcWeaponOptions options)
    {}

    /** Someone a gun may fire at, with its ranks, lower first. */
    private record Candidate(LivingEntity entity, int air, int threat, int armour, double distance)
    {}

    /** What one seat gun is doing. */
    private static final class Gun
    {
        /** Ticks until the gun may fire again; below 1, it fires within this tick. */
        private double cooldown;
        /** Rounds fired since the last reload, and the trigger index that takes the barrels in turn. */
        private int fired;
        private int sequence;
        private int sightCheckedAt = Integer.MIN_VALUE;
        private boolean clear;
        /** What the gun picked to fire at, when it last looked, and when it last looked whether its line to it is clear; null while it bears on nothing. */
        @Nullable
        private LivingEntity target;
        private int chosenAt = Integer.MIN_VALUE;
        private int reachCheckedAt = Integer.MIN_VALUE;
        /** What the gun was laid on last, whose line of fire {@link #clear} tells. */
        @Nullable
        private LivingEntity laidOn;
        /** How the gun's round flies, looked up every so often; no speed while it is not known. */
        private int ballisticsAt = Integer.MIN_VALUE;
        private double speed = Double.NaN;
        private double gravity;
        private double drag = 1D;
        private double quadraticDrag;
        /** What the gun fires and how it reloads, looked up every so often for the gunner they were looked up for. */
        private ItemStack ammo = ItemStack.EMPTY;
        @Nullable
        private ReloadCycle cycle;
        @Nullable
        private LivingEntity suppliedFor;
        private int suppliedAt = Integer.MIN_VALUE;
    }

    /** Runs once per server tick of the vehicle, after its seat guns have been aimed. */
    public void tick(EntityNPCInterface vehicle)
    {
        guns.values().forEach(gun -> gun.cooldown = Math.max(0D, gun.cooldown - 1D));
        NpcWeaponOptions options = ((NpcWeaponSettings) vehicle.stats).wolffsmodnpcsWeaponOptions();
        FlanModelEntity model = NpcModels.flan(vehicle);
        IContentType definition = model == null ? null : model.getInfoType();
        LivingEntity target = vehicle.getTarget();
        NpcVehicleState state = NpcVehicleState.of(vehicle);
        if (definition == null)
        {
            triggers.clear();
            return;
        }
        Context context = new Context(vehicle, definition, model, target, state, options);
        Set<UUID> manning = new HashSet<>();
        if (playersFire(vehicle, options))
        {
            for (Entity rider : vehicle.getPassengers())
            {
                if (rider instanceof Player player)
                    NpcCrew.mannedGun(player).filter(mount -> NpcCrew.gunUsable(vehicle, mount)).ifPresent(mount ->
                    {
                        manning.add(player.getUUID());
                        man(context, player, mount);
                    });
            }
        }
        // A trigger held by someone who no longer mans a gun here is let go.
        triggers.retainAll(manning);
        if (!engages(vehicle, options, target, state))
            return;
        Map<Entity, WeaponMount> seating = NpcCrew.seating(vehicle);
        for (WeaponMount mount : state.crewSeats(vehicle))
            gunner(vehicle, options, mount, seating).ifPresent(gunner -> fire(context, gunner, mount));
    }

    /** Holds or lets go of the trigger of the seat gun a player mans in this vehicle, as their client says. */
    public void trigger(Player player, boolean held)
    {
        if (held)
            triggers.add(player.getUUID());
        else
            triggers.remove(player.getUUID());
    }

    /** Whether players may lay and fire the seat guns they man: the vehicle is intact, its seat guns work and it is not under repair. */
    private static boolean playersFire(EntityNPCInterface vehicle, NpcWeaponOptions options)
    {
        return vehicle.isAlive() && !vehicle.isKilled() && options.enabled(Feature.PASSENGER_GUNS) && !options.enabled(Feature.TURRET_LOCKED) && !NpcRepairs.active(vehicle);
    }

    /**
     * @return who fires the seat's gun: the crew member sitting behind it, or the vehicle itself for a seat nobody sits in
     *         while its guns fire unmanned; none for a seat without a gun of its own, or one another rider sits in
     */
    private static Optional<EntityNPCInterface> gunner(EntityNPCInterface vehicle, NpcWeaponOptions options, WeaponMount mount, Map<Entity, WeaponMount> seating)
    {
        if (mount.driver() || mount.gun().isEmpty())
            return Optional.empty();
        Optional<EntityNPCInterface> crew = NpcCrew.occupant(seating, mount.seat());
        if (crew.isPresent())
            return options.enabled(Feature.MANNED_GUNS_FIRE) && NpcCrew.gunUsable(vehicle, mount) ? crew : Optional.empty();
        // Nobody works the gun of a destroyed seat.
        return options.enabled(Feature.UNMANNED_GUNS_FIRE) && !NpcCrew.occupied(seating, mount.seat()) && !NpcCrew.seatDestroyed(vehicle, mount) ? Optional.of(vehicle)
            : Optional.empty();
    }

    /** Whether the vehicle has a target its seat guns may fire at at all. */
    private static boolean engages(EntityNPCInterface vehicle, NpcWeaponOptions options, @Nullable LivingEntity target, NpcVehicleState state)
    {
        boolean anyFire = options.enabled(Feature.MANNED_GUNS_FIRE) || options.enabled(Feature.UNMANNED_GUNS_FIRE);
        boolean allowed = anyFire && options.enabled(Feature.PASSENGER_GUNS) && !options.enabled(Feature.TURRET_LOCKED);
        boolean search = NpcEquipment.enabled(vehicle, Feature.DEFENSIVE_GUNNERS) && options.enabled(Feature.GUNNER_TARGETS);
        return !NpcRepairs.active(vehicle) && allowed && (search || target != null && target.isAlive() && target.level() == vehicle.level()) && vehicle.isAlive() && !vehicle.isKilled()
            && !state.getFlight().holdsFire();
    }

    private void fire(Context context, EntityNPCInterface gunner, WeaponMount mount)
    {
        Gun gun = guns.computeIfAbsent(mount.seat(), seat -> new Gun());
        supply(context, gunner, mount, gun);
        ItemStack ammo = gun.ammo;
        // Where the gun's rounds leave from as it is laid now, which choosing and laying on a target both go by.
        Vec3 origin = FlansProjectiles.getSeatMuzzle(context.definition(), mount.seat(), gun.sequence, context.state().turretAim(), context.state().seatAim(mount.seat()))
            .map(muzzle -> NpcModels.world(context.vehicle(), context.model(), muzzle.offset(), context.state().getHullYaw())).orElse(null);
        LivingEntity target = target(context, mount, gun, origin);
        if (target == null)
            return;
        if (target != gun.laidOn)
        {
            gun.laidOn = target;
            gun.sightCheckedAt = Integer.MIN_VALUE;
        }
        Vec3 aimPoint = NpcVehicleState.aimPoint(target);
        ReloadCycle cycle = gun.cycle;
        if (ammo.isEmpty() || cycle == null || origin == null || !lay(context, gunner, mount, gun, ammo, origin, target))
            return;
        shoot(context, gunner, mount, gun, ammo, cycle, aimPoint);
    }

    /**
     * Looks up what the gun fires and how it reloads every so often, and at once for another gunner: neither changes from
     * tick to tick, and working them out means building ammunition and reading the gun's definition.
     */
    private static void supply(Context context, EntityNPCInterface gunner, WeaponMount mount, Gun gun)
    {
        int now = context.vehicle().tickCount;
        if (gunner == gun.suppliedFor && now - gun.suppliedAt < SUPPLY_INTERVAL && now >= gun.suppliedAt)
            return;
        gun.suppliedFor = gunner;
        gun.suppliedAt = now;
        gun.ammo = NpcAmmunition.crewGunTemplate(context.vehicle(), gunner, mount.gun().orElseThrow());
        gun.cycle = FlansEntityTypes.getSeatReloadCycle(context.definition(), mount.seat(), gun.ammo).orElse(null);
    }

    /** Lays the gun a player mans where they look, and fires it along its barrel while they hold the trigger. */
    private void man(Context context, Player player, WeaponMount mount)
    {
        context.state().leadSeat(mount.seat(), player.getLookAngle());
        Gun gun = guns.computeIfAbsent(mount.seat(), seat -> new Gun());
        if (!triggers.contains(player.getUUID()) || gun.cooldown >= 1D)
            return;
        ItemStack ammo = NpcAmmunition.crewGunTemplate(context.vehicle(), player, mount.gun().orElseThrow());
        ReloadCycle cycle = FlansEntityTypes.getSeatReloadCycle(context.definition(), mount.seat(), ammo).orElse(null);
        if (!ammo.isEmpty() && cycle != null)
            shoot(context, player, mount, gun, ammo, cycle, null);
    }

    /**
     * Fires the gun along its barrel as often as its cadence lets it this tick.
     *
     * @param aimPoint
     *            what the gun is laid on, which it only fires at while nothing solid stands in the way; null for a gun a
     *            player fires where they will
     */
    private static void shoot(Context context, LivingEntity gunner, WeaponMount mount, Gun gun, ItemStack ammo, ReloadCycle cycle, @Nullable Vec3 aimPoint)
    {
        EntityNPCInterface vehicle = context.vehicle();
        NpcVehicleState state = context.state();
        IContentType weapon = mount.gun().orElseThrow();
        for (int shot = 0; shot < MAX_SHOTS_PER_TICK && gun.cooldown < 1D; shot++)
        {
            WeaponMuzzle muzzle = FlansProjectiles.getSeatMuzzle(context.definition(), mount.seat(), gun.sequence, state.turretAim(), state.seatAim(mount.seat())).orElse(null);
            Vec3 origin = muzzle == null ? null : NpcModels.world(vehicle, context.model(), muzzle.offset(), state.getHullYaw());
            if (origin != null && aimPoint != null && gun.laidOn != null && !useful(context, mount, origin, gun.laidOn, ammo, gun.fired))
                return;
            if (origin == null || (aimPoint != null && !clear(vehicle, gun, origin, aimPoint)) || !launch(context, gunner, mount, ammo, gun, origin, muzzle))
                return;
            effects(context, gunner, weapon, muzzle, origin, state.seatFacing(mount), shot == 0);
            afterShot(context, gunner, weapon, gun, cycle);
        }
    }

    /** Advances the magazine and barrel sequence, starting one reload with its sound when the magazine is spent. */
    private static void afterShot(Context context, LivingEntity gunner, IContentType weapon, Gun gun, ReloadCycle cycle)
    {
        gun.sequence = gun.sequence >= Integer.MAX_VALUE / 2 ? 0 : gun.sequence + 1;
        gun.fired++;
        if (gun.fired >= cycle.volleys())
        {
            gun.fired = 0;
            gun.cooldown += cycle.reloadTicks();
            if (context.options().enabled(Feature.RELOAD_SOUNDS) && weapon.getItem() != null)
                FlansEquipment.playReloadSound(gunner, new ItemStack(weapon.getItem()));
        }
        else
            gun.cooldown += Math.max(cycle.shotDelay(), MIN_SHOT_DELAY / MAX_SHOTS_PER_TICK);
    }

    /**
     * @return what the gun fires at, chosen as {@link #choose} says: looked for again every so often, more often while it
     *         bears on nothing, and at once when its target dies or the vehicle's movement takes it out of the gun's reach.
     *         While it bears on nothing it is laid on the vehicle's target, ready for when the hull or turret turns.
     */
    private static LivingEntity target(Context context, WeaponMount mount, Gun gun, @Nullable Vec3 origin)
    {
        if (!context.options().enabled(Feature.GUNNER_TARGETS))
            return context.target();
        EntityNPCInterface vehicle = context.vehicle();
        LivingEntity current = gun.target;
        boolean lost = current != null && (origin == null || !fightable(vehicle, current) || !reachable(context, mount, gun, origin, current));
        int interval = current == null ? SIGHT_INTERVAL : TARGET_INTERVAL;
        if (lost || gun.chosenAt == Integer.MIN_VALUE || vehicle.tickCount - gun.chosenAt >= interval || vehicle.tickCount < gun.chosenAt)
        {
            // The second look comes early by a share of its own, so that the guns of a vehicle, or of a column, do not all look at once.
            gun.chosenAt = gun.chosenAt == Integer.MIN_VALUE ? vehicle.tickCount - Math.floorMod(vehicle.getId() + mount.seat(), SIGHT_INTERVAL) : vehicle.tickCount;
            gun.reachCheckedAt = vehicle.tickCount;
            LivingEntity kept = lost ? null : current;
            gun.target = origin == null ? null : choose(context, mount, origin, kept, gun.ammo, gun.fired);
        }
        return gun.target == null ? context.target() : gun.target;
    }

    /**
     * Whether the gun still reaches its target as the hull and turret stand now: within its arc and range, looked at every
     * tick, and with a clear line to it, looked at every few ticks.
     */
    private static boolean reachable(Context context, WeaponMount mount, Gun gun, Vec3 origin, LivingEntity target)
    {
        if (!inArc(context, mount, origin, target))
            return false;
        int now = context.vehicle().tickCount;
        if (gun.reachCheckedAt != Integer.MIN_VALUE && now - gun.reachCheckedAt < SIGHT_INTERVAL && now >= gun.reachCheckedAt)
            return true;
        gun.reachCheckedAt = now;
        return lineClear(context.vehicle(), origin, NpcVehicleState.aimPoint(target));
    }

    /**
     * Each gun chooses for itself, whatever the turret and the other guns fire at: it keeps what it fires at while it bears
     * on it, and otherwise takes the nearest enemy of the vehicle it bears on, the vehicle's own target among them.
     *
     * @param origin
     *            where the gun's rounds leave from
     * @return what the gun fires at; null while it bears on nothing
     */
    @Nullable
    private static LivingEntity choose(Context context, WeaponMount mount, Vec3 origin, @Nullable LivingEntity last, ItemStack ammo, int round)
    {
        EntityNPCInterface vehicle = context.vehicle();
        // Staying on its target spares the gun turning away mid-burst.
        boolean adaptive = NpcEquipment.enabled(vehicle, Feature.ADAPTIVE_VEHICLE_COMBAT);
        if (last != null && bears(context, mount, origin, last) && useful(context, mount, origin, last, ammo, round) && (!adaptive || NpcVehicleCombat.threatRank(vehicle, last) == 0)
            && (!NpcAirCombat.active(vehicle) || NpcAirCombat.airborne(last)))
            return last;
        List<Candidate> candidates = candidates(context, mount, origin, ammo, last, adaptive);
        candidates.sort(TARGET_ORDER);
        NPCAttackSelector enemies = new NPCAttackSelector(vehicle);
        int checked = 0;
        for (Candidate ranked : candidates)
        {
            LivingEntity candidate = ranked.entity();
            if (!useful(context, mount, origin, candidate, ammo, round))
                continue;
            // The vehicle's own rules of whom it attacks, which may look for a line of sight from it; its target it attacks already.
            if (checked < MAX_CANDIDATES && (candidate == context.target() || enemies.isEntityApplicable(candidate)))
            {
                checked++;
                if (lineClear(vehicle, origin, NpcVehicleState.aimPoint(candidate)))
                    return candidate;
            }
        }
        return null;
    }

    private static boolean useful(Context context, WeaponMount mount, Vec3 origin, LivingEntity target, ItemStack ammo, int round)
    {
        return NpcVehicleCombat.mayFire(context.vehicle(), target, origin, FlansProjectiles.getArmorPerformance(ammo, round, mount.gun().orElse(null), null), NpcBlastSafety.reach(ammo) > 0D);
    }

    /** Whom the gun bears on by its arc and range, ranked for {@link #TARGET_ORDER}. */
    private static List<Candidate> candidates(Context context, WeaponMount mount, Vec3 origin, ItemStack ammo, @Nullable LivingEntity last, boolean adaptive)
    {
        EntityNPCInterface vehicle = context.vehicle();
        boolean antiArmour = adaptive && FlansProjectiles.getArmorPerformance(ammo, 0).map(AmmunitionArmor::penetrationMm).orElse(0D) >= 40D;
        List<Candidate> candidates = new ArrayList<>();
        if (vehicle.level() instanceof ServerLevel level)
        {
            NpcCombatants combatants = NpcCombatants.of(level);
            for (int index = 0; index < combatants.size(); index++)
            {
                LivingEntity entity = combatants.get(index).entity();
                if (entity != context.target() && entity != last && fightable(vehicle, entity) && inArc(context, mount, origin, entity) && entity.getRootVehicle() != vehicle.getRootVehicle()
                    && NpcTargetRules.mayPick(vehicle, entity))
                    candidates.add(candidate(vehicle, entity, antiArmour, false, adaptive));
            }
        }
        if (context.target() != null && context.target() != last && inArc(context, mount, origin, context.target()))
            candidates.add(candidate(vehicle, context.target(), antiArmour, false, adaptive));
        if (last != null && inArc(context, mount, origin, last))
            candidates.add(candidate(vehicle, last, antiArmour, true, adaptive));
        return candidates;
    }

    /** Ranks one candidate, once: its threat and armour are too costly to look up on every comparison. */
    private static Candidate candidate(EntityNPCInterface vehicle, LivingEntity entity, boolean antiArmour, boolean last, boolean adaptive)
    {
        double distance = vehicle.distanceToSqr(entity) * (last ? 0.8D : 1D);
        if (!adaptive)
            return new Candidate(entity, 0, 0, 0, distance);
        int air = NpcAirCombat.active(vehicle) && !NpcAirCombat.airborne(entity) ? 1 : 0;
        return new Candidate(entity, air, NpcVehicleCombat.threatRank(vehicle, entity), NpcVehicleThreats.groundVehicle(entity) == antiArmour ? 0 : 1, distance);
    }

    /** Whether the gun bears on an entity: within the vehicle's firing range, within its arc and with nothing solid in the way. */
    private static boolean bears(Context context, WeaponMount mount, Vec3 origin, LivingEntity entity)
    {
        return inArc(context, mount, origin, entity) && lineClear(context.vehicle(), origin, NpcVehicleState.aimPoint(entity));
    }

    /** Whether an entity lies within the vehicle's firing range and within the arc the seat gun turns through as the hull and turret stand. */
    private static boolean inArc(Context context, WeaponMount mount, Vec3 origin, LivingEntity entity)
    {
        EntityNPCInterface vehicle = context.vehicle();
        if (entity.distanceTo(vehicle) > vehicle.stats.ranged.getRange())
            return false;
        NpcVehicleState state = context.state();
        float frame = state.getHullYaw() + (mount.onTurret() ? state.turretAim().yaw() : 0F);
        MountAim wanted = MountMotion.relative(NpcVehicleState.aimPoint(entity).subtract(origin), frame);
        return MountMotion.error(mount.clamp(wanted), wanted) <= ARC_SLACK;
    }

    /** Whether an entity can still be fought: alive, not knocked out and in the vehicle's world. */
    private static boolean fightable(EntityNPCInterface vehicle, LivingEntity entity)
    {
        return entity.isAlive() && entity.level() == vehicle.level() && !(entity instanceof EntityNPCInterface npc && npc.isKilled());
    }

    private static boolean lineClear(EntityNPCInterface vehicle, Vec3 origin, Vec3 aimPoint)
    {
        return NpcSight.unobstructed(vehicle.level(), origin, aimPoint, vehicle);
    }

    /**
     * Lays the gun where its rounds have to go, even while it reloads, so that it is on target when it may fire again.
     *
     * @return whether it may fire now: it is ready, the target is within the vehicle's firing range and the gun points there
     */
    private static boolean lay(Context context, EntityNPCInterface gunner, WeaponMount mount, Gun gun, ItemStack ammo, Vec3 origin, LivingEntity target)
    {
        EntityNPCInterface vehicle = context.vehicle();
        NpcVehicleState state = context.state();
        Vec3 lead = lead(context, gunner, mount.gun().orElseThrow(), ammo, gun, origin, target);
        state.leadSeat(mount.seat(), lead);
        // The gun is laid on its target while the gunner is still reacting to it; only the trigger waits.
        return gun.cooldown < 1D && !NpcSkill.holdsFire(gunner, target) && target.distanceTo(vehicle) <= vehicle.stats.ranged.getRange() && aligned(context, mount, lead);
    }

    /**
     * Whether the seat gun points where its rounds have to go, turned within its limits; without Fire only when aligned, it
     * only has to be able to turn there.
     *
     * @param lead
     *            the world direction the rounds have to leave in
     */
    private static boolean aligned(Context context, WeaponMount mount, Vec3 lead)
    {
        NpcVehicleState state = context.state();
        float frame = state.getHullYaw() + (mount.onTurret() ? state.turretAim().yaw() : 0F);
        MountAim wanted = MountMotion.relative(lead, frame);
        if (MountMotion.error(mount.clamp(wanted), wanted) > ARC_SLACK)
            return false;
        return !context.options().enabled(Feature.FIRE_WHEN_ALIGNED) || state.seatPoints(context.vehicle(), mount, lead);
    }

    /** @return the world direction the gun's rounds have to leave the muzzle in to meet the target, led as the vehicle leads its own shots */
    private static Vec3 lead(Context context, EntityNPCInterface gunner, IContentType weapon, ItemStack ammo, Gun gun, Vec3 origin, LivingEntity target)
    {
        EntityNPCInterface vehicle = context.vehicle();
        if (vehicle.tickCount - gun.ballisticsAt >= BALLISTICS_INTERVAL || vehicle.tickCount < gun.ballisticsAt)
        {
            gun.ballisticsAt = vehicle.tickCount;
            ProjectileShot shot = FlansProjectiles.prepare(gunner, ammo, ItemStack.EMPTY, weapon, null, false, new ProjectileParameters(gun.fired, true, 0F, 0F, 1F)).orElse(null);
            gun.speed = shot == null ? Double.NaN : shot.speed();
            gun.gravity = shot == null ? 0D : shot.gravity();
            gun.drag = shot == null ? 1D : shot.drag();
            gun.quadraticDrag = shot == null ? 0D : shot.quadraticDrag();
        }
        Vec3 toTarget = NpcVehicleState.aimPoint(target).subtract(origin);
        if (Double.isNaN(gun.speed))
            return toTarget.normalize();
        boolean arc = context.options().enabled(Feature.BALLISTIC_AIM);
        return context.state().lead(gunner, toTarget, target, context.options(), gun.speed, arc ? gun.gravity : 0D, arc ? BallisticDrag.effectiveRetention(gun.drag, gun.quadraticDrag, gun.speed, toTarget.length()) : 1D, false);
    }

    /** Whether nothing solid stands between the gun and the target, looked at every few ticks. */
    private static boolean clear(EntityNPCInterface vehicle, Gun gun, Vec3 origin, Vec3 aimPoint)
    {
        if (gun.sightCheckedAt == Integer.MIN_VALUE || vehicle.tickCount - gun.sightCheckedAt >= SIGHT_INTERVAL || vehicle.tickCount < gun.sightCheckedAt)
        {
            gun.sightCheckedAt = vehicle.tickCount;
            gun.clear = lineClear(vehicle, origin, aimPoint);
        }
        return gun.clear;
    }

    /** Fires one round of the gun along its barrel, as a player's leaves, which was laid where the round has to go. */
    private static boolean launch(Context context, LivingEntity gunner, WeaponMount mount, ItemStack ammo, Gun gun, Vec3 origin, WeaponMuzzle muzzle)
    {
        ProjectileShot shot = FlansProjectiles.prepare(gunner, ammo, ItemStack.EMPTY, mount.gun().orElseThrow(), null, false, new ProjectileParameters(gun.fired, true, 0F, 0F, 1F)).orElse(null);
        if (shot == null)
            return false;
        Vec3 direction = aimError(context, gunner, gun).apply(context.state().seatBarrelDirection(context.vehicle(), mount));
        var launched = shot.launch(origin, direction, false);
        if (launched.isEmpty())
            return false;
        AttackWarnings.launched(gunner, ammo, shot, launched);
        NpcMuzzleFlashes.fired(context.vehicle(), muzzle, direction, context.state().getHullYaw(), false);
        return true;
    }

    /**
     * @return how far this round goes astray of the barrel: while the gunner's aim settles on what the gun is laid on, and
     *         for the motion of the vehicle it rides. Never for a gun a player mans, whose rounds leave exactly where they
     *         point it.
     */
    private static NpcSkill.AimError aimError(Context context, LivingEntity gunner, Gun gun)
    {
        if (!(gunner instanceof EntityNPCInterface npc) || gun.laidOn == null)
            return NpcSkill.AimError.NONE;
        return NpcSkill.aimError(npc, gun.laidOn).plus(NpcGunSteadiness.spread(context.vehicle(), context.state(), context.options()));
    }

    private static void effects(Context context, LivingEntity gunner, IContentType weapon, WeaponMuzzle muzzle, Vec3 origin, float facing, boolean first)
    {
        NpcWeaponOptions options = context.options();
        if (first && options.enabled(Feature.FIRE_SOUNDS))
            FlansProjectiles.playShootSound(gunner, weapon, ItemStack.EMPTY, false);
        if (options.enabled(Feature.SHOOT_PARTICLES))
            NpcMuzzleFlashes.shootParticles(context.vehicle(), muzzle, origin, facing, NpcModels.scale(context.vehicle()), false);
    }
}
