package com.wolffsmod.npcs.sim;

import com.flansmodultimate.api.equipment.FlansJetpacks;
import com.flansmodultimate.api.equipment.JetpackProperties;
import com.wolffsmod.npcs.sim.JetpackCourse.Air;
import com.wolffsmod.npcs.tactics.NpcCombatMovement;
import com.wolffsmod.npcs.tactics.NpcCover;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import noppes.npcs.api.constants.AnimationType;
import noppes.npcs.entity.EntityNPCInterface;
import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;

/**
 * NPCs fly with the jetpacks of the armor they wear, on the same fuel as players. One whose path ends short of where it is
 * going, below a wall, a roof or a gap, or leads a long way round, flies there; one that closes in on a target it sees leaps
 * toward it now and then; and one that falls brakes in time to land unhurt. NPCs drawn as Flan models, flying ones and those
 * in a vehicle never do. Server thread.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class NpcJetpacks
{
    /** Custom NPCs' movement type of an NPC that flies. */
    private static final int FLYING = 1;
    private static final double TICKS_PER_SECOND = 20D;
    private static final double GRAVITY = 0.08D;
    /** Share of its vertical speed an entity in the air keeps each tick, and the speed that holds its fall to. */
    private static final double AIR_DRAG = 0.98D;
    private static final double TERMINAL_SPEED = 3.92D;
    /** Ticks between two looks of an NPC on the ground for a reason to fly. */
    private static final int CHECK_INTERVAL = 10;
    /** Ticks an NPC stays on the ground after a flight, so that it finds its way on from there. */
    private static final int REST = 40;
    /** Ticks before an NPC that found no way through the air looks again. */
    private static final int RETRY = 100;
    /** Ticks a flight may take beyond what it was planned for before the NPC gives it up. */
    private static final int OVERDUE = 60;
    /** Ticks after which an NPC back on the ground has landed rather than not yet taken off. */
    private static final int TAKE_OFF = 5;
    /** Upward speed of the jump an NPC takes off with. */
    private static final double JUMP = 0.42D;

    /** Share of the tank an NPC needs to take off, and to leap in a fight. */
    private static final float FUEL_TO_FLY = 0.5F;
    private static final float FUEL_TO_LEAP = 0.95F;
    /** Seconds of fuel kept for the landing. */
    private static final double RESERVE = 1D;

    /** Falling speed that is still harmless, in blocks per tick, and the one an NPC lands at. */
    private static final double SAFE_FALL = 0.6D;
    private static final double LANDING_SPEED = 0.35D;
    /** Blocks an NPC starts braking earlier than it would have to. */
    private static final double BRAKE_MARGIN = 2D;
    /** Blocks above the ground from which an NPC that has slowed its fall comes down on its thrust. */
    private static final double SETTLE_HEIGHT = 5D;
    /** Ticks of thrust after which a jetpack too weak to stop a fall is taken to have slowed it as far as it can. */
    private static final int MAX_BRAKING = 100;

    /** Path points left with which an NPC counts as having come as far as its path leads. */
    private static final int PATH_END = 2;
    /** A way on foot this many times as long as the straight one, and at least this long, is worth a flight. */
    private static final double DETOUR = 2.5D;
    private static final int DETOUR_LENGTH = 14;
    /** Blocks across the ground below which an NPC is where it was going, whatever the height of its goal. */
    private static final double THERE = 3D;
    /** Blocks nearer to its goal a flight has to bring the NPC. */
    private static final double PROGRESS = 3D;
    /** Landings tried from the goal back toward the NPC, and the blocks between them. */
    private static final int LANDINGS = 4;
    private static final double LANDING_STEP = 3D;
    /** Blocks above and below the NPC and its goal searched for ground to land on. */
    private static final double GROUND_ABOVE = 5D;
    private static final double GROUND_BELOW = 10D;
    /** Blocks above its goal an NPC still lands near it. */
    private static final double LANDING_ABOVE = 2D;

    /** Blocks to a target between which an NPC leaps toward it, one leap's length, and one chance in how many looks. */
    private static final double LEAP_NEAREST = 12D;
    private static final double LEAP_FARTHEST = 48D;
    private static final double LEAP_LENGTH = 12D;
    private static final int LEAP_CHANCE = 8;
    /** Degrees off the straight line to the target a leap may lead, to either side. */
    private static final float LEAP_ANGLE = 50F;

    private static final Map<EntityNPCInterface, Pilot> PILOTS = new WeakHashMap<>();

    /** Takes the NPC off when it has a reason to, flies it, and brakes its fall. */
    public static void tick(EntityNPCInterface npc)
    {
        Pilot pilot = PILOTS.get(npc);
        if (npc.isKilled() || !npc.isAlive() || npc.isPassenger() || npc.isNoGravity() || npc.isInWater() || npc.isInLava() || npc.ais.movementType == FLYING)
        {
            if (pilot != null)
                pilot.finish(npc);
            return;
        }
        if (npc.onGround())
            tickOnGround(npc, pilot);
        else if (pilot == null || !flies(npc, pilot))
            brake(npc, pilot);
    }

    /** @return whether the NPC wears a jetpack with the fuel to land unhurt from any height, so that it needs no parachute */
    public static boolean landsSafely(EntityNPCInterface npc)
    {
        return FlansJetpacks.getWorn(npc).filter(jetpack -> jetpack.thrust() > 1D && FlansJetpacks.getFuel(npc) * jetpack.fuelSeconds() >= stopping(TERMINAL_SPEED, jetpack.thrust()).ticks() / TICKS_PER_SECOND + RESERVE)
            .isPresent();
    }

    private static void tickOnGround(EntityNPCInterface npc, @Nullable Pilot pilot)
    {
        if (pilot != null && !pilot.ready(npc) || (npc.tickCount + npc.getId()) % CHECK_INTERVAL != 0 || NpcFreeze.frozen(npc) || !upright(npc))
            return;
        // Only an NPC on its way somewhere flies; one that stands its ground stays there.
        Path path = npc.getNavigation().getPath();
        if (path == null)
            return;
        JetpackProperties jetpack = FlansJetpacks.getWorn(npc).orElse(null);
        float fuel = FlansJetpacks.getFuel(npc);
        if (jetpack == null || fuel < FUEL_TO_FLY || NpcModels.flan(npc) != null)
            return;
        LivingEntity target = npc.getTarget() != null && npc.getTarget().isAlive() ? npc.getTarget() : null;
        Optional<Vec3> goal = outOfReach(npc, path, target);
        if (goal.isEmpty() && target != null && !path.isDone() && fuel >= FUEL_TO_LEAP)
            goal = leap(npc, target);
        goal.ifPresent(place -> takeOff(npc, course(npc, place, target != null, jetpack, fuel * jetpack.fuelSeconds() - RESERVE).orElse(null)));
    }

    /** Starts a flight, or puts off looking for one again where none was found. */
    private static void takeOff(EntityNPCInterface npc, @Nullable JetpackCourse course)
    {
        long now = npc.level().getGameTime();
        Pilot pilot = PILOTS.computeIfAbsent(npc, entity -> new Pilot());
        pilot.readyAt = now + RETRY;
        Vec3 motion = npc.getDeltaMovement();
        if (course == null || !FlansJetpacks.fly(npc, new Vec3(motion.x, JUMP, motion.z)))
            return;
        pilot.course = course;
        pilot.since = now;
        npc.getNavigation().stop();
        npc.setDeltaMovement(motion.x, Math.max(motion.y, JUMP), motion.z);
    }

    private static boolean upright(EntityNPCInterface npc)
    {
        return npc.currentAnimation != AnimationType.SLEEP && npc.currentAnimation != AnimationType.CRAWL;
    }

    /**
     * @return where the NPC is going while its path does not lead there, and it has come as far as the path does, or only leads
     *         there a long way round
     */
    private static Optional<Vec3> outOfReach(EntityNPCInterface npc, Path path, @Nullable LivingEntity target)
    {
        Vec3 goal = Vec3.atBottomCenterOf(path.getTarget());
        Vec3 way = goal.subtract(npc.position());
        int left = path.isDone() ? 0 : path.getNodeCount() - path.getNextNodeIndex();
        if (path.canReach())
            return left >= DETOUR_LENGTH && left > DETOUR * way.length() ? Optional.of(goal) : Optional.empty();
        // Objectives lie on the surface: one under a roof is reached below it. Only a target is worth a climb straight up.
        boolean pursuit = target != null && target.position().distanceTo(goal) < THERE;
        double distance = pursuit ? way.length() : way.horizontalDistance();
        return left <= PATH_END && distance > THERE ? Optional.of(goal) : Optional.empty();
    }

    /** @return where the NPC leaps in a fight, now and then, while it closes in on a target it sees */
    private static Optional<Vec3> leap(EntityNPCInterface npc, LivingEntity target)
    {
        double distance = npc.distanceTo(target);
        if (distance < LEAP_NEAREST || distance > LEAP_FARTHEST || npc.getRandom().nextInt(LEAP_CHANCE) != 0 || !npc.getSensing().hasLineOfSight(target))
            return Optional.empty();
        Vec3 way = target.position().subtract(npc.position());
        float angle = (npc.getRandom().nextFloat() * 2F - 1F) * LEAP_ANGLE * Mth.DEG_TO_RAD;
        double share = Math.min(LEAP_LENGTH / distance, 0.5D);
        return Optional.of(npc.position().add(way.scale(share).yRot(angle)));
    }

    /** @return the flight to the goal, or to ground on the way there that brings the NPC nearer */
    private static Optional<JetpackCourse> course(EntityNPCInterface npc, Vec3 goal, boolean fighting, JetpackProperties jetpack, double seconds)
    {
        Vec3 from = npc.position();
        Vec3 way = new Vec3(goal.x - from.x, 0D, goal.z - from.z);
        double distance = way.length();
        double reach = Math.min(distance, seconds * jetpack.flightSpeed());
        Air air = air(npc);
        for (int i = 0; i < LANDINGS && reach - i * LANDING_STEP >= 0D; i++)
        {
            Vec3 spot = distance == 0D ? goal : from.add(way.scale((reach - i * LANDING_STEP) / distance));
            // On its way to a goal beyond its fuel it lands on any height; near the goal, not on a roof above it.
            double highest = reach < distance ? Math.max(from.y, goal.y) + GROUND_ABOVE : goal.y + LANDING_ABOVE;
            Vec3 landing = ground(npc.level(), spot, Math.min(from.y, goal.y) - GROUND_BELOW, highest);
            if (landing == null || landing.distanceTo(goal) > from.distanceTo(goal) - PROGRESS || fighting && !NpcCombatMovement.permits(npc, landing))
                continue;
            Optional<JetpackCourse> course = JetpackCourse.plan(air, from, landing, jetpack.climbSpeed(), jetpack.flightSpeed(), seconds);
            if (course.isPresent())
                return course;
        }
        return Optional.empty();
    }

    /** @return the highest place to stand in the column of a spot, leaves aside, or null without one */
    @Nullable
    private static Vec3 ground(Level level, Vec3 spot, double lowest, double highest)
    {
        BlockPos.MutableBlockPos stand = new BlockPos.MutableBlockPos();
        for (int y = Mth.floor(highest); y >= Mth.floor(lowest); y--)
        {
            stand.set(spot.x, y, spot.z);
            if (NpcCover.standable(level, stand) && level.getFluidState(stand).isEmpty() && !level.getBlockState(stand.below()).is(BlockTags.LEAVES))
                return Vec3.atBottomCenterOf(stand);
        }
        return null;
    }

    private static Air air(EntityNPCInterface npc)
    {
        // Lifted off the ground a little, so that standing on it does not count as being in it.
        AABB box = npc.getBoundingBox().move(npc.position().scale(-1D)).move(0D, 0.05D, 0D);
        return feet -> !npc.level().getBlockCollisions(npc, box.move(feet)).iterator().hasNext();
    }

    /** @return whether the NPC is on a flight that still needs thrust this tick */
    private static boolean flies(EntityNPCInterface npc, Pilot pilot)
    {
        if (pilot.course == null)
            return false;
        JetpackProperties jetpack = FlansJetpacks.getWorn(npc).orElse(null);
        if (jetpack == null || npc.level().getGameTime() - pilot.since > pilot.course.seconds() * TICKS_PER_SECOND + OVERDUE)
        {
            pilot.finish(npc);
            return false;
        }
        Vec3 velocity = pilot.course.steer(air(npc), npc.position(), jetpack.climbSpeed() / TICKS_PER_SECOND, jetpack.flightSpeed() / TICKS_PER_SECOND).orElse(null);
        if (velocity == null)
            return false;
        if (npc.getTarget() == null && velocity.horizontalDistanceSqr() > 1.0E-4D)
            face(npc, velocity);
        return FlansJetpacks.fly(npc, velocity);
    }

    private static void face(EntityNPCInterface npc, Vec3 heading)
    {
        float yaw = (float) (Mth.atan2(heading.z, heading.x) * Mth.RAD_TO_DEG) - 90F;
        npc.setYRot(yaw);
        npc.setYBodyRot(yaw);
        npc.setYHeadRot(yaw);
    }

    /** Slows a dangerous fall once the ground is as near as the jetpack needs to stop it, and holds it until the NPC lands. */
    private static void brake(EntityNPCInterface npc, @Nullable Pilot pilot)
    {
        boolean braking = pilot != null && pilot.braking;
        Vec3 motion = npc.getDeltaMovement();
        double falling = -motion.y;
        if (!braking && falling <= SAFE_FALL)
            return;
        JetpackProperties jetpack = FlansJetpacks.getWorn(npc).orElse(null);
        if (jetpack == null || !braking && (NpcModels.flan(npc) != null || !groundWithin(npc, stopping(falling, jetpack.thrust()).blocks() + BRAKE_MARGIN)))
            return;
        if (braking && falling <= SAFE_FALL && !groundWithin(npc, SETTLE_HEIGHT))
        {
            // Slow enough with height left: it falls on rather than hanging in the air until its fuel is gone.
            pilot.braking = false;
            return;
        }
        PILOTS.computeIfAbsent(npc, entity -> new Pilot()).braking = FlansJetpacks.fly(npc, new Vec3(motion.x, -LANDING_SPEED, motion.z));
    }

    /**
     * @param falling
     *            in blocks per tick
     * @param thrust
     *            lift as a multiple of gravity
     * @return what it takes to slow a fall down to the landing speed, as far as the jetpack is strong enough to
     */
    static Stopping stopping(double falling, double thrust)
    {
        double speed = falling;
        double blocks = 0D;
        int ticks = 0;
        while (speed > LANDING_SPEED && ticks < MAX_BRAKING)
        {
            speed -= thrust * GRAVITY;
            blocks += speed;
            speed = (speed + GRAVITY) * AIR_DRAG;
            ticks++;
        }
        return new Stopping(blocks, ticks);
    }

    private static boolean groundWithin(EntityNPCInterface npc, double distance)
    {
        Vec3 feet = npc.position();
        return npc.level().clip(new ClipContext(feet, feet.subtract(0D, distance, 0D), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, npc)).getType() != HitResult.Type.MISS;
    }

    /** The height a fall is slowed down over, and the ticks of thrust it takes. */
    record Stopping(double blocks, int ticks)
    {}

    private static final class Pilot
    {
        /** The flight the NPC is on, or null while it is on none. */
        @Nullable
        private JetpackCourse course;
        /** Whether the NPC is slowing a fall. */
        private boolean braking;
        /** Game time of the last take-off. */
        private long since;
        /** Game time from which the NPC looks for a flight again. */
        private long readyAt;

        /** Ends the flight of an NPC that is back on the ground, and tells whether it may look for another one. */
        private boolean ready(EntityNPCInterface npc)
        {
            braking = false;
            long now = npc.level().getGameTime();
            if (course != null && now - since > TAKE_OFF)
            {
                // Its path began where it took off.
                npc.getNavigation().stop();
                finish(npc);
            }
            return course == null && now >= readyAt;
        }

        private void finish(EntityNPCInterface npc)
        {
            if (course != null)
                readyAt = npc.level().getGameTime() + REST;
            course = null;
            braking = false;
        }
    }
}
