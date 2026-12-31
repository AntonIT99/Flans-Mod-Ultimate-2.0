package com.flansmodultimate.common.command;

import com.flansmodultimate.api.world.WorldAddition;
import com.flansmodultimate.common.world.WorldAdditionChanges;
import com.flansmodultimate.common.world.WorldAdditionChanges.Change;
import com.flansmodultimate.content.WorldAdditionRegistry;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;

import java.util.List;

/** Adds the optional dimensions of a world later, or takes them out again so that the world no longer needs their mod. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class WorldDimensionsCommand
{
    public static final String NAME = "dimensions";
    static final String DELETE_FILES = "deleteFiles";
    static final String CONFIRM = "confirm";
    private static final String ADD = "add";
    private static final String REMOVE = "remove";
    private static final String ID = "id";
    /** Command blocks and ordinary operators cannot delete what cannot be brought back. */
    private static final int DELETE_LEVEL = 4;
    private static final DynamicCommandExceptionType UNKNOWN = new DynamicCommandExceptionType(id -> Component.literal("There are no optional dimensions with the id '" + id + "'"));
    private static final DynamicCommandExceptionType ALREADY_THERE = new DynamicCommandExceptionType(title -> Component.literal("The world already has: ").append((Component) title));
    private static final DynamicCommandExceptionType NOT_THERE = new DynamicCommandExceptionType(title -> Component.literal("The world does not have: ").append((Component) title));

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher)
    {
        dispatcher.register(Commands.literal(FlansModCommandAliases.ROOT).then(Commands.literal(NAME).requires(source -> source.hasPermission(2)).executes(context -> list(context.getSource()))
            .then(Commands.literal(ADD).then(id().executes(context -> add(context.getSource(), addition(context)))))
            .then(Commands.literal(REMOVE).then(id().executes(context -> remove(context.getSource(), addition(context)))
                .then(Commands.literal(DELETE_FILES).requires(source -> source.hasPermission(DELETE_LEVEL)).executes(context -> askToDelete(context.getSource(), addition(context)))
                    .then(Commands.literal(CONFIRM).executes(context -> delete(context.getSource(), addition(context)))))))));
    }

    private static RequiredArgumentBuilder<CommandSourceStack, ResourceLocation> id()
    {
        return Commands.argument(ID, ResourceLocationArgument.id())
            .suggests((context, builder) -> SharedSuggestionProvider.suggestResource(WorldAdditionRegistry.all().stream().map(WorldAddition::id), builder));
    }

    private static WorldAddition addition(CommandContext<CommandSourceStack> context) throws CommandSyntaxException
    {
        ResourceLocation id = ResourceLocationArgument.getId(context, ID);
        return WorldAdditionRegistry.all().stream().filter(addition -> addition.id().equals(id)).findFirst().orElseThrow(() -> UNKNOWN.create(id));
    }

    private static int list(CommandSourceStack source)
    {
        List<WorldAddition> additions = WorldAdditionRegistry.all();
        if (additions.isEmpty())
        {
            source.sendSuccess(() -> Component.literal("No installed mod has optional dimensions."), false);
            return 0;
        }
        for (WorldAddition addition : additions)
        {
            boolean isThere = WorldAdditionChanges.isLoaded(source.getServer(), addition);
            MutableComponent line = Component.empty().append(addition.title()).append(Component.literal(" (" + addition.id() + "): ").withStyle(ChatFormatting.GRAY))
                .append(Component.literal(isThere ? "in this world" : "not in this world").withStyle(isThere ? ChatFormatting.GREEN : ChatFormatting.YELLOW));
            if (!isThere && WorldAdditionChanges.hasFiles(source.getServer(), addition))
                line.append(Component.literal(", its files are kept").withStyle(ChatFormatting.GRAY));
            Change pending = WorldAdditionChanges.pending(addition);
            if (pending != null)
                line.append(Component.literal(", " + describe(pending) + " " + whenClosed(source)).withStyle(ChatFormatting.GOLD));
            source.sendSuccess(() -> line, false);
        }
        return additions.size();
    }

    private static String describe(Change change)
    {
        return switch (change)
        {
            case ADD -> "will be added";
            case REMOVE -> "will be removed";
            case DELETE -> "will be removed with all its files";
        };
    }

    private static int add(CommandSourceStack source, WorldAddition addition) throws CommandSyntaxException
    {
        MinecraftServer server = source.getServer();
        Change pending = WorldAdditionChanges.pending(addition);
        if (WorldAdditionChanges.isLoaded(server, addition) && WorldAdditionChanges.isSwitchedOn(server, addition))
        {
            if (pending == null)
                throw ALREADY_THERE.create(addition.title());
            WorldAdditionChanges.order(addition, null);
            source.sendSuccess(() -> Component.empty().append(addition.title()).append(" stays in this world."), true);
            return 1;
        }
        WorldAdditionChanges.order(addition, Change.ADD);
        source.sendSuccess(() -> Component.empty().append(addition.title()).append(" will be added " + whenClosed(source) + "."), true);
        source.sendSuccess(() -> note("From then on the world cannot be opened without the mod they come from, until you remove them again."), false);
        return 1;
    }

    private static int remove(CommandSourceStack source, WorldAddition addition) throws CommandSyntaxException
    {
        if (!isThere(source.getServer(), addition))
        {
            if (WorldAdditionChanges.pending(addition) == null)
                throw NOT_THERE.create(addition.title());
            WorldAdditionChanges.order(addition, null);
            source.sendSuccess(() -> Component.empty().append(addition.title()).append(" stays out of this world."), true);
            return 1;
        }
        WorldAdditionChanges.order(addition, Change.REMOVE);
        source.sendSuccess(() -> Component.empty().append(addition.title()).append(" will be removed " + whenClosed(source) + "."), true);
        source.sendSuccess(() -> note("Whoever is there comes back at the world spawn. The files are kept, so everything returns when you add them again."), false);
        explainMod(source);
        return 1;
    }

    private static int askToDelete(CommandSourceStack source, WorldAddition addition) throws CommandSyntaxException
    {
        requireSomethingToDelete(source, addition);
        String command = "/" + FlansModCommandAliases.ROOT + " " + NAME + " " + REMOVE + " " + addition.id() + " " + DELETE_FILES + " " + CONFIRM;
        source.sendSuccess(() -> Component.literal("This deletes everything built and left in these dimensions for good: ").withStyle(ChatFormatting.RED).append(addition.title()), false);
        source.sendSuccess(() -> Component.literal("Make a copy of the world first if you may want it back. To go on, use ").withStyle(ChatFormatting.GRAY)
            .append(Component.literal(command).withStyle(style -> style.withColor(ChatFormatting.AQUA).withClickEvent(new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND, command))
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal("Click to fill chat"))))),
            false);
        return 0;
    }

    private static int delete(CommandSourceStack source, WorldAddition addition) throws CommandSyntaxException
    {
        requireSomethingToDelete(source, addition);
        WorldAdditionChanges.order(addition, Change.DELETE);
        source.sendSuccess(() -> Component.empty().append(addition.title()).append(" will be removed with all its files " + whenClosed(source) + "."), true);
        String undo = isThere(source.getServer(), addition) ? ADD : REMOVE;
        source.sendSuccess(() -> note("Until then, '" + undo + " " + addition.id() + "' calls it off. Whoever is there comes back at the world spawn."), false);
        explainMod(source);
        return 1;
    }

    private static void requireSomethingToDelete(CommandSourceStack source, WorldAddition addition) throws CommandSyntaxException
    {
        if (!isThere(source.getServer(), addition) && !WorldAdditionChanges.hasFiles(source.getServer(), addition))
            throw NOT_THERE.create(addition.title());
    }

    /** Also when it was only switched on, as with the datapack command, and appears when the world is opened again. */
    private static boolean isThere(MinecraftServer server, WorldAddition addition)
    {
        return WorldAdditionChanges.isLoaded(server, addition) || WorldAdditionChanges.isSwitchedOn(server, addition);
    }

    private static void explainMod(CommandSourceStack source)
    {
        source.sendSuccess(() -> note("The world can then be opened without the mod they come from. Without it, its blocks, items and entities elsewhere in the world are lost."), false);
    }

    private static String whenClosed(CommandSourceStack source)
    {
        return source.getServer().isDedicatedServer() ? "when the server is stopped" : "when you leave the world";
    }

    private static Component note(String text)
    {
        return Component.literal(text).withStyle(ChatFormatting.GRAY);
    }
}
