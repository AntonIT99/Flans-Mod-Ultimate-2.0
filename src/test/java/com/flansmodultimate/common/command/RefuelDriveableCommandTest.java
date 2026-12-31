package com.flansmodultimate.common.command;

import com.flansmodultimate.common.entity.Driveable;
import com.flansmodultimate.common.entity.DriveableSupplies;
import com.flansmodultimate.common.entity.Seat;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

import java.util.List;
import java.util.OptionalDouble;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class RefuelDriveableCommandTest
{
    private final CommandDispatcher<CommandSourceStack> dispatcher = new CommandDispatcher<>();

    @BeforeAll
    static void bootstrapRegistries() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @BeforeEach
    void registerCommand()
    {
        RefuelDriveableCommand.register(dispatcher);
    }

    @Test
    void fillsTheTankOfTheRiddenDriveable() throws Exception
    {
        Driveable driveable = mock(Driveable.class);
        CommandSourceStack operator = rider(driveable);
        try (var supplies = mockStatic(DriveableSupplies.class))
        {
            supplies.when(() -> DriveableSupplies.refuel(driveable)).thenReturn(true);
            assertEquals(1, dispatcher.execute("refuel", operator));
            verify(operator, never()).sendFailure(any());
        }
    }

    @Test
    void fillsTheHyperdriveOfAShipWithAFullTank() throws Exception
    {
        Driveable ship = mock(Driveable.class);
        CommandSourceStack operator = rider(ship);
        try (var supplies = mockStatic(DriveableSupplies.class))
        {
            supplies.when(() -> DriveableSupplies.fillHyperdrive(ship)).thenReturn(true);
            assertEquals(1, dispatcher.execute("refuel", operator));
        }
    }

    @Test
    void reportsWhenNoFuelWasAdded() throws Exception
    {
        Driveable driveable = mock(Driveable.class);
        when(driveable.getFuelShare()).thenReturn(OptionalDouble.of(1D));
        CommandSourceStack operator = rider(driveable);
        try (var supplies = mockStatic(DriveableSupplies.class))
        {
            assertEquals(0, dispatcher.execute("refuel", operator));
            when(driveable.isWreck()).thenReturn(true);
            assertEquals(0, dispatcher.execute("refuel", operator));
            supplies.verify(() -> DriveableSupplies.refuel(driveable), times(1));
        }
        CommandSourceStack onFoot = source(true);
        ServerPlayer walker = mock(ServerPlayer.class);
        when(onFoot.getPlayerOrException()).thenReturn(walker);
        assertEquals(0, dispatcher.execute("refuel", onFoot));
        verify(operator, times(2)).sendFailure(any());
        verify(onFoot).sendFailure(any());
    }

    @Test
    void allCountsOnlyTheDriveablesThatTookFuel() throws Exception
    {
        Driveable empty = mock(Driveable.class);
        Driveable full = mock(Driveable.class);
        when(empty.isAlive()).thenReturn(true);
        when(full.isAlive()).thenReturn(true);
        ServerLevel level = mock(ServerLevel.class);
        when(level.getAllEntities()).thenReturn(List.of(empty, mock(Entity.class), full));
        MinecraftServer server = mock(MinecraftServer.class);
        when(server.getAllLevels()).thenReturn(List.of(level));
        CommandSourceStack operator = source(true);
        when(operator.getServer()).thenReturn(server);
        try (var supplies = mockStatic(DriveableSupplies.class))
        {
            supplies.when(() -> DriveableSupplies.refuel(empty)).thenReturn(true);
            assertEquals(1, dispatcher.execute("refuel all", operator));
        }
    }

    @Test
    void onlyOperatorsMayUseIt()
    {
        CommandSourceStack player = source(false);
        assertFalse(dispatcher.getRoot().getChild("refuel").canUse(player));
        assertThrows(CommandSyntaxException.class, () -> dispatcher.execute("refuel", player));
        assertThrows(CommandSyntaxException.class, () -> dispatcher.execute("refuel all", player));
    }

    private static CommandSourceStack rider(Driveable driveable) throws CommandSyntaxException
    {
        Seat seat = mock(Seat.class);
        when(seat.getDriveable()).thenReturn(driveable);
        ServerPlayer player = mock(ServerPlayer.class);
        when(player.getVehicle()).thenReturn(seat);
        CommandSourceStack source = source(true);
        when(source.getPlayerOrException()).thenReturn(player);
        return source;
    }

    private static CommandSourceStack source(boolean operator)
    {
        CommandSourceStack source = mock(CommandSourceStack.class);
        when(source.hasPermission(2)).thenReturn(operator);
        return source;
    }
}
