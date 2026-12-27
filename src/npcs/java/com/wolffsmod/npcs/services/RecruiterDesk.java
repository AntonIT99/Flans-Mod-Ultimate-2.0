package com.wolffsmod.npcs.services;

import com.wolffsmod.npcs.services.ServiceStore.Contract;
import com.wolffsmod.npcs.services.SquadText.Member;
import com.wolffsmod.npcs.soldier.FlanSoldierSelection;
import com.wolffsmod.npcs.teams.SquadSoldiers;
import noppes.npcs.entity.EntityNPCInterface;
import noppes.npcs.roles.RoleFollower;
import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

import java.util.*;

/** Hires out squads, which follow the player as Custom NPCs followers, and passes the player's orders on to them. */
final class RecruiterDesk implements ServiceDesk
{
    private static final int FOLLOW = 0;
    private static final int WAIT = 1;
    private static final int HOME = 2;
    private static final int FOLLOWER_ROLE = 2;

    /** Marks a soldier of a contract; it names the soldier too, so that a clone made of it is no part of the contract. */
    private static final String NBT_CONTRACT = "WolffsmodnpcsContract";
    private static final String NBT_SOLDIER = "WolffsmodnpcsContractSoldier";

    @Override
    public ServiceMenu menu(Visit visit)
    {
        int limit = visit.settings().get(ServiceValue.LIMIT);
        int hired = visit.store().soldiersOf(visit.player().getUUID());
        List<ServiceMenu.Row> rows = new ArrayList<>();
        List<ServiceOffer> offers = visit.settings().getOffers();
        for (int index = 0; index < offers.size(); index++)
        {
            ServiceOffer offer = offers.get(index);
            List<Member> squad = available(offer.content());
            boolean room = hired + SquadText.size(squad) <= limit;
            Component tooltip;
            if (squad.isEmpty())
                tooltip = Component.translatable(MESSAGE + "missing_squad");
            else if (room)
                tooltip = tooltip(visit, squad);
            else
                tooltip = Component.translatable(MESSAGE + "too_many", hired, limit);
            rows.add(visit.row(index, offer, describe(squad), tooltip, !squad.isEmpty() && room));
        }
        return new ServiceMenu(Component.translatable(visit.settings().getKind().key()), visit.hint(), rows);
    }

    private static Component tooltip(Visit visit, List<Member> squad)
    {
        int minutes = visit.settings().get(ServiceValue.CONTRACT);
        MutableComponent text = describe(squad).append("\n");
        return text.append(minutes == 0 ? Component.translatable("wolffsmodnpcs.service.recruiter.hire.open") : Component.translatable("wolffsmodnpcs.service.recruiter.hire.tip", minutes));
    }

    /** @return the members whose class is installed */
    static List<Member> available(String squad)
    {
        return SquadText.parse(squad).stream().filter(member -> FlanSoldierSelection.resolve(member.team(), member.playerClass()).isPresent()).toList();
    }

    static MutableComponent describe(List<Member> squad)
    {
        MutableComponent text = Component.empty();
        for (int index = 0; index < squad.size(); index++)
        {
            Member member = squad.get(index);
            Component name = FlanSoldierSelection.resolve(member.team(), member.playerClass()).<Component>map(selection -> selection.playerClass().getNameComponent())
                .orElseGet(() -> Component.literal(member.playerClass()));
            text.append(index == 0 ? "" : ", ").append(member.count() + " × ").append(name);
        }
        return text;
    }

    @Override
    public void choose(Visit visit, int action)
    {
        ServiceOffer offer = visit.settings().getOffers().get(action);
        if (!ServicePayment.take(visit.player(), offer.priceItem(), offer.priceCount()))
            return;
        int minutes = visit.settings().get(ServiceValue.CONTRACT);
        List<EntityNPCInterface> soldiers = muster(visit.level(), available(offer.content()), visit.npc().position(), visit.npc().faction.id);
        if (soldiers.isEmpty())
        {
            visit.store().refund(visit.store().hold(visit.player().getUUID(), visit.player().getAbilities().instabuild ? "" : offer.priceItem(), offer.priceCount()));
            visit.say("missing_squad");
            return;
        }
        enlist(visit.store(), visit.player().getUUID(), false, minutes, visit.now(), soldiers);
        soldiers.forEach(soldier -> follow(soldier, visit.player()));
        visit.startCooldown();
        visit.say("hired", soldiers.size());
    }

    /** Places the soldiers of a squad round a spot. */
    static List<EntityNPCInterface> muster(ServerLevel level, List<Member> squad, Vec3 spot, int faction)
    {
        List<EntityNPCInterface> soldiers = new ArrayList<>();
        for (Member member : squad)
            for (int index = 0; index < member.count(); index++)
                SquadSoldiers.create(level, member.team(), member.playerClass(), spot, faction).ifPresent(soldiers::add);
        return soldiers;
    }

    static void enlist(ServiceStore store, UUID owner, boolean reinforcements, int minutes, long now, List<EntityNPCInterface> soldiers)
    {
        UUID id = UUID.randomUUID();
        Set<UUID> members = new LinkedHashSet<>();
        for (EntityNPCInterface soldier : soldiers)
        {
            members.add(soldier.getUUID());
            soldier.getPersistentData().putUUID(NBT_CONTRACT, id);
            soldier.getPersistentData().putUUID(NBT_SOLDIER, soldier.getUUID());
        }
        store.sign(new Contract(id, owner, reinforcements, minutes == 0 ? 0L : now + minutes * 60L * 20L, members));
    }

    private static void follow(EntityNPCInterface soldier, ServerPlayer player)
    {
        soldier.advanced.setRole(FOLLOWER_ROLE);
        if (soldier.role instanceof RoleFollower follower)
        {
            follower.setOwner(player);
            // The contract says when it ends, in place of the role's days, and its orders come from this mod's menu.
            follower.setInfinite(true);
            follower.setGuiDisabled(true);
            follower.setRefuseSoulstone(true);
            follower.isFollowing = true;
        }
        SquadSoldiers.ridesAlong(soldier);
        soldier.updateClient = true;
    }

    // Soldiers under contract

    /** @return the contract an NPC serves under, whether or not that still runs; a clone of a soldier serves under none */
    @Nullable
    static UUID contractOf(EntityNPCInterface npc)
    {
        CompoundTag data = npc.getPersistentData();
        return data.hasUUID(NBT_CONTRACT) && data.hasUUID(NBT_SOLDIER) && data.getUUID(NBT_SOLDIER).equals(npc.getUUID()) ? data.getUUID(NBT_CONTRACT) : null;
    }

    /** Sends a soldier off once its contract is over. */
    static void serve(EntityNPCInterface soldier, ServiceStore store, UUID id)
    {
        if (store.contract(id).isEmpty())
            soldier.delete();
    }

    /** Ends the contracts whose time is up; the soldiers leave on their own next tick, or once they are loaded. */
    static void watch(MinecraftServerPlayers players, ServiceStore store, long now)
    {
        for (Contract contract : store.contracts())
        {
            if (contract.getUntil() <= 0L || contract.getUntil() > now)
                continue;
            store.endContract(contract.getId());
            ServerPlayer owner = contract.isReinforcements() ? null : players.find(contract.getOwner());
            if (owner != null)
                owner.displayClientMessage(Component.translatable(MESSAGE + "contract_over"), false);
        }
    }

    /** Finds a player who is online. */
    @FunctionalInterface
    interface MinecraftServerPlayers
    {
        @Nullable
        ServerPlayer find(UUID id);
    }

    /** @return the orders a player may give this soldier's squad, or empty for a soldier that is not theirs */
    static Optional<ServiceMenu> orders(EntityNPCInterface soldier, ServiceStore store, ServerPlayer player, long now)
    {
        Contract contract = hiredBy(soldier, store, player).orElse(null);
        if (contract == null)
            return Optional.empty();
        long left = contract.getUntil() - now;
        Component hint = contract.getUntil() <= 0L ? Component.translatable("wolffsmodnpcs.service.orders.open", contract.getSoldiers().size())
            : Component.translatable("wolffsmodnpcs.service.orders.left", contract.getSoldiers().size(), NpcServices.time(left));
        return Optional.of(new ServiceMenu(Component.translatable("wolffsmodnpcs.service.orders"), hint, List.of(order(FOLLOW, "follow"), order(WAIT, "wait"), order(HOME, "home"))));
    }

    private static ServiceMenu.Row order(int action, String name)
    {
        String key = "wolffsmodnpcs.service.orders." + name;
        return new ServiceMenu.Row(action, Component.translatable(key), Component.empty(), Component.translatable(key + ".tip"), true);
    }

    private static Optional<Contract> hiredBy(EntityNPCInterface soldier, ServiceStore store, ServerPlayer player)
    {
        return store.contract(contractOf(soldier)).filter(contract -> !contract.isReinforcements() && contract.getOwner().equals(player.getUUID()));
    }

    /** Gives an order to the soldier's whole squad, as far as it is loaded. */
    static void order(EntityNPCInterface soldier, ServiceStore store, ServerPlayer player, int action)
    {
        Contract contract = hiredBy(soldier, store, player).orElse(null);
        if (contract == null)
            return;
        if (action == HOME)
        {
            store.endContract(contract.getId());
            player.displayClientMessage(Component.translatable(MESSAGE + "sent_home"), false);
            return;
        }
        for (UUID member : contract.getSoldiers())
        {
            if (((ServerLevel) soldier.level()).getEntity(member) instanceof EntityNPCInterface comrade && comrade.role instanceof RoleFollower follower)
            {
                follower.isFollowing = action == FOLLOW;
                comrade.ais.setStartPos(BlockPos.containing(comrade.position()));
                comrade.getNavigation().stop();
            }
        }
        player.displayClientMessage(Component.translatable(MESSAGE + (action == FOLLOW ? "follows" : "waits")), true);
    }
}
