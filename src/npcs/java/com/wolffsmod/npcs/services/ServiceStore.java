package com.wolffsmod.npcs.services;

import com.wolffsmod.npcs.platform.world.NpcSavedData;
import lombok.AllArgsConstructor;
import lombok.Getter;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;

import java.util.*;

/**
 * What service NPCs remember over a restart: who has to wait, which vehicles are lent, which soldiers are hired, and what is
 * paid for work not done yet. Times are game ticks of the overworld. Server thread.
 */
public final class ServiceStore extends NpcSavedData
{
    private static final String ID = "wolffsmodnpcs_services";
    private static final String NBT_ID = "id";
    private static final String NBT_PLAYER = "player";
    private static final String NBT_NPC = "npc";
    private static final String NBT_UNTIL = "until";
    private static final String NBT_ITEM = "item";
    private static final String NBT_COUNT = "count";
    /** Ticks a vehicle that is nowhere to be found is remembered: 60 days of a running server. */
    private static final long REMEMBERED = 60L * 24L * 60L * 60L * 20L;

    private record CooldownKey(UUID npc, UUID player)
    {}

    /** A vehicle put out by an NPC. */
    @Getter
    @AllArgsConstructor
    static final class Loan
    {
        private final UUID vehicle;
        /** Who has it; the chauffeur itself for the vehicle it drives. */
        private final UUID borrower;
        private final UUID npc;
        private final ResourceLocation dimension;
        private BlockPos position;
        /** Ticks it may stand empty with nobody near; 0 is forever. */
        private final int patience;
        private long lastUsed;
        /** It is over, and the vehicle is removed as soon as it is loaded. */
        private boolean expired;
        /** It is not where it was last: destroyed, or out of the world with a player who left the game in it. */
        private boolean missing;
    }

    /** Soldiers that come from one order. */
    @Getter
    @AllArgsConstructor
    static final class Contract
    {
        private final UUID id;
        /** The player who hired them, or the NPC that called them. */
        private final UUID owner;
        private final boolean reinforcements;
        /** 0 is without an end. */
        private final long until;
        private final Set<UUID> soldiers;
    }

    /** A price paid for something that is not done yet. */
    private record Escrow(UUID player, String item, int count)
    {}

    private final Map<CooldownKey, Long> cooldowns = new HashMap<>();
    private final Map<UUID, Loan> loans = new LinkedHashMap<>();
    private final Map<UUID, Contract> contracts = new LinkedHashMap<>();
    private final Map<UUID, Escrow> escrows = new HashMap<>();
    private final List<Escrow> refunds = new ArrayList<>();

    public static ServiceStore get(MinecraftServer server)
    {
        return NpcSavedData.computeIfAbsent(server.overworld(), ID, ServiceStore::new, ServiceStore::load);
    }

    static long now(MinecraftServer server)
    {
        return server.overworld().getGameTime();
    }

    // Cooldowns

    /** @return the ticks this player still has to wait for the NPC, 0 when served */
    long wait(UUID npc, UUID player, long now)
    {
        return Math.max(0L, cooldowns.getOrDefault(new CooldownKey(npc, player), 0L) - now);
    }

    void startCooldown(UUID npc, UUID player, long now, int seconds)
    {
        cooldowns.values().removeIf(until -> until <= now);
        if (seconds > 0)
            cooldowns.put(new CooldownKey(npc, player), now + seconds * 20L);
        setDirty();
    }

    void clearCooldown(UUID npc, UUID player)
    {
        if (cooldowns.remove(new CooldownKey(npc, player)) != null)
            setDirty();
    }

    // Vehicles

    void lend(UUID vehicle, UUID borrower, UUID npc, ResourceLocation dimension, BlockPos position, int patience, long now)
    {
        loans.put(vehicle, new Loan(vehicle, borrower, npc, dimension, position, patience, now, false, false));
        setDirty();
    }

    /** @return the vehicle this player or chauffeur has now */
    Optional<Loan> loanOf(UUID borrower)
    {
        return loans.values().stream().filter(loan -> !loan.expired && !loan.missing && loan.borrower.equals(borrower)).findFirst();
    }

    @Nullable
    Loan loan(UUID vehicle)
    {
        return loans.get(vehicle);
    }

    Collection<Loan> loans()
    {
        return List.copyOf(loans.values());
    }

    /** The vehicle is gone. Its borrower may have another, but it stays a lent one should it turn up again. */
    void miss(Loan loan, long now)
    {
        if (now - loan.lastUsed > REMEMBERED)
            loans.remove(loan.vehicle);
        else if (loan.missing)
            return;
        loan.missing = true;
        setDirty();
    }

    void seen(Loan loan, BlockPos position, boolean used, long now)
    {
        if (loan.missing)
        {
            // One vehicle for each borrower, so the one that turned up again gives way to its replacement.
            loan.expired |= loanOf(loan.borrower).isPresent();
            loan.missing = false;
        }
        loan.position = position;
        if (used)
            loan.lastUsed = now;
        setDirty();
    }

    void expire(Loan loan)
    {
        loan.expired = true;
        setDirty();
    }

    void endLoan(UUID vehicle)
    {
        if (loans.remove(vehicle) != null)
            setDirty();
    }

    // Soldiers

    void sign(Contract contract)
    {
        contracts.put(contract.id, contract);
        setDirty();
    }

    Optional<Contract> contract(@Nullable UUID id)
    {
        return Optional.ofNullable(id == null ? null : contracts.get(id));
    }

    Collection<Contract> contracts()
    {
        return List.copyOf(contracts.values());
    }

    /** @return the soldiers a player has hired, or a caller has called, that still live */
    int soldiersOf(UUID owner)
    {
        return contracts.values().stream().filter(contract -> contract.owner.equals(owner)).mapToInt(contract -> contract.soldiers.size()).sum();
    }

    void endContract(UUID id)
    {
        if (contracts.remove(id) != null)
            setDirty();
    }

    /** Strikes a fallen soldier off, and the contract with the last of them. */
    void discharge(UUID soldier)
    {
        boolean changed = false;
        for (Contract contract : contracts())
        {
            changed |= contract.soldiers.remove(soldier);
            if (contract.soldiers.isEmpty())
                changed |= contracts.remove(contract.id) != null;
        }
        if (changed)
            setDirty();
    }

    // Payments

    /** Keeps a price until the work is done. @return its id, or null when there was nothing to pay */
    @Nullable
    UUID hold(UUID player, String item, int count)
    {
        if (count <= 0 || item.isBlank())
            return null;
        UUID id = UUID.randomUUID();
        escrows.put(id, new Escrow(player, item, count));
        setDirty();
        return id;
    }

    /** The work is done, or as good as done: the price is spent. */
    void spend(@Nullable UUID payment)
    {
        if (payment != null && escrows.remove(payment) != null)
            setDirty();
    }

    /** The work came to nothing: the player gets the price back, at once or when next online. */
    void refund(@Nullable UUID payment)
    {
        Escrow escrow = payment == null ? null : escrows.remove(payment);
        if (escrow == null)
            return;
        refunds.add(escrow);
        setDirty();
    }

    void deliverRefunds(MinecraftServer server)
    {
        if (refunds.isEmpty())
            return;
        boolean changed = refunds.removeIf(refund ->
        {
            var player = server.getPlayerList().getPlayer(refund.player);
            if (player == null || !player.isAlive())
                return false;
            ServicePayment.give(player, refund.item, refund.count);
            player.displayClientMessage(Component.translatable("wolffsmodnpcs.service.msg.refunded", ServicePayment.text(refund.item, refund.count)), false);
            return true;
        });
        if (changed)
            setDirty();
    }

    // Saving

    @Override
    @NotNull
    public CompoundTag save(@NotNull CompoundTag tag, @NotNull HolderLookup.Provider registries)
    {
        return write(tag);
    }

    CompoundTag write(CompoundTag tag)
    {
        ListTag cooldownList = new ListTag();
        cooldowns.forEach((key, until) ->
        {
            CompoundTag entry = new CompoundTag();
            entry.putUUID(NBT_NPC, key.npc);
            entry.putUUID(NBT_PLAYER, key.player);
            entry.putLong(NBT_UNTIL, until);
            cooldownList.add(entry);
        });
        tag.put("cooldowns", cooldownList);
        ListTag loanList = new ListTag();
        loans.values().forEach(loan ->
        {
            CompoundTag entry = new CompoundTag();
            entry.putUUID(NBT_ID, loan.vehicle);
            entry.putUUID(NBT_PLAYER, loan.borrower);
            entry.putUUID(NBT_NPC, loan.npc);
            entry.putString("dimension", loan.dimension.toString());
            entry.putLong("position", loan.position.asLong());
            entry.putInt("patience", loan.patience);
            entry.putLong("used", loan.lastUsed);
            entry.putBoolean("expired", loan.expired);
            entry.putBoolean("missing", loan.missing);
            loanList.add(entry);
        });
        tag.put("loans", loanList);
        ListTag contractList = new ListTag();
        contracts.values().forEach(contract ->
        {
            CompoundTag entry = new CompoundTag();
            entry.putUUID(NBT_ID, contract.id);
            entry.putUUID(NBT_PLAYER, contract.owner);
            entry.putBoolean("reinforcements", contract.reinforcements);
            entry.putLong(NBT_UNTIL, contract.until);
            ListTag soldiers = new ListTag();
            contract.soldiers.forEach(soldier -> soldiers.add(StringTag.valueOf(soldier.toString())));
            entry.put("soldiers", soldiers);
            contractList.add(entry);
        });
        tag.put("contracts", contractList);
        // Work under way does not outlast the server, so its price comes back with the next start.
        ListTag refundList = new ListTag();
        refunds.forEach(refund -> refundList.add(write(refund)));
        escrows.values().forEach(escrow -> refundList.add(write(escrow)));
        tag.put("refunds", refundList);
        return tag;
    }

    private static CompoundTag write(Escrow escrow)
    {
        CompoundTag entry = new CompoundTag();
        entry.putUUID(NBT_PLAYER, escrow.player);
        entry.putString(NBT_ITEM, escrow.item);
        entry.putInt(NBT_COUNT, escrow.count);
        return entry;
    }

    @SuppressWarnings("unused") // The registries are part of the loader's signature.
    static ServiceStore load(CompoundTag tag, HolderLookup.Provider registries)
    {
        return read(tag);
    }

    static ServiceStore read(CompoundTag tag)
    {
        ServiceStore store = new ServiceStore();
        for (CompoundTag entry : compounds(tag, "cooldowns"))
            store.cooldowns.put(new CooldownKey(entry.getUUID(NBT_NPC), entry.getUUID(NBT_PLAYER)), entry.getLong(NBT_UNTIL));
        for (CompoundTag entry : compounds(tag, "loans"))
        {
            ResourceLocation dimension = ResourceLocation.tryParse(entry.getString("dimension"));
            if (dimension == null)
                continue;
            UUID vehicle = entry.getUUID(NBT_ID);
            store.loans.put(vehicle, new Loan(vehicle, entry.getUUID(NBT_PLAYER), entry.getUUID(NBT_NPC), dimension, BlockPos.of(entry.getLong("position")), entry.getInt("patience"),
                entry.getLong("used"), entry.getBoolean("expired"), entry.getBoolean("missing")));
        }
        for (CompoundTag entry : compounds(tag, "contracts"))
        {
            Set<UUID> soldiers = new LinkedHashSet<>();
            for (Tag soldier : entry.getList("soldiers", Tag.TAG_STRING))
                soldiers.add(UUID.fromString(soldier.getAsString()));
            UUID id = entry.getUUID(NBT_ID);
            store.contracts.put(id, new Contract(id, entry.getUUID(NBT_PLAYER), entry.getBoolean("reinforcements"), entry.getLong(NBT_UNTIL), soldiers));
        }
        for (CompoundTag entry : compounds(tag, "refunds"))
            store.refunds.add(new Escrow(entry.getUUID(NBT_PLAYER), entry.getString(NBT_ITEM), entry.getInt(NBT_COUNT)));
        return store;
    }

    private static List<CompoundTag> compounds(CompoundTag tag, String key)
    {
        return tag.getList(key, Tag.TAG_COMPOUND).stream().map(CompoundTag.class::cast).toList();
    }

    /** @return the refunds waiting for a player, for tests */
    int refundsOf(UUID player)
    {
        return refunds.stream().filter(refund -> refund.player.equals(player)).mapToInt(Escrow::count).sum();
    }
}
