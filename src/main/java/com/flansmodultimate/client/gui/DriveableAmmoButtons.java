package com.flansmodultimate.client.gui;

import com.flansmodultimate.common.inventory.DriveableInventoryMenu;
import com.flansmodultimate.common.inventory.DriveableInventoryMenu.Page;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.function.IntConsumer;
import java.util.stream.IntStream;

/** The creative ammunition buttons of the driveable inventory: one loads the default rounds, the other opens {@link DriveableAmmoScreen}. */
public final class DriveableAmmoButtons
{
    private static final int BUTTON_TOP = 84;
    private static final int BUTTON_WIDTH = 48;
    private static final int BUTTON_HEIGHT = 12;

    private final DriveableInventoryMenu menu;
    private final IntConsumer menuButtonSender;
    private final Runnable chooser;
    private Button loadButton;
    private Button chooseButton;
    private Page shownPage = Page.MENU;
    private boolean hasChoices;

    /**
     * @param menuButtonSender
     *            sends a menu button id to the server
     * @param chooser
     *            opens the window with the supported rounds
     */
    public DriveableAmmoButtons(DriveableInventoryMenu menu, IntConsumer menuButtonSender, Runnable chooser)
    {
        this.menu = menu;
        this.menuButtonSender = menuButtonSender;
        this.chooser = chooser;
    }

    /** Creates the buttons for a panel at this position; the screen adds them as its widgets. */
    public List<Button> create(int left, int top)
    {
        loadButton = loadButton(left + 122, top + BUTTON_TOP,
            () -> menuButtonSender.accept(Screen.hasShiftDown() ? DriveableInventoryMenu.REPLACE_AMMO_BUTTON : DriveableInventoryMenu.LOAD_AMMO_BUTTON));
        chooseButton = Button.builder(Component.translatable("gui.flansmodultimate.driveable.pick_ammo"), ignored -> chooser.run()).bounds(left + 72, top + BUTTON_TOP, BUTTON_WIDTH, BUTTON_HEIGHT)
            .tooltip(Tooltip.create(Component.translatable("gui.flansmodultimate.driveable.pick_ammo.tooltip"))).build();
        return List.of(loadButton, chooseButton);
    }

    static Button loadButton(int x, int y, Runnable action)
    {
        return Button.builder(Component.translatable("gui.flansmodultimate.driveable.load_ammo"), ignored -> action.run()).bounds(x, y, BUTTON_WIDTH, BUTTON_HEIGHT)
            .tooltip(Tooltip.create(Component.translatable("gui.flansmodultimate.driveable.load_ammo.tooltip"))).build();
    }

    /** Follows the menu's page and the player's game mode. */
    public void refresh()
    {
        if (menu.getPage() != shownPage)
        {
            shownPage = menu.getPage();
            hasChoices = IntStream.range(0, menu.getWeaponSlotCount()).anyMatch(slot -> !menu.getAmmoChoices(slot).isEmpty());
        }
        Minecraft minecraft = Minecraft.getInstance();
        boolean allowed = minecraft.player != null && menu.canLoadAmmo(minecraft.player);
        loadButton.visible = allowed;
        chooseButton.visible = allowed && shownPage != Page.MENU;
        chooseButton.active = hasChoices;
    }

    public boolean isHovered()
    {
        return loadButton.isHovered() || chooseButton.isHovered();
    }
}
