package com.flansmodultimate.client.gui;

import com.flansmodultimate.common.driveables.weapons.CarriedAmmoLoader;
import com.flansmodultimate.common.inventory.DriveableInventoryMenu;
import com.flansmodultimate.common.inventory.DriveableInventoryMenu.Page;
import com.flansmodultimate.common.types.GunType;
import com.flansmodultimate.common.types.ShootableType;
import com.flansmodultimate.network.PacketHandler;
import com.flansmodultimate.network.server.driveable.PacketLoadDriveableAmmo;
import com.flansmodultimate.platform.client.ClientPlatform;
import com.flansmodultimate.platform.client.ScrollableScreen;
import com.flansmodultimate.util.ModUtils;
import org.jetbrains.annotations.NotNull;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.function.IntConsumer;
import java.util.stream.IntStream;

/**
 * Lists every round the weapons on the open page of a driveable inventory support, below the slots they go into. The
 * inventory's menu stays open underneath, so the slots show what the server put there.
 *
 * <p>
 * Creative players load any round. Others load the ones they carry, the rest being greyed out; whoever may use /give can
 * switch to having the rounds made instead.
 * </p>
 */
public final class DriveableAmmoScreen extends ScrollableScreen
{
    private static final int MARGIN = 8;
    private static final int MAX_WIDTH = 400;
    private static final int MIN_COLUMN_WIDTH = 130;
    private static final int SCROLLBAR_WIDTH = 6;
    private static final int SLOTS_TOP = 20;
    private static final int SLOT_SIZE = 18;
    private static final int SLOT_ROW_HEIGHT = 19;
    private static final int LIST_LABEL_HEIGHT = 14;
    private static final int ROUND_HEIGHT = 20;
    private static final int FOOTER_HEIGHT = 28;
    private static final int PANEL_COLOR = 0xFFC6C6C6;
    private static final int LIGHT_EDGE_COLOR = 0xFFFFFFFF;
    private static final int DARK_EDGE_COLOR = 0xFF555555;
    private static final int SLOT_COLOR = 0xFF8B8B8B;
    private static final int HOVER_COLOR = 0x60FFFFFF;
    private static final int SELECTED_COLOR = 0xFF30A030;
    private static final int LABEL_COLOR = 0x404040;
    private static final int ROUND_NAME_COLOR = 0xFFFFFF;
    private static final int MISSING_NAME_COLOR = 0xB0B0B0;
    private static final int MISSING_COLOR = 0xA08B8B8B;
    private static final int GIVE_COLOR = 0xFFB04800;
    private static final String KEY = "gui.flansmodultimate.driveable.pick_ammo.";

    /** Where the rounds come from. */
    private enum Source
    {
        CREATIVE, INVENTORY, GIVE
    }

    /** What only the inventory screen knows about the weapons. Slots count from the first one of the open page. */
    public interface WeaponDetails
    {
        String gunName(int slot);

        /** The round's name with the hints, or its stats in this weapon while Shift is held. */
        List<Component> roundTooltip(ShootableType round, int slot, List<Component> hints);

        /** Turns the pages of a long tooltip, if one is shown. */
        boolean scrollTooltip(double scroll);
    }

    private record Round(ShootableType type, ItemStack stack, Component name)
    {}

    private final Screen parent;
    private final DriveableInventoryMenu menu;
    private final IntConsumer menuButtonSender;
    private final WeaponDetails details;
    private int left;
    private int top;
    private int panelWidth;
    private int panelHeight;
    private int listTop;
    private int columns;
    private int visibleRows;
    private Button previousSlots;
    private Button nextSlots;
    private Button sourceButton;
    private Source source = Source.INVENTORY;
    /** The slot the next round goes into. */
    private int selectedSlot = -1;
    private List<Round> rounds = List.of();
    private int firstRow;
    private boolean draggingScrollbar;

    public DriveableAmmoScreen(Screen parent, Component title, DriveableInventoryMenu menu, IntConsumer menuButtonSender, WeaponDetails details)
    {
        super(title);
        this.parent = parent;
        this.menu = menu;
        this.menuButtonSender = menuButtonSender;
        this.details = details;
    }

    @Override
    protected void init()
    {
        updateSource(source);
        if (selectedSlot < 0)
            selectFirstSlot();
        panelWidth = Math.min(MAX_WIDTH, width - 2 * MARGIN);
        columns = Math.max(1, listWidth() / MIN_COLUMN_WIDTH);
        int slotCount = menu.getWeaponSlotCount();
        int slotRows = Math.min(DriveableInventoryMenu.VISIBLE_ROWS, Mth.positiveCeilDiv(slotCount, menu.getSlotsPerRow()));
        int listOffset = SLOTS_TOP + slotRows * SLOT_ROW_HEIGHT + LIST_LABEL_HEIGHT;
        // The guns of a page take different rounds; the longest list sets the height, so choosing a gun does not resize the window.
        int mostRounds = IntStream.range(0, menu.getPage() == Page.GUNS ? slotCount : 1).map(slot -> menu.getAmmoChoices(slot).size()).max().orElse(0);
        int fittingRows = Math.max(1, (height - 2 * MARGIN - listOffset - FOOTER_HEIGHT) / ROUND_HEIGHT);
        visibleRows = Mth.clamp(Mth.positiveCeilDiv(mostRounds, columns), 1, fittingRows);
        panelHeight = listOffset + visibleRows * ROUND_HEIGHT + FOOTER_HEIGHT;
        left = (width - panelWidth) / 2;
        top = (height - panelHeight) / 2;
        listTop = top + listOffset;
        firstRow = Mth.clamp(firstRow, 0, maxFirstRow());

        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, ignored -> onClose()).bounds(left + panelWidth - MARGIN - 80, top + panelHeight - 24, 80, 18).build());
        previousSlots = addRenderableWidget(Button.builder(Component.literal("<"), ignored -> scrollSlots(-1)).bounds(left + panelWidth - MARGIN - 30, top + 4, 14, 14).build());
        nextSlots = addRenderableWidget(Button.builder(Component.literal(">"), ignored -> scrollSlots(1)).bounds(left + panelWidth - MARGIN - 14, top + 4, 14, 14).build());
        sourceButton = addRenderableWidget(Button.builder(sourceName(), ignored ->
        {
            updateSource(source == Source.GIVE ? Source.INVENTORY : Source.GIVE);
            refreshRounds();
            refreshSourceButton();
        }).bounds(left + MARGIN, top + panelHeight - 24, 130, 18).tooltip(Tooltip.create(Component.translatable(KEY + "source.tooltip"))).build());
        refreshSourceButton();
        refreshSlotButtons();
    }

    /** Takes the source over as far as the player's game mode and permissions allow it. */
    private void updateSource(Source wanted)
    {
        if (minecraft == null || minecraft.player == null)
            return;
        if (menu.canLoadAmmo(minecraft.player))
            source = Source.CREATIVE;
        else
            source = wanted == Source.GIVE && mayGive() ? Source.GIVE : Source.INVENTORY;
    }

    /** The server only tells a client about the commands its player may use. */
    private boolean mayGive()
    {
        return minecraft != null && minecraft.player != null && minecraft.player.connection.getCommands().getRoot().getChild(DriveableInventoryMenu.GIVE_COMMAND) != null;
    }

    private Component sourceName()
    {
        return source == Source.GIVE ? Component.translatable(KEY + "source.give").withStyle(ChatFormatting.GOLD) : Component.translatable(KEY + "source.inventory");
    }

    private void refreshSourceButton()
    {
        sourceButton.visible = source != Source.CREATIVE && mayGive();
        sourceButton.setMessage(sourceName());
    }

    private int listWidth()
    {
        return panelWidth - 2 * MARGIN - SCROLLBAR_WIDTH - 2;
    }

    private void selectFirstSlot()
    {
        List<ItemStack> stacks = menu.getVisibleWeaponStacks();
        int first = menu.getFirstVisibleSlot();
        List<Integer> usable = IntStream.range(0, stacks.size()).filter(index -> !menu.getAmmoChoices(first + index).isEmpty()).boxed().toList();
        int index = usable.stream().filter(candidate -> stacks.get(candidate).isEmpty()).findFirst().or(() -> usable.stream().findFirst()).orElse(0);
        selectSlot(first + index);
    }

    private void selectSlot(int slot)
    {
        boolean sameRounds = selectedSlot >= 0 && gunAt(slot) == gunAt(selectedSlot);
        selectedSlot = slot;
        if (!sameRounds)
            refreshRounds();
    }

    /** Lists the rounds for the selected slot, those the player carries first if they are loaded from there. */
    private void refreshRounds()
    {
        List<Round> supported = new ArrayList<>();
        for (ShootableType type : menu.getAmmoChoices(selectedSlot))
            ModUtils.getItemStack(type).ifPresent(stack -> supported.add(new Round(type, stack, ModUtils.getDisplayName(type))));
        if (source == Source.INVENTORY)
            supported.sort(Comparator.comparing(round -> carriedCount(round) == 0));
        rounds = supported;
        firstRow = 0;
    }

    private int carriedCount(Round round)
    {
        return minecraft == null || minecraft.player == null ? 0 : CarriedAmmoLoader.count(minecraft.player.getInventory(), round.stack().getItem());
    }

    private boolean isAvailable(Round round)
    {
        return source != Source.INVENTORY || !menu.rearmingInFlight() && carriedCount(round) > 0;
    }

    /** The gun the slot feeds, or null on the pages whose slots all take the same rounds. */
    private GunType gunAt(int slot)
    {
        return menu.getPage() == Page.GUNS ? menu.getGunType(slot) : null;
    }

    private void load(Round round)
    {
        if (!isAvailable(round))
            return;
        boolean wholePage = hasShiftDown();
        PacketHandler.sendToServer(new PacketLoadDriveableAmmo(menu.containerId, BuiltInRegistries.ITEM.getKey(round.stack().getItem()), selectedSlot, wholePage, source == Source.GIVE));
        playClick();
        if (!wholePage && menu.getPage() != Page.GUNS)
            selectNextEmptySlot();
    }

    /** Moves on once the selected slot was filled. A slot that already held a round stays selected, so another round can replace it. */
    private void selectNextEmptySlot()
    {
        List<ItemStack> stacks = menu.getVisibleWeaponStacks();
        int first = menu.getFirstVisibleSlot();
        int current = selectedSlot - first;
        if (current < 0 || current >= stacks.size() || !stacks.get(current).isEmpty())
            return;
        IntStream.range(1, stacks.size()).map(step -> (current + step) % stacks.size()).filter(index -> stacks.get(index).isEmpty()).findFirst().ifPresent(index -> selectSlot(first + index));
    }

    private void scrollSlots(int direction)
    {
        menuButtonSender.accept(direction > 0 ? DriveableInventoryMenu.SCROLL_DOWN_BUTTON : DriveableInventoryMenu.SCROLL_UP_BUTTON);
        refreshSlotButtons();
    }

    private void refreshSlotButtons()
    {
        boolean scrollable = menu.getMaxScrollRow() > 0;
        previousSlots.visible = scrollable;
        nextSlots.visible = scrollable;
        previousSlots.active = menu.getScrollRow() > 0;
        nextSlots.active = menu.getScrollRow() < menu.getMaxScrollRow();
    }

    @Override
    public void tick()
    {
        if (minecraft == null || minecraft.player == null)
            return;
        if (minecraft.player.containerMenu != menu)
            minecraft.setScreen(null);
        else if (!minecraft.player.isAlive() || minecraft.player.isRemoved())
            minecraft.player.closeContainer();
        else if (!menu.canChooseAmmo())
            onClose();
        else
        {
            Source previous = source;
            updateSource(source);
            if (source != previous)
                refreshRounds();
            refreshSourceButton();
        }
    }

    @Override
    public void render(@NotNull GuiGraphics graphics, int mouseX, int mouseY, float partialTick)
    {
        ClientPlatform.renderBackground(this, graphics, mouseX, mouseY, partialTick);
        graphics.fill(left - 1, top - 1, left + panelWidth + 1, top + panelHeight + 1, 0xFF000000);
        graphics.fill(left, top, left + panelWidth, top + panelHeight, DARK_EDGE_COLOR);
        graphics.fill(left, top, left + panelWidth - 2, top + panelHeight - 2, LIGHT_EDGE_COLOR);
        graphics.fill(left + 2, top + 2, left + panelWidth - 2, top + panelHeight - 2, PANEL_COLOR);
        int titleWidth = panelWidth - 2 * MARGIN - (menu.getMaxScrollRow() > 0 ? 34 : 0);
        graphics.drawString(font, fit(title, titleWidth), left + MARGIN, top + 7, LABEL_COLOR, false);
        renderSlots(graphics, mouseX, mouseY);
        Component label = Component.translatable("gui.flansmodultimate.driveable.ammo_choices").append(" (" + rounds.size() + ")");
        graphics.drawString(font, label, left + MARGIN, listTop - 11, LABEL_COLOR, false);
        renderSourceNote(graphics, font.width(label) + 8);
        renderRounds(graphics, mouseX, mouseY);
        super.render(graphics, mouseX, mouseY, partialTick);
        renderHoveredTooltip(graphics, mouseX, mouseY);
    }

    /** Says at the right of the list's label whether loading costs anything, and frames the list while rounds are given. */
    private void renderSourceNote(GuiGraphics graphics, int labelWidth)
    {
        if (source == Source.CREATIVE)
            return;
        boolean give = source == Source.GIVE;
        String note = fit(Component.translatable(KEY + (give ? "note.give" : "note.inventory")), panelWidth - 2 * MARGIN - labelWidth);
        graphics.drawString(font, note, left + panelWidth - MARGIN - font.width(note), listTop - 11, give ? GIVE_COLOR : LABEL_COLOR, false);
        if (give)
            graphics.renderOutline(left + MARGIN - 2, listTop - 2, panelWidth - 2 * MARGIN + 4, visibleRows * ROUND_HEIGHT + 3, GIVE_COLOR);
    }

    private void renderSlots(GuiGraphics graphics, int mouseX, int mouseY)
    {
        List<ItemStack> stacks = menu.getVisibleWeaponStacks();
        boolean guns = menu.getPage() == Page.GUNS;
        int hovered = visibleSlotAt(mouseX, mouseY);
        for (int index = 0; index < stacks.size(); index++)
        {
            int slot = menu.getFirstVisibleSlot() + index;
            int x = left + MARGIN + (guns ? SLOT_SIZE : index % menu.getSlotsPerRow() * SLOT_SIZE);
            int y = top + SLOTS_TOP + index / menu.getSlotsPerRow() * SLOT_ROW_HEIGHT;
            boolean selected = slot == selectedSlot;
            graphics.fill(x, y, x + SLOT_SIZE, y + SLOT_SIZE, selected ? SELECTED_COLOR : DARK_EDGE_COLOR);
            graphics.fill(x + 1, y + 1, x + SLOT_SIZE - 1, y + SLOT_SIZE - 1, SLOT_COLOR);
            graphics.renderItem(stacks.get(index), x + 1, y + 1);
            graphics.renderItemDecorations(font, stacks.get(index), x + 1, y + 1);
            if (guns)
            {
                GunType gun = menu.getGunType(slot);
                if (gun != null)
                    graphics.renderItem(ModUtils.getItemStack(gun).orElse(ItemStack.EMPTY), x - SLOT_SIZE, y + 1);
                graphics.drawString(font, fit(Component.literal(details.gunName(slot)), panelWidth - 2 * MARGIN - 2 * SLOT_SIZE - 4), x + SLOT_SIZE + 4, y + 5, selected ? SELECTED_COLOR : LABEL_COLOR, false);
            }
            else if (index == hovered)
                graphics.fill(x + 1, y + 1, x + SLOT_SIZE - 1, y + SLOT_SIZE - 1, HOVER_COLOR);
        }
    }

    private void renderRounds(GuiGraphics graphics, int mouseX, int mouseY)
    {
        int columnWidth = listWidth() / columns;
        int hovered = roundIndexAt(mouseX, mouseY);
        for (int cell = 0; cell < visibleRows * columns; cell++)
        {
            int index = firstRow * columns + cell;
            if (index >= rounds.size())
                break;
            renderRound(graphics, rounds.get(index), left + MARGIN + cell % columns * columnWidth, listTop + cell / columns * ROUND_HEIGHT, columnWidth, index == hovered);
        }
        if (maxFirstRow() > 0)
        {
            int x = scrollbarLeft();
            int trackHeight = visibleRows * ROUND_HEIGHT - 1;
            int thumbHeight = thumbHeight();
            int thumbTop = listTop + (trackHeight - thumbHeight) * firstRow / maxFirstRow();
            graphics.fill(x, listTop, x + SCROLLBAR_WIDTH, listTop + trackHeight, SLOT_COLOR);
            graphics.fill(x, thumbTop, x + SCROLLBAR_WIDTH, thumbTop + thumbHeight, DARK_EDGE_COLOR);
        }
    }

    private void renderRound(GuiGraphics graphics, Round round, int x, int y, int columnWidth, boolean hovered)
    {
        int right = x + columnWidth - 2;
        int bottom = y + ROUND_HEIGHT - 1;
        boolean available = isAvailable(round);
        graphics.fill(x, y, right, bottom, SLOT_COLOR);
        if (hovered && available)
            graphics.fill(x, y, right, bottom, HOVER_COLOR);
        graphics.renderItem(round.stack(), x + 2, y + 1);
        if (!available)
            graphics.fill(RenderType.guiOverlay(), x, y, right, bottom, MISSING_COLOR);
        int color = available ? ROUND_NAME_COLOR : MISSING_NAME_COLOR;
        int nameWidth = columnWidth - 26;
        int carried = source == Source.INVENTORY ? carriedCount(round) : 0;
        if (carried > 0)
        {
            String count = "x" + carried;
            graphics.drawString(font, count, right - 3 - font.width(count), y + 6, color);
            nameWidth -= font.width(count) + 4;
        }
        graphics.drawString(font, fit(round.name(), nameWidth), x + 21, y + 6, color);
    }

    private void renderHoveredTooltip(GuiGraphics graphics, int mouseX, int mouseY)
    {
        int roundIndex = roundIndexAt(mouseX, mouseY);
        if (roundIndex >= 0)
        {
            graphics.renderTooltip(font, details.roundTooltip(rounds.get(roundIndex).type(), selectedSlot, hints(rounds.get(roundIndex))), Optional.empty(), mouseX, mouseY);
            return;
        }
        int slot = visibleSlotAt(mouseX, mouseY);
        if (slot < 0)
            return;
        List<Component> lines = new ArrayList<>();
        ItemStack stack = menu.getVisibleWeaponStacks().get(slot);
        if (!stack.isEmpty())
            lines.add(stack.getHoverName());
        lines.add(Component.translatable("gui.flansmodultimate.driveable.pick_ammo.select_hint").withStyle(ChatFormatting.GRAY));
        graphics.renderTooltip(font, lines, Optional.empty(), mouseX, mouseY);
    }

    /** What a click on the round does, or why it does nothing. */
    private List<Component> hints(Round round)
    {
        if (source == Source.INVENTORY && menu.rearmingInFlight())
            return List.of(Component.translatable(KEY + "in_flight").withStyle(ChatFormatting.RED));
        if (!isAvailable(round))
            return List.of(Component.translatable(KEY + "not_carried").withStyle(ChatFormatting.RED));
        List<Component> hints = new ArrayList<>();
        if (source == Source.GIVE)
            hints.add(Component.translatable(KEY + "note.give").withStyle(ChatFormatting.GOLD));
        hints.add(Component.translatable(KEY + (menu.getPage() == Page.GUNS ? "gun_hint" : "slot_hint")).withStyle(ChatFormatting.GRAY));
        hints.add(Component.translatable(KEY + "fill_hint").withStyle(ChatFormatting.GRAY));
        return hints;
    }

    private String fit(Component text, int maxWidth)
    {
        String full = text.getString();
        return font.width(full) <= maxWidth ? full : font.plainSubstrByWidth(full, maxWidth - font.width("...")) + "...";
    }

    /** The weapon slot under the mouse, counted from the first visible one, or -1. A gun's whole row belongs to its slot. */
    private int visibleSlotAt(double mouseX, double mouseY)
    {
        int x = Mth.floor(mouseX) - left - MARGIN;
        int y = Mth.floor(mouseY) - top - SLOTS_TOP;
        int perRow = menu.getSlotsPerRow();
        int rowWidth = menu.getPage() == Page.GUNS ? panelWidth - 2 * MARGIN : perRow * SLOT_SIZE;
        if (x < 0 || x >= rowWidth || y < 0)
            return -1;
        int index = y / SLOT_ROW_HEIGHT * perRow + (perRow == 1 ? 0 : x / SLOT_SIZE);
        return index < menu.getVisibleWeaponStacks().size() ? index : -1;
    }

    private int roundIndexAt(double mouseX, double mouseY)
    {
        int columnWidth = listWidth() / columns;
        int x = Mth.floor(mouseX) - left - MARGIN;
        int y = Mth.floor(mouseY) - listTop;
        if (x < 0 || x >= columns * columnWidth || y < 0 || y >= visibleRows * ROUND_HEIGHT)
            return -1;
        int index = (firstRow + y / ROUND_HEIGHT) * columns + x / columnWidth;
        return index < rounds.size() ? index : -1;
    }

    private int maxFirstRow()
    {
        return Math.max(0, Mth.positiveCeilDiv(rounds.size(), columns) - visibleRows);
    }

    private int scrollbarLeft()
    {
        return left + panelWidth - MARGIN - SCROLLBAR_WIDTH;
    }

    private int thumbHeight()
    {
        int trackHeight = visibleRows * ROUND_HEIGHT - 1;
        return Math.max(8, trackHeight * visibleRows / (maxFirstRow() + visibleRows));
    }

    private void dragScrollbar(double mouseY)
    {
        int thumbHeight = thumbHeight();
        double range = Math.max(1, visibleRows * ROUND_HEIGHT - 1 - thumbHeight);
        firstRow = Mth.clamp((int) Math.round((mouseY - listTop - thumbHeight / 2D) / range * maxFirstRow()), 0, maxFirstRow());
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button)
    {
        if (super.mouseClicked(mouseX, mouseY, button))
        {
            // Without this, a clicked arrow keeps the frame that marks the keyboard focus.
            setFocused(null);
            return true;
        }
        if (button != 0)
            return false;
        int round = roundIndexAt(mouseX, mouseY);
        if (round >= 0)
        {
            load(rounds.get(round));
            return true;
        }
        int slot = visibleSlotAt(mouseX, mouseY);
        if (slot >= 0)
        {
            selectSlot(menu.getFirstVisibleSlot() + slot);
            playClick();
            return true;
        }
        if (maxFirstRow() > 0 && mouseX >= scrollbarLeft() && mouseX < scrollbarLeft() + SCROLLBAR_WIDTH && mouseY >= listTop && mouseY < listTop + visibleRows * ROUND_HEIGHT)
        {
            draggingScrollbar = true;
            dragScrollbar(mouseY);
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY)
    {
        if (!draggingScrollbar)
            return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
        dragScrollbar(mouseY);
        return true;
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button)
    {
        draggingScrollbar = false;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    protected boolean onScroll(double mouseX, double mouseY, double scroll)
    {
        if (roundIndexAt(mouseX, mouseY) >= 0 && details.scrollTooltip(scroll))
            return true;
        int direction = scroll < 0D ? 1 : -1;
        if (mouseY < listTop)
        {
            scrollSlots(direction);
            return true;
        }
        int previousRow = firstRow;
        firstRow = Mth.clamp(firstRow + direction, 0, maxFirstRow());
        return firstRow != previousRow;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers)
    {
        if (super.keyPressed(keyCode, scanCode, modifiers))
            return true;
        if (minecraft == null || !minecraft.options.keyInventory.matches(keyCode, scanCode))
            return false;
        onClose();
        return true;
    }

    private void playClick()
    {
        if (minecraft != null)
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1F));
    }

    @Override
    public void onClose()
    {
        if (minecraft != null)
            minecraft.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen()
    {
        return false;
    }
}
