package com.wolffsmod.npcs.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.wolffsmod.npcs.diag.NpcBudgets;
import com.wolffsmod.npcs.diag.NpcProfiler;
import com.wolffsmod.npcs.diag.NpcWatch;
import com.wolffsmod.npcs.mounts.NpcMounts;
import com.wolffsmod.npcs.sim.NpcFlightPaths;
import com.wolffsmod.npcs.sim.NpcMobility;
import com.wolffsmod.npcs.sim.NpcPathWorkers;
import com.wolffsmod.npcs.sim.NpcPathWorkers.FollowPath;
import com.wolffsmod.npcs.sim.NpcPursuit;
import com.wolffsmod.npcs.tactics.NpcSafetyState;
import com.wolffsmod.npcs.tactics.NpcTacticState;
import noppes.npcs.entity.EntityNPCInterface;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.navigation.FlyingPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.PathNavigationRegion;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.level.pathfinder.PathFinder;

import java.util.Set;
import java.util.function.BooleanSupplier;

/**
 * Every navigator an NPC may use: Custom NPCs' own on the ground, vanilla's in the air and in water.
 *
 * <ul>
 * <li>Diagnostics: while a benchmark or the profiler measures, every path search of an NPC is timed, the failed ones are
 * counted and the slow ones are recorded; an NPC whose live statistics an editor shows has its own searches counted. A
 * call that keeps its path or may not search is not a search.</li>
 * <li>Limits: with a path search limit set for the whole server, an NPC search over it finds no path this time and is
 * tried again later; overdue searches share a bounded extra allowance. The searches of a horse an NPC rides count as the
 * NPC's.</li>
 * <li>Worker searches: with {@link NpcPathWorkers} on, an NPC search is handed to a worker thread and its path taken up
 * on a later tick, so the NPC keeps the path it has instead of the server thread waiting for a new one. At most one
 * search of a navigator runs at a time, superseded requests are cancelled, and overload defers new work. A worker
 * failure keeps its synchronous fallback, under the path budget. A move order that got no path while its search ran
 * follows the path once it is found, even if nothing asks for it again; another path set meanwhile supersedes it.</li>
 * <li>Followers distinguish a deferred path search from a failed move, and take up the path while their owner moves. Goals
 * that give a destination up without a path, as boarding a driveable or manning a gun does, ask the same of their order.</li>
 * <li>Aircraft: a plane, and a helicopter that sees its goal, take a straight path to it instead of searching, which is
 * not a search either; see {@link NpcFlightPaths}.</li>
 * <li>Efficient path searches in the air: as on the ground, a search reaches only as far as its goal plus the detour
 * margin, and a pursuit keeps its path for the retry interval. Custom NPCs' own ground navigator does this itself.</li>
 * </ul>
 *
 * The path search is wrapped rather than redirected: only one mod may redirect a call, and others redirect this one.
 */
@Mixin(PathNavigation.class)
// The (Object) casts are required: the mixin class itself is unrelated to the navigator subclasses until merged, which
// IntelliJ takes for an instanceof that can never hold.
@SuppressWarnings({"AddedMixinMembersNamePattern", "java:S1905", "ConstantValue"})
public abstract class PathNavigationMixin implements NpcPathWorkers.Navigator
{
    @Unique
    private static final String WOLFFSMODNPCS_CREATE_PATH = "createPath(Ljava/util/Set;IZIF)Lnet/minecraft/world/level/pathfinder/Path;";
    @Unique
    private static final String WOLFFSMODNPCS_FIND_PATH = "Lnet/minecraft/world/level/pathfinder/PathFinder;findPath(Lnet/minecraft/world/level/PathNavigationRegion;Lnet/minecraft/world/entity/Mob;Ljava/util/Set;FIF)Lnet/minecraft/world/level/pathfinder/Path;";

    @Shadow @Final
    protected Mob mob;
    @Shadow @Final
    protected Level level;
    @Shadow
    protected double speedModifier;
    @Shadow @Nullable
    protected Path path;
    /** Zero doubles as "not measuring": the clock never reads it in practice. */
    @Unique
    private long wolffsmodnpcsSearchStarted;
    /** Game time a path search was first put off by the server's limit, or {@link Long#MIN_VALUE} while none waits. */
    @Unique
    private long wolffsmodnpcsPathWaitingSince = Long.MIN_VALUE;
    /**
     * This navigator's search on a worker thread, or null while none runs. The worker owns a separate path finder and
     * evaluator, so path following can keep using the navigator's evaluator on the server thread.
     */
    @Unique @Nullable
    private NpcPathWorkers.Search wolffsmodnpcsPathSearch;
    /** Speed of the move order waiting for {@link #wolffsmodnpcsPathSearch}, or NaN while nothing waits to move along it. */
    @Unique
    private double wolffsmodnpcsPendingSpeed = Double.NaN;
    /** Whether the last search was deferred by the path budget or worker queue. */
    @Unique
    private boolean wolffsmodnpcsSearchDeferred;
    @Unique @Nullable
    private Entity wolffsmodnpcsFollowTarget;
    /** Pending worker search or a completed failed move to report to the follow goal on its next update. */
    @Unique @Nullable
    private FollowPath wolffsmodnpcsFollowResult;
    /** Created on the first pursuit of an NPC in the air, so that other mobs' navigators carry none. */
    @Unique @Nullable
    private NpcPursuit wolffsmodnpcsPursuit;

    // Diagnostics

    @Inject(method = WOLFFSMODNPCS_CREATE_PATH, at = @At(value = "INVOKE", target = WOLFFSMODNPCS_FIND_PATH))
    private void wolffsmodnpcsSearchStarts(Set<BlockPos> targets, int regionOffset, boolean offsetUpward, int accuracy, float followRange, CallbackInfoReturnable<Path> callback)
    {
        boolean measured = !level.isClientSide && mob instanceof EntityNPCInterface && (NpcProfiler.server() || NpcWatch.watched(mob));
        wolffsmodnpcsSearchStarted = measured ? System.nanoTime() : 0L;
    }

    @Inject(method = WOLFFSMODNPCS_CREATE_PATH, at = @At("RETURN"))
    private void wolffsmodnpcsSearchEnds(Set<BlockPos> targets, int regionOffset, boolean offsetUpward, int accuracy, float followRange, CallbackInfoReturnable<Path> callback)
    {
        long started = wolffsmodnpcsSearchStarted;
        if (started == 0L)
            return;
        wolffsmodnpcsSearchStarted = 0L;
        long nanos = System.nanoTime() - started;
        Path found = callback.getReturnValue();
        NpcWatch.pathSearch(mob, nanos, found == null ? 0 : found.getNodeCount());
        if (!NpcProfiler.server())
            return;
        double nearest = Double.MAX_VALUE;
        for (BlockPos target : targets)
            nearest = Math.min(nearest, target.distToCenterSqr(mob.getX(), mob.getY(), mob.getZ()));
        NpcProfiler.pathSearch(level.getGameTime(), mob.getName().getString(), mob.getBlockX(), mob.getBlockY(), mob.getBlockZ(), targets.isEmpty() ? 0D : Math.sqrt(nearest), nanos, found != null);
    }

    // Limits

    // Mirrors the path finder's own call, plus the original operation a wrapper receives.
    @SuppressWarnings("java:S107")
    @WrapOperation(method = WOLFFSMODNPCS_CREATE_PATH, at = @At(value = "INVOKE", target = WOLFFSMODNPCS_FIND_PATH))
    private Path wolffsmodnpcsLimitPathSearches(PathFinder finder, PathNavigationRegion region, Mob searcher, Set<BlockPos> targets, float followRange, int accuracy, float maxVisitedNodes, Operation<Path> search)
    {
        MinecraftServer server = level.getServer();
        // A horse an NPC rides searches for the NPC. Without an allowance it keeps to the path it is on.
        if (server != null && NpcMounts.carriesNpc(searcher) && !wolffsmodnpcsMaySearch(server))
        {
            wolffsmodnpcsSearchDeferred = true;
            return wolffsmodnpcsUntimed(path != null && !path.isDone() ? path : null);
        }
        if (!(searcher instanceof EntityNPCInterface) || level.isClientSide || server == null)
            return search.call(finder, region, searcher, targets, followRange, accuracy, maxVisitedNodes);
        Path direct = NpcFlightPaths.direct(searcher, targets);
        if (direct != null)
            return wolffsmodnpcsUntimed(direct);
        // A pursuit result must never become the path of a retreat requested while that search was running.
        if (wolffsmodnpcsPathSearch != null)
            return wolffsmodnpcsWorkerSearch(finder, region, searcher, targets, followRange, accuracy, maxVisitedNodes, search);
        if (!wolffsmodnpcsMaySearch(server))
        {
            wolffsmodnpcsSearchDeferred = true;
            return wolffsmodnpcsUntimed(null);
        }
        NpcPathWorkers.Submission submitted = NpcPathWorkers.submit(finder, region, searcher, targets, followRange, accuracy, maxVisitedNodes, wolffsmodnpcsUrgentPath());
        wolffsmodnpcsPathSearch = submitted.search();
        // Only a move order that follows this request waits for its path; a search asked for its own sake does not.
        wolffsmodnpcsPendingSpeed = Double.NaN;
        // A search handed to a worker is timed and counted when it is taken up, not now.
        return wolffsmodnpcsPathSearch != null || submitted.deferred() ? wolffsmodnpcsPendingPath(targets) : search.call(finder, region, searcher, targets, followRange, accuracy, maxVisitedNodes);
    }

    @Unique
    private boolean wolffsmodnpcsUrgentPath()
    {
        if (!(mob instanceof NpcTacticState.Holder holder))
            return false;
        NpcSafetyState safety = holder.wolffsmodnpcsTacticState().getSafety();
        return safety.getAction() == NpcSafetyState.Action.EVADE || safety.getAction() == NpcSafetyState.Action.RETREAT || safety.getAction() == NpcSafetyState.Action.HIDE;
    }

    /** Keep a usable path only when it belongs to the destination still being requested. */
    @Unique
    @Nullable
    private Path wolffsmodnpcsPendingPath(Set<BlockPos> targets)
    {
        wolffsmodnpcsSearchDeferred = true;
        boolean matches = path != null && !path.isDone() && path.getTarget() != null && targets.contains(path.getTarget());
        return wolffsmodnpcsUntimed(matches ? path : null);
    }

    @Inject(method = "stop", at = @At("HEAD"))
    private void wolffsmodnpcsCancelPathSearch(CallbackInfo callback)
    {
        wolffsmodnpcsCancelSearch();
        wolffsmodnpcsFollowTarget = null;
        wolffsmodnpcsPathWaitingSince = Long.MIN_VALUE;
    }

    @Unique
    private void wolffsmodnpcsCancelSearch()
    {
        if (wolffsmodnpcsPathSearch != null)
        {
            wolffsmodnpcsPathSearch.cancel();
            wolffsmodnpcsPathSearch = null;
        }
        wolffsmodnpcsPendingSpeed = Double.NaN;
        wolffsmodnpcsFollowResult = null;
    }

    @Override
    public FollowPath wolffsmodnpcsFollow(Entity target, double speed)
    {
        if (wolffsmodnpcsFollowTarget != null && wolffsmodnpcsFollowTarget != target)
            wolffsmodnpcsCancelSearch();
        wolffsmodnpcsFollowTarget = target;
        if (wolffsmodnpcsFollowResult == FollowPath.PENDING)
            return FollowPath.PENDING;
        if (wolffsmodnpcsFollowResult == FollowPath.FAILED)
        {
            wolffsmodnpcsFollowResult = null;
            return FollowPath.FAILED;
        }
        wolffsmodnpcsSearchDeferred = false;
        boolean moving = moveTo(target, speed);
        if (!wolffsmodnpcsSearchDeferred)
            return moving ? FollowPath.STARTED : FollowPath.FAILED;
        if (wolffsmodnpcsPathSearch != null)
        {
            // moveTo(Entity) can return before calling moveTo(Path) when the worker is still searching.
            wolffsmodnpcsPendingSpeed = speed;
            wolffsmodnpcsFollowResult = FollowPath.PENDING;
        }
        return FollowPath.PENDING;
    }

    @Override
    public boolean wolffsmodnpcsOrder(BooleanSupplier order)
    {
        wolffsmodnpcsSearchDeferred = false;
        return order.getAsBoolean() || wolffsmodnpcsSearchDeferred;
    }

    @Shadow
    public abstract boolean moveTo(Entity entity, double speed);

    /**
     * A move order that got no path while its search runs waits for it at its speed; another path supersedes the search.
     * Passing the path already followed is no other path: a pursuit keeps it while its next search runs.
     */
    @Inject(method = "moveTo(Lnet/minecraft/world/level/pathfinder/Path;D)Z", at = @At("HEAD"))
    private void wolffsmodnpcsAwaitPathSearch(@Nullable Path requested, double speed, CallbackInfoReturnable<Boolean> callback)
    {
        if (wolffsmodnpcsPathSearch == null)
            return;
        if (requested == null)
            wolffsmodnpcsPendingSpeed = speed;
        else if (requested != path)
            wolffsmodnpcsCancelSearch();
    }

    @Override
    public void wolffsmodnpcsTakeUpPathSearch()
    {
        NpcPathWorkers.Search running = wolffsmodnpcsPathSearch;
        if (running == null || !running.done() || Double.isNaN(wolffsmodnpcsPendingSpeed))
            return;
        boolean following = wolffsmodnpcsFollowResult == FollowPath.PENDING;
        double speed = wolffsmodnpcsPendingSpeed;
        wolffsmodnpcsPendingSpeed = Double.NaN;
        wolffsmodnpcsFollowResult = null;
        // Keep a failed worker search for the follow goal's budgeted synchronous retry.
        if (following && running.failed())
            return;
        wolffsmodnpcsPathSearch = null;
        // A failed worker leaves the destination to the next request, which searches on the server thread.
        Path found = running.failed() ? null : running.path();
        boolean moving = found != null && moveTo(found, speed);
        if (following && !moving)
            wolffsmodnpcsFollowResult = FollowPath.FAILED;
    }

    @Shadow
    public abstract boolean moveTo(@Nullable Path path, double speed);

    /** Marks the call as no path search of this tick, so that nothing is timed, counted or recorded for it. */
    @Unique
    @Nullable
    private Path wolffsmodnpcsUntimed(@Nullable Path path)
    {
        wolffsmodnpcsSearchStarted = 0L;
        return path;
    }

    /**
     * @return the path of this navigator's worker search, null while it is still running and the NPC keeps the path it
     *         has, or a fresh search on the server thread when the worker failed
     */
    // Mirrors the path finder's own call, whose arguments a server-thread search has to pass on unchanged.
    @SuppressWarnings("java:S107")
    @Unique
    @Nullable
    private Path wolffsmodnpcsWorkerSearch(PathFinder finder, PathNavigationRegion region, Mob searcher, Set<BlockPos> targets, float followRange, int accuracy, float maxVisitedNodes, Operation<Path> search)
    {
        NpcPathWorkers.Search running = wolffsmodnpcsPathSearch;
        if (running == null)
            return wolffsmodnpcsPendingPath(targets);
        boolean precise = searcher instanceof NpcTacticState.Holder holder && holder.wolffsmodnpcsTacticState().getSafety().getAction() != NpcSafetyState.Action.NONE;
        if (!running.matches(targets, precise))
        {
            wolffsmodnpcsCancelSearch();
            return wolffsmodnpcsLimitPathSearches(finder, region, searcher, targets, followRange, accuracy, maxVisitedNodes, search);
        }
        if (!running.done() || running.failed() && !wolffsmodnpcsMaySearch(java.util.Objects.requireNonNull(level.getServer())))
            return wolffsmodnpcsPendingPath(targets);
        wolffsmodnpcsPathSearch = null;
        wolffsmodnpcsPendingSpeed = Double.NaN;
        wolffsmodnpcsFollowResult = null;
        // A worker that failed leaves its search to the server thread, which is timed and counted as usual.
        return running.failed() ? search.call(finder, region, searcher, targets, followRange, accuracy, maxVisitedNodes) : wolffsmodnpcsUntimed(running.path());
    }

    /**
     * @return whether the server's path search limit lets this navigator search now; one that may not remembers since when
     *         it waits, and qualifies for the bounded overdue allowance after a second
     */
    @Unique
    private boolean wolffsmodnpcsMaySearch(MinecraftServer server)
    {
        long now = level.getGameTime();
        long waited = wolffsmodnpcsPathWaitingSince == Long.MIN_VALUE ? 0L : now - wolffsmodnpcsPathWaitingSince;
        if (NpcBudgets.pathSearch(server, waited))
        {
            wolffsmodnpcsPathWaitingSince = Long.MIN_VALUE;
            return true;
        }
        if (wolffsmodnpcsPathWaitingSince == Long.MIN_VALUE)
            wolffsmodnpcsPathWaitingSince = now;
        return false;
    }

    // Efficient path searches in the air

    @ModifyVariable(method = WOLFFSMODNPCS_CREATE_PATH, at = @At("HEAD"), argsOnly = true)
    private float wolffsmodnpcsAirSearchRange(float followRange, Set<BlockPos> targets)
    {
        return wolffsmodnpcsFliesNpc() ? NpcMobility.searchRange(mob, targets, followRange) : followRange;
    }

    @Inject(method = "moveTo(Lnet/minecraft/world/entity/Entity;D)Z", at = @At("HEAD"), cancellable = true)
    private void wolffsmodnpcsAirPursuit(Entity entity, double speed, CallbackInfoReturnable<Boolean> callback)
    {
        if (!wolffsmodnpcsFliesNpc())
            return;
        if (wolffsmodnpcsPursuit == null)
            wolffsmodnpcsPursuit = new NpcPursuit();
        if (wolffsmodnpcsPursuit.keeps(mob, entity, level.getGameTime(), path != null && !path.isDone()))
        {
            speedModifier = speed;
            callback.setReturnValue(true);
        }
    }

    /** @return whether this is the navigator of an NPC in the air, on the server */
    @Unique
    private boolean wolffsmodnpcsFliesNpc()
    {
        return (Object) this instanceof FlyingPathNavigation && mob instanceof EntityNPCInterface && !level.isClientSide;
    }
}
