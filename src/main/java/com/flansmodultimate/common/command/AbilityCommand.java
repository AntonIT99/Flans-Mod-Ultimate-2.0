package com.flansmodultimate.common.command;

import com.flansmodultimate.common.abilities.AbilityProgress;
import com.flansmodultimate.common.abilities.AbilityRules;
import com.flansmodultimate.common.abilities.AbilitySide;
import com.flansmodultimate.common.abilities.AbilitySupport;
import com.flansmodultimate.common.types.AbilityType;
import com.flansmodultimate.common.types.InfoType;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;

import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.function.BiConsumer;

/** {@code /flansmodultimate ability}: the abilities, levels, points and energy of players. Output is operator-facing. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class AbilityCommand
{
    private static final String PLAYERS = "players";
    private static final String ABILITY = "ability";
    private static final String LEVEL = "level";
    private static final String AMOUNT = "amount";
    private static final double MAX_POINTS = 1_000_000D;
    private static final DynamicCommandExceptionType UNKNOWN_ABILITY = new DynamicCommandExceptionType(id -> Component.literal("Unknown ability '" + id + "'"));
    private static final SuggestionProvider<CommandSourceStack> ABILITIES = (context, builder) -> SharedSuggestionProvider.suggest(AbilityType.all().stream().map(InfoType::getShortName), builder);

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher)
    {
        LiteralArgumentBuilder<CommandSourceStack> ability = Commands.literal(ABILITY).requires(source -> source.hasPermission(2));
        ability.then(Commands.literal("list").executes(context -> list(context.getSource(), List.of(context.getSource().getPlayerOrException())))
            .then(Commands.argument(PLAYERS, EntityArgument.players()).executes(context -> list(context.getSource(), EntityArgument.getPlayers(context, PLAYERS)))));
        ability.then(Commands.literal("give").then(Commands.argument(PLAYERS, EntityArgument.players()).then(Commands.argument(ABILITY, StringArgumentType.word()).suggests(ABILITIES)
            .executes(context -> give(context, 1))
            .then(Commands.argument(LEVEL, IntegerArgumentType.integer(1, AbilityProgress.MAX_LEVEL)).executes(context -> give(context, IntegerArgumentType.getInteger(context, LEVEL)))))));
        ability.then(Commands.literal("take").then(Commands.argument(PLAYERS, EntityArgument.players()).then(Commands.argument(ABILITY, StringArgumentType.word()).suggests(ABILITIES)
            .executes(AbilityCommand::take))));
        LiteralArgumentBuilder<CommandSourceStack> points = Commands.literal("points");
        for (AbilitySide side : List.of(AbilitySide.LIGHT, AbilitySide.DARK))
            points.then(Commands.literal(side.name().toLowerCase(Locale.ROOT)).then(Commands.argument(PLAYERS, EntityArgument.players())
                .then(Commands.argument(AMOUNT, DoubleArgumentType.doubleArg(-MAX_POINTS, MAX_POINTS)).executes(context -> addPoints(context, side)))));
        ability.then(points);
        ability.then(Commands.literal("refill").executes(context -> refill(context.getSource(), List.of(context.getSource().getPlayerOrException())))
            .then(Commands.argument(PLAYERS, EntityArgument.players()).executes(context -> refill(context.getSource(), EntityArgument.getPlayers(context, PLAYERS)))));
        ability.then(Commands.literal("clear").then(Commands.argument(PLAYERS, EntityArgument.players()).executes(context ->
        {
            Collection<ServerPlayer> players = EntityArgument.getPlayers(context, PLAYERS);
            return change(context.getSource(), players, (player, progress) -> progress.clear(), "Cleared the abilities of " + count(players));
        })));
        dispatcher.register(Commands.literal(FlansModCommandAliases.ROOT).then(ability));
    }

    private static AbilityType ability(CommandContext<CommandSourceStack> context) throws CommandSyntaxException
    {
        String id = StringArgumentType.getString(context, ABILITY);
        AbilityType type = AbilityType.get(id);
        if (type == null)
            throw UNKNOWN_ABILITY.create(id);
        return type;
    }

    private static int give(CommandContext<CommandSourceStack> context, int level) throws CommandSyntaxException
    {
        AbilityType type = ability(context);
        Collection<ServerPlayer> players = EntityArgument.getPlayers(context, PLAYERS);
        int given = Math.min(level, type.getMaxLevel());
        return change(context.getSource(), players, (player, progress) ->
        {
            progress.learn(type, AbilityRules.slotCount());
            progress.setLevel(type, given);
        }, "Gave " + type.getShortName() + " at level " + given + " to " + count(players));
    }

    private static int take(CommandContext<CommandSourceStack> context) throws CommandSyntaxException
    {
        AbilityType type = ability(context);
        Collection<ServerPlayer> players = EntityArgument.getPlayers(context, PLAYERS);
        return change(context.getSource(), players, (player, progress) -> progress.setLevel(type, 0), "Took " + type.getShortName() + " from " + count(players));
    }

    private static int addPoints(CommandContext<CommandSourceStack> context, AbilitySide side) throws CommandSyntaxException
    {
        double amount = DoubleArgumentType.getDouble(context, AMOUNT);
        Collection<ServerPlayer> players = EntityArgument.getPlayers(context, PLAYERS);
        return change(context.getSource(), players, (player, progress) -> progress.addPoints(side, amount), "Added " + amount + " " + side.name().toLowerCase(Locale.ROOT) + " points to " + count(players));
    }

    private static int refill(CommandSourceStack source, Collection<ServerPlayer> players)
    {
        return change(source, players, (player, progress) ->
        {
            progress.getEnergy().refill();
            progress.getEnergy().clearCooldowns();
        }, "Refilled the energy of " + count(players));
    }

    private static int change(CommandSourceStack source, Collection<ServerPlayer> players, BiConsumer<ServerPlayer, AbilityProgress> change, String message)
    {
        for (ServerPlayer player : players)
        {
            change.accept(player, AbilitySupport.getProgress(player));
            AbilitySupport.changed(player);
        }
        source.sendSuccess(() -> Component.literal(message), true);
        return players.size();
    }

    private static int list(CommandSourceStack source, Collection<ServerPlayer> players)
    {
        for (ServerPlayer player : players)
        {
            AbilityProgress progress = AbilitySupport.getProgress(player);
            MutableComponent line = Component.empty().append(player.getDisplayName()).append(String.format(Locale.ROOT, ": %.0f energy, %.0f light and %.0f dark points", progress.getEnergy().getEnergy(),
                progress.getLightPoints(), progress.getDarkPoints()));
            for (AbilityType type : progress.getAbilities())
                line.append("\n  ").append(type.getNameComponent()).append(" " + progress.getChosenLevel(type) + "/" + progress.getLevel(type) + (progress.slotOf(type) < 0 ? "" : ", slot " + (progress.slotOf(type) + 1)));
            source.sendSuccess(() -> line, false);
        }
        return players.size();
    }

    private static String count(Collection<ServerPlayer> players)
    {
        return players.size() == 1 ? players.iterator().next().getScoreboardName() : players.size() + " players";
    }
}
