package com.flansmodultimate.common.command;

import com.flansmodultimate.common.abilities.AbilityRounds;
import com.flansmodultimate.common.species.*;
import com.flansmodultimate.common.types.ArmorType;
import com.flansmodultimate.common.types.InfoType;
import com.flansmodultimate.common.types.SpeciesType;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.Nullable;

import net.minecraft.ChatFormatting;
import net.minecraft.commands.*;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;

import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;

/**
 * Tells and changes the species of players. Everyone may change their own; others need permission. A species whose body is a
 * worn armor, such as droids, is taken on by putting on one of its armors, which is named where other species name a skin.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class SpeciesCommand
{
    private static final String SPECIES = "species";
    private static final String SKIN = "skin";
    private static final String TARGETS = "targets";
    private static final String RANDOM = "random";
    private static final DynamicCommandExceptionType UNKNOWN_SPECIES = new DynamicCommandExceptionType(id -> Component.literal("Unknown species: " + id));
    private static final DynamicCommandExceptionType UNKNOWN_SKIN = new DynamicCommandExceptionType(id -> Component.literal("This species has no such skin or armor: " + id));
    private static final SimpleCommandExceptionType ARMOR_NEEDED = new SimpleCommandExceptionType(Component.literal("This species is a worn armor: name one after it, or random"));
    private static final SimpleCommandExceptionType NO_ARMOR = new SimpleCommandExceptionType(Component.literal("There is no armor of this species to put on"));

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher)
    {
        dispatcher.register(Commands.literal(SPECIES).executes(context -> get(context, context.getSource().getPlayerOrException()))
            .then(Commands.literal("get").executes(context -> get(context, context.getSource().getPlayerOrException()))
                .then(Commands.argument("target", EntityArgument.player()).requires(source -> source.hasPermission(2)).executes(context -> get(context, EntityArgument.getPlayer(context, "target")))))
            .then(Commands.literal("set").then(Commands.argument(SPECIES, StringArgumentType.string()).suggests(SpeciesCommand::suggestSpecies).executes(context -> set(context, null, self(context)))
                .then(Commands.argument(SKIN, StringArgumentType.string()).suggests(SpeciesCommand::suggestSkins)
                    .executes(context -> set(context, StringArgumentType.getString(context, SKIN), self(context)))
                    .then(Commands.argument(TARGETS, EntityArgument.players()).requires(source -> source.hasPermission(2))
                        .executes(context -> set(context, StringArgumentType.getString(context, SKIN), EntityArgument.getPlayers(context, TARGETS))))))));
    }

    private static List<ServerPlayer> self(CommandContext<CommandSourceStack> context) throws CommandSyntaxException
    {
        return List.of(context.getSource().getPlayerOrException());
    }

    private static int get(CommandContext<CommandSourceStack> context, ServerPlayer player)
    {
        BodyState state = Species.of(player);
        MutableComponent line = Component.empty().append(player.getDisplayName()).append(": ").append(name(state.species()));
        if (state.armor() != null)
            line.append(" (").append(state.armor().getNameComponent()).append(")");
        else if (!state.skin().isEmpty())
            line.append(" (" + state.skin() + ")");
        SpeciesChoice chosen = SpeciesSavedData.get(player.server).get(player.getUUID());
        if (!chosen.isHuman() && (state.species() == null || state.species() != SpeciesType.find(chosen.species())))
            line.append(Component.literal(", chosen: " + chosen.species()).withStyle(ChatFormatting.GRAY));
        context.getSource().sendSuccess(() -> line, false);
        return 1;
    }

    private static int set(CommandContext<CommandSourceStack> context, @Nullable String skin, Collection<ServerPlayer> players) throws CommandSyntaxException
    {
        String id = StringArgumentType.getString(context, SPECIES);
        SpeciesType species = SpeciesType.HUMAN.equalsIgnoreCase(id) ? null : SpeciesType.find(id);
        if (species == null && !SpeciesType.HUMAN.equalsIgnoreCase(id))
            throw UNKNOWN_SPECIES.create(id);
        if (species != null && species.isArmorBody() && skin == null)
            throw ARMOR_NEEDED.create();

        int changed = 0;
        for (ServerPlayer player : players)
        {
            Optional<Component> refusal;
            if (AbilityRounds.isPlaying(player))
                refusal = Optional.of(Component.empty().append(player.getDisplayName()).append(" is in a round, where the species cannot be changed"));
            else if (species != null && species.isArmorBody())
                refusal = SpeciesArmors.wear(player, chooseArmor(context.getSource(), player, species, skin), mayHaveEvery(context.getSource(), player));
            else
                refusal = choose(player, species, chooseSkin(player, species, skin));
            if (refusal.isPresent())
            {
                context.getSource().sendFailure(refusal.get());
                continue;
            }
            changed++;
            confirm(context.getSource(), player, species);
        }
        return changed;
    }

    /** Takes over the player's own choice, which counts whenever no worn armor brings a species. */
    private static Optional<Component> choose(ServerPlayer player, @Nullable SpeciesType species, String skin)
    {
        SpeciesBody body = species == null ? SpeciesBody.STANDARD : species.getBody();
        if (Species.ofArmor(player) == null && !SpeciesSize.fits(player, body))
            return Optional.of(Component.empty().append(player.getDisplayName()).append(" has no room here for a body of that size"));
        SpeciesSavedData.get(player.server).set(player.getUUID(), species == null ? SpeciesChoice.HUMAN : new SpeciesChoice(species.getShortName(), skin));
        SpeciesChoices.tick(player);
        return Optional.empty();
    }

    private static void confirm(CommandSourceStack source, ServerPlayer player, @Nullable SpeciesType species)
    {
        BodyState now = Species.of(player);
        MutableComponent line = Component.empty().append(player.getDisplayName()).append(" is now: ").append(name(species));
        ArmorType armor = now.armor();
        if (armor != null && now.species() == species)
            line.append(" (").append(armor.getNameComponent()).append(")");
        else if (armor != null)
            line.append(", once they take off ").append(armor.getNameComponent());
        source.sendSuccess(() -> line.withStyle(ChatFormatting.GREEN), true);
    }

    private static String chooseSkin(ServerPlayer player, @Nullable SpeciesType species, @Nullable String skin) throws CommandSyntaxException
    {
        List<String> skins = species == null ? List.of() : List.copyOf(species.getSkinNames());
        if (skin == null || skin.isBlank())
            return StringUtils.EMPTY;
        if (RANDOM.equalsIgnoreCase(skin))
            return skins.isEmpty() ? StringUtils.EMPTY : skins.get(player.getRandom().nextInt(skins.size()));
        return skins.stream().filter(skin::equalsIgnoreCase).findFirst().orElseThrow(() -> UNKNOWN_SKIN.create(skin));
    }

    private static ArmorType chooseArmor(CommandSourceStack source, ServerPlayer player, SpeciesType species, String name) throws CommandSyntaxException
    {
        if (RANDOM.equalsIgnoreCase(name))
        {
            List<ArmorType> armors = SpeciesArmors.selectable(player, species, mayHaveEvery(source, player));
            if (armors.isEmpty())
                throw NO_ARMOR.create();
            return armors.get(player.getRandom().nextInt(armors.size()));
        }
        List<ArmorType> armors = SpeciesArmors.of(species);
        return armors.stream().filter(armor -> armor.getShortName().equalsIgnoreCase(name)).findFirst()
            .or(() -> armors.stream().filter(armor -> armor.getOriginalShortName().equalsIgnoreCase(name)).findFirst()).orElseThrow(() -> UNKNOWN_SKIN.create(name));
    }

    private static boolean mayHaveEvery(CommandSourceStack source, ServerPlayer player)
    {
        return source.hasPermission(2) || Species.hasEveryArmorBody(player);
    }

    private static MutableComponent name(@Nullable SpeciesType species)
    {
        return species == null ? Component.literal("Human") : Component.empty().append(species.getNameComponent());
    }

    private static CompletableFuture<Suggestions> suggestSpecies(CommandContext<CommandSourceStack> context, SuggestionsBuilder builder)
    {
        return SharedSuggestionProvider.suggest(Stream.concat(Stream.of(SpeciesType.HUMAN), SpeciesType.values().stream().map(InfoType::getShortName)), builder);
    }

    private static CompletableFuture<Suggestions> suggestSkins(CommandContext<CommandSourceStack> context, SuggestionsBuilder builder)
    {
        SpeciesType species = SpeciesType.find(StringArgumentType.getString(context, SPECIES));
        if (species == null)
            return builder.buildFuture();
        Stream<String> names;
        ServerPlayer player = context.getSource().getPlayer();
        if (!species.isArmorBody())
            names = species.getSkinNames().stream();
        else if (player == null)
            names = SpeciesArmors.of(species).stream().map(InfoType::getShortName);
        else
            names = SpeciesArmors.selectable(player, species, mayHaveEvery(context.getSource(), player)).stream().map(InfoType::getShortName);
        return SharedSuggestionProvider.suggest(Stream.concat(names, Stream.of(RANDOM)), builder);
    }
}
