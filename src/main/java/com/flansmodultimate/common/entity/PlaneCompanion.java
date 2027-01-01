package com.flansmodultimate.common.entity;

import com.flansmodultimate.api.driveables.AutopilotEnd;
import com.flansmodultimate.api.driveables.AutopilotGoal;
import com.flansmodultimate.api.equipment.WeaponBallistics;
import com.flansmodultimate.common.abilities.AbilityTargets;
import com.flansmodultimate.common.driveables.DriveableInput;
import com.flansmodultimate.common.driveables.autopilot.FlightHull;
import com.flansmodultimate.common.driveables.autopilot.FlightHull.Part;
import com.flansmodultimate.common.driveables.companion.CompanionOrder;
import com.flansmodultimate.common.driveables.companion.CompanionRules;
import com.flansmodultimate.common.driveables.companion.CompanionRules.Following;
import com.flansmodultimate.common.driveables.companion.WalkSearch;
import com.flansmodultimate.common.integration.AgentDriving;
import com.flansmodultimate.common.types.PlaneType;
import lombok.Getter;
import lombok.Setter;
import org.jetbrains.annotations.Nullable;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * What an aircraft does by itself for its owner while nobody sits in it: it comes when called, goes with them and shoots at whoever
 * attacked them or itself. It holds the controls a pilot would, so it uses its own fuel and ammunition. Server side.
 */
final class PlaneCompanion
{
    private static final String TEXT = "message.flansmodultimate.companion.";
    /** Distance from its owner at which its hull stops. */
    private static final double STOP = 3D;
    /** Blocks within which another call makes it stay. */
    private static final double STAY_DISTANCE = 32D;
    /** Ticks it keeps its engine running after it last did something. */
    private static final int IDLE_TICKS = 100;
    /** Ticks for which it remembers who attacked. */
    private static final int GRUDGE_TICKS = 300;
    /** Ticks after it was loaded in which it finds the ground it stands on. The autopilot would take it for one in the air before. */
    private static final int SETTLE_TICKS = 5;
    private static final int FLIGHT_PAUSE = 200;
    private static final int SEARCH_PAUSE = 100;
    private static final int SEARCH_AGAIN = 20;
    private static final long SEARCH_NANOS = 1_000_000L;
    /** How far its owner gets from the end of its way before it looks for a new one. */
    private static final double GOAL_MOVED = 4D;
    private static final double REACHED = 1.5D;
    /** How many places ahead on its way it walks to, which takes the corners off. */
    private static final int LOOK_AHEAD = 2;
    private static final int STUCK_TICKS = 40;
    private static final double STUCK_DISTANCE = 0.6D;
    private static final int LOOK_INTERVAL = 5;
    private static final int MISSILE_INTERVAL = 40;
    /** Nobody it spares may be this close to where a missile hits. */
    private static final double BLAST_ROOM = 10D;
    /** Room around a shot in which nobody it spares may be. */
    private static final double SHOT_ROOM = 0.6D;
    private static final int COMPLAINT_TICKS = 1200;
    private static final int NOTE_INTERVAL = 20;

    private final Plane plane;
    private final PlaneType type;
    private final double halfLength;
    private final double halfWidth;
    private final double height;
    @Getter
    @Setter
    private CompanionOrder order = CompanionOrder.NONE;
    /** Whether it was called and has not arrived since. */
    private boolean called;
    private int busyUntil;
    private boolean suspended;

    // Flying
    /** Whether the autopilot flies it for its owner. */
    private boolean flying;
    private int nextFlight;
    /** Where the last flight was to go. */
    @Nullable
    private Vec3 flownTo;

    // Walking
    private boolean walking;
    private boolean noWay;
    @Nullable
    private WalkSearch search;
    @Nullable
    private WalkTerrain terrain;
    @Nullable
    private Vec3 searchGoal;
    @Nullable
    private List<Vec3> way;
    @Nullable
    private Vec3 wayGoal;
    private int nextPlace;
    private int nextSearch;
    private int forwardTicks;
    private int timesStuck;
    @Nullable
    private Vec3 stuckAt;

    // Fighting
    private final Map<UUID, Integer> attackers = new HashMap<>();
    @Nullable
    private LivingEntity enemy;
    /** Where its weapons point, or null while it does not fight. */
    @Getter
    @Nullable
    private Vec3 aim;
    private int nextMissile;
    private int nextComplaint;

    PlaneCompanion(Plane plane, PlaneType type)
    {
        this.plane = plane;
        this.type = type;
        FlightHull hull = FlightHull.of(type);
        halfLength = hull.halfLength();
        double side = 0.5D;
        double top = 1D;
        for (Part part : hull.parts())
        {
            side = Math.max(side, Math.max(-part.minSide(), part.maxSide()));
            top = Math.max(top, part.top());
        }
        halfWidth = side;
        height = top - hull.legBottom();
    }

    // What the aircraft asks

    /** @return whether it does something for its owner that takes the engine */
    boolean isBusy()
    {
        return !suspended && order != CompanionOrder.NONE && plane.tickCount < busyUntil;
    }

    /** @return whether the autopilot may fly it with nobody aboard */
    boolean isComing()
    {
        return order == CompanionOrder.FOLLOW;
    }

    /** @return whether it walks, and is not to be parked */
    boolean isAfoot()
    {
        return isBusy() && plane.isWalking();
    }

    /** @return its owner while it fights for them, who answers for its shots, or null */
    @Nullable
    ServerPlayer getFightingOwner()
    {
        return aim == null || suspended ? null : owner();
    }

    /** @return whether its owner lets it use no fuel */
    boolean isFuelFree()
    {
        ServerPlayer owner = isBusy() ? owner() : null;
        return owner != null && owner.isCreative();
    }

    @Nullable
    private ServerPlayer owner()
    {
        return plane.ownerId != null && plane.level().getPlayerByUUID(plane.ownerId) instanceof ServerPlayer player && player.isAlive() && !player.isSpectator() ? player : null;
    }

    private ServerLevel level()
    {
        return (ServerLevel) plane.level();
    }

    private void tell(@Nullable ServerPlayer player, String message)
    {
        if (player != null)
            player.displayClientMessage(Component.translatable(TEXT + message, plane.getDisplayName()), true);
    }

    /** Writes down where it is, so that its owner finds it from afar. */
    void note()
    {
        if (plane.ownerId != null && plane.tickCount % NOTE_INTERVAL == 1 && !plane.isWreck())
            CompanionSavedData.get(level().getServer()).note(plane.getUUID(), new CompanionSavedData.Place(plane.ownerId, level().dimension(), plane.blockPosition()));
    }

    // Orders

    /** @return whether it can act on an order, which one that was just loaded cannot yet */
    boolean isReady()
    {
        return plane.tickCount >= SETTLE_TICKS;
    }

    /** Its owner calls it: it comes, or it stays where it is if it is with them already. */
    void call(ServerPlayer player)
    {
        if (plane.hasRider() || plane.isCarried() || plane.isHeld())
        {
            tell(player, "occupied");
            return;
        }
        boolean here = player.level() == plane.level();
        if (here && order == CompanionOrder.FOLLOW && !flying && plane.distanceTo(player) <= STAY_DISTANCE)
        {
            order = CompanionOrder.STAY;
            stop();
            tell(player, "stay");
            return;
        }
        AutopilotGoal goal = here ? null : PlaneAutopilot.wayToOwner(level(), player);
        if (!here && goal == null)
        {
            tell(player, "elsewhere");
            return;
        }
        if (!plane.hasFuelForEngine(player.isCreative()))
        {
            tell(player, "no_fuel");
            return;
        }
        order = CompanionOrder.FOLLOW;
        called = true;
        noWay = false;
        nextFlight = 0;
        nextSearch = 0;
        flownTo = null;
        if (goal != null && !fly(player, goal))
            return;
        tell(player, "coming");
    }

    private void stop()
    {
        called = false;
        walking = false;
        search = null;
        way = null;
        release();
    }

    /** Lets go of the controls. */
    private void release()
    {
        aim = null;
        plane.setInputMask(0);
    }

    // Each tick

    void tick()
    {
        if (order == CompanionOrder.NONE || !isReady())
            return;
        if (plane.hasRider())
        {
            suspend();
            return;
        }
        suspended = false;
        ServerPlayer owner = owner();
        if (plane.isAutopilotActive())
        {
            followByAir(owner);
            return;
        }
        if (owner == null || !plane.isFlyable(type))
        {
            if (aim != null || walking)
                stop();
            return;
        }
        remember(owner);
        enemy = choose(owner);
        int mask = act(owner);
        if (mask != 0 || enemy != null)
            busyUntil = plane.tickCount + IDLE_TICKS;
        if (!plane.isAutopilotActive())
            plane.setInputMask(mask);
        plane.inputTimeout = 0;
    }

    /** @return the controls for what it does now */
    private int act(ServerPlayer owner)
    {
        // One that follows does not let itself be held up far from its owner.
        if (enemy != null && !plane.isHovering() && (order == CompanionOrder.STAY || plane.distanceTo(owner) <= CompanionRules.FLY_DISTANCE))
            return fight(owner, enemy);
        aim = null;
        if (order != CompanionOrder.FOLLOW)
            return 0;
        if (!plane.isHovering())
            return follow(owner);
        // Left in the air, it comes down to its owner.
        if (plane.tickCount >= nextFlight)
            fly(owner, landingAt(owner));
        return 0;
    }

    /** Whoever sits in it or carries it has it to themselves. */
    void suspend()
    {
        if (flying && plane.getControllingEntity() != null)
            plane.endAutopilot(AutopilotEnd.TAKEN_OVER);
        if (!suspended)
            stop();
        suspended = true;
        attackers.clear();
        enemy = null;
    }

    // Flying

    private static AutopilotGoal landingAt(ServerPlayer owner)
    {
        return new AutopilotGoal.Land(owner.getX(), owner.getZ(), owner.getDisplayName());
    }

    /** Keeps the autopilot on its owner. One that flies it with nobody aboard does so for them, also after it came from an orbit. */
    private void followByAir(@Nullable ServerPlayer owner)
    {
        if (order != CompanionOrder.FOLLOW)
            return;
        flying = true;
        aim = null;
        if (owner == null || !(plane.getAutopilotGoal() instanceof AutopilotGoal.Land land) || plane.tickCount < nextFlight)
            return;
        if (Math.hypot(land.x() - owner.getX(), land.z() - owner.getZ()) > CompanionRules.SHORT_FLIGHT)
            fly(owner, landingAt(owner));
    }

    /** @return whether it flies now */
    private boolean fly(ServerPlayer owner, AutopilotGoal goal)
    {
        nextFlight = plane.tickCount + FLIGHT_PAUSE;
        plane.stopWalk();
        Component refusal = plane.startAutopilot(goal, null, owner.isCreative());
        if (refusal != null)
        {
            if (called)
                owner.displayClientMessage(refusal, true);
            return false;
        }
        flying = true;
        flownTo = owner.position();
        walking = false;
        search = null;
        way = null;
        return true;
    }

    /** The autopilot has stopped. */
    void flightEnded(AutopilotEnd end, @Nullable Component message)
    {
        if (!flying)
            return;
        flying = false;
        nextFlight = plane.tickCount + FLIGHT_PAUSE;
        nextSearch = 0;
        noWay = false;
        ServerPlayer owner = owner();
        if (end != AutopilotEnd.ARRIVED && end != AutopilotEnd.TAKEN_OVER && called && message != null && owner != null)
            owner.displayClientMessage(message, true);
        called = false;
    }

    // Walking

    private int follow(ServerPlayer owner)
    {
        double distance = Math.hypot(owner.getX() - plane.getX(), owner.getZ() - plane.getZ());
        boolean travelling = owner.isPassenger() || owner.isFallFlying() || owner.getAbilities().flying;
        boolean mayFly = plane.tickCount >= nextFlight && (called || !travelling);
        double sinceFlight = flownTo == null ? Double.POSITIVE_INFINITY : flownTo.distanceTo(owner.position());
        switch (CompanionRules.follow(new Following(distance, halfLength + STOP, walking, called, noWay, mayFly, sinceFlight)))
        {
            case FLY ->
            {
                fly(owner, landingAt(owner));
                return 0;
            }
            case WALK ->
            {
                walking = true;
                return walk(owner);
            }
            case STAND ->
            {
                if (walking || called)
                {
                    walking = false;
                    called = false;
                    way = null;
                    search = null;
                }
                if (noWay && plane.tickCount >= nextSearch)
                    noWay = false;
            }
        }
        return 0;
    }

    /** One tick on its way over the ground. @return the controls for it */
    private int walk(ServerPlayer owner)
    {
        findWay(owner);
        if (way == null)
            return 0;
        Vec3 here = plane.position();
        // Where a step took it past a place, it does not go back to it.
        for (int i = Math.min(way.size() - 1, nextPlace + LOOK_AHEAD); i >= nextPlace; i--)
        {
            if (way.get(i).subtract(here).horizontalDistance() < REACHED)
            {
                nextPlace = i + 1;
                break;
            }
        }
        if (nextPlace >= way.size())
        {
            way = null;
            return 0;
        }
        Vec3 next = way.get(Math.min(way.size() - 1, nextPlace + LOOK_AHEAD));
        float off = AgentDriving.off(plane.flightForwardVector(), next.subtract(here));
        int mask = turn(off);
        if (!CompanionRules.walksOn(off))
            return mask;
        watchForStuck(here);
        return mask | DriveableInput.FORWARD;
    }

    /** Stands up if it has to, and turns. */
    private int turn(float off)
    {
        plane.beginWalk();
        int side = CompanionRules.turn(off, plane.walkingTurnLeft(type));
        if (side == 0)
            return 0;
        return side > 0 ? DriveableInput.RIGHT : DriveableInput.LEFT;
    }

    private void findWay(ServerPlayer owner)
    {
        boolean wanted = way == null || wayGoal == null || wayGoal.distanceTo(owner.position()) > GOAL_MOVED;
        if (search == null && wanted && plane.tickCount >= nextSearch)
        {
            terrain = terrain();
            searchGoal = owner.position();
            search = new WalkSearch(plane.position(), searchGoal, halfLength + STOP);
        }
        if (search == null || terrain == null || !search.run(terrain, SEARCH_NANOS))
            return;
        way = search.getWay();
        wayGoal = searchGoal;
        search = null;
        terrain = null;
        nextPlace = 0;
        noWay = way == null;
        nextSearch = plane.tickCount + (noWay ? SEARCH_PAUSE : SEARCH_AGAIN);
    }

    private WalkTerrain terrain()
    {
        return new WalkTerrain(level(), plane.position(), halfWidth, height, type.getWheelStepHeight());
    }

    private void watchForStuck(Vec3 here)
    {
        if (stuckAt == null || here.distanceTo(stuckAt) > STUCK_DISTANCE)
        {
            stuckAt = here;
            forwardTicks = 0;
            return;
        }
        if (!plane.isEngineActive() || ++forwardTicks < STUCK_TICKS)
            return;
        stuckAt = null;
        way = null;
        nextSearch = 0;
        // The second time the ground is not what it looks like.
        if (++timesStuck < 2)
            return;
        timesStuck = 0;
        noWay = true;
        nextSearch = plane.tickCount + SEARCH_PAUSE;
    }

    // Fighting

    /** Somebody damaged it. */
    void attackedBy(@Nullable Entity attacker)
    {
        if (order != CompanionOrder.NONE && attacker instanceof LivingEntity living && !living.getUUID().equals(plane.ownerId))
            attackers.put(living.getUUID(), plane.tickCount + GRUDGE_TICKS);
    }

    private void remember(ServerPlayer owner)
    {
        LivingEntity attacker = owner.getLastHurtByMob();
        if (attacker != null && attacker != owner && owner.tickCount - owner.getLastHurtByMobTimestamp() <= 1)
            attackers.put(attacker.getUUID(), plane.tickCount + GRUDGE_TICKS);
    }

    @Nullable
    private LivingEntity choose(ServerPlayer owner)
    {
        if (attackers.isEmpty())
            return null;
        if (plane.tickCount % LOOK_INTERVAL != 0)
            return enemy != null && attackers.containsKey(enemy.getUUID()) && isFoe(enemy, owner) ? enemy : null;
        attackers.entrySet().removeIf(entry -> !(level().getEntity(entry.getKey()) instanceof LivingEntity living) || !living.isAlive() || plane.tickCount > entry.getValue() && !isAfter(living, owner));
        Vec3 muzzle = plane.getDriverWeaponOrigin(false);
        if (muzzle == null)
            return null;
        return attackers.keySet().stream().map(id -> (LivingEntity) level().getEntity(id)).filter(living -> isFoe(living, owner) && plane.hasLineOfSight(muzzle, Driveable.targetCentre(body(living)), owner))
            .min(Comparator.comparingDouble(plane::distanceToSqr)).orElse(null);
    }

    private static boolean isAfter(LivingEntity living, ServerPlayer owner)
    {
        return living instanceof Mob mob && mob.getTarget() == owner;
    }

    private boolean isFoe(@Nullable LivingEntity living, ServerPlayer owner)
    {
        return living != null && living.isAlive() && living.level() == plane.level() && plane.distanceTo(living) <= CompanionRules.REACH && !(living instanceof ArmorStand)
            && !AbilityTargets.isSpared(living, owner) && !(living instanceof Player player && (player.getAbilities().invulnerable || !owner.canHarmPlayer(player)));
    }

    /** @return what has to be shot to get at somebody: what they drive, or themselves */
    private static Entity body(LivingEntity living)
    {
        Driveable driven = Driveable.ofRiddenEntity(living.getVehicle());
        return driven == null ? living : driven;
    }

    /** One tick of a fight. It stands and turns to its enemy, and does not run after them. @return the controls for it */
    private int fight(ServerPlayer owner, LivingEntity living)
    {
        Entity target = body(living);
        Vec3 muzzle = plane.getDriverWeaponOrigin(false);
        Vec3 centre = Driveable.targetCentre(target);
        // Its owner answers for the shots from here on.
        aim = centre;
        WeaponBallistics cannon = plane.getDriverWeaponBallistics(false);
        boolean missiles = target instanceof Driveable && plane.getDriverWeaponBallistics(true) != null;
        if (muzzle == null || cannon == null && !missiles)
            return giveUp(owner);
        if (cannon != null)
            aim = AgentDriving.aimPoint(muzzle, CompanionRules.lead(muzzle, centre, target.getDeltaMovement().multiply(1D, 0D, 1D), cannon.speed()), cannon);
        // From its middle, since the nose goes round with it.
        float off = AgentDriving.off(plane.flightForwardVector(), aim.subtract(plane.position()));
        float elevation = CompanionRules.elevation(aim.subtract(muzzle));
        int mask = turn(off);
        if (order == CompanionOrder.FOLLOW && plane.distanceTo(target) < halfLength + STOP && canBackOff())
            mask |= DriveableInput.BACKWARD;
        if (!CompanionRules.isInAim(off, elevation) || !isClear(owner, living, target, muzzle, centre))
            return mask;
        if (cannon != null)
            mask |= DriveableInput.PRIMARY_FIRE;
        if (missiles && plane.getLockOnTarget() == target && plane.tickCount >= nextMissile && isClearOfFriends(owner, target))
        {
            nextMissile = plane.tickCount + MISSILE_INTERVAL;
            mask |= DriveableInput.SECONDARY_FIRE;
        }
        return mask;
    }

    /** It has nothing to fire, so it does what it was told before. @return the controls for it */
    private int giveUp(ServerPlayer owner)
    {
        aim = null;
        enemy = null;
        if (plane.tickCount >= nextComplaint)
        {
            nextComplaint = plane.tickCount + COMPLAINT_TICKS;
            tell(owner, "no_ammo");
        }
        return order == CompanionOrder.FOLLOW ? follow(owner) : 0;
    }

    private boolean canBackOff()
    {
        Vec3 behind = plane.position().subtract(plane.flightForwardVector().multiply(1D, 0D, 1D).normalize().scale(2D));
        return !Double.isNaN(terrain().stand(Mth.floor(behind.x), Mth.floor(behind.z), plane.getY()));
    }

    /** @return whether nothing and nobody else stands between its weapons and its enemy */
    private boolean isClear(ServerPlayer owner, LivingEntity living, Entity target, Vec3 muzzle, Vec3 centre)
    {
        if (!plane.hasLineOfSight(muzzle, centre, owner))
            return false;
        for (Entity entity : level().getEntities(plane, new AABB(muzzle, centre).inflate(1D), entity -> entity instanceof LivingEntity && entity != living && entity.getRootVehicle() != target.getRootVehicle()))
        {
            if (isBystander((LivingEntity) entity) && entity.getBoundingBox().inflate(SHOT_ROOM).clip(muzzle, centre).isPresent())
                return false;
        }
        return true;
    }

    private boolean isClearOfFriends(ServerPlayer owner, Entity target)
    {
        return owner.distanceTo(target) > BLAST_ROOM && level().getEntitiesOfClass(LivingEntity.class, target.getBoundingBox().inflate(BLAST_ROOM), this::isBystander).stream()
            .noneMatch(entity -> Driveable.ofRiddenEntity(entity.getVehicle()) != target);
    }

    private boolean isBystander(LivingEntity living)
    {
        return !attackers.containsKey(living.getUUID()) && !(living instanceof Enemy) && !(living instanceof ArmorStand);
    }
}
