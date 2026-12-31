package com.flansmodultimate.client.search;

import com.flansmodultimate.hooks.client.ClientTooltipHooksImpl;
import com.flansmodultimate.platform.client.ClientPlatform;
import com.flansmodultimate.util.FlansLog;
import org.jetbrains.annotations.Nullable;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.ItemStack;

import java.lang.ref.WeakReference;
import java.util.List;

/**
 * Does the long work of the creative inventory before a player in creative mode needs it.
 * <p>
 * The tabs are filled behind the loading screen of a world. The tooltips of all their items are then read in small steps, a few
 * milliseconds per tick, so that the first search finds them ready; see {@link LazySearchTrees}. A search that comes earlier reads
 * the missing ones itself. Used on the render thread only.
 */
public final class CreativeSearchPreparation
{
    private static final long NANOS_PER_TICK = 4_000_000L;
    /** With a screen open, nobody is steering or aiming. */
    private static final long NANOS_PER_TICK_IN_SCREEN = 15_000_000L;

    private static final PreparedLines<ItemStack, Component> TOOLTIPS = new PreparedLines<>(CreativeSearchPreparation::readTooltip);
    private static boolean outdated;
    /** The connection the tabs were filled for. */
    private static WeakReference<Object> filledFor = new WeakReference<>(null);

    private CreativeSearchPreparation()
    {}

    /** Called when the game starts a search tree over, because its items or their tooltips may have changed. */
    static void restart()
    {
        outdated = true;
    }

    /** @return the tooltip of an item of the creative tabs as plain lines, or null when it was not read yet */
    @Nullable
    public static List<Component> preparedTooltip(ItemStack stack)
    {
        return outdated ? null : TOOLTIPS.get(stack);
    }

    public static void tick()
    {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player == null)
        {
            if (TOOLTIPS.size() > 0)
                TOOLTIPS.restart(List.of());
            return;
        }
        if (minecraft.gameMode == null || !minecraft.gameMode.hasInfiniteItems())
            return;

        // The player's own chunk comes after everything the tabs depend on, such as the tags.
        if (minecraft.screen instanceof ReceivingLevelScreen && filledFor.get() != player.connection && player.level().hasChunkAt(player.blockPosition()))
        {
            filledFor = new WeakReference<>(player.connection);
            fillTabs(minecraft, player);
            return;
        }

        if (outdated)
        {
            outdated = false;
            TOOLTIPS.restart(CreativeModeTabs.searchTab().getDisplayItems());
        }
        if (TOOLTIPS.isDone())
            return;
        long end = System.nanoTime() + (minecraft.screen == null ? NANOS_PER_TICK : NANOS_PER_TICK_IN_SCREEN);
        ClientTooltipHooksImpl.withoutHeldKeys(() ->
        {
            TOOLTIPS.advance(() -> System.nanoTime() - end < 0);
            return null;
        });
        if (TOOLTIPS.isDone())
            FlansLog.log.debug("Prepared the tooltips of {} items for the creative search", TOOLTIPS.size());
    }

    /** The creative screen fills the tabs when it is created, together with everything the loader and other mods attach to that. */
    private static void fillTabs(Minecraft minecraft, LocalPlayer player)
    {
        long start = System.nanoTime();
        AbstractContainerMenu openMenu = player.containerMenu;
        new CreativeModeInventoryScreen(player, player.connection.enabledFeatures(), minecraft.options.operatorItemsTab().get());
        // The screen is never shown, so its menu must not stay the open one.
        player.containerMenu = openMenu;
        FlansLog.log.debug("Filled the creative tabs in {} ms while the world loads", (System.nanoTime() - start) / 1_000_000);
    }

    /** The search only uses the plain text of a line, so nothing else of it is kept. */
    private static List<Component> readTooltip(ItemStack stack)
    {
        return ClientPlatform.creativeSearchTooltip(stack).stream()
            .map(line -> (Component) Component.literal(ChatFormatting.stripFormatting(line.getString()).trim())).toList();
    }
}
