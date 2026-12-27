package com.flansmodultimate.client.gui;

import com.flansmodultimate.FlansMod;
import com.flansmodultimate.common.cartridge.CartridgeBench;
import com.flansmodultimate.common.cartridge.CartridgeConversion;
import com.flansmodultimate.common.cartridge.EnumCartridge;
import com.flansmodultimate.common.eras.EraEnforcement;
import com.flansmodultimate.common.inventory.AmmoBenchMenu;
import com.flansmodultimate.common.item.BulletItem;
import com.flansmodultimate.common.types.BulletType;
import com.flansmodultimate.common.types.EnumType;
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
import java.util.List;
import java.util.Locale;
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
    private record Shown(boolean cartridges, String query, Set<EnumCartridge> calibers)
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
    private static final int TEXT_COLOR = 0x404040;
    private static final int HOVER_COLOR = 0x80FFFFFF;
    private static final int UNAVAILABLE_COLOR = 0xA08B8B8B;

    private final Player player;
    private Button magazinesTab;
    private Button cartridgesTab;
    private Button unloadButton;
    private Button fillButton;
    private EditBox searchBox;
    private boolean showCartridges;
    private boolean draggingThumb;
    private int scrollRow;
    @Nullable
    private Shown shown;
    private List<Offer> offers = List.of();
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
        searchBox = new EditBox(font, leftPos + 129, topPos + 18, 57, 14, text("search"));
        searchBox.setHint(text("search"));
        searchBox.setValue(query);
        addRenderableWidget(searchBox);
        unloadButton = addRenderableWidget(Button.builder(text("unload"), button -> PacketHandler.sendToServer(PacketAmmoBench.unload(menu.containerId, Screen.hasShiftDown())))
            .bounds(leftPos + 131, topPos + 110, 56, 13).tooltip(Tooltip.create(text("unload.tooltip"))).build());
        fillButton = addRenderableWidget(Button.builder(text("fill"), button -> PacketHandler.sendToServer(PacketAmmoBench.fill(menu.containerId)))
            .bounds(leftPos + 131, topPos + 124, 56, 13).tooltip(Tooltip.create(text("fill.tooltip"))).build());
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
        magazinesTab.active = showCartridges;
        cartridgesTab.active = !showCartridges;
        ItemStack work = menu.getWorkStack();
        unloadButton.active = CartridgeBench.unloading(player, work, true).cartridges(1) > 0;
        fillButton.active = CartridgeBench.filling(player, work) > 0;

        Shown wanted = new Shown(showCartridges, searchBox.getValue().trim().toLowerCase(Locale.ROOT), calibers(work));
        if (wanted.equals(shown))
            return;
        boolean sameList = shown != null && shown.cartridges() == wanted.cartridges() && shown.query().equals(wanted.query());
        shown = wanted;
        List<Offer> source = showCartridges ? Arrays.stream(EnumCartridge.values()).map(cartridge -> new Offer(CartridgeBench.stackOf(cartridge), cartridge, null)).toList() : allMagazines;
        offers = source.stream().filter(offer -> wanted.calibers().contains(offer.cartridge()) && matches(offer, wanted.query()))
            .filter(offer -> offer.ammo() == null || EraEnforcement.permits(player, offer.ammo())).toList();
        scrollRow = sameList ? Mth.clamp(scrollRow, 0, maxScrollRow()) : 0;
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

    private static boolean matches(Offer offer, String query)
    {
        return query.isEmpty() || offer.stack().getHoverName().getString().toLowerCase(Locale.ROOT).contains(query) || offer.cartridge().getDisplayName().toLowerCase(Locale.ROOT).contains(query)
            || offer.cartridge().getKey().toLowerCase(Locale.ROOT).contains(query);
    }

    private boolean isAffordable(Offer offer)
    {
        if (player.getAbilities().instabuild)
            return true;
        if (offer.ammo() == null)
            return InventoryHelper.canConsumeAll(player.getInventory(), CartridgeBench.materials());
        return CartridgeBench.available(player, menu.getWorkStack(), offer.cartridge()) >= CartridgeConversion.cartridgesPerItem(offer.ammo());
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

        Offer hovered = offerAt(mouseX, mouseY);
        for (int cell = 0; cell < COLUMNS * ROWS && scrollRow * COLUMNS + cell < offers.size(); cell++)
        {
            Offer offer = offers.get(scrollRow * COLUMNS + cell);
            int x = leftPos + GRID_X + cell % COLUMNS * CELL;
            int y = topPos + GRID_Y + cell / COLUMNS * CELL;
            graphics.renderItem(offer.stack(), x, y);
            if (!isAffordable(offer))
                graphics.fill(RenderType.guiGhostRecipeOverlay(), x, y, x + 16, y + 16, UNAVAILABLE_COLOR);
            if (offer == hovered)
                graphics.fill(RenderType.guiOverlay(), x, y, x + 16, y + 16, HOVER_COLOR);
        }
    }

    @Override
    protected void renderLabels(@NotNull GuiGraphics graphics, int mouseX, int mouseY)
    {
        super.renderLabels(graphics, mouseX, mouseY);
        if (offers.isEmpty())
            graphics.drawWordWrap(font, text(shown != null && !shown.query().isEmpty() ? "no_match" : "hint"), GRID_X + 4, GRID_Y + 4, COLUMNS * CELL - 8, 0xFFFFFF);

        EnumCartridge cartridge = CartridgeConversion.cartridgeOf(menu.getWorkStack());
        if (cartridge == null)
            return;
        graphics.drawString(font, font.plainSubstrByWidth(cartridge.getDisplayName(), INFO_WIDTH), INFO_X, AmmoBenchMenu.WORK_SLOT_Y - 1, TEXT_COLOR, false);
        String available = text("available", CartridgeBench.available(player, menu.getWorkStack(), cartridge)).getString();
        graphics.drawString(font, font.plainSubstrByWidth(available, INFO_WIDTH), INFO_X, AmmoBenchMenu.WORK_SLOT_Y + 9, TEXT_COLOR, false);
    }

    @Override
    public void render(@NotNull GuiGraphics graphics, int mouseX, int mouseY, float partialTick)
    {
        ClientPlatform.renderBackground(this, graphics, mouseX, mouseY, partialTick);
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
        Offer offer = offerAt(mouseX, mouseY);
        if (offer != null && menu.getCarried().isEmpty())
            graphics.renderTooltip(font, tooltip(offer), Optional.empty(), mouseX, mouseY);
    }

    private List<Component> tooltip(Offer offer)
    {
        List<Component> lines = new ArrayList<>(getTooltipFromItem(Minecraft.getInstance(), offer.stack()));
        if (offer.ammo() == null)
        {
            lines.add(text("batch", offer.cartridge().getBatchSize()).copy().withStyle(ChatFormatting.GRAY));
            for (ItemStack material : CartridgeBench.materials())
                lines.add(cost(material.getHoverName(), InventoryHelper.countInInventory(player.getInventory(), material), material.getCount()));
        }
        else
        {
            lines.add(cost(CartridgeBench.stackOf(offer.cartridge()).getHoverName(), CartridgeBench.available(player, menu.getWorkStack(), offer.cartridge()),
                CartridgeConversion.cartridgesPerItem(offer.ammo())));
        }
        lines.add(text("make_hint").copy().withStyle(ChatFormatting.DARK_GRAY));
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
