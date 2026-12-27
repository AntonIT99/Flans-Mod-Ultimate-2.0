package com.flansmodultimate.client.gui;

import com.flansmodultimate.common.driveables.weapons.DriveableAmmoLoader;
import com.flansmodultimate.common.entity.Driveable;
import com.flansmodultimate.common.inventory.DriveableInventoryMenu;
import com.flansmodultimate.common.inventory.DriveableInventoryMenu.Page;
import com.flansmodultimate.common.types.DriveableType;
import com.flansmodultimate.common.types.GunType;
import com.flansmodultimate.common.types.ShootableType;
import com.flansmodultimate.network.PacketHandler;
import com.flansmodultimate.network.server.driveable.PacketLoadDriveableAmmo;
import com.flansmodultimate.util.ModUtils;
import lombok.Getter;
import org.jetbrains.annotations.Nullable;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.function.IntConsumer;

/**
 * The creative ammunition controls of the driveable inventory: a button that loads the default rounds, and a picker that
 * shows every supported round in place of the player's own slots.
 */
public final class DriveableAmmoPicker
{
    private static final int COLUMNS = 9;
    private static final int ROWS = 4;
    private static final int CELLS = COLUMNS * ROWS;
    private static final int CELL_SIZE = 18;
    private static final int GRID_LEFT = 8;
    private static final int GRID_TOP = 98;
    /** The last row sits on the hotbar slots, which are set apart from the rows above. */
    private static final int LAST_ROW_TOP = 156;
    private static final int BUTTON_TOP = 84;
    private static final int BUTTON_WIDTH = 48;
    private static final int BUTTON_HEIGHT = 12;
    private static final int GUN_ROWS = 3;
    private static final int GUN_ROW_TOP = 25;
    private static final int GUN_ROW_HEIGHT = 19;
    private static final int GUN_ROW_RIGHT = 108;
    private static final int HOVER_COLOR = 0x80FFFFFF;
    private static final int SELECTED_GUN_COLOR = 0x6030A030;

    private final DriveableInventoryMenu menu;
    private final IntConsumer menuButtonSender;
    private int left;
    private int top;
    private Button loadButton;
    private Button pickButton;
    @Getter
    private boolean open;
    private Page shownPage = Page.MENU;
    /** The chosen gun's index in the driveable's ammunition range. */
    @Getter
    private int gunSlot;
    private List<ShootableType> choices = List.of();
    private int choicePage;

    /**
     * @param menuButtonSender
     *            sends a menu button id to the server
     */
    public DriveableAmmoPicker(DriveableInventoryMenu menu, IntConsumer menuButtonSender)
    {
        this.menu = menu;
        this.menuButtonSender = menuButtonSender;
    }

    /** Creates the buttons for a panel at this position; the screen adds them as its widgets. */
    public List<Button> createButtons(int panelLeft, int panelTop)
    {
        left = panelLeft;
        top = panelTop;
        loadButton = loadButton(left + 122, top + BUTTON_TOP,
            () -> menuButtonSender.accept(Screen.hasShiftDown() ? DriveableInventoryMenu.REPLACE_AMMO_BUTTON : DriveableInventoryMenu.LOAD_AMMO_BUTTON));
        pickButton = Button.builder(Component.translatable("gui.flansmodultimate.driveable.pick_ammo"), ignored -> setOpen(!open)).bounds(left + 72, top + BUTTON_TOP, BUTTON_WIDTH, BUTTON_HEIGHT)
            .tooltip(Tooltip.create(Component.translatable("gui.flansmodultimate.driveable.pick_ammo.tooltip"))).build();
        return List.of(loadButton, pickButton);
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
            setOpen(false);
            selectFirstGun();
        }
        Minecraft minecraft = Minecraft.getInstance();
        boolean allowed = minecraft.player != null && menu.canLoadAmmo(minecraft.player);
        loadButton.visible = allowed;
        pickButton.visible = allowed && shownPage != Page.MENU;
        pickButton.active = !choices.isEmpty();
        if (open && !pickButton.visible)
            setOpen(false);
    }

    private void setOpen(boolean open)
    {
        this.open = open;
        choicePage = 0;
        menu.setPlayerSlotsHidden(open);
    }

    private void selectFirstGun()
    {
        int first = menu.getVisibleGunStart();
        selectGun(first);
        for (int slot = first + 1; shownPage == Page.GUNS && choices.isEmpty() && slot < first + menu.getVisibleGunCount(); slot++)
            selectGun(slot);
    }

    private void selectGun(int slot)
    {
        gunSlot = slot;
        choicePage = 0;
        choices = findChoices().stream().filter(round -> ModUtils.getItemStack(round).isPresent()).toList();
    }

    private List<ShootableType> findChoices()
    {
        Driveable driveable = menu.getDriveable();
        DriveableType type = driveable == null ? null : driveable.getConfigType();
        if (type == null)
            return List.of();
        return switch (shownPage)
        {
            case GUNS ->
            {
                GunType gunType = type.getGunTypeForAmmoSlot(gunSlot);
                yield gunType == null ? List.of() : DriveableAmmoLoader.gunChoices(type, gunType);
            }
            case BOMBS, MISSILES -> DriveableAmmoLoader.bankChoices(type, shownPage == Page.BOMBS);
            default -> List.of();
        };
    }

    public boolean isOverButton()
    {
        return loadButton.isHovered() || pickButton.isHovered();
    }

    /** What the panel shows instead of the inventory label while the picker is open. */
    public Component label()
    {
        MutableComponent label = Component.translatable("gui.flansmodultimate.driveable.ammo_choices");
        return pageCount() > 1 ? label.append(" " + (choicePage + 1) + "/" + pageCount()) : label;
    }

    private int pageCount()
    {
        return (choices.size() + CELLS - 1) / CELLS;
    }

    /** Drawn over the slot background and below the items, so that the row of the chosen gun stands out. */
    public void renderSelectedGun(GuiGraphics graphics)
    {
        int row = gunSlot - menu.getVisibleGunStart() - menu.getScrollRow();
        if (open && shownPage == Page.GUNS && row >= 0 && row < GUN_ROWS)
            graphics.fill(left + 9, top + GUN_ROW_TOP - 1 + row * GUN_ROW_HEIGHT, left + 159, top + GUN_ROW_TOP + 17 + row * GUN_ROW_HEIGHT, SELECTED_GUN_COLOR);
    }

    public void render(GuiGraphics graphics, int mouseX, int mouseY)
    {
        if (!open)
            return;
        int hovered = cellAt(mouseX, mouseY);
        for (int cell = 0; cell < CELLS && choicePage * CELLS + cell < choices.size(); cell++)
        {
            int x = left + GRID_LEFT + cell % COLUMNS * CELL_SIZE;
            int y = top + rowTop(cell / COLUMNS);
            if (cell == hovered)
                graphics.fill(x, y, x + 16, y + 16, HOVER_COLOR);
            graphics.renderItem(ModUtils.getItemStack(choices.get(choicePage * CELLS + cell)).orElse(ItemStack.EMPTY), x, y);
        }
    }

    /** The round under the mouse, or null. */
    @Nullable
    public ShootableType roundAt(double mouseX, double mouseY)
    {
        int cell = open ? cellAt(mouseX, mouseY) : -1;
        int index = choicePage * CELLS + cell;
        return cell >= 0 && index < choices.size() ? choices.get(index) : null;
    }

    private int cellAt(double mouseX, double mouseY)
    {
        int x = Mth.floor(mouseX) - left - GRID_LEFT;
        if (x < 0 || x >= COLUMNS * CELL_SIZE)
            return -1;
        for (int row = 0; row < ROWS; row++)
        {
            int y = Mth.floor(mouseY) - top - rowTop(row);
            if (y >= 0 && y < CELL_SIZE)
                return row * COLUMNS + x / CELL_SIZE;
        }
        return -1;
    }

    private static int rowTop(int row)
    {
        return row == ROWS - 1 ? LAST_ROW_TOP : GRID_TOP + row * CELL_SIZE;
    }

    public boolean mouseClicked(double mouseX, double mouseY, int button)
    {
        if (!open || button != 0)
            return false;
        ShootableType round = roundAt(mouseX, mouseY);
        if (round != null)
        {
            ModUtils.getItemStack(round).ifPresent(stack -> PacketHandler
                .sendToServer(new PacketLoadDriveableAmmo(menu.containerId, BuiltInRegistries.ITEM.getKey(stack.getItem()), gunSlot, Screen.hasShiftDown())));
            playClick();
            return true;
        }
        return clickGunRow(Mth.floor(mouseX) - left, Mth.floor(mouseY) - top - GUN_ROW_TOP);
    }

    /** The gun's icon and name choose the gun; its ammunition slot between them keeps working as a slot. */
    private boolean clickGunRow(int x, int y)
    {
        boolean overGun = x >= 10 && x < 27 || x >= 53 && x < GUN_ROW_RIGHT;
        if (shownPage != Page.GUNS || !overGun || y < 0 || y >= GUN_ROWS * GUN_ROW_HEIGHT)
            return false;
        int index = menu.getScrollRow() + y / GUN_ROW_HEIGHT;
        if (index >= menu.getVisibleGunCount())
            return false;
        selectGun(menu.getVisibleGunStart() + index);
        playClick();
        return true;
    }

    private static void playClick()
    {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1F));
    }

    public boolean mouseScrolled(double mouseX, double mouseY, double scroll)
    {
        if (cellAt(mouseX, mouseY) < 0 || !open)
            return false;
        choicePage = Mth.clamp(choicePage + (scroll < 0D ? 1 : -1), 0, Math.max(0, pageCount() - 1));
        return true;
    }
}
