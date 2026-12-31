package com.flansmodultimate.common.command;

import com.flansmodultimate.api.factions.FactionRelation;
import com.flansmodultimate.api.factions.IFlansFaction;
import com.flansmodultimate.common.factions.FactionAllegiance;
import com.flansmodultimate.common.factions.Factions;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.*;
import java.util.function.Predicate;

/** {@code /allegiance}: players swear allegiance to factions and leave them; operators move players and change factions. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class AllegianceCommand
{
    static final String NAME = "allegiance";
    private static final String FACTION = "faction";
    private static final String OTHER = "other";
    private static final String TARGETS = "targets";
    private static final String COLOUR = "colour";
    private static final String MINUTES = "minutes";
    private static final SimpleCommandExceptionType UNKNOWN = new SimpleCommandExceptionType(FactionAllegiance.text("unknown"));
    private static final SimpleCommandExceptionType SAME = new SimpleCommandExceptionType(FactionAllegiance.text("same"));
    private static final SimpleCommandExceptionType BAD_COLOUR = new SimpleCommandExceptionType(FactionAllegiance.text("bad_colour"));

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher)
    {
        LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal(NAME).executes(AllegianceCommand::own);
        root.then(Commands.literal("list").executes(AllegianceCommand::list));
        root.then(Commands.literal("info").then(faction(FACTION).executes(AllegianceCommand::info)));
        root.then(Commands.literal("join").then(Commands.argument(FACTION, ResourceLocationArgument.id()).suggests(membership(false)).executes(AllegianceCommand::join)));
        root.then(Commands.literal("leave").then(Commands.argument(FACTION, ResourceLocationArgument.id()).suggests(membership(true)).executes(AllegianceCommand::leave)));
        root.then(Commands.literal("member").requires(AllegianceCommand::operator)
            .then(Commands.argument(TARGETS, EntityArgument.players()).then(Commands.literal("add").then(faction(FACTION).executes(context -> member(context, true))))
                .then(Commands.literal("remove").then(faction(FACTION).executes(context -> member(context, false))))));
        RequiredArgumentBuilder<CommandSourceStack, ResourceLocation> other = faction(OTHER);
        for (FactionRelation relation : FactionRelation.values())
            other.then(Commands.literal(lower(relation)).executes(context -> relate(context, relation)));
        root.then(Commands.literal("relation").requires(AllegianceCommand::operator).then(faction(FACTION).then(other)));
        root.then(Commands.literal(COLOUR).requires(AllegianceCommand::operator)
            .then(faction(FACTION).then(Commands.argument(COLOUR, StringArgumentType.word()).executes(AllegianceCommand::colour))));
        root.then(Commands.literal("cooldown").requires(AllegianceCommand::operator)
            .then(faction(FACTION).then(Commands.argument(MINUTES, IntegerArgumentType.integer(0)).executes(AllegianceCommand::cooldown))));
        dispatcher.register(root);
    }

    private static boolean operator(CommandSourceStack source)
    {
        return source.hasPermission(2);
    }

    // --- Naming factions ---

    private static RequiredArgumentBuilder<CommandSourceStack, ResourceLocation> faction(String name)
    {
        return Commands.argument(name, ResourceLocationArgument.id()).suggests((context, builder) -> SharedSuggestionProvider.suggest(shortIds(faction -> true), builder));
    }

    /** Suggests the factions the player belongs to, or the others. */
    private static SuggestionProvider<CommandSourceStack> membership(boolean member)
    {
        return (context, builder) ->
        {
            ServerPlayer player = context.getSource().getPlayer();
            Set<ResourceLocation> own = player == null ? Set.of() : FactionAllegiance.of(player.server, player.getUUID());
            return SharedSuggestionProvider.suggest(shortIds(faction -> own.contains(faction.getId()) == member), builder);
        };
    }

    /** The ids of factions, without the namespace where only one faction has the name. */
    private static List<String> shortIds(Predicate<IFlansFaction> wanted)
    {
        return Factions.all().stream().filter(wanted).map(IFlansFaction::getId).map(id -> named(id.getPath()).size() == 1 ? id.getPath() : id.toString()).toList();
    }

    private static List<IFlansFaction> named(String path)
    {
        return Factions.all().stream().filter(faction -> faction.getId().getPath().equals(path)).toList();
    }

    /** The faction an argument names, with or without its namespace, which reads as minecraft's when left out. */
    private static IFlansFaction faction(CommandContext<CommandSourceStack> context, String argument) throws CommandSyntaxException
    {
        ResourceLocation id = ResourceLocationArgument.getId(context, argument);
        Optional<IFlansFaction> exact = Factions.find(id);
        if (exact.isPresent())
            return exact.get();
        List<IFlansFaction> named = id.getNamespace().equals(ResourceLocation.DEFAULT_NAMESPACE) ? named(id.getPath()) : List.of();
        if (named.size() != 1)
            throw UNKNOWN.create();
        return named.get(0);
    }

    // --- Players ---

    private static int own(CommandContext<CommandSourceStack> context) throws CommandSyntaxException
    {
        ServerPlayer player = context.getSource().getPlayerOrException();
        Set<ResourceLocation> own = FactionAllegiance.of(player.server, player.getUUID());
        context.getSource().sendSuccess(() -> own.isEmpty() ? text("own_none") : text("own", FactionAllegiance.names(own)), false);
        return own.size();
    }

    private static int list(CommandContext<CommandSourceStack> context)
    {
        List<IFlansFaction> factions = Factions.all();
        if (factions.isEmpty())
            context.getSource().sendSuccess(() -> text("none"), false);
        ServerPlayer player = context.getSource().getPlayer();
        Set<ResourceLocation> own = player == null ? Set.of() : FactionAllegiance.of(player.server, player.getUUID());
        for (IFlansFaction faction : factions)
            context.getSource().sendSuccess(() -> text(own.contains(faction.getId()) ? "list_entry_member" : "list_entry", name(faction), FactionAllegiance.names(faction.getEnemies())), false);
        return factions.size();
    }

    private static int info(CommandContext<CommandSourceStack> context) throws CommandSyntaxException
    {
        IFlansFaction faction = faction(context, FACTION);
        int members = FactionAllegiance.count(context.getSource().getServer(), faction.getId());
        context.getSource().sendSuccess(() -> text("info", name(faction), members, FactionAllegiance.names(faction.getEnemies()), FactionAllegiance.names(faction.getAllies()), faction.getRejoinMinutes()),
            false);
        return 1;
    }

    private static int join(CommandContext<CommandSourceStack> context) throws CommandSyntaxException
    {
        ServerPlayer player = context.getSource().getPlayerOrException();
        IFlansFaction faction = faction(context, FACTION);
        Optional<Component> refusal = FactionAllegiance.join(player, faction.getId());
        if (refusal.isPresent())
        {
            context.getSource().sendFailure(refusal.get());
            return 0;
        }
        context.getSource().sendSuccess(() -> text("joined", name(faction)), false);
        return 1;
    }

    private static int leave(CommandContext<CommandSourceStack> context) throws CommandSyntaxException
    {
        ServerPlayer player = context.getSource().getPlayerOrException();
        IFlansFaction faction = faction(context, FACTION);
        if (!FactionAllegiance.leave(player, faction.getId()))
        {
            context.getSource().sendFailure(text("not_member", faction.getNameComponent()));
            return 0;
        }
        context.getSource().sendSuccess(() -> text("left", name(faction)), false);
        return 1;
    }

    // --- Operators ---

    /** Moves players whatever the rules; who joins an enemy of one of their factions leaves that one. */
    private static int member(CommandContext<CommandSourceStack> context, boolean member) throws CommandSyntaxException
    {
        MinecraftServer server = context.getSource().getServer();
        IFlansFaction faction = faction(context, FACTION);
        Collection<ServerPlayer> players = EntityArgument.getPlayers(context, TARGETS);
        for (ServerPlayer player : players)
        {
            if (member)
                FactionAllegiance.of(server, player.getUUID()).stream().filter(faction.getEnemies()::contains).forEach(enemy -> FactionAllegiance.set(server, player.getUUID(), enemy, false));
            FactionAllegiance.set(server, player.getUUID(), faction.getId(), member);
            context.getSource().sendSuccess(() -> text(member ? "member_added" : "member_removed", player.getDisplayName(), name(faction)), true);
        }
        return players.size();
    }

    private static int relate(CommandContext<CommandSourceStack> context, FactionRelation relation) throws CommandSyntaxException
    {
        IFlansFaction faction = faction(context, FACTION);
        IFlansFaction other = faction(context, OTHER);
        if (faction.getId().equals(other.getId()))
            throw SAME.create();
        Factions.setRelation(context.getSource().getServer(), faction.getId(), other.getId(), relation);
        context.getSource().sendSuccess(() -> text("relation." + lower(relation), name(faction), name(other)), true);
        return 1;
    }

    private static int colour(CommandContext<CommandSourceStack> context) throws CommandSyntaxException
    {
        IFlansFaction faction = faction(context, FACTION);
        String text = StringArgumentType.getString(context, COLOUR);
        if (!text.matches("[0-9a-fA-F]{6}"))
            throw BAD_COLOUR.create();
        Factions.setColour(context.getSource().getServer(), faction.getId(), Integer.parseInt(text, 16));
        context.getSource().sendSuccess(() -> text("colour", faction(faction.getId())), true);
        return 1;
    }

    private static int cooldown(CommandContext<CommandSourceStack> context) throws CommandSyntaxException
    {
        IFlansFaction faction = faction(context, FACTION);
        int minutes = IntegerArgumentType.getInteger(context, MINUTES);
        Factions.setRejoinMinutes(context.getSource().getServer(), faction.getId(), minutes);
        context.getSource().sendSuccess(() -> text("cooldown", name(faction), minutes), true);
        return 1;
    }

    // --- Texts ---

    /** The name of a faction as it stands now, in its colour. */
    private static Component faction(ResourceLocation id)
    {
        return Factions.find(id).map(AllegianceCommand::name).orElseGet(() -> Component.literal(id.toString()));
    }

    private static Component name(IFlansFaction faction)
    {
        return Component.empty().append(faction.getNameComponent()).withStyle(style -> style.withColor(faction.getColour()));
    }

    private static MutableComponent text(String key, Object... args)
    {
        return FactionAllegiance.text(key, args);
    }

    private static String lower(FactionRelation relation)
    {
        return relation.name().toLowerCase(Locale.ROOT);
    }
}
