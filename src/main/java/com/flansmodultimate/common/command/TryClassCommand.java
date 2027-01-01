package com.flansmodultimate.common.command;

import com.flansmodultimate.common.PlayerData;
import com.flansmodultimate.common.abilities.AbilityRounds;
import com.flansmodultimate.common.species.SpeciesArmors;
import com.flansmodultimate.common.species.SpeciesChoice;
import com.flansmodultimate.common.species.SpeciesChoices;
import com.flansmodultimate.common.teams.ClassHorses;
import com.flansmodultimate.common.teams.ClassMounts;
import com.flansmodultimate.common.teams.TeamsManager;
import com.flansmodultimate.common.types.ArmorType;
import com.flansmodultimate.common.types.PlayerClass;
import com.flansmodultimate.common.types.Team;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.ChatFormatting;
import net.minecraft.commands.*;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

import java.util.*;
import java.util.concurrent.CompletableFuture;

import static com.flansmodultimate.common.command.TryCommandSupport.*;

/**
 * Equips a Teams player class outside of a round, so that a class can be tried without setting
 * up a map, a game type and two teams first.
 *
 * <p>
 * It does what the respawn loadout does for a spawning player, minus the parts only a round
 * can supply: the carried items are emptied, the class armour is worn, the starting items are
 * handed over, the class is recorded on the player so its SkinOverride is broadcast, its abilities
 * stand in for the player's own, and a mounted class gets its horse or vehicle. No team is joined, so ranked loadout pools are deliberately left out of it.
 * </p>
 *
 * <p>
 * The armour slots are treated the way a real spawn treats them: a class only writes the
 * pieces it actually defines, and whatever is worn in the other slots stays. That is what makes
 * {@code /tryteam} useful next to this command, since team armour set up there survives trying
 * one class after another. {@code clear} empties the carried items, drops the skin override and
 * gives the player their own abilities back, again leaving the armour alone.
 * </p>
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class TryClassCommand
{
    public static void register(CommandDispatcher<CommandSourceStack> dispatcher)
    {
        dispatcher.register(commandRoot("tryclass"));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> commandRoot(String name)
    {
        return Commands.literal(name).requires(source -> source.hasPermission(2)).executes(TryClassCommand::usage).then(Commands.literal("clear").executes(TryClassCommand::clearClass))
            .then(Commands.literal("list").executes(context -> list(context, null))
                .then(Commands.argument("filter", StringArgumentType.greedyString()).suggests(TryClassCommand::suggestFilters)
                    .executes(context -> list(context, StringArgumentType.getString(context, "filter")))))
            // Reached only when the first word is neither "clear" nor "list", so a class named
            // after one of those has to be found through the team or content pack listing.
            .then(Commands.argument("class", StringArgumentType.string()).suggests(TryClassCommand::suggestClasses).executes(TryClassCommand::equipClass));
    }

    private static int usage(CommandContext<CommandSourceStack> context)
    {
        send(context, ChatFormatting.GRAY, "/tryclass <class>, /tryclass clear, /tryclass list [<team>|<content pack>]");
        return 1;
    }

    private static int equipClass(CommandContext<CommandSourceStack> context) throws CommandSyntaxException
    {
        ServerPlayer player = context.getSource().getPlayerOrException();
        String id = StringArgumentType.getString(context, "class");
        PlayerClass playerClass = PlayerClass.getPlayerClass(id);
        if (playerClass == null)
        {
            context.getSource().sendFailure(Component.literal("Unknown player class: " + id));
            return 0;
        }

        clearCarriedItems(player);

        // A slot the class leaves undefined keeps what is worn, exactly as a real spawn lets team
        // armour fill the gaps the class does not cover.
        int worn = 0;
        String uniform = playerClass.drawSpecies(playerClass.chooseUniform(PlayerClass.uniformOf(id), "", type -> true, null), PlayerClass.uniformOf(id), type -> true, player.getRandom());
        SpeciesChoice species = SpeciesChoices.withClass(player, playerClass, uniform, PlayerClass.uniformOf(id));
        boolean hasSpecies = !playerClass.getSpecies().getChoices().isEmpty();
        if (hasSpecies)
            takeOffBody(player);
        for (EquipmentSlot slot : ARMOUR_SLOTS)
        {
            ItemStack armour = playerClass.getArmour(slot, uniform);
            if (armour.isEmpty())
                continue;
            player.setItemSlot(slot, armour.copy());
            worn++;
        }

        int given = 0;
        var layout = playerClass.createStartingInventory();
        if (!layout.isEmpty())
        {
            layout.forEach((slot, stack) -> player.getInventory().setItem(slot, stack.copy()));
            given = layout.size();
        }
        else
            for (ItemStack stack : playerClass.createStartingItems())
            {
                give(player, stack);
                given++;
            }
        player.getInventory().setChanged();
        player.containerMenu.broadcastChanges();

        int abilities = applyClass(player, playerClass);
        PlayerData.getInstance(player).setClassSpecies(species);
        ClassHorses.remove(player);
        ClassMounts.remove(player);
        if (!player.isPassenger())
        {
            playerClass.getHorse().ifPresent(horse -> ClassHorses.give(player, horse));
            playerClass.getMountType().ifPresent(mount -> ClassMounts.give(player, mount));
        }

        Component equipped = describeEquipped(playerClass, given, worn, abilities);
        context.getSource().sendSuccess(() -> equipped, true);
        if (abilities > 0 && !AbilityRounds.isPlaying(player))
            send(context, ChatFormatting.GRAY, "Its abilities stand in for your own until /tryclass clear");
        if (hasSpecies)
            context.getSource().sendSuccess(() -> Component.literal("Species: ").append(species.displayName()).withStyle(ChatFormatting.GRAY), false);
        if (playerClass.getSkinOverride().isBlank())
            send(context, ChatFormatting.DARK_GRAY, "This class defines no SkinOverride");
        return 1;
    }

    private static Component describeEquipped(PlayerClass playerClass, int items, int pieces, int abilities)
    {
        String equipment = counted(items, "item", "items") + ", " + counted(pieces, "armour piece", "armour pieces");
        if (abilities > 0)
            equipment += ", " + counted(abilities, "ability", "abilities");
        return Component.literal("Equipped class ").append(playerClass.getNameComponent()).append(" (" + equipment + ")").withStyle(ChatFormatting.GREEN);
    }

    private static String counted(int amount, String one, String several)
    {
        return amount + " " + (amount == 1 ? one : several);
    }

    /** Takes off an armor that is a body, which would count more than the species of a class. */
    private static void takeOffBody(ServerPlayer player)
    {
        ArmorType body = SpeciesArmors.worn(player);
        if (body != null)
            player.setItemSlot(body.getArmorItemType().getSlot(), ItemStack.EMPTY);
    }

    private static int clearClass(CommandContext<CommandSourceStack> context) throws CommandSyntaxException
    {
        ServerPlayer player = context.getSource().getPlayerOrException();
        clearCarriedItems(player);
        applyClass(player, null);
        ClassHorses.remove(player);
        ClassMounts.remove(player);
        send(context, ChatFormatting.GREEN, "Class cleared and carried items emptied; your armour was left on. Use /tryteam clear to take it off");
        return 1;
    }

    /**
     * Records the class on the player and pushes the assignment out at once. Both the current and
     * the pending class are set, so a respawn does not silently undo the choice.
     *
     * @return how many abilities the class gave them
     */
    private static int applyClass(ServerPlayer player, @Nullable PlayerClass playerClass)
    {
        PlayerData data = PlayerData.getInstance(player);
        data.setPlayerClass(playerClass);
        data.setNewPlayerClass(playerClass);
        TeamsManager.getInstance().syncPlayerClassSkins(true);
        return AbilityRounds.tryOut(player, playerClass);
    }

    private static int list(CommandContext<CommandSourceStack> context, @Nullable String filter)
    {
        Collection<PlayerClass> classes;
        Component header;
        if (filter == null)
        {
            classes = PlayerClass.values();
            header = Component.literal("All player classes");
        }
        else
        {
            Team team = Team.getTeam(filter.trim());
            if (team != null)
            {
                classes = team.getClasses();
                header = Component.literal("Classes of team ").append(team.getNameComponent());
            }
            else
            {
                String pack = matchingContentPack(filter, PlayerClass.values());
                if (pack == null)
                {
                    context.getSource().sendFailure(Component.literal("No team or content pack named " + filter.trim()));
                    return 0;
                }
                classes = PlayerClass.values().stream().filter(type -> pack.equals(packName(type))).toList();
                header = Component.literal("Classes of content pack " + pack);
            }
        }

        if (classes.isEmpty())
        {
            context.getSource().sendSuccess(() -> Component.empty().append(header).append(": none").withStyle(ChatFormatting.GRAY), false);
            return 0;
        }

        context.getSource().sendSuccess(() -> Component.literal("=== ").append(header).append(" (" + classes.size() + ") ===").withStyle(ChatFormatting.GOLD), false);
        for (PlayerClass playerClass : classes)
            context.getSource().sendSuccess(() -> classLine(playerClass), false);
        return classes.size();
    }

    private static Component classLine(PlayerClass playerClass)
    {
        MutableComponent line = idPrefix(playerClass).append(Component.literal(" - ").withStyle(ChatFormatting.GOLD)).append(playerClass.getNameComponent().withStyle(ChatFormatting.WHITE));
        if (playerClass.getUnlockLevel() > 0)
            line.append(Component.literal(" (rank " + playerClass.getUnlockLevel() + ")").withStyle(ChatFormatting.YELLOW));
        return line.append(packSuffix(playerClass));
    }

    private static CompletableFuture<Suggestions> suggestClasses(CommandContext<CommandSourceStack> context, SuggestionsBuilder builder)
    {
        return SharedSuggestionProvider.suggest(PlayerClass.references().map(StringArgumentType::escapeIfRequired), builder);
    }

    private static CompletableFuture<Suggestions> suggestFilters(CommandContext<CommandSourceStack> context, SuggestionsBuilder builder)
    {
        Set<String> filters = new LinkedHashSet<>();
        Team.values().forEach(team -> filters.add(team.getShortName()));
        filters.addAll(contentPacks(PlayerClass.values()));
        return SharedSuggestionProvider.suggest(filters, builder);
    }
}
