package com.flansmodultimate.common.command;

import com.flansmodultimate.common.entity.Driveable;
import com.flansmodultimate.common.entity.DriveableSupplies;
import com.flansmodultimate.common.entity.Seat;
import com.mojang.brigadier.CommandDispatcher;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;

/** Operator refuelling of a ridden driveable, an explicitly selected one or all loaded ones. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class RefuelDriveableCommand
{
    public static final String NAME = "refuel";
    private static final String TARGET = "target";

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher)
    {
        dispatcher.register(Commands.literal(NAME).requires(source -> source.hasPermission(2)).executes(context -> refuel(context.getSource(), context.getSource().getPlayerOrException().getVehicle()))
            .then(Commands.literal("all").executes(context -> refuelAll(context.getSource())))
            .then(Commands.argument(TARGET, EntityArgument.entity()).executes(context -> refuel(context.getSource(), EntityArgument.getEntity(context, TARGET)))));
    }

    private static int refuel(CommandSourceStack source, Entity target)
    {
        Entity entity = target instanceof Seat seat ? seat.getDriveable() : target;
        if (!(entity instanceof Driveable driveable) || driveable.isWreck())
        {
            source.sendFailure(Component.literal("Ride or select a surviving driveable to refuel it"));
            return 0;
        }
        if (fill(driveable))
        {
            source.sendSuccess(() -> Component.literal("Filled the tank of ").append(driveable.getDisplayName()), true);
            return 1;
        }
        String reason = driveable.getFuelShare().isPresent() ? " already has a full tank" : " needs no fuel";
        source.sendFailure(Component.empty().append(driveable.getDisplayName()).append(reason));
        return 0;
    }

    /** Fills the tank and the hyperdrive. */
    private static boolean fill(Driveable driveable)
    {
        boolean tank = DriveableSupplies.refuel(driveable);
        return DriveableSupplies.fillHyperdrive(driveable) || tank;
    }

    /** Fills the tank of every surviving driveable loaded in any dimension. */
    private static int refuelAll(CommandSourceStack source)
    {
        int count = 0;
        for (ServerLevel level : source.getServer().getAllLevels())
        {
            for (Entity entity : level.getAllEntities())
            {
                if (entity instanceof Driveable driveable && driveable.isAlive() && fill(driveable))
                    count++;
            }
        }
        int refuelled = count;
        source.sendSuccess(() -> Component.literal("Filled the tanks of " + refuelled + " loaded driveable(s)"), true);
        return refuelled;
    }
}
