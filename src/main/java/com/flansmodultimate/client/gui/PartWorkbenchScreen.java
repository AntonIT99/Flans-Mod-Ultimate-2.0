package com.flansmodultimate.client.gui;

import com.flansmod.client.model.GunAnimations;
import com.flansmod.client.model.ModelGun;
import com.flansmodultimate.FlansMod;
import com.flansmodultimate.client.model.ModelCache;
import com.flansmodultimate.client.render.item.GunItemRenderer;
import com.flansmodultimate.client.sound.SoundHelper;
import com.flansmodultimate.common.eras.EraEnforcement;
import com.flansmodultimate.common.guns.parts.FittedPart;
import com.flansmodultimate.common.guns.parts.PartBench;
import com.flansmodultimate.common.guns.parts.PartSlot;
import com.flansmodultimate.common.guns.parts.WeaponAssembly;
import com.flansmodultimate.common.guns.parts.WeaponParts;
import com.flansmodultimate.common.guns.parts.WeaponPreset;
import com.flansmodultimate.common.inventory.PartWorkbenchMenu;
import com.flansmodultimate.common.item.GunItem;
import com.flansmodultimate.common.types.GunType;
import com.flansmodultimate.platform.client.ClientPlatform;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * The bench for weapons that are put together from parts: a turning preview above the slots of the weapon and its parts, and the ready-made combinations
 * below. The preview shows what a preset or a carried part under the mouse would look like.
 */
public class PartWorkbenchScreen extends AbstractContainerScreen<PartWorkbenchMenu>
{
    /** One ready-made combination, as the grid shows it. */
    private record Offer(int number, WeaponPreset preset, ItemStack stack)
    {}

    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(FlansMod.FLANSMOD_ID, "textures/gui/part_workbench.png");
    private static final String KEY = "gui.flansmodultimate.part_workbench.";
    private static final int CELL = 18;
    private static final int COLUMNS = 11;
    private static final int ROWS = 2;
    private static final int GRID_X = 9;
    private static final int GRID_Y = 100;
    private static final int SCROLL_X = 210;
    private static final int SCROLL_HEIGHT = ROWS * CELL - 2;
    private static final int THUMB_WIDTH = 12;
    private static final int THUMB_HEIGHT = 15;
    private static final int THUMB_U = 232;
    private static final int SLOT_V = 232;
    private static final int PREVIEW_X = 9;
    private static final int PREVIEW_Y = 18;
    private static final int PREVIEW_WIDTH = 212;
    private static final int PREVIEW_HEIGHT = 55;
    private static final int TOOLTIP_WIDTH = 170;
    private static final int TEXT_COLOR = 0x404040;
    private static final int PREVIEW_TEXT_COLOR = 0xD0D8E0;
    private static final int SELECTED_COLOR = 0xFFFFC94A;
    private static final int HOVER_COLOR = 0x80FFFFFF;
    private static final int UNAVAILABLE_COLOR = 0xA08B8B8B;

    /** Preview: share of the width that the weapon takes, and the largest size of a block in pixels, which keeps a hilt within the height */
    private static final float PREVIEW_FILL = 0.9F;
    private static final float MAX_PREVIEW_SCALE = 250F;
    /** How far a part reaches beyond the place where it is joined, in blocks */
    private static final float PART_REACH = 2.5F / 16F;
    private static final float DEGREES_PER_TICK = 1.5F;
    private static final float PREVIEW_DEPTH = 150F;

    private final Player player;
    /** Own state of the blade, since the weapon on the bench is in nobody's hand */
    private final GunAnimations previewAnimations = new GunAnimations();
    private boolean switchedOn = true;
    private int ticks;
    private Button switchButton;
    private Button takeApartButton;
    private boolean draggingThumb;
    private int scrollRow;
    @Nullable
    private WeaponParts offered;
    private List<Offer> offers = List.of();

    public PartWorkbenchScreen(PartWorkbenchMenu menu, Inventory inventory, Component title)
    {
        super(menu, inventory, title);
        player = inventory.player;
        imageWidth = 230;
        imageHeight = 231;
        titleLabelX = 9;
        inventoryLabelX = PartWorkbenchMenu.INVENTORY_X;
        inventoryLabelY = PartWorkbenchMenu.INVENTORY_Y - 11;
    }

    @Override
    protected void init()
    {
        super.init();
        switchButton = addRenderableWidget(Button.builder(text("switch_on"), button -> toggleBlade()).bounds(leftPos + 134, topPos + 3, 72, 13).build());
        switchButton.setTooltip(Tooltip.create(text("switch.tooltip")));
        addRenderableWidget(Button.builder(Component.literal("?"), button -> {}).bounds(leftPos + 209, topPos + 3, 13, 13).tooltip(Tooltip.create(text("help"))).build());
        takeApartButton = addRenderableWidget(Button.builder(text("take_apart"), button -> press(PartWorkbenchMenu.TAKE_APART)).bounds(leftPos + 150, topPos + 78, 72, 18).build());
        takeApartButton.setTooltip(Tooltip.create(text("take_apart.tooltip")));
        refresh();
    }

    private static Component text(String key, Object... arguments)
    {
        return Component.translatable(KEY + key, arguments);
    }

    private void press(int button)
    {
        if (minecraft != null && minecraft.gameMode != null)
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, button);
    }

    private void toggleBlade()
    {
        switchedOn = !switchedOn;
        if (menu.getWeapon().getItem() instanceof GunItem gun)
            SoundHelper.getSoundEvent(gun.getConfigType().getToggleSound(menu.getWeapon(), switchedOn))
                .ifPresent(sound -> Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound, 1F)));
        refresh();
    }

    @Override
    protected void containerTick()
    {
        super.containerTick();
        ticks++;
        previewAnimations.update();
        refresh();
    }

    private void refresh()
    {
        ItemStack weapon = menu.getWeapon();
        WeaponParts parts = WeaponParts.ofWeapon(weapon);
        takeApartButton.active = parts != null && !parts.of(weapon).parts().isEmpty();
        switchButton.active = parts != null && !parts.of(weapon).blades().isEmpty();
        switchButton.setMessage(text(switchedOn ? "switch_off" : "switch_on"));
        if (parts == offered)
            return;
        offered = parts;
        scrollRow = 0;
        offers = new ArrayList<>();
        for (int i = 0; parts != null && i < parts.getPresets().size(); i++)
        {
            WeaponPreset preset = parts.getPresets().get(i);
            ItemStack stack = weapon.copy();
            parts.applyPreset(stack, preset);
            offers.add(new Offer(i, preset, stack));
        }
    }

    private boolean isPermitted(Offer offer)
    {
        return offered != null && offered.getParts(offer.preset()).stream().allMatch(part -> EraEnforcement.permits(player, part.type()));
    }

    private boolean isAvailable(Offer offer)
    {
        return isPermitted(offer) && (player.getAbilities().instabuild || PartBench.findMissing(menu.getWeapon(), offer.preset(), player.getInventory()).isEmpty());
    }

    private boolean isFitted(Offer offer)
    {
        return offered != null && offer.preset().equals(offered.of(menu.getWeapon()).preset());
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
        renderPartSlots(graphics);

        Offer hovered = menu.getCarried().isEmpty() ? offerAt(mouseX, mouseY) : null;
        renderPreview(graphics, previewStack(hovered), partialTick);
        for (int cell = 0; cell < COLUMNS * ROWS && scrollRow * COLUMNS + cell < offers.size(); cell++)
        {
            Offer offer = offers.get(scrollRow * COLUMNS + cell);
            int x = leftPos + GRID_X + cell % COLUMNS * CELL;
            int y = topPos + GRID_Y + cell / COLUMNS * CELL;
            graphics.renderItem(offer.stack(), x, y);
            if (!isAvailable(offer))
                graphics.fill(RenderType.guiGhostRecipeOverlay(), x, y, x + 16, y + 16, UNAVAILABLE_COLOR);
            if (isFitted(offer))
                graphics.renderOutline(x - 1, y - 1, CELL, CELL, SELECTED_COLOR);
            if (offer == hovered)
                graphics.fill(RenderType.guiOverlay(), x, y, x + 16, y + 16, HOVER_COLOR);
        }
    }

    /** Frames of the slots this weapon has, with a faint part in an empty one that shows what belongs there. */
    private void renderPartSlots(GuiGraphics graphics)
    {
        for (Slot slot : menu.slots)
        {
            PartSlot partSlot = PartWorkbenchMenu.getPartSlot(slot);
            if (partSlot == null)
                continue;
            int x = leftPos + slot.x;
            int y = topPos + slot.y;
            graphics.blit(TEXTURE, x - 1, y - 1, 0, SLOT_V, CELL, CELL);
            if (!slot.hasItem())
                renderMissingPart(graphics, partSlot, x, y);
        }
    }

    private void renderMissingPart(GuiGraphics graphics, PartSlot partSlot, int x, int y)
    {
        if (offered == null || offered.getPresets().isEmpty())
            return;
        offered.getParts(offered.getPresets().get(0)).stream().filter(part -> part.slot().equals(partSlot)).findFirst().ifPresent(part ->
        {
            graphics.renderFakeItem(part.stack(), x, y);
            graphics.fill(RenderType.guiGhostRecipeOverlay(), x, y, x + 16, y + 16, UNAVAILABLE_COLOR);
        });
    }

    /** The weapon as it is, or with the preset or the carried part the mouse is on. */
    private ItemStack previewStack(@Nullable Offer hovered)
    {
        ItemStack preview = menu.getWeapon().copy();
        if (offered == null || !(preview.getItem() instanceof GunItem gun))
            return ItemStack.EMPTY;
        if (hovered != null)
            offered.applyPreset(preview, hovered.preset());
        else if (!menu.getCarried().isEmpty())
            offered.fit(preview, menu.getCarried());
        else if (hoveredSlot != null && hoveredSlot.container instanceof Inventory)
            offered.fit(preview, hoveredSlot.getItem());
        gun.getConfigType().setToggledOn(preview, switchedOn);
        return preview;
    }

    private void renderPreview(GuiGraphics graphics, ItemStack preview, float partialTick)
    {
        int x = leftPos + PREVIEW_X;
        int y = topPos + PREVIEW_Y;
        if (offered == null || !(preview.getItem() instanceof GunItem gun) || !(ModelCache.getOrLoadTypeModel(gun.getConfigType()) instanceof ModelGun model))
        {
            graphics.drawWordWrap(font, text("insert"), x + 6, y + 6, PREVIEW_WIDTH - 12, PREVIEW_TEXT_COLOR);
            return;
        }

        GunType type = gun.getConfigType();
        previewAnimations.followToggle(type, type.isToggledOn(preview));
        float extension = previewAnimations.getToggleExtension(partialTick);
        WeaponAssembly assembly = offered.of(preview);
        float bottom = -PART_REACH;
        float top = PART_REACH;
        for (WeaponAssembly.PlacedPart part : assembly.placedParts())
        {
            bottom = Math.min(bottom, part.placement().m31() - PART_REACH);
            top = Math.max(top, part.placement().m31() + PART_REACH);
        }
        for (WeaponAssembly.Blade blade : assembly.blades())
        {
            float tip = Mth.lerp(extension, blade.base().y, blade.tip().y);
            bottom = Math.min(bottom, tip);
            top = Math.max(top, tip);
        }

        graphics.enableScissor(x, y, x + PREVIEW_WIDTH, y + PREVIEW_HEIGHT);
        PoseStack pose = graphics.pose();
        pose.pushPose();
        pose.translate(x + PREVIEW_WIDTH / 2F, y + PREVIEW_HEIGHT / 2F, PREVIEW_DEPTH);
        float scale = Math.min(PREVIEW_WIDTH * PREVIEW_FILL / (top - bottom), MAX_PREVIEW_SCALE);
        pose.scale(scale, -scale, scale);
        // The weapon stands upright in its model and lies on its side here, turning about itself.
        pose.mulPose(Axis.ZP.rotationDegrees(-90F));
        pose.mulPose(Axis.YP.rotationDegrees((ticks + partialTick) * DEGREES_PER_TICK));
        pose.translate(-offered.getAxisX() / 16F, -(top + bottom) / 2F, -offered.getAxisZ() / 16F);
        Lighting.setupFor3DItems();
        GunItemRenderer.renderEmbedded(model, preview, previewAnimations, pose, graphics.bufferSource(), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
        graphics.flush();
        pose.popPose();
        Lighting.setupForFlatItems();
        graphics.disableScissor();
        graphics.drawString(font, font.plainSubstrByWidth(preview.getHoverName().getString(), PREVIEW_WIDTH - 8), x + 4, y + 4, PREVIEW_TEXT_COLOR, false);
    }

    @Override
    protected void renderLabels(@NotNull GuiGraphics graphics, int mouseX, int mouseY)
    {
        graphics.drawString(font, font.plainSubstrByWidth(title.getString(), 122), titleLabelX, titleLabelY, TEXT_COLOR, false);
        graphics.drawString(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, TEXT_COLOR, false);
    }

    @Override
    public void render(@NotNull GuiGraphics graphics, int mouseX, int mouseY, float partialTick)
    {
        ClientPlatform.renderBackground(this, graphics, mouseX, mouseY, partialTick);
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
        if (!menu.getCarried().isEmpty())
            return;
        if (hoveredSlot != null && !hoveredSlot.hasItem())
        {
            PartSlot partSlot = PartWorkbenchMenu.getPartSlot(hoveredSlot);
            if (partSlot != null)
                graphics.renderTooltip(font, slotTooltip(partSlot), Optional.empty(), mouseX, mouseY);
            else if (hoveredSlot.index == 0)
                graphics.renderTooltip(font, font.split(text("insert"), TOOLTIP_WIDTH), mouseX, mouseY);
        }
        Offer offer = offerAt(mouseX, mouseY);
        if (offer != null)
            graphics.renderTooltip(font, tooltip(offer), Optional.empty(), mouseX, mouseY);
    }

    private static List<Component> slotTooltip(PartSlot slot)
    {
        List<Component> lines = new ArrayList<>(List.of(slot.getDisplayName()));
        if (slot.required())
            lines.add(text("slot.required").copy().withStyle(ChatFormatting.RED));
        else if (slot.optional())
            lines.add(text("slot.optional").copy().withStyle(ChatFormatting.GRAY));
        return lines;
    }

    private List<Component> tooltip(Offer offer)
    {
        List<Component> lines = new ArrayList<>(List.of(offer.stack().getHoverName()));
        if (offered == null)
            return lines;
        boolean free = player.getAbilities().instabuild;
        List<FittedPart> missing = free ? List.of() : PartBench.findMissing(menu.getWeapon(), offer.preset(), player.getInventory());
        for (FittedPart part : offered.getParts(offer.preset()))
            lines.add(describe(part).copy().withStyle(missing.contains(part) ? ChatFormatting.RED : ChatFormatting.GREEN));
        if (isFitted(offer))
            lines.add(text("preset.fitted").copy().withStyle(ChatFormatting.GOLD));
        else if (!isPermitted(offer))
            lines.add(text("preset.era").copy().withStyle(ChatFormatting.RED));
        else if (!missing.isEmpty())
            lines.add(text("preset.missing").copy().withStyle(ChatFormatting.RED));
        else
            lines.add(text("preset.click").copy().withStyle(ChatFormatting.YELLOW));
        return lines;
    }

    /** The name of the part, with that of its paintjob since the preset needs this very one. */
    private static Component describe(FittedPart part)
    {
        Component name = part.stack().getHoverName();
        return StringUtils.isBlank(part.paintjob().getDisplayName()) ? name : text("painted_part", name, part.paintjob().getDisplayText());
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button)
    {
        if (button == 0 && isOverScrollBar(mouseX, mouseY))
        {
            draggingThumb = true;
            scrollTo(mouseY);
            return true;
        }
        Offer offer = offerAt(mouseX, mouseY);
        if (button == 0 && offer != null && menu.getCarried().isEmpty())
        {
            if (isAvailable(offer) && !isFitted(offer))
            {
                press(PartWorkbenchMenu.FIRST_PRESET + offer.number());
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
}
