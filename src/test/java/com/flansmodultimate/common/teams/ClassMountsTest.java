package com.flansmodultimate.common.teams;

import com.flansmodultimate.common.PlayerData;
import com.flansmodultimate.common.entity.Driveable;
import com.flansmodultimate.common.entity.Seat;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ClassMountsTest
{
    private final Seat seat = mock(Seat.class);
    private final ServerLevel level = mock(ServerLevel.class);
    private TeamsManager manager;
    private Driveable mount;
    private ServerPlayer owner;

    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @BeforeEach
    void setUp()
    {
        manager = mock(TeamsManager.class);
        owner = player();
        CompoundTag tag = new CompoundTag();
        tag.putUUID(ClassMounts.NBT_OWNER, owner.getUUID());
        CompoundTag data = new CompoundTag();
        data.put(ClassMounts.NBT_CLASS_MOUNT, tag);
        UUID id = UUID.randomUUID();
        mount = mock(Driveable.class);
        when(mount.getPersistentData()).thenReturn(data);
        when(mount.getUUID()).thenReturn(id);
        when(mount.level()).thenReturn(level);
        when(mount.getSeats()).thenReturn(new Seat[]{seat, null});
        when(level.getEntity(id)).thenReturn(mount);
    }

    private ServerPlayer player()
    {
        ServerPlayer player = mock(ServerPlayer.class);
        MinecraftServer server = mock(MinecraftServer.class);
        when(server.getAllLevels()).thenReturn(List.of(level));
        when(player.getUUID()).thenReturn(UUID.randomUUID());
        when(player.level()).thenReturn(level);
        when(player.getServer()).thenReturn(server);
        when(player.isAlive()).thenReturn(true);
        return player;
    }

    private void tick(int ticks)
    {
        try (var managers = mockStatic(TeamsManager.class))
        {
            managers.when(TeamsManager::getInstance).thenReturn(manager);
            for (int i = 0; i < ticks; i++)
                ClassMounts.tick(mount);
        }
    }

    @Test
    void aForsakenMountLeavesAfterAWhile()
    {
        tick(ClassMounts.FORSAKEN_TICKS - 1);
        verify(mount, never()).discard();
        tick(1);
        verify(mount).discard();
    }

    @Test
    void aMountStaysWithItsOwnerNearOrSomebodyAboard()
    {
        when(level.getPlayerByUUID(owner.getUUID())).thenReturn(owner);
        tick(ClassMounts.FORSAKEN_TICKS * 2);
        when(owner.distanceToSqr(mount)).thenReturn(ClassMounts.OWNER_REACH * ClassMounts.OWNER_REACH);
        ServerPlayer thief = player();
        when(seat.getFirstPassenger()).thenReturn(thief);
        tick(ClassMounts.FORSAKEN_TICKS * 2);
        verify(mount, never()).discard();
        when(seat.getFirstPassenger()).thenReturn(null);
        tick(ClassMounts.FORSAKEN_TICKS);
        verify(mount).discard();
    }

    @Test
    void theOwnerIsSeatedOnceTheMountHasSeatsAndMayGetOffAgain()
    {
        mount.getPersistentData().getCompound(ClassMounts.NBT_CLASS_MOUNT).putInt(ClassMounts.NBT_BOARDING, 10);
        when(level.getPlayerByUUID(owner.getUUID())).thenReturn(owner);
        tick(2);
        when(mount.seatHullRider(owner)).thenReturn(true);
        tick(10);
        verify(mount, times(3)).seatHullRider(owner);
    }

    @Test
    void aMountLeavesWithItsRoundAndAWreckIsLeftAlone()
    {
        when(manager.isStaleRoundDevice(mount)).thenReturn(true);
        when(mount.isWreck()).thenReturn(true);
        tick(1);
        verify(mount, never()).discard();
        when(mount.isWreck()).thenReturn(false);
        tick(1);
        verify(mount).discard();
    }

    @Test
    void anotherVehicleIsNoClassMount()
    {
        when(mount.getPersistentData()).thenReturn(new CompoundTag());
        assertFalse(ClassMounts.isClassMount(mount));
        tick(ClassMounts.FORSAKEN_TICKS * 2);
        verify(mount, never()).discard();
    }

    @Test
    void theOwnersNextLifeTakesTheMountAwayUnlessSomebodyElseUsesIt()
    {
        PlayerData.getInstance(owner).setClassMount(mount.getUUID());
        ServerPlayer thief = player();
        when(seat.getFirstPassenger()).thenReturn(thief);
        ClassMounts.remove(owner);
        verify(mount, never()).discard();
        assertNull(PlayerData.getInstance(owner).getClassMount());

        PlayerData.getInstance(owner).setClassMount(mount.getUUID());
        when(seat.getFirstPassenger()).thenReturn(owner);
        ClassMounts.remove(owner);
        verify(mount).discard();
    }
}
