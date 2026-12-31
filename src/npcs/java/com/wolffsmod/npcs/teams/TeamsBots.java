package com.wolffsmod.npcs.teams;

import com.flansmodultimate.api.teams.*;
import com.flansmodultimate.api.teams.ITeamsRespawnRule.Reason;
import com.wolffsmod.npcs.NpcsMod;
import com.wolffsmod.npcs.combat.NpcAirCombat;
import com.wolffsmod.npcs.model.FlanModelEntity;
import com.wolffsmod.npcs.model.FlanModelNpcs;
import com.wolffsmod.npcs.properties.NpcCorpses;
import com.wolffsmod.npcs.services.NpcServices;
import com.wolffsmod.npcs.sim.NpcTargetRules;
import com.wolffsmod.npcs.sim.NpcTargetSearch;
import com.wolffsmod.npcs.tactics.*;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import noppes.npcs.entity.EntityCustomNpc;
import noppes.npcs.entity.EntityNPCInterface;
import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import java.util.random.RandomGenerator;

/**
 * Runs the bots of Teams rounds. When a round with bots starts, each team's force is raised from the round's settings:
 * loose infantry, squads and vehicles, spawned at the team's spawn points and vehicle spawners and assigned to the team.
 * Fallen bots come back while the settings, budgets and tickets allow; every side's commander gives its squads tasks;
 * the bots appear on the scoreboard; and when the round ends, they are removed. Server thread.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class TeamsBots implements ITeamsListener, ITeamsSpawnProvider
{
    private static final TeamsBots INSTANCE = new TeamsBots();
    /** Bots added to the level each tick at most, so a large force arrives over a few seconds instead of in one tick. */
    private static final int SPAWNS_PER_TICK = 2;
    private static final int UPKEEP_INTERVAL = 20;
    private static final int COMMAND_INTERVAL = 40;
    private static final int SWEEP_INTERVAL = 200;
    /** Ticks a fallen bot's body stays before it is removed. */
    private static final int BODY_TICKS = 60;
    /** Ticks a destroyed vehicle bot's body stays at most, long enough for its ammunition to finish cooking off before a wreck takes its place. */
    private static final int VEHICLE_BODY_TICKS = 160;
    /** Ticks a bot may be missing from a loaded chunk before it counts as lost. */
    private static final int LOST_TICKS = 100;
    /** Ticks before a spawn that found no spawn point is tried again. */
    private static final int RETRY_TICKS = 200;
    /** Blocks from where its duty sends it within which a bot counts as there. */
    private static final double DUTY_ARRIVAL = 2D;
    /** Blocks beyond the objective it holds within which a soldier prepares its side's minefield. */
    private static final double MINE_RANGE = 32D;

    @Nullable
    private BotBattle round;

    /** Hooks the bots into Teams rounds; called once while the module is constructed. */
    public static void register()
    {
        com.flansmodultimate.api.commandcentre.FlansCommandCentre.addPresets(BotSettingsPresets.KEY, new BotSettingsPresets());
        FlansTeams.addListener(INSTANCE);
        FlansTeams.addSpawnProvider(INSTANCE);
        NpcTargetSearch.setPriority(BotTargeting::rank);
        NpcCombatPolicy.overrides(npc -> BotBattles.of(npc).map(battle -> battle.getSettings().getTacticalProfile()).orElse(NpcTacticalProfile.INHERIT));
    }

    public static void serverTick(MinecraftServer server)
    {
        BotMarkerDisplay.tick(server);
        // Skirmishes are taken back after a restart before the sweep could take their bots for leftovers.
        Skirmishes.tick(server);
        Wars.tick(server);
        INSTANCE.tick(server);
    }

    /**
     * Lets go of the round as the server stops. Its bots stay in the world, saved with their chunks and with the round
     * store, to be taken back when the same playing resumes.
     */
    public static void serverStopping(MinecraftServer server)
    {
        if (INSTANCE.round != null)
        {
            BotRoundStore.get(server).setDirty();
            BotBattles.remove(INSTANCE.round);
        }
        INSTANCE.round = null;
        BotFactions.tearDown();
        forgetDuties(server);
        Skirmishes.serverStopping(server);
        Wars.serverStopping();
        BotMarkerDisplay.clear();
    }

    private static void forgetDuties(MinecraftServer server)
    {
        BotRadio.forget();
        BotDuties.forget();
        NpcSuppression.forget(server);
        BotRoles.forget();
    }

    /** A player leading a squad may come back on it, or at its rally point, as they chose. */
    @Override
    public Optional<Vec3> spawnPosition(ITeamsLiveRound live, ServerPlayer player, ITeam team, Reason reason)
    {
        BotBattle current = round;
        if (current == null || !current.getInstance().equals(live.getInstanceId()) || player.getServer() == null)
            return Optional.empty();
        return BotLeaders.spawnFor(player.getServer(), current, player, ThreadLocalRandom.current());
    }

    /**
     * @return where an NPC should go: for its duty, such as healing an ally or falling back, or else, for a bot, for its
     *         squad's task; empty while it has neither
     */
    static Optional<BotCommander.Order> orderFor(EntityNPCInterface npc)
    {
        MinecraftServer server = npc.getServer();
        if (server == null)
            return Optional.empty();
        Optional<BotCommander.Order> transport = SquadTransports.order(npc);
        if (transport.isPresent())
            return transport;
        Vec3 service = NpcServices.destination(npc);
        if (service != null)
            return Optional.of(new BotCommander.Order(service, DUTY_ARRIVAL, BotRole.INFANTRY, SquadTask.Kind.HOLD));
        Optional<BotCommander.Order> duty = BotDuties.destination(npc).map(spot -> new BotCommander.Order(spot, DUTY_ARRIVAL, BotRole.INFANTRY, SquadTask.Kind.HOLD));
        if (duty.isPresent() || BotBattles.isEmpty() || !BotTag.isBot(npc))
            return duty;
        return BotBattles.of(npc).flatMap(battle -> BotCommander.order(server, battle, npc));
    }

    /** A mission uses reported positions only; the aircraft acquires a live target itself once it can see one. */
    public static Optional<NpcAirCombat.Mission> airMission(EntityNPCInterface npc)
    {
        Optional<BotCommander.Order> order = orderFor(npc).filter(found -> found.role().flies());
        return order.map(found -> BotAirMissions.assign(npc, found.spot(), found.kind() == SquadTask.Kind.PATROL));
    }

    /** Whether this battle allows soldiers to deploy and man placed guns; ordinary NPCs keep their own setting. */
    public static boolean mayManEmplacements(EntityNPCInterface npc)
    {
        return BotTag.read(npc).flatMap(data -> BotBattles.get(data.instance())).map(battle -> battle.getSettings().isEmplacements()).orElse(true);
    }

    /** Whether a battle bot consumes ammunition; ordinary NPCs keep their own switch. Server thread. */
    public static boolean consumesAmmo(EntityNPCInterface npc, boolean own)
    {
        return BotBattles.of(npc).map(battle -> battle.getSettings().isConsumeAmmo()).orElse(own);
    }

    /** When the battle lets its bots fire at aircraft; ordinary NPCs, and bots of a battle that leaves it to them, inherit. Server thread. */
    public static AirTargets.Choice airTargets(EntityNPCInterface npc)
    {
        return BotBattles.of(npc).map(battle -> battle.getSettings().getAirTargets()).orElse(AirTargets.Choice.INHERIT);
    }

    /** Whether allied players may deploy into seats occupied by bots of this battle. */
    public static boolean playerSeatDeployment(EntityNPCInterface npc)
    {
        return BotTag.read(npc).flatMap(data -> BotBattles.get(data.instance())).map(battle -> battle.getSettings().isPlayerSeatDeployment()).orElse(true);
    }

    /** Whether the NPC is a bot of a running battle, which goes where its squad is ordered rather than keeping to a place of its own. */
    public static boolean underOrders(EntityNPCInterface npc)
    {
        return BotTag.isBot(npc) && BotBattles.of(npc).isPresent();
    }

    /** Whether this NPC occupies the physical commander slot of its battle. */
    public static boolean isCommander(EntityNPCInterface npc)
    {
        return BotBattles.of(npc).flatMap(battle -> BotBattles.slotOf(battle, npc)).filter(slot -> slot.getSource() == BotSlot.Source.COMMANDER).isPresent();
    }

    /** Shares a fresh sighting or incoming-fire report with the observer's side, never following a hidden contact. */
    public static void reportContact(EntityNPCInterface observer, LivingEntity enemy)
    {
        reportContact(observer, enemy, false);
    }

    /** Confirmed incoming fire or a visible attack approach calls for interception, including a player-piloted aircraft. */
    public static void reportAirAttack(EntityNPCInterface observer, LivingEntity enemy)
    {
        reportContact(observer, enemy, true);
    }

    private static void reportContact(EntityNPCInterface observer, LivingEntity enemy, boolean airAttack)
    {
        if (observer.level().isClientSide || enemy.level() != observer.level())
            return;
        BotBattles.of(observer).ifPresent(battle ->
        {
            if (!Objects.equals(battle.getGround().dimension(), observer.level().dimension()))
                return;
            int side = BotBattles.slotOf(battle, observer).map(slot -> battle.sideOf(slot.getTeam())).orElse(-1);
            if (side >= 0 && battle.getGround().areEnemies(observer, enemy))
            {
                boolean air = NpcInfantryAirDefense.airborne(enemy);
                boolean intercept = air && (airAttack || enemy instanceof Mob mob && mob.getTarget() != null && battle.getGround().sideOf(mob.getTarget()) == side);
                battle.getIntelligence().report(side, enemy.getUUID(), enemy.position(), BotTargeting.armoured(battle, enemy), observer.level().getGameTime(), air, intercept);
            }
        });
    }

    public static boolean reportedAirThreat(EntityNPCInterface observer, LivingEntity enemy)
    {
        return BotBattles.of(observer).map(battle ->
        {
            int side = BotBattles.slotOf(battle, observer).map(slot -> battle.sideOf(slot.getTeam())).orElse(-1);
            return battle.getIntelligence().intercept(side, enemy.getUUID(), observer.level().getGameTime());
        }).orElse(false);
    }

    /** A report prompts a local sight check, never a shot at a hidden contact or a chase outside the mount's firing arc. */
    @Nullable
    public static LivingEntity airDefenseTarget(EntityNPCInterface observer, @Nullable LivingEntity current, double range, java.util.function.Predicate<LivingEntity> usable)
    {
        if (!(observer.level() instanceof ServerLevel level))
            return current;
        if (current != null && current.isAlive() && observer.distanceToSqr(current) <= range * range && reportedAirThreat(observer, current) && observer.getSensing().hasLineOfSight(current)
            && usable.test(current))
            return current;
        return BotBattles.of(observer).map(battle ->
        {
            int side = BotBattles.slotOf(battle, observer).map(slot -> battle.sideOf(slot.getTeam())).orElse(-1);
            for (BotIntelligence.Contact contact : battle.getIntelligence().contacts(side, level.getGameTime()))
            {
                if (!contact.intercept() || !contact.airborne())
                    continue;
                Entity entity = level.getEntity(contact.enemy());
                if (entity instanceof LivingEntity enemy && enemy.isAlive() && observer.distanceToSqr(enemy) <= range * range && battle.getGround().areEnemies(observer, enemy)
                    && NpcTargetRules.mayTarget(observer, enemy) && observer.getSensing().hasLineOfSight(enemy) && usable.test(enemy))
                    return enemy;
            }
            return current;
        }).orElse(current);
    }

    /**
     * A spot of its side's minefield for a soldier holding an objective, which it keeps until it lays its mine there or
     * gives it up. Only infantry bots of a battle whose minefields are switched on prepare one, and only while they hold
     * ground they have reached; a spot in unloaded terrain is passed over rather than loading it.
     *
     * @param armour
     *            whether the soldier carries a mine that answers to vehicles alone
     * @return the spot, or empty while the soldier should lay no prepared mine
     */
    public static Optional<Vec3> minePost(EntityNPCInterface npc, boolean armour)
    {
        if (!(npc.level() instanceof ServerLevel level) || !BotTag.isBot(npc))
            return Optional.empty();
        BotCommander.Order order = orderFor(npc).orElse(null);
        if (order == null || order.role() != BotRole.INFANTRY || !BotCommander.holds(order.kind()))
            return Optional.empty();
        double reach = order.radius() + MINE_RANGE;
        if (npc.position().subtract(order.centre()).horizontalDistanceSqr() > reach * reach)
            return Optional.empty();
        return battleMinefields(npc).flatMap(minefields -> minefields.claim(sideOf(npc), npc.getUUID(), armour, npc.position(), level.getGameTime())).flatMap(spot -> onGround(level, spot));
    }

    /** Records a mine a soldier laid, so that its side lays no second one on the same spot. Server thread. */
    public static void mineLaid(EntityNPCInterface npc, Vec3 spot)
    {
        battleMinefields(npc).ifPresent(minefields -> minefields.laid(sideOf(npc), npc.getUUID(), spot, npc.level().getGameTime()));
    }

    /** Gives up a spot a soldier did not mine, so that another soldier of its side may take it. Server thread. */
    public static void releaseMinePost(EntityNPCInterface npc)
    {
        battleMinefields(npc).ifPresent(minefields -> minefields.release(npc.getUUID()));
    }

    private static Optional<BotMinefields> battleMinefields(EntityNPCInterface npc)
    {
        return BotTag.isBot(npc) ? BotBattles.of(npc).filter(battle -> battle.getSettings().isMinefields()).map(BotBattle::getMinefields) : Optional.empty();
    }

    private static int sideOf(EntityNPCInterface npc)
    {
        return BotBattles.of(npc).map(battle -> BotBattles.slotOf(battle, npc).map(slot -> battle.sideOf(slot.getTeam())).orElse(-1)).orElse(-1);
    }

    /** @return the spot on the surface below or above it, or empty where the terrain is not loaded */
    private static Optional<Vec3> onGround(ServerLevel level, Vec3 spot)
    {
        BlockPos position = BlockPos.containing(spot);
        if (!level.hasChunkAt(position))
            return Optional.empty();
        return Optional.of(new Vec3(spot.x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, position.getX(), position.getZ()), spot.z));
    }

    /** A battle order or ordinary NPC duty retained by the shared infantry combat movement. Server thread. */
    public static Optional<NpcCombatIntent> combatIntent(EntityNPCInterface npc)
    {
        return orderFor(npc).filter(order -> order.role() == BotRole.INFANTRY).map(BotCommander.Order::combatIntent);
    }

    /** A squad member covers its moving or reloading allies; non-battle NPCs retain their existing local coordination. */
    public static Optional<Boolean> coveringFire(EntityNPCInterface npc, long now)
    {
        return combatSquad(npc).map(entry -> entry.squad().getCombat().decisions().covers(BotSquadCombat.snapshot(npc, now), entry.members(npc, now), now));
    }

    /**
     * Whether an autonomous squad soldier still travelling to its objective walks on while it fires at a distant target,
     * instead of standing to fight it or chasing it; see {@link SquadTactics#transit}. Reads cached orders only.
     */
    public static boolean movesUnderFire(EntityNPCInterface npc)
    {
        LivingEntity target = npc.getTarget();
        if (target == null || !target.isAlive() || target.level() != npc.level() || NpcDuties.retreating(npc) || !NpcCombatMovement.allowed(npc))
            return false;
        BotSquad squad = combatSquad(npc).map(CombatSquad::squad).orElse(null);
        if (squad == null || squad.getOrder() != null || squad.getTask() == null)
            return false;
        return orderFor(npc).filter(order -> order.role() == BotRole.INFANTRY)
            .map(order -> SquadTactics.transit(squad.getTactics().getPhase(), order.kind(), npc.position(), order.spot(), order.arrival(), target.position(), NpcSuppression.isPinned(npc)))
            .orElse(false);
    }

    /** @return whether the NPC is a soldier of a squad that acts on its commander's plan, with no order of a player */
    public static boolean inAutonomousSquad(EntityNPCInterface npc)
    {
        return combatSquad(npc).map(CombatSquad::squad).filter(squad -> squad.getOrder() == null && squad.getTask() != null).isPresent();
    }

    /** Leadership orders are cached by the commander; reading them never samples combat or starts a path search. */
    public static Optional<Vec3> squadWithdrawal(EntityNPCInterface npc)
    {
        return combatSquad(npc).filter(entry -> entry.squad().getOrder() == null && entry.squad().getTask() != null)
            .map(entry -> entry.squad().getTactics().order(entry.squad().getTask(), npc.getUUID())).filter(SquadTactics.Directive::retreat).map(SquadTactics.Directive::spot);
    }

    /** Only a squad leader can request rerouting, and repeated reports have a squad-local cooldown. */
    static void reportSquadRouteFailure(EntityNPCInterface npc, long now)
    {
        combatSquad(npc).filter(entry -> entry.squad().getOrder() == null).ifPresent(entry -> entry.squad().getTactics().blocked(npc.getUUID(), now));
    }

    /** The team's explicit or equipment-derived class role, including overrides changed during a round. */
    public static Optional<BotSettings.ClassRole> classRole(EntityNPCInterface npc)
    {
        return BotBattles.of(npc)
            .flatMap(battle -> BotBattles.slotOf(battle, npc).filter(slot -> !slot.isVehicle()).map(slot -> BotRoles.of(battle.getSettings().team(slot.getTeam()), slot.getRole())));
    }

    /** Whether another member of this squad already occupies or has reserved the candidate cover. */
    public static boolean coverAvailable(EntityNPCInterface npc, BlockPos point, long now)
    {
        return combatSquad(npc).map(entry -> entry.squad().getCombat().decisions().available(npc.getUUID(), point, entry.members(npc, now), now)).orElse(true);
    }

    /** Claims cover until renewed or expired. It cannot displace a squadmate's live reservation. */
    public static boolean claimCover(EntityNPCInterface npc, BlockPos point, long now)
    {
        LivingEntity enemy = npc.getTarget();
        return combatSquad(npc).map(entry -> entry.squad().getCombat().decisions().claim(npc.getUUID(), enemy == null ? -1 : enemy.getId(), point, entry.members(npc, now), now)).orElse(true);
    }

    public static void releaseCover(EntityNPCInterface npc)
    {
        combatSquad(npc).ifPresent(entry -> entry.squad().getCombat().decisions().release(npc.getUUID()));
    }

    private record CombatSquad(BotBattle battle, BotSquad squad)
    {
        List<SquadCombat.Member> members(EntityNPCInterface npc, long now)
        {
            return squad.getCombat().members(npc, battle, squad, now);
        }
    }

    private static Optional<CombatSquad> combatSquad(EntityNPCInterface npc)
    {
        if (npc.level().isClientSide || npc.isPassenger())
            return Optional.empty();
        return BotBattles.of(npc).filter(battle -> Objects.equals(battle.getGround().dimension(), npc.level().dimension())).flatMap(battle -> BotBattles.slotOf(battle, npc)
            .map(slot -> battle.getSquads().get(slot.getSquad())).filter(squad -> squad.getRole() == BotRole.INFANTRY && !squad.isDisbanded()).map(squad -> new CombatSquad(battle, squad)));
    }

    /** @return the bots of the round being played, for commands; empty between rounds */
    static Optional<BotBattle> current()
    {
        return Optional.ofNullable(INSTANCE.round);
    }

    /** Removes every bot of the round now; the force is raised again by the next upkeep while bots are enabled. */
    static int clear(MinecraftServer server)
    {
        BotBattle current = INSTANCE.round;
        if (current == null)
            return 0;
        int removed = removeAll(server, current);
        current.getSlots().clear();
        current.getSquads().clear();
        current.getQueue().clear();
        current.getSlotOfEntity().clear();
        current.getIntelligence().clear();
        return removed;
    }

    private void tick(MinecraftServer server)
    {
        Optional<ITeamsLiveRound> live = FlansTeams.getRunningRound();
        int tick = server.getTickCount();
        if (live.isEmpty())
        {
            if (round != null)
                end(server);
            else if (tick % SWEEP_INTERVAL == 0)
                sweep(server);
            return;
        }
        if (round == null || !round.getInstance().equals(live.get().getInstanceId()))
            begin(server, live.get());
        BotBattle current = Objects.requireNonNull(round);
        ServerLevel level = server.getLevel(live.get().getDimension());
        if (level == null)
            return;
        long now = level.getGameTime();
        RandomGenerator random = ThreadLocalRandom.current();
        if (tick % UPKEEP_INTERVAL == 0)
        {
            current.setSettings(BotSettings.load(live.get().getRound().getExtensionData(BotSettings.KEY)));
            if (current.getSettings().isEnabled() && current.getFactions().isEmpty())
                current.getFactions().putAll(BotFactions.setUp(live.get().getRound()));
            upkeep(server, level, current, now, random);
            // The world saves the round as it is now, whenever it is saved next.
            BotRoundStore.get(server).setDirty();
        }
        spawnQueued(level, current, now, random);
        if (tick % COMMAND_INTERVAL == 0)
        {
            BotCommander.plan(server, level, current);
            BotRadio.tick(server, level, current);
            BotOrders.sendWaypoints(server, current);
            BotCommander.scoreboard(current);
        }
        if (tick % SWEEP_INTERVAL == 0)
            sweep(server);
    }

    /**
     * Keeps the force of a battle going: calls off bots whose class a player took, notes who fell or went missing, brings the force in line with the settings, puts
     * down the squads transports carried to the front, and gives soldiers their duties.
     */
    static void upkeep(MinecraftServer server, ServerLevel level, BotBattle battle, long now, RandomGenerator random)
    {
        BotPopulation.recall(battle);
        track(level, battle, now);
        SquadTransports.tick(level, battle, now);
        BotPopulation.upkeep(server, battle, now, random);
        BotTransports.unload(level, battle, now, random);
        BotDuties.tick(server, level, battle);
    }

    private void begin(MinecraftServer server, ITeamsLiveRound live)
    {
        if (round != null)
            end(server);
        BotSettings settings = BotSettings.load(live.getRound().getExtensionData(BotSettings.KEY));
        BotBattle started = new BotBattle(live.getInstanceId(), new RoundBattleground(live), settings, settings.isEnabled() ? BotFactions.setUp(live.getRound()) : Map.of());
        round = started;
        BotBattles.add(started);
        // The same playing resumed after a restart takes back the bots it had; bots of any other playing are removed.
        ServerLevel level = server.getLevel(live.getDimension());
        BotRoundStore.get(server).resume(started, level == null ? 0L : level.getGameTime());
        sweep(server);
    }

    private void end(MinecraftServer server)
    {
        BotBattle ended = round;
        round = null;
        if (ended != null)
        {
            BotBattles.remove(ended);
            removeAll(server, ended);
            BotTransports.clearRoundWrecks(server, ended.getInstance());
        }
        BotFactions.tearDown();
        forgetDuties(server);
        BotRoundStore.get(server).forget();
        BotOrders.clearWaypoints(server);
        sweep(server);
    }

    // --- Following the bots ---

    /** Notes which bots died, went missing or left the force, and removes the bodies of the fallen. */
    private static void track(ServerLevel level, BotBattle current, long now)
    {
        for (BotSlot slot : current.getSlots().values())
        {
            if (slot.getEntity() != null)
                track(level, current, slot, now);
        }
        current.getSlots().values().removeIf(slot -> slot.isRetired() && slot.getEntity() == null && slot.getKills() == 0 && slot.getDeaths() == 0);
        // A squad goes once none of its slots is left, including a vehicle whose entry was removed.
        current.getSquads().values().removeIf(squad -> squad.getSlots().stream().noneMatch(current.getSlots()::containsKey));
    }

    private static void track(ServerLevel level, BotBattle current, BotSlot slot, long now)
    {
        Entity entity = level.getEntity(Objects.requireNonNull(slot.getEntity()));
        if (entity instanceof EntityNPCInterface npc)
        {
            slot.setLastSeen(now);
            slot.setLastPosition(npc.position());
            boolean dead = !npc.isAlive() || npc.isKilled();
            if (!dead)
            {
                SquadTransports.capture(npc);
                keepTrained(npc, current.getSettings());
            }
            if (dead && slot.getDiedAt() == 0)
                fallenUnreported(current, slot, now);
            if (dead && now - slot.getDiedAt() > bodyTicks(slot) && !slot.isVehicle() && NpcCorpses.lifeSeconds(npc).isPresent())
                forget(current, slot);
            else if (dead && now - slot.getDiedAt() > bodyTicks(slot) || !dead && withdrawn(current, slot))
                removeBody(level, current, slot, npc, dead);
        }
        else if (slot.getDiedAt() > 0)
            forget(current, slot);
        else if (slot.getLastPosition() != null && level.isLoaded(BlockPos.containing(slot.getLastPosition())) && now - slot.getLastSeen() > LOST_TICKS)
        {
            // The NPC was removed without dying, by a command or another mod.
            fallen(current, slot, now);
            forget(current, slot);
        }
    }

    /** Ticks a fallen bot's body stays: a vehicle's burns out first, unless its replacement, which waits for the body to be gone, is due sooner. */
    static int bodyTicks(BotSlot slot)
    {
        if (!slot.isVehicle())
            return BODY_TICKS;
        // Two rounds of upkeep: one removes the body, the next queues the replacement.
        long untilRespawn = slot.getRespawnAt() - slot.getDiedAt() - 2L * UPKEEP_INTERVAL;
        return (int) Math.max(BODY_TICKS, Math.min(VEHICLE_BODY_TICKS, untilRespawn));
    }

    /** Whether a living bot must leave the field after the operator changed the force or a player took its class. */
    private static boolean withdrawn(BotBattle current, BotSlot slot)
    {
        return slot.isRetired() || slot.isRecalled() || slot.isVehicle() && !current.getSettings().isVehiclesEnabled();
    }

    /** Trains a bot and the crew riding in it again once the round's difficulty has changed, so a saved level takes effect at once. */
    private static void keepTrained(EntityNPCInterface npc, BotSettings settings)
    {
        BotFactory.keepTrained(npc, settings);
        for (Entity passenger : npc.getPassengers())
        {
            if (passenger instanceof EntityNPCInterface crew)
                BotFactory.keepTrained(crew, settings);
        }
    }

    /** Removes a fallen bot's body, or a retired bot, leaving the wreck a destroyed vehicle left. */
    private static void removeBody(ServerLevel level, BotBattle current, BotSlot slot, EntityNPCInterface npc, boolean dead)
    {
        remove(npc);
        if (dead && slot.isVehicle())
            BotTransports.leaveWreck(level, slot, npc.position(), npc.getYRot(), paintjobOf(npc), current.getGround().round().map(ITeamsLiveRound::getInstanceId));
        forget(current, slot);
    }

    /** The paintjob a vehicle bot is drawn with, which its wreck keeps. */
    private static int paintjobOf(EntityNPCInterface npc)
    {
        return npc instanceof EntityCustomNpc custom ? Math.max(0, custom.modelData.extra.getInt(FlanModelEntity.PAINTJOB_KEY)) : 0;
    }

    private static void fallen(BotBattle current, BotSlot slot, long now)
    {
        slot.setDiedAt(now);
        slot.setRecalled(false);
        CommanderBots.fallen(current, slot, now);
        int seconds = respawnSeconds(current.getSettings(), slot);
        slot.setRespawnAt(now + seconds * 20L);
        // A soldier a transport brought never comes back; a new transport brings others.
        if (slot.getSource() == BotSlot.Source.CARGO || slot.getSource() == BotSlot.Source.VOLUNTEER)
            slot.setRetired(true);
    }

    /** The destroyed slot's delay, independently for each vehicle, with a per-entry override ahead of the default. */
    static int respawnSeconds(BotSettings settings, BotSlot slot)
    {
        if (!slot.isVehicle())
            return settings.getRespawnSeconds();
        List<BotSettings.VehicleEntry> vehicles = settings.team(slot.getTeam()).getVehicles();
        return slot.getEntry() < vehicles.size() && vehicles.get(slot.getEntry()).respawnSeconds() > 0 ? vehicles.get(slot.getEntry()).respawnSeconds() : settings.getVehicleRespawnSeconds();
    }

    /**
     * A bot found dead that no kill reported. A round counts the deaths and leaves the wrecks of its bots as their kills are
     * reported; other battles do it here.
     */
    private static void fallenUnreported(BotBattle current, BotSlot slot, long now)
    {
        fallen(current, slot, now);
        if (current.getGround().round().isEmpty())
            died(current, slot);
    }

    /** Counts a bot's death; some destroyed vehicles leave a wreck players can repair, put in place once the bot's body is gone. */
    private static void died(BotBattle current, BotSlot slot)
    {
        slot.setDeaths(slot.getDeaths() + 1);
        if (slot.isVehicle() && ThreadLocalRandom.current().nextInt(100) < current.getSettings().getAbandonChance())
            slot.setWreckPending(true);
    }

    private static void forget(BotBattle current, BotSlot slot)
    {
        if (slot.getEntity() != null)
            current.getSlotOfEntity().remove(slot.getEntity());
        slot.setEntity(null);
    }

    // --- Spawning ---

    /** Brings in the next bots waiting in a battle's spawn queue, a few a tick. */
    static void spawnQueued(ServerLevel level, BotBattle current, long now, RandomGenerator random)
    {
        current.getSpawnerWaves().retain(current.getQueue());
        int spawned = 0;
        while (spawned < SPAWNS_PER_TICK && !current.getQueue().isEmpty())
        {
            BotSlot slot = current.getSlots().get(current.getQueue().poll());
            if (slot != null)
                slot.setQueued(false);
            // Settings or spending may have changed since the slot was queued.
            if (slot != null && slot.getEntity() == null && now >= slot.getRespawnAt() && BotPopulation.canSpawn(current, slot))
            {
                spawn(level, current, slot, now, random);
                spawned++;
            }
            if (slot != null)
                current.getSpawnerWaves().attempted(slot.getId());
        }
    }

    private static void spawn(ServerLevel level, BotBattle current, BotSlot slot, long now, RandomGenerator random)
    {
        spawnAt(level, current, slot, now, random, null);
    }

    /**
     * Makes the NPC of a slot, at a spawn point of its team or at the place given, and records the spawn against the
     * budgets and tickets.
     *
     * @return the new NPC, or empty when it could not be made; the slot then tries again later
     */
    static Optional<EntityNPCInterface> spawnAt(ServerLevel level, BotBattle current, BotSlot slot, long now, RandomGenerator random, @Nullable Vec3 at)
    {
        ITeam team = current.team(slot.getTeam()).orElse(null);
        Deployment deployment = team == null ? null : deployment(level, current, slot, team, random, at).orElse(null);
        Integer faction = current.getFactions().get(slot.getTeam());
        if (team == null || deployment == null || faction == null)
        {
            slot.setRespawnAt(now + RETRY_TICKS);
            return Optional.empty();
        }
        BotSettings.TeamForce force = current.getSettings().team(slot.getTeam());
        BotSquad squad = current.getSquads().get(slot.getSquad());
        String nameList = squad == null || squad.getTemplate().isEmpty()
            ? force.getNameList()
            : SquadTemplates.get().find(squad.getTemplate()).map(SquadTemplate::nameList).filter(list -> !list.isEmpty()).orElse(force.getNameList());
        BotFactory.Order order = new BotFactory.Order(slot, team, faction, current.getSettings(), force, current.getInstance(), deployment.position(), nameList,
            current.getGround().round().isPresent());
        Optional<EntityNPCInterface> npc = slot.isVehicle() ? BotFactory.vehicle(level, order, deployment.yaw(), random) : BotFactory.soldier(level, order, random);
        if (npc.isEmpty())
        {
            NpcsMod.log.warn("Teams bot of team {} could not be made as {}", slot.getTeam(), slot.getRole());
            slot.setRespawnAt(now + RETRY_TICKS);
            return npc;
        }
        BotPopulation.charge(current, slot);
        slot.setRecalled(false);
        Map<Vec3, Integer> uses = slot.isVehicle() ? current.getVehicleSpawnUses() : current.getSoldierSpawnUses();
        uses.merge(deployment.source().origin(), 1, Integer::sum);
        if (slot.isVehicle() && deployment.source().spawner() != null)
        {
            BotSpawnPlacement.recordSpawner(npc.get(), deployment.source().spawner().id());
            if (deployment.source().spawner().npcSpawnAll())
                current.getSpawnerWaves().started(deployment.source().spawner().id(), current.getQueue());
            FlansTeams.recordVehicleSpawnerSpawn(deployment.source().spawner());
        }
        slot.setSpawns(slot.getSpawns() + 1);
        slot.setEntity(npc.get().getUUID());
        slot.setDiedAt(0);
        slot.setLastSeen(now);
        slot.setLastPosition(npc.get().position());
        current.getSlotOfEntity().put(npc.get().getUUID(), slot.getId());
        if (slot.isVehicle() && squad != null)
            BotTransports.load(current, slot, squad);
        if (slot.isVehicle())
            BotCrews.crew(level, current, order, npc.get(), random);
        return npc;
    }

    private record SpawnPoint(Vec3 origin, @Nullable TeamsSpawner spawner)
    {}

    private record Deployment(SpawnPoint source, Vec3 position, float yaw)
    {}

    private static Optional<Deployment> deployment(ServerLevel level, BotBattle current, BotSlot slot, ITeam team, RandomGenerator random, @Nullable Vec3 at)
    {
        float yaw = random.nextFloat() * 360F;
        List<SpawnPoint> points = at == null ? spawnPoints(level, current, slot, team, random) : List.of(new SpawnPoint(at, null));
        for (SpawnPoint point : points)
        {
            Optional<Vec3> position = position(level, current, slot, point, yaw);
            if (position.isPresent())
                return Optional.of(new Deployment(point, position.get(), yaw));
        }
        return Optional.empty();
    }

    private static Optional<Vec3> position(ServerLevel level, BotBattle current, BotSlot slot, SpawnPoint point, float yaw)
    {
        if (point.spawner() != null && !(point.spawner().npcSpawnAll() && current.getSpawnerWaves().contains(point.spawner().id(), slot.getId())) && !FlansTeams.isVehicleSpawnerReady(point.spawner()))
            return Optional.empty();
        if (point.spawner() != null && !point.spawner().npcSpawnAll() && BotSpawnPlacement.stagingOccupied(level, point.spawner().id(), point.origin()))
            return Optional.empty();
        return slot.isVehicle() ? FlanModelNpcs.type(slot.getRole()).flatMap(type -> BotSpawnPlacement.vehicle(level, type, point.origin(), yaw)) : BotSpawnPlacement.soldier(level, point.origin());
    }

    /** Tries the least-used eligible origins first, retaining explicit assignments and squad rally points. */
    private static List<SpawnPoint> spawnPoints(ServerLevel level, BotBattle current, BotSlot slot, ITeam team, RandomGenerator random)
    {
        if (slot.isVehicle())
        {
            List<BotSettings.VehicleEntry> vehicles = current.getSettings().team(slot.getTeam()).getVehicles();
            UUID wanted = slot.getEntry() < vehicles.size() ? vehicles.get(slot.getEntry()).spawner() : null;
            List<TeamsSpawner> spawners = current.getGround().spawners(team).stream().filter(spawner -> spawner.kind() == TeamsSpawner.Kind.VEHICLE)
                .filter(spawner -> spawner.dimension().equals(level.dimension())).filter(spawner -> wanted == null || wanted.equals(spawner.id())).toList();
            spawners = spawners.stream().filter(spawner -> FlanModelNpcs.type(slot.getRole()).map(type -> spawner.npcPolicy().allows(type.getInfoType())).orElse(false)).toList();
            if (!spawners.isEmpty())
            {
                List<SpawnPoint> points = spawners.stream().map(spawner -> new SpawnPoint(Vec3.atBottomCenterOf(spawner.position().above()), spawner)).toList();
                return orderSpawns(points, current.getVehicleSpawnUses(), null, random);
            }
            if (current.getGround().round().isPresent())
                return List.of();
        }
        List<Vec3> positions = current.getGround().spawnPositions(team);
        if (positions.isEmpty())
            return List.of();
        BotSquad squad = current.getSquads().get(slot.getSquad());
        // A squad's fallen come back at its rally point while it has one.
        if (squad != null && squad.getRally() != null)
            return List.of(new SpawnPoint(squad.getRally(), null));
        SquadTask task = squad == null ? null : squad.getTask();
        return orderSpawns(positions.stream().map(position -> new SpawnPoint(position, null)).toList(), slot.isVehicle() ? current.getVehicleSpawnUses() : current.getSoldierSpawnUses(),
            task == null ? null : task.target(), random);
    }

    private static List<SpawnPoint> orderSpawns(List<SpawnPoint> points, Map<Vec3, Integer> uses, @Nullable Vec3 target, RandomGenerator random)
    {
        List<Vec3> origins = BotSpawnPlacement.order(points.stream().map(SpawnPoint::origin).toList(), uses, target, random);
        Map<Vec3, SpawnPoint> byOrigin = new HashMap<>();
        points.forEach(point -> byOrigin.put(point.origin(), point));
        return origins.stream().map(byOrigin::get).toList();
    }

    // --- Removing bots ---

    /** Removes every bot of a battle in its level now. */
    static int removeAll(MinecraftServer server, BotBattle current)
    {
        ServerLevel level = server.getLevel(current.getGround().dimension());
        int removed = 0;
        for (BotSlot slot : current.getSlots().values())
        {
            Entity entity = level == null || slot.getEntity() == null ? null : level.getEntity(slot.getEntity());
            if (entity instanceof EntityNPCInterface npc)
            {
                remove(npc);
                removed++;
            }
        }
        return removed;
    }

    /** Removes every bot in the loaded levels that is not the living bot of a slot of a battle being fought. */
    private static void sweep(MinecraftServer server)
    {
        Optional<UUID> runningRound = FlansTeams.getRunningRound().map(ITeamsLiveRound::getInstanceId);
        for (ServerLevel level : server.getAllLevels())
        {
            List<Entity> staleWrecks = new ArrayList<>();
            List<EntityNPCInterface> stale = new ArrayList<>();
            for (Entity entity : level.getAllEntities())
            {
                if (BotTransports.staleWreck(entity.getPersistentData(), runningRound))
                    staleWrecks.add(entity);
                if (entity instanceof EntityNPCInterface npc && BotTag.read(npc).filter(data -> belongs(npc, data) || corpse(npc, data)).isEmpty() && BotTag.isBot(npc))
                    stale.add(npc);
            }
            stale.forEach(TeamsBots::remove);
            staleWrecks.forEach(Entity::discard);
        }
    }

    /**
     * Whether a bot is the living bot of a slot of the battle it was made for, or crews the vehicle of a slot of it, aboard
     * or on foot since the vehicle was lost.
     */
    private static boolean belongs(EntityNPCInterface npc, BotTag.Data data)
    {
        return BotBattles.get(data.instance()).filter(battle -> data.crew() ? battle.getSlots().containsKey(data.slot()) : battle.getSlotOfEntity().containsKey(npc.getUUID())).isPresent();
    }

    /**
     * Whether a bot is the corpse of a fallen soldier its slot let go of, kept by the Teams corpses rule for as long as its
     * battle is fought; the body removes itself when its corpse time has passed.
     */
    private static boolean corpse(EntityNPCInterface npc, BotTag.Data data)
    {
        return npc.isDeadOrDying() && BotBattles.get(data.instance()).isPresent() && NpcCorpses.lifeSeconds(npc).isPresent();
    }

    /** Removes a bot; an NPC that was enlisted as it was is given back instead, awake and no bot any more. */
    private static void remove(EntityNPCInterface npc)
    {
        FlansTeams.releaseCombatant(npc);
        if (BotTag.read(npc).map(BotTag.Data::enlisted).orElse(false))
        {
            Skirmishes.wake(npc);
            BotTag.clear(npc);
            return;
        }
        npc.delete();
    }

    /**
     * A bot that dies drops what the Teams {@code weaponDrops} and {@code armourDrops} rules let a dying player drop, in a
     * round or a battle outside one; other NPCs keep their own drops.
     *
     * @param drops
     *            the drops of the bot's drop event, changed in place
     */
    public static void entityDrops(LivingEntity victim, Collection<ItemEntity> drops)
    {
        if (!victim.level().isClientSide && BotTag.isBot(victim))
            FlansTeams.applyDeathDropRules(drops);
    }

    /**
     * Credits the bot that killed an enemy in a battle fought outside rounds, a crew member scoring for its vehicle. Rounds
     * credit their bots as the round reports its kills.
     */
    public static void entityDied(LivingEntity victim, DamageSource source)
    {
        if (victim.level().isClientSide || !(source.getEntity() instanceof EntityNPCInterface killer))
            return;
        for (BotBattle battle : BotBattles.all())
        {
            if (battle.getGround().round().isPresent())
                continue;
            Optional<BotSlot> scorer = BotBattles.slotOf(battle, killer).or(() -> BotCrews.slotOf(battle, killer));
            if (scorer.isPresent())
            {
                if (battle.getGround().areEnemies(killer, victim))
                    scorer.get().setKills(scorer.get().getKills() + 1);
                return;
            }
        }
    }

    // --- Round events ---

    @Override
    public void roundEnded(ITeamsLiveRound ended, @Nullable ITeam winner)
    {
        // The next tick removes the bots, once the round's end has been handled everywhere.
        if (round != null && round.getInstance().equals(ended.getInstanceId()))
            round.getQueue().clear();
    }

    @Override
    public void capturePointChanged(ITeamsLiveRound live, TeamsCapturePoint point, int previousOwnerSide)
    {
        if (round != null && round.getInstance().equals(live.getInstanceId()))
            BotRadio.pointChanged(point, previousOwnerSide);
    }

    @Override
    public void combatantKilled(ITeamsLiveRound live, LivingEntity victim, @Nullable LivingEntity killer, DamageSource source)
    {
        BotBattle current = round;
        if (current == null || !current.getInstance().equals(live.getInstanceId()))
            return;
        Integer victimSlot = current.getSlotOfEntity().get(victim.getUUID());
        BotSlot fallen = victimSlot == null ? null : current.getSlots().get(victimSlot);
        if (fallen != null)
        {
            if (fallen.getDiedAt() == 0)
                fallen(current, fallen, victim.level().getGameTime());
            died(current, fallen);
        }
        Integer killerSlot = killer == null ? null : current.getSlotOfEntity().get(killer.getUUID());
        BotSlot scorer = killerSlot == null ? null : current.getSlots().get(killerSlot);
        // A crew member scores for its vehicle.
        if (scorer == null && killer instanceof EntityNPCInterface crew)
            scorer = BotCrews.slotOf(current, crew).orElse(null);
        if (scorer != null && FlansTeams.areEnemies(killer, victim))
            scorer.setKills(scorer.getKills() + 1);
    }
}
