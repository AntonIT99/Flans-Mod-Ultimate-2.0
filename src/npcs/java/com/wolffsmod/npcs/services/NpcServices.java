package com.wolffsmod.npcs.services;

import com.flansmodultimate.api.driveables.FlansDriveables;
import com.wolffsmod.npcs.network.NpcNetwork;
import com.wolffsmod.npcs.network.ServiceMenuPacket;
import com.wolffsmod.npcs.teams.BotTag;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import noppes.npcs.entity.EntityNPCInterface;
import noppes.npcs.roles.RoleFollower;
import org.jetbrains.annotations.Nullable;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.*;

/**
 * The roles and the job this mod adds to Custom NPCs: players use the roles through a menu whose every choice the server
 * checks again, and the job runs by itself. Server thread.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class NpcServices
{
    /** Blocks from the NPC within which its menu works. */
    private static final double TALKING = 8D;
    private static final int UPKEEP = 20;
    private static final int LOAN_CHECK = 100;
    /** Blocks from the fight at which called soldiers are on their own, and the most ticks they march. */
    private static final double MARCHED = 16D;
    private static final int MARCH = 90 * 20;

    private static final ChauffeurDesk CHAUFFEUR = new ChauffeurDesk();
    private static final WorkshopDesk WORKSHOP = new WorkshopDesk();
    private static final FireSupportDesk FIRE_SUPPORT = new FireSupportDesk();
    private static final Map<ServiceKind, ServiceDesk> DESKS = Map.of(ServiceKind.MOTOR_POOL, new MotorPoolDesk(), ServiceKind.RECRUITER, new RecruiterDesk(), ServiceKind.CHAUFFEUR, CHAUFFEUR,
        ServiceKind.WORKSHOP, WORKSHOP, ServiceKind.ARMOURER, new ArmourerDesk(), ServiceKind.FIRE_SUPPORT, FIRE_SUPPORT);

    /** Soldiers on their way to the fight they were called to. */
    private static final Map<UUID, March> MARCHES = new HashMap<>();

    private record March(Vec3 spot, long until)
    {}

    /** Registers what the main mod asks about lent vehicles; once while the mod loads. */
    public static void register()
    {
        FlansDriveables.addPickupRefusalRule((vehicle, player) -> !player.getAbilities().instabuild && player.getServer() != null && ServiceStore.get(player.getServer()).loan(vehicle.getUUID()) != null);
    }

    // Menus

    static void open(EntityNPCInterface npc, ServiceRole role, ServerPlayer player)
    {
        if (!serves(npc, role.getSettings(), player))
            return;
        NpcNetwork.sendTo(player, new ServiceMenuPacket(npc.getId(), DESKS.get(role.kind()).menu(visit(npc, role.getSettings(), player))));
    }

    /** Opens the orders of a hired soldier for the player who hired it. @return whether it was theirs */
    public static boolean openOrders(EntityNPCInterface soldier, Player player)
    {
        if (!(player instanceof ServerPlayer owner) || !hired(soldier))
            return false;
        Optional<ServiceMenu> orders = RecruiterDesk.orders(soldier, store(owner), owner, now(owner));
        orders.ifPresent(menu -> NpcNetwork.sendTo(owner, new ServiceMenuPacket(soldier.getId(), menu)));
        return orders.isPresent();
    }

    /** Does what a player chose in a menu, as long as the NPC would still offer it. */
    public static void choose(ServerPlayer player, int entityId, int action)
    {
        if (!player.isAlive() || player.isSpectator() || !(player.level().getEntity(entityId) instanceof EntityNPCInterface npc) || !npc.isAlive() || npc.isKilled()
            || npc.distanceTo(player) > TALKING)
            return;
        if (hired(npc))
        {
            RecruiterDesk.order(npc, store(player), player, action);
            return;
        }
        if (!(npc.role instanceof ServiceRole role) || !serves(npc, role.getSettings(), player))
            return;
        ServiceDesk desk = DESKS.get(role.kind());
        ServiceDesk.Visit visit = visit(npc, role.getSettings(), player);
        ServiceMenu.Row row = desk.menu(visit).rows().stream().filter(candidate -> candidate.action() == action).findFirst().orElse(null);
        if (row == null)
            return;
        if (row.enabled())
            desk.choose(visit, action);
        else
            player.displayClientMessage(visit.waits() ? visit.hint() : row.tooltip(), false);
    }

    private static ServiceDesk.Visit visit(EntityNPCInterface npc, ServiceSettings settings, ServerPlayer player)
    {
        return new ServiceDesk.Visit(npc, settings, player, store(player), now(player));
    }

    private static boolean serves(EntityNPCInterface npc, ServiceSettings settings, ServerPlayer player)
    {
        boolean friendsOnly = settings.get(ServiceValue.CUSTOMERS) == 1;
        if (!npc.faction.isAggressiveToPlayer(player) && (!friendsOnly || npc.faction.isFriendlyToPlayer(player)))
            return true;
        say(npc, player, "not_served");
        return false;
    }

    static void say(EntityNPCInterface npc, @Nullable ServerPlayer player, String message, Object... args)
    {
        if (player == null)
            return;
        MutableComponent text = Component.translatable(ServiceDesk.MESSAGE + message, args);
        player.displayClientMessage(Component.translatable("chat.type.text", npc.getName(), text), false);
    }

    /** @return ticks as minutes and seconds */
    static Component time(long ticks)
    {
        long seconds = (ticks + 19L) / 20L;
        return Component.literal(String.format(Locale.ROOT, "%d:%02d", seconds / 60L, seconds % 60L));
    }

    private static ServiceStore store(ServerPlayer player)
    {
        return ServiceStore.get(player.server);
    }

    private static long now(ServerPlayer player)
    {
        return ServiceStore.now(player.server);
    }

    // Upkeep

    /** Runs on the NPC's own server tick, whether or not the mod's combat features are on for it. */
    public static void tick(EntityNPCInterface npc)
    {
        MinecraftServer server = npc.getServer();
        if (server == null || (npc.tickCount + npc.getId()) % UPKEEP != 0)
            return;
        UUID contract = RecruiterDesk.contractOf(npc);
        if (contract != null)
            RecruiterDesk.serve(npc, ServiceStore.get(server), contract);
        if (chauffeur(npc))
            CHAUFFEUR.recover(npc);
        if (npc.job instanceof ServiceJob job && npc.isAlive() && !npc.isKilled() && !BotTag.isBot(npc))
            job.getCall().tick(npc, job.getSettings(), ServiceStore.get(server), ServiceStore.now(server));
    }

    public static void serverTick(MinecraftServer server)
    {
        ServiceStore store = ServiceStore.get(server);
        long now = ServiceStore.now(server);
        CHAUFFEUR.tick(server, store, now);
        WORKSHOP.tick(server, store, now);
        FIRE_SUPPORT.tick(server, store, now);
        if (server.getTickCount() % UPKEEP == 0)
        {
            RecruiterDesk.watch(server.getPlayerList()::getPlayer, store, now);
            store.deliverRefunds(server);
            MARCHES.values().removeIf(march -> march.until() < now);
        }
        if (server.getTickCount() % LOAN_CHECK == 0)
            MotorPoolDesk.watch(server, store, now);
    }

    public static void serverStopping()
    {
        CHAUFFEUR.clear();
        WORKSHOP.clear();
        FIRE_SUPPORT.clear();
        MARCHES.clear();
    }

    public static void entityDied(LivingEntity entity)
    {
        MinecraftServer server = entity.getServer();
        if (server != null && entity instanceof EntityNPCInterface npc && RecruiterDesk.contractOf(npc) != null)
            ServiceStore.get(server).discharge(npc.getUUID());
    }

    // What the NPC's own behaviour asks

    static void march(EntityNPCInterface soldier, Entity enemy, long now)
    {
        MARCHES.put(soldier.getUUID(), new March(enemy.position(), now + MARCH));
    }

    /** @return where the NPC is bound for by a service: its trip's destination or the fight it was called to; null for nowhere */
    @Nullable
    public static Vec3 destination(EntityNPCInterface npc)
    {
        Vec3 trip = CHAUFFEUR.destination(npc);
        if (trip != null || MARCHES.isEmpty())
            return trip;
        March march = MARCHES.get(npc.getUUID());
        if (march == null)
            return null;
        if (npc.getTarget() == null && npc.position().distanceTo(march.spot()) > MARCHED)
            return march.spot();
        MARCHES.remove(npc.getUUID());
        return null;
    }

    /** Whether the NPC serves as a chauffeur, who drives on orders only. */
    public static boolean chauffeur(EntityNPCInterface npc)
    {
        return npc.role instanceof ServiceRole role && role.kind() == ServiceKind.CHAUFFEUR;
    }

    /** Whether the NPC is on a ride now. */
    public static boolean driving(EntityNPCInterface npc)
    {
        return CHAUFFEUR.onTrip(npc);
    }

    /** Whether a service lent the vehicle to somebody the NPC does not follow, who alone finds the driver seat free. Server thread. */
    public static boolean lentToOthers(EntityNPCInterface npc, Entity vehicle)
    {
        MinecraftServer server = npc.getServer();
        ServiceStore.Loan loan = server == null ? null : ServiceStore.get(server).loan(vehicle.getUUID());
        return loan != null && !loan.getBorrower().equals(npc.getUUID()) && (npc.getOwner() == null || !loan.getBorrower().equals(npc.getOwner().getUUID()));
    }

    /** Whether the NPC is a soldier hired by a player. */
    public static boolean hired(EntityNPCInterface npc)
    {
        return npc.role instanceof RoleFollower && RecruiterDesk.contractOf(npc) != null;
    }
}
