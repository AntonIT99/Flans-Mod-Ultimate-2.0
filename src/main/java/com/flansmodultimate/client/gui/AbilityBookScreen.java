package com.flansmodultimate.client.gui;

import com.flansmodultimate.client.abilities.AbilityClient;
import com.flansmodultimate.client.gui.centre.CentreStyle;
import com.flansmodultimate.common.abilities.AbilityBooks;
import com.flansmodultimate.common.abilities.AbilityProgress;
import com.flansmodultimate.common.item.AbilityBookItem;
import com.flansmodultimate.common.types.AbilityBookType;
import com.flansmodultimate.common.types.AbilityType;
import com.flansmodultimate.network.PacketHandler;
import com.flansmodultimate.network.server.abilities.PacketAbilityBookChoice;
import com.flansmodultimate.platform.client.ClientPlatform;
import com.flansmodultimate.util.ModUtils;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;

import java.util.ArrayList;
import java.util.List;

/** The choice of one ability from something that teaches several, such as a holocron. */
public final class AbilityBookScreen extends Screen
{
    private static final int MAX_WIDTH = 320;
    private static final int HEADER = 32;
    private static final int FOOTER = 28;
    private static final int ROW_HEIGHT = 38;
    private static final int GAP = 6;
    private static final int TEXT_LEFT = 36;
    private static final int DESCRIPTION_LINES = 2;
    private static final int TOOLTIP_WIDTH = 200;
    private static final float ICON_SCALE = 1.5F;

    private final AbilityBookType book;
    private final InteractionHand hand;
    private final List<AbilityType> offered;
    @Nullable
    private AbilityType selected;
    private int page;
    private int rows;
    private int left;
    private int top;
    private int panelWidth;
    private int panelHeight;
    private Button learnButton;
    private Button previousButton;
    private Button nextButton;

    public AbilityBookScreen(AbilityBookType book, InteractionHand hand)
    {
        super(book.getNameComponent());
        this.book = book;
        this.hand = hand;
        offered = book.getOffered();
        AbilityProgress progress = AbilityClient.progress();
        selected = offered.stream().filter(type -> !progress.knows(type)).findFirst().orElse(null);
    }

    private static Component text(String key, Object... arguments)
    {
        return Component.translatable("gui.flansmodultimate.ability_book." + key, arguments);
    }

    @Override
    protected void init()
    {
        panelWidth = Math.min(MAX_WIDTH, width - 12);
        rows = Mth.clamp((height - 12 - HEADER - FOOTER - GAP) / ROW_HEIGHT, 1, Math.max(1, offered.size()));
        panelHeight = HEADER + FOOTER + GAP + rows * ROW_HEIGHT;
        left = (width - panelWidth) / 2;
        top = (height - panelHeight) / 2;
        page = Math.max(0, offered.indexOf(selected)) / rows;
        int buttonTop = top + panelHeight - FOOTER + 4;
        previousButton = addRenderableWidget(Button.builder(Component.literal("<"), button -> page--).bounds(left + GAP, buttonTop, 20, 18).build());
        nextButton = addRenderableWidget(Button.builder(Component.literal(">"), button -> page++).bounds(left + GAP + 24, buttonTop, 20, 18).build());
        learnButton = addRenderableWidget(Button.builder(Component.empty(), button -> learn()).bounds(left + panelWidth - GAP - 160, buttonTop, 160, 18).build());
        addRenderableWidget(Button.builder(Component.literal("x"), button -> onClose()).bounds(left + panelWidth - 18, top + 4, 14, 14).build());
        refresh();
    }

    private void refresh()
    {
        int pages = Mth.positiveCeilDiv(Math.max(1, offered.size()), rows);
        page = Mth.clamp(page, 0, pages - 1);
        previousButton.visible = pages > 1;
        nextButton.visible = pages > 1;
        previousButton.active = page > 0;
        nextButton.active = page < pages - 1;
        learnButton.visible = selected != null;
        learnButton.active = selected != null && AbilityBooks.teaches(book, selected, AbilityClient.progress());
        if (selected != null)
            learnButton.setMessage(text("learn", selected.getNameComponent()));
    }

    @Override
    public void tick()
    {
        // It may have been thrown away, taken or used up by now.
        if (minecraft == null || minecraft.player == null || !(minecraft.player.getItemInHand(hand).getItem() instanceof AbilityBookItem item) || item.getConfigType() != book)
            onClose();
        else
            refresh();
    }

    private void learn()
    {
        if (selected == null)
            return;
        PacketHandler.sendToServer(new PacketAbilityBookChoice(hand, selected.getShortName()));
        onClose();
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button)
    {
        if (super.mouseClicked(mouseX, mouseY, button))
            return true;
        AbilityType row = rowAt(mouseX, mouseY);
        if (row == null || AbilityClient.progress().knows(row))
            return false;
        selected = row;
        refresh();
        return true;
    }

    private int rowTop(int row)
    {
        return top + HEADER + row * ROW_HEIGHT;
    }

    @Nullable
    private AbilityType rowAt(double mouseX, double mouseY)
    {
        int row = Mth.floor((mouseY - top - HEADER) / ROW_HEIGHT);
        int index = page * rows + row;
        if (row < 0 || row >= rows || index >= offered.size() || mouseX < left + GAP || mouseX >= (double) left + panelWidth - GAP)
            return null;
        return offered.get(index);
    }

    @Override
    public void render(@NotNull GuiGraphics graphics, int mouseX, int mouseY, float partialTick)
    {
        ClientPlatform.renderBackground(this, graphics, mouseX, mouseY, partialTick);
        int colour = CentreStyle.opaque(book.getSide().getColour());
        graphics.fill(left, top, left + panelWidth, top + panelHeight, CentreStyle.FRAME);
        graphics.renderOutline(left, top, panelWidth, panelHeight, CentreStyle.FRAME_BORDER);
        graphics.fill(left + 1, top + 1, left + panelWidth - 1, top + HEADER - 4, CentreStyle.HEADER);
        graphics.fill(left + 1, top + HEADER - 5, left + panelWidth - 1, top + HEADER - 4, colour);
        ModUtils.getItemStack(book).ifPresent(stack -> graphics.renderItem(stack, left + 7, top + 6));
        CentreStyle.drawText(graphics, font, title, left + 29, top + 5, panelWidth - 52, colour);
        CentreStyle.drawText(graphics, font, text("hint"), left + 29, top + 16, panelWidth - 52, CentreStyle.DIM);

        AbilityProgress progress = AbilityClient.progress();
        AbilityType hovered = rowAt(mouseX, mouseY);
        for (int row = 0; row < rows && page * rows + row < offered.size(); row++)
        {
            AbilityType type = offered.get(page * rows + row);
            renderRow(graphics, type, rowTop(row), type == hovered, progress.knows(type));
        }
        super.render(graphics, mouseX, mouseY, partialTick);
        if (hovered != null)
        {
            List<FormattedCharSequence> lines = new ArrayList<>();
            // What the row has no room for
            if (describe(hovered, rowTextWidth()).size() > DESCRIPTION_LINES)
                describe(hovered, TOOLTIP_WIDTH).forEach(line -> lines.add(Language.getInstance().getVisualOrder(line)));
            lines.add(Component.translatable("gui.flansmodultimate.abilities.level").append(" 1").getVisualOrderText());
            AbilitiesScreen.statistics(hovered, 1, progress.getAlignment()).forEach(line -> lines.add(line.getVisualOrderText()));
            graphics.renderTooltip(font, lines, mouseX, mouseY);
        }
    }

    private void renderRow(GuiGraphics graphics, AbilityType type, int y, boolean hovered, boolean known)
    {
        int x = left + GAP;
        int right = left + panelWidth - GAP;
        int side = CentreStyle.opaque(type.getSide().getColour());
        int fill = hovered && !known ? CentreStyle.ROW_HOVER : CentreStyle.ROW;
        graphics.fill(x, y, right, y + ROW_HEIGHT - 2, type == selected ? CentreStyle.ROW_SELECTED : fill);
        graphics.fill(x, y, x + 2, y + ROW_HEIGHT - 2, known ? CentreStyle.MUTED : side);
        if (type == selected)
            graphics.renderOutline(x, y, right - x, ROW_HEIGHT - 2, side);

        graphics.pose().pushPose();
        graphics.pose().translate(x + 6F, y + 6F, 0F);
        graphics.pose().scale(ICON_SCALE, ICON_SCALE, 1F);
        ModUtils.getItemStack(type).ifPresent(stack -> graphics.renderItem(stack, 0, 0));
        graphics.pose().popPose();

        CentreStyle.badge(graphics, font, known ? text("known") : type.getSideComponent(), right - 4, y + 4, known ? CentreStyle.MUTED & 0xFFFFFF : type.getSide().getColour());
        CentreStyle.drawText(graphics, font, type.getNameComponent(), x + TEXT_LEFT, y + 5, right - x - TEXT_LEFT - 84, known ? CentreStyle.MUTED : CentreStyle.TEXT);
        List<FormattedText> description = describe(type, rowTextWidth());
        for (int line = 0; line < Math.min(DESCRIPTION_LINES, description.size()); line++)
        {
            String shown = description.get(line).getString();
            // The line that is too long with the next one ends in an ellipsis.
            if (line == DESCRIPTION_LINES - 1 && description.size() > DESCRIPTION_LINES)
                shown += " " + description.get(line + 1).getString();
            graphics.drawString(font, CentreStyle.fit(font, Component.literal(shown), rowTextWidth()), x + TEXT_LEFT, y + 16 + line * (font.lineHeight + 1), known ? CentreStyle.MUTED : CentreStyle.DIM, false);
        }
    }

    private int rowTextWidth()
    {
        return panelWidth - 2 * GAP - TEXT_LEFT - 6;
    }

    private List<FormattedText> describe(AbilityType type, int width)
    {
        return font.getSplitter().splitLines(type.getDescription().replace('_', ' '), width, Style.EMPTY);
    }

    @Override
    public boolean isPauseScreen()
    {
        return false;
    }
}
