package com.wolffsmod.npcs.services;

import org.junit.jupiter.api.Test;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;

import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class ServiceStoreTest
{
    private static final UUID NPC = new UUID(1L, 1L);
    private static final UUID PLAYER = new UUID(2L, 2L);
    private static final UUID SOLDIER = new UUID(3L, 3L);
    private static final UUID OTHER_SOLDIER = new UUID(4L, 4L);

    private static ServiceStore restarted(ServiceStore store)
    {
        return ServiceStore.read(store.write(new CompoundTag()));
    }

    @Test
    void cooldownsRunOnThroughARestart()
    {
        ServiceStore store = new ServiceStore();
        store.startCooldown(NPC, PLAYER, 1000L, 10);
        ServiceStore loaded = restarted(store);
        assertEquals(200L, loaded.wait(NPC, PLAYER, 1000L));
        assertEquals(50L, loaded.wait(NPC, PLAYER, 1150L));
        assertEquals(0L, loaded.wait(NPC, PLAYER, 5000L));
        assertEquals(0L, loaded.wait(NPC, SOLDIER, 1000L));
    }

    @Test
    void aVehicleThatLeavesTheWorldWithItsBorrowerStaysLent()
    {
        ServiceStore store = new ServiceStore();
        ServiceStore.Loan loan = lend(store, SOLDIER);
        store.miss(loan, 200L);
        assertTrue(store.loanOf(PLAYER).isEmpty(), "the borrower may have another vehicle");

        ServiceStore loaded = restarted(store);
        ServiceStore.Loan back = loaded.loan(SOLDIER);
        assertNotNull(back);
        loaded.seen(back, BlockPos.ZERO, true, 300L);
        assertSame(back, loaded.loanOf(PLAYER).orElseThrow());

        loaded.miss(back, 400L);
        ServiceStore.Loan replacement = lend(loaded, OTHER_SOLDIER);
        loaded.seen(back, BlockPos.ZERO, true, 500L);
        assertTrue(back.isExpired());
        assertSame(replacement, loaded.loanOf(PLAYER).orElseThrow());

        loaded.miss(replacement, Long.MAX_VALUE / 2L);
        assertNull(loaded.loan(OTHER_SOLDIER), "a vehicle that never turns up is forgotten in the end");
    }

    private static ServiceStore.Loan lend(ServiceStore store, UUID vehicle)
    {
        store.lend(vehicle, PLAYER, NPC, Objects.requireNonNull(ResourceLocation.tryParse("minecraft:overworld")), BlockPos.ZERO, 12000, 100L);
        return Objects.requireNonNull(store.loan(vehicle));
    }

    @Test
    void contractsEndWithTheirLastSoldier()
    {
        ServiceStore store = new ServiceStore();
        UUID id = new UUID(5L, 5L);
        store.sign(new ServiceStore.Contract(id, PLAYER, false, 9000L, new LinkedHashSet<>(Set.of(SOLDIER, OTHER_SOLDIER))));
        ServiceStore loaded = restarted(store);
        assertEquals(2, loaded.soldiersOf(PLAYER));
        assertEquals(9000L, loaded.contract(id).orElseThrow().getUntil());
        loaded.discharge(SOLDIER);
        assertEquals(1, loaded.soldiersOf(PLAYER));
        loaded.discharge(OTHER_SOLDIER);
        assertTrue(loaded.contract(id).isEmpty());
    }

    @Test
    void aPriceIsReturnedUnlessTheWorkWasDone()
    {
        ServiceStore store = new ServiceStore();
        store.spend(store.hold(PLAYER, "minecraft:emerald", 3));
        assertEquals(0, restarted(store).refundsOf(PLAYER));

        UUID payment = store.hold(PLAYER, "minecraft:emerald", 4);
        store.refund(payment);
        store.refund(payment);
        assertEquals(4, store.refundsOf(PLAYER));

        // Work a stopped server never finished.
        store.hold(PLAYER, "minecraft:emerald", 5);
        assertEquals(9, restarted(store).refundsOf(PLAYER));
        assertNull(store.hold(PLAYER, "", 5));
        assertNull(store.hold(PLAYER, "minecraft:emerald", 0));
    }
}
