package com.flansmodultimate.common.command;

import com.flansmodultimate.common.driveables.EnumPlaneMode;
import com.flansmodultimate.common.driveables.physics.TargetFlight;
import com.flansmodultimate.common.driveables.physics.TargetFlight.Manoeuvre;
import com.flansmodultimate.common.entity.Plane;
import com.flansmodultimate.common.types.InfoType;
import com.flansmodultimate.common.types.PlaneType;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.commands.*;
import net.minecraft.commands.arguments.coordinates.Vec3Argument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** Sends up aircraft that fly a set figure by themselves, to practise anti-air fire on, as the Labjac fork's {@code /flanTargetPlane} does. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class TargetPlaneCommand
{
    static final String NAME = "targetplane";
    private static final String PLANE = "plane";
    private static final String SPEED = "speed";
    private static final String POSITION = "position";
    private static final double DISTANCE = 48D;
    private static final double HEIGHT = 40D;

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher)
    {
        var plane = Commands.argument(PLANE, StringArgumentType.string())
            .suggests((context, builder) -> SharedSuggestionProvider.suggest(InfoType.getInfoTypes().values().stream().filter(TargetPlaneCommand::canBeTarget).map(TargetPlaneCommand::argument).distinct(),
                builder))
            .executes(context -> spawn(context, Manoeuvre.CIRCLE, TargetFlight.DEFAULT_SPEED_KMH, null));
        for (Manoeuvre manoeuvre : Manoeuvre.values())
        {
            plane.then(Commands.literal(manoeuvre.id()).executes(context -> spawn(context, manoeuvre, TargetFlight.DEFAULT_SPEED_KMH, null))
                .then(Commands.argument(SPEED, IntegerArgumentType.integer(TargetFlight.MIN_SPEED_KMH, TargetFlight.MAX_SPEED_KMH))
                    .executes(context -> spawn(context, manoeuvre, IntegerArgumentType.getInteger(context, SPEED), null))
                    .then(Commands.argument(POSITION, Vec3Argument.vec3())
                        .executes(context -> spawn(context, manoeuvre, IntegerArgumentType.getInteger(context, SPEED), Vec3Argument.getVec3(context, POSITION))))));
        }
        dispatcher.register(Commands.literal(FlansModCommandAliases.ROOT).then(Commands.literal(NAME).requires(source -> source.hasPermission(2))
            .then(Commands.literal("spawn").then(plane)).then(Commands.literal("clear").executes(TargetPlaneCommand::clear))));
    }

    private static int spawn(CommandContext<CommandSourceStack> context, Manoeuvre manoeuvre, int speedKmh, @Nullable Vec3 position)
    {
        CommandSourceStack source = context.getSource();
        String name = StringArgumentType.getString(context, PLANE);
        if (!(InfoType.getInfoType(name) instanceof PlaneType type) || !canBeTarget(type))
        {
            source.sendFailure(Component.literal("Unknown aircraft: " + name));
            return 0;
        }
        float facing = source.getRotation().y;
        Vec3 start = position == null ? defaultStart(source.getPosition(), facing) : position;
        ServerLevel level = source.getLevel();
        // Across the shooter's view, turning towards and around them.
        if (!Plane.spawnTarget(level, type, start, new TargetFlight(manoeuvre, speedKmh, facing + 90F)))
        {
            source.sendFailure(Component.literal("Could not place a target aircraft there"));
            return 0;
        }
        source.sendSuccess(() -> Component.literal("Target aircraft up: " + type.getName() + " (" + manoeuvre.id() + ", " + speedKmh + " km/h)"), true);
        return 1;
    }

    static Vec3 defaultStart(Vec3 origin, float facing)
    {
        return origin.add(Vec3.directionFromRotation(0F, facing).scale(DISTANCE)).add(0D, HEIGHT, 0D);
    }

    private static int clear(CommandContext<CommandSourceStack> context)
    {
        List<Entity> targets = new ArrayList<>();
        for (Entity entity : context.getSource().getLevel().getAllEntities())
        {
            if (entity instanceof Plane plane && plane.isTargetAircraft())
                targets.add(plane);
        }
        targets.forEach(Entity::discard);
        context.getSource().sendSuccess(() -> Component.literal("Removed target aircraft: " + targets.size()), true);
        return targets.size();
    }

    /** Six-degree and walking craft aside, whatever flies. */
    private static boolean canBeTarget(InfoType type)
    {
        return type instanceof PlaneType plane && (plane.getMode() == EnumPlaneMode.PLANE || plane.getMode() == EnumPlaneMode.HELI || plane.getMode() == EnumPlaneMode.VTOL);
    }

    private static String argument(InfoType type)
    {
        return StringArgumentType.escapeIfRequired(type.getShortName());
    }
}
