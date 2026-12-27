package com.flansmodultimate.client.gui;

import com.flansmodultimate.FlansMod;
import com.flansmodultimate.common.cartridge.CartridgeBench;
import com.flansmodultimate.common.cartridge.CartridgeConversion;
import com.flansmodultimate.common.cartridge.EnumCartridge;
import com.flansmodultimate.common.eras.EraEnforcement;
import com.flansmodultimate.common.inventory.AmmoBenchMenu;
import com.flansmodultimate.common.item.BulletItem;
import com.flansmodultimate.common.item.GunItem;
import com.flansmodultimate.common.types.BulletType;
import com.flansmodultimate.common.types.EnumType;
import com.flansmodultimate.common.types.GunType;
import com.flansmodultimate.common.types.ShootableType;
import com.flansmodultimate.network.PacketHandler;
import com.flansmodultimate.network.server.PacketAmmoBench;
import com.flansmodultimate.platform.client.ClientPlatform;
import com.flansmodultimate.util.InventoryHelper;
import com.mojang.blaze3d.platform.InputConstants;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * The ammo bench: a grid of the magazines that can be filled, or of the cartridges that can be made, above the slot whose
 * magazine is unloaded or topped up.
 */
public class AmmoBenchScreen extends AbstractContainerScreen<AmmoBenchMenu>
{
    /** One thing the grid offers; {@code ammo} is null for a cartridge to be made. */
    private record Offer(ItemStack stack, EnumCartridge cartridge, @Nullable BulletType ammo)
    {}

    /** What the shown list depends on, compared each tick so that it is only rebuilt when that changes. */
    private record Shown(boolean cartridges, String query, Set<EnumCartridge> calibers, Set<GunType> guns)
    {}

    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(FlansMod.FLANSMOD_ID, "textures/gui/ammo_bench.png");
    private static final String KEY = "gui.flansmodultimate.ammo_bench.";
    private static final int COLUMNS = 9;
    private static final int ROWS = 4;
    private static final int CELL = 18;
    private static final int GRID_X = 9;
    private static final int GRID_Y = 37;
    private static final int SCROLL_X = 175;
    private static final int SCROLL_HEIGHT = ROWS * CELL - 2;
    private static final int THUMB_WIDTH = 12;
    private static final int THUMB_HEIGHT = 15;
    private static final int THUMB_U = 200;
    private static final int INFO_X = 31;
    private static final int INFO_WIDTH = 98;
    private static final int INFO_Y = 112;
    private static final int TOOLTIP_WIDTH = 170;
    private static final int SELECTED_COLOR = 0xFFFFC94A;
    private static final int EMPTY_LIST_COLOR = 0xFF4C4C4C;
    private static final int TEXT_COLOR = 0x404040;
    private static final int HOVER_COLOR = 0x80FFFFFF;
    private static final int UNAVAILABLE_COLOR = 0xA08B8B8B;

    private final Player player;
    private Button magazinesTab;
    private Button cartridgesTab;
    private Button unloadButton;
    private Button fillButton;
    private EditBox searchBox;
    /** The explanation each button shows now, since setting an equal tooltip again would only restart it. */
    private final Map<AbstractWidget, Component> explanations = new HashMap<>();
    private boolean showCartridges;
    private boolean draggingThumb;
    private int scrollRow;
    @Nullable
    private Shown shown;
    private List<Offer> offers = List.of();
    /** The convertible ammunition of the guns the player carries, and the cartridges it is filled with. */
    private final Set<ShootableType> fittingAmmo = new HashSet<>();
    private final Set<EnumCartridge> fittingCartridges = EnumSet.noneOf(EnumCartridge.class);
    /** Every convertible ammunition, read once per opening. */
    private List<Offer> allMagazines = List.of();

    public AmmoBenchScreen(AmmoBenchMenu menu, Inventory inventory, Component title)
    {
        super(menu, inventory, title);
        player = inventory.player;
        imageWidth = 195;
        imageHeight = 232;
        titleLabelX = 9;
        inventoryLabelX = 9;
        inventoryLabelY = AmmoBenchMenu.INVENTORY_Y - 11;
    }

    @Override
    protected void init()
    {
        super.init();
        if (allMagazines.isEmpty())
            allMagazines = findMagazines();
        String query = searchBox == null ? "" : searchBox.getValue();

        magazinesTab = addRenderableWidget(Button.builder(text("magazines"), button -> showTab(false)).bounds(leftPos + 8, topPos + 17, 58, 16).build());
        cartridgesTab = addRenderableWidget(Button.builder(text("cartridges"), button -> showTab(true)).bounds(leftPos + 68, topPos + 17, 58, 16).build());
        addRenderableWidget(Button.builder(Component.literal("?"), button -> {}).bounds(leftPos + 174, topPos + 4, 13, 12).tooltip(Tooltip.create(text("help"))).build());
        searchBox = new EditBox(font, leftPos + 129, topPos + 18, 57, 14, text("search"));
        searchBox.setHint(text("search"));
        searchBox.setValue(query);
        searchBox.setTooltip(Tooltip.create(text("search.tooltip")));
        addRenderableWidget(searchBox);
        magazinesTab.setTooltip(Tooltip.create(text("magazines.tooltip")));
        cartridgesTab.setTooltip(Tooltip.create(text("cartridges.tooltip", CartridgeBench.materials().get(0).getHoverName(), CartridgeBench.materials().get(1).getHoverName(),
            CartridgeBench.materials().get(2).getHoverName())));
        explanations.clear();
        unloadButton = addRenderableWidget(Button.builder(text("unload"), button -> PacketHandler.sendToServer(PacketAmmoBench.unload(menu.containerId, Screen.hasShiftDown())))
            .bounds(leftPos + 131, topPos + 110, 56, 13).build());
        fillButton = addRenderableWidget(Button.builder(text("fill"), button -> PacketHandler.sendToServer(PacketAmmoBench.fill(menu.containerId)))
            .bounds(leftPos + 131, topPos + 124, 56, 13).build());
        shown = null;
        refresh();
    }

    private static Component text(String key, Object... arguments)
    {
        return Component.translatable(KEY + key, arguments);
    }

    private static List<Offer> findMagazines()
    {
        List<Offer> found = new ArrayList<>();
        FlansMod.getItems(EnumType.BULLET).forEach(entry ->
        {
            if (entry.get() instanceof BulletItem item && item.getConfigType().getCartridge() != null)
                found.add(new Offer(new ItemStack(item), item.getConfigType().getCartridge(), item.getConfigType()));
        });
        found.sort(Comparator.comparing(Offer::cartridge).thenComparing(offer -> offer.stack().getHoverName().getString(), String.CASE_INSENSITIVE_ORDER));
        return found;
    }

    private void showTab(boolean cartridges)
    {
        showCartridges = cartridges;
        refresh();
    }

    @Override
    protected void containerTick()
    {
        super.containerTick();
        ClientPlatform.tick(searchBox);
        refresh();
    }

    private void refresh()
    {
        ItemStack work = menu.getWorkStack();
        unloadButton.active = CartridgeBench.unloading(player, work, true).cartridges(1) > 0;
        fillButton.active = CartridgeBench.filling(player, work) > 0;
        explain(unloadButton, explainUnloading(work));
        explain(fillButton, explainFilling(work));

        Shown wanted = new Shown(showCartridges, searchBox.getValue().trim().toLowerCase(Locale.ROOT), calibers(work), carriedGuns());
        if (wanted.equals(shown))
            return;
        boolean sameList = shown != null && shown.cartridges() == wanted.cartridges() && shown.query().equals(wanted.query());
        shown = wanted;
        fittingAmmo.clear();
        fittingCartridges.clear();
        wanted.guns().forEach(gun -> fittingAmmo.addAll(gun.getAmmoTypes()));
        fittingAmmo.forEach(ammo ->
        {
            if (ammo instanceof BulletType bullet && bullet.getCartridge() != null)
                fittingCartridges.add(bullet.getCartridge());
        });
        List<Offer> source = showCartridges ? Arrays.stream(EnumCartridge.values()).map(cartridge -> new Offer(CartridgeBench.stackOf(cartridge), cartridge, null)).toList() : allMagazines;
        offers = source.stream().filter(offer -> wanted.calibers().contains(offer.cartridge()) && matches(offer, wanted.query()))
            .filter(offer -> offer.ammo() == null || EraEnforcement.permits(player, offer.ammo())).sorted(Comparator.comparing(offer -> !fits(offer))).toList();
        scrollRow = sameList ? Mth.clamp(scrollRow, 0, maxScrollRow()) : 0;
    }

    private void explain(AbstractWidget widget, Component explanation)
    {
        if (!explanation.equals(explanations.put(widget, explanation)))
            widget.setTooltip(Tooltip.create(explanation));
    }

    /** What the button would do now, or why it does nothing. */
    private Component explainUnloading(ItemStack work)
    {
        BulletType type = CartridgeConversion.convertibleType(work);
        if (type == null)
            return text("unload.insert");
        int each = CartridgeConversion.roundsEach(work, type);
        if (each <= 0)
            return text("unload.empty");
        int one = CartridgeBench.unloading(player, work, false).cartridges(each);
        int all = CartridgeBench.unloading(player, work, true).cartridges(each);
        if (all <= 0)
            return text("unload.no_room");
        return work.getCount() > 1 ? text("unload.stack", one, all) : text("unload.one", one);
    }

    private Component explainFilling(ItemStack work)
    {
        BulletType type = CartridgeConversion.convertibleType(work);
        if (type == null)
            return text("fill.insert");
        if (CartridgeConversion.roundsEach(work, type) >= CartridgeConversion.cartridgesPerItem(type))
            return text("fill.full");
        int added = CartridgeBench.filling(player, work);
        if (added <= 0)
            return text("fill.missing", CartridgeBench.stackOf(type.getCartridge()).getHoverName(), work.getCount());
        return work.getCount() > 1 ? text("fill.stack", added, added * work.getCount()) : text("fill.one", added);
    }

    /** The bench's slot chooses one caliber; when it is empty, the player's cartridges do. */
    private Set<EnumCartridge> calibers(ItemStack work)
    {
        if (showCartridges)
            return EnumSet.allOf(EnumCartridge.class);
        EnumCartridge chosen = CartridgeConversion.cartridgeOf(work);
        if (chosen != null)
            return EnumSet.of(chosen);
        if (player.getAbilities().instabuild)
            return EnumSet.allOf(EnumCartridge.class);
        Set<EnumCartridge> carried = EnumSet.noneOf(EnumCartridge.class);
        for (EnumCartridge cartridge : EnumCartridge.values())
            if (CartridgeBench.available(player, work, cartridge) > 0)
                carried.add(cartridge);
        return carried;
    }

    private Set<GunType> carriedGuns()
    {
        Set<GunType> guns = new HashSet<>();
        Inventory inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++)
            if (inventory.getItem(slot).getItem() instanceof GunItem gun)
                guns.add(gun.getConfigType());
        return guns;
    }

    /** @return whether a gun the player carries uses this; such entries come first and are framed */
    private boolean fits(Offer offer)
    {
        return offer.ammo() == null ? fittingCartridges.contains(offer.cartridge()) : fittingAmmo.contains(offer.ammo());
    }

    private static boolean matches(Offer offer, String query)
    {
        return query.isEmpty() || offer.stack().getHoverName().getString().toLowerCase(Locale.ROOT).contains(query) || offer.cartridge().getDisplayName().toLowerCase(Locale.ROOT).contains(query)
            || offer.cartridge().getKey().toLowerCase(Locale.ROOT).contains(query);
    }

    private boolean isAffordable(Offer offer)
    {
        return affordableAmount(offer) > 0;
    }

    /** @return how many clicks' worth a Shift-click would make now */
    private int affordableAmount(Offer offer)
    {
        boolean creative = player.getAbilities().instabuild;
        if (offer.ammo() != null)
        {
            int limit = offer.stack().getMaxStackSize();
            return creative ? limit : Math.min(limit, CartridgeBench.available(player, menu.getWorkStack(), offer.cartridge()) / CartridgeConversion.cartridgesPerItem(offer.ammo()));
        }
        int limit = offer.stack().getMaxStackSize() / offer.cartridge().getBatchSize();
        if (!creative)
            for (ItemStack material : CartridgeBench.materials())
                limit = Math.min(limit, InventoryHelper.countInInventory(player.getInventory(), material) / material.getCount());
        return limit;
    }

    private int maxScrollRow()
    {
        return Math.max(0, (offers.size() + COLUMNS - 1) / COLUMNS - ROWS);
    }

    @Nullable
    private Offer offerAt(double mouseX, double mouseY)
    {
        int x = Mth.floor(mouseX) - leftPos - GRID_X;
        int y = Mth.floor(mouseY) - topPos - GRID_Y;
        if (x < 0 || y < 0 || x >= COLUMNS * CELL || y >= ROWS * CELL)
            return null;
        int index = (scrollRow + y / CELL) * COLUMNS + x / CELL;
        return index < offers.size() ? offers.get(index) : null;
    }

    @Override
    protected void renderBg(@NotNull GuiGraphics graphics, float partialTick, int mouseX, int mouseY)
    {
        graphics.blit(TEXTURE, leftPos, topPos, 0, 0, imageWidth, imageHeight);
        int thumbY = maxScrollRow() == 0 ? 0 : (SCROLL_HEIGHT - THUMB_HEIGHT) * scrollRow / maxScrollRow();
        graphics.blit(TEXTURE, leftPos + SCROLL_X, topPos + GRID_Y + thumbY, maxScrollRow() == 0 ? THUMB_U + THUMB_WIDTH : THUMB_U, 0, THUMB_WIDTH, THUMB_HEIGHT);

        if (menu.getWorkStack().isEmpty())
        {
            // A faint cartridge shows what the slot is for.
            int x = leftPos + AmmoBenchMenu.WORK_SLOT_X;
            int y = topPos + AmmoBenchMenu.WORK_SLOT_Y;
            graphics.renderFakeItem(CartridgeBench.stackOf(EnumCartridge.C_5_56X45), x, y);
            graphics.fill(RenderType.guiGhostRecipeOverlay(), x, y, x + 16, y + 16, UNAVAILABLE_COLOR);
        }

        Offer hovered = offerAt(mouseX, mouseY);
        for (int cell = 0; cell < COLUMNS * ROWS && scrollRow * COLUMNS + cell < offers.size(); cell++)
        {
            Offer offer = offers.get(scrollRow * COLUMNS + cell);
            int x = leftPos + GRID_X + cell % COLUMNS * CELL;
            int y = topPos + GRID_Y + cell / COLUMNS * CELL;
            graphics.renderItem(offer.stack(), x, y);
            if (offer.ammo() == null)
                graphics.renderItemDecorations(font, offer.stack(), x, y, Integer.toString(offer.cartridge().getBatchSize()));
            if (!isAffordable(offer))
                graphics.fill(RenderType.guiGhostRecipeOverlay(), x, y, x + 16, y + 16, UNAVAILABLE_COLOR);
            if (fits(offer))
                graphics.renderOutline(x - 1, y - 1, CELL, CELL, SELECTED_COLOR);
            if (offer == hovered)
                graphics.fill(RenderType.guiOverlay(), x, y, x + 16, y + 16, HOVER_COLOR);
        }
    }

    @Override
    protected void renderLabels(@NotNull GuiGraphics graphics, int mouseX, int mouseY)
    {
        super.renderLabels(graphics, mouseX, mouseY);
        Button selected = showCartridges ? cartridgesTab : magazinesTab;
        graphics.renderOutline(selected.getX() - leftPos, selected.getY() - topPos, selected.getWidth(), selected.getHeight(), SELECTED_COLOR);
        if (offers.isEmpty())
        {
            graphics.fill(GRID_X - 1, GRID_Y - 1, GRID_X + COLUMNS * CELL - 1, GRID_Y + ROWS * CELL - 1, EMPTY_LIST_COLOR);
            graphics.drawWordWrap(font, emptyListText(), GRID_X + 4, GRID_Y + 4, COLUMNS * CELL - 8, 0xFFFFFF);
        }

        ItemStack work = menu.getWorkStack();
        EnumCartridge cartridge = CartridgeConversion.cartridgeOf(work);
        if (cartridge == null)
        {
            graphics.drawWordWrap(font, text("slot"), INFO_X, INFO_Y + 2, INFO_WIDTH, TEXT_COLOR);
            return;
        }
        drawInfo(graphics, Component.literal(cartridge.getDisplayName()), 0);
        drawInfo(graphics, text("available", CartridgeBench.available(player, work, cartridge)), 1);
        BulletType type = CartridgeConversion.convertibleType(work);
        if (type != null)
            drawInfo(graphics, text("rounds", CartridgeConversion.roundsEach(work, type), CartridgeConversion.cartridgesPerItem(type)), 2);
    }

    private void drawInfo(GuiGraphics graphics, Component line, int row)
    {
        graphics.drawString(font, font.plainSubstrByWidth(line.getString(), INFO_WIDTH), INFO_X, INFO_Y + row * font.lineHeight, TEXT_COLOR, false);
    }

    private Component emptyListText()
    {
        if (shown != null && !shown.query().isEmpty())
            return text("no_match");
        return text(shown == null || shown.calibers().isEmpty() ? "hint" : "no_ammo");
    }

    @Override
    public void render(@NotNull GuiGraphics graphics, int mouseX, int mouseY, float partialTick)
    {
        ClientPlatform.renderBackground(this, graphics, mouseX, mouseY, partialTick);
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
        if (!menu.getCarried().isEmpty())
            return;
        if (hoveredSlot != null && hoveredSlot.index == 0 && !hoveredSlot.hasItem())
            graphics.renderTooltip(font, font.split(text("slot.tooltip"), TOOLTIP_WIDTH), mouseX, mouseY);
        Offer offer = offerAt(mouseX, mouseY);
        if (offer != null)
            graphics.renderTooltip(font, tooltip(offer), Optional.empty(), mouseX, mouseY);
    }

    private List<Component> tooltip(Offer offer)
    {
        List<Component> lines = new ArrayList<>(getTooltipFromItem(Minecraft.getInstance(), offer.stack()));
        if (fits(offer))
            lines.add(text("fits").copy().withStyle(ChatFormatting.GOLD));
        if (offer.ammo() == null)
        {
            for (ItemStack material : CartridgeBench.materials())
                lines.add(cost(material.getHoverName(), InventoryHelper.countInInventory(player.getInventory(), material), material.getCount()));
        }
        else
        {
            lines.add(cost(CartridgeBench.stackOf(offer.cartridge()).getHoverName(), CartridgeBench.available(player, menu.getWorkStack(), offer.cartridge()),
                CartridgeConversion.cartridgesPerItem(offer.ammo())));
        }
        int amount = affordableAmount(offer);
        int each = offer.ammo() == null ? offer.cartridge().getBatchSize() : 1;
        if (amount <= 0)
            lines.add(text(offer.ammo() == null ? "missing.materials" : "missing.cartridges").copy().withStyle(ChatFormatting.RED));
        else
            lines.add(text("click", each).copy().withStyle(ChatFormatting.YELLOW));
        if (amount > 1)
            lines.add(text("shift_click", amount * each).copy().withStyle(ChatFormatting.YELLOW));
        return lines;
    }

    private static Component cost(Component name, int available, int needed)
    {
        return text("cost", name, available, needed).copy().withStyle(available >= needed ? ChatFormatting.GREEN : ChatFormatting.RED);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button)
    {
        searchBox.setFocused(false);
        if (button == 0 && isOverScrollBar(mouseX, mouseY))
        {
            draggingThumb = true;
            scrollTo(mouseY);
            return true;
        }
        Offer offer = offerAt(mouseX, mouseY);
        if (button == 0 && offer != null && menu.getCarried().isEmpty())
        {
            if (isAffordable(offer))
            {
                PacketHandler.sendToServer(PacketAmmoBench.make(menu.containerId, offer.stack().getItem(), Screen.hasShiftDown()));
                Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1F));
            }
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private boolean isOverScrollBar(double mouseX, double mouseY)
    {
        double x = mouseX - leftPos - SCROLL_X;
        double y = mouseY - topPos - GRID_Y;
        return x >= 0 && x < THUMB_WIDTH && y >= 0 && y < SCROLL_HEIGHT;
    }

    private void scrollTo(double mouseY)
    {
        double position = (mouseY - topPos - GRID_Y - THUMB_HEIGHT / 2D) / (SCROLL_HEIGHT - THUMB_HEIGHT);
        scrollRow = Mth.clamp((int) Math.round(position * maxScrollRow()), 0, maxScrollRow());
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY)
    {
        if (!draggingThumb)
            return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
        scrollTo(mouseY);
        return true;
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button)
    {
        draggingThumb = false;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    /** The mouse wheel in Minecraft 1.20.1; without {@code @Override} because later versions pass a horizontal amount too. */
    @SuppressWarnings({"java:S1161", "unused"}) // Overrides the vanilla method in one of the versions only.
    public boolean mouseScrolled(double mouseX, double mouseY, double scroll)
    {
        scrollRow = Mth.clamp(scrollRow - (int) Math.signum(scroll), 0, maxScrollRow());
        return true;
    }

    /** The mouse wheel in Minecraft 1.21.1. */
    @SuppressWarnings({"java:S1161", "java:S1172", "unused"}) // Overrides the vanilla method in one of the versions only.
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical)
    {
        return mouseScrolled(mouseX, mouseY, vertical);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers)
    {
        // While typing, letters such as the inventory key must not close the screen.
        if (keyCode != InputConstants.KEY_ESCAPE && searchBox.isFocused())
            return searchBox.keyPressed(keyCode, scanCode, modifiers) || searchBox.canConsumeInput() || super.keyPressed(keyCode, scanCode, modifiers);
        return super.keyPressed(keyCode, scanCode, modifiers);
    }
}
