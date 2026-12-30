package com.flansmodultimate.client.tutorial;

import com.flansmodultimate.client.gui.centre.CentreStyle;
import com.flansmodultimate.client.input.KeyInputHandler;
import com.flansmodultimate.platform.client.ClientPlatform;
import com.flansmodultimate.platform.client.ScrollableScreen;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.List;

/** Every tutorial card to read again, by subject. */
public final class HandbookScreen extends ScrollableScreen
{
    private static final int MAX_WIDTH = 420;
    private static final int MAX_HEIGHT = 260;
    private static final int HEADER = 18;
    private static final int TOPIC_WIDTH = 100;
    private static final int BUTTON_HEIGHT = 20;
    private static final int GAP = 4;
    private static final int MARGIN = 6;
    private static final int LINE_HEIGHT = 10;
    private static final int CARD_GAP = 8;
    private static final int SCROLL_STEP = 3 * LINE_HEIGHT;

    /** A line of the chapter and how far below its top it stands. */
    private record Line(FormattedCharSequence text, int y, int colour)
    {}

    /** The chapter read last, which the handbook opens at again. */
    private static HandbookTopic topic = HandbookTopic.GUNS;

    @Nullable
    private final Screen parent;
    private final List<Line> lines = new ArrayList<>();
    private int left;
    private int top;
    private int panelWidth;
    private int panelHeight;
    private int textHeight;
    private int scroll;

    public HandbookScreen(@Nullable Screen parent)
    {
        super(Component.translatable("gui.flansmodultimate.handbook.title"));
        this.parent = parent;
    }

    @Override
    protected void init()
    {
        panelWidth = Math.min(MAX_WIDTH, width - 12);
        panelHeight = Math.min(MAX_HEIGHT, height - 12);
        left = (width - panelWidth) / 2;
        top = (height - panelHeight) / 2;
        int y = top + HEADER + GAP;
        for (HandbookTopic choice : HandbookTopic.values())
        {
            Button button = addRenderableWidget(Button.builder(choice.getTitle(), pressed -> open(choice)).bounds(left + GAP, y, TOPIC_WIDTH, BUTTON_HEIGHT).build());
            button.active = choice != topic;
            y += BUTTON_HEIGHT + GAP;
        }
        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, button -> onClose()).bounds(left + GAP, top + panelHeight - BUTTON_HEIGHT - GAP, TOPIC_WIDTH, BUTTON_HEIGHT).build());
        layOut();
    }

    private void open(HandbookTopic choice)
    {
        select(choice);
        scroll = 0;
        rebuildWidgets();
    }

    private static void select(HandbookTopic choice)
    {
        topic = choice;
    }

    private void layOut()
    {
        lines.clear();
        int y = 0;
        for (TutorialCard card : topic.cards(minecraft == null ? null : minecraft.player))
        {
            y = add(card.title(), y, CentreStyle.ACCENT) + 2;
            for (Component line : card.lines())
                y = add(line, y, CentreStyle.TEXT);
            y += CARD_GAP;
        }
        textHeight = y - CARD_GAP;
        scrollTo(scroll);
    }

    private int add(Component text, int top, int colour)
    {
        int y = top;
        for (FormattedCharSequence part : font.split(text, textWidth()))
        {
            lines.add(new Line(part, y, colour));
            y += LINE_HEIGHT;
        }
        return y;
    }

    private int textLeft()
    {
        return left + TOPIC_WIDTH + 2 * GAP + MARGIN;
    }

    private int textWidth()
    {
        return left + panelWidth - GAP - MARGIN - textLeft();
    }

    private int textTop()
    {
        return top + HEADER + GAP + MARGIN;
    }

    private int visibleHeight()
    {
        return top + panelHeight - GAP - MARGIN - textTop();
    }

    private void scrollTo(int position)
    {
        scroll = Mth.clamp(position, 0, Math.max(0, textHeight - visibleHeight()));
    }

    @Override
    protected boolean onScroll(double mouseX, double mouseY, double amount)
    {
        scrollTo(scroll - (int) Math.round(amount * SCROLL_STEP));
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers)
    {
        if (!KeyInputHandler.isHandbookKey(keyCode, scanCode))
            return super.keyPressed(keyCode, scanCode, modifiers);
        onClose();
        return true;
    }

    @Override
    public void render(@NotNull GuiGraphics graphics, int mouseX, int mouseY, float partialTick)
    {
        ClientPlatform.renderBackground(this, graphics, mouseX, mouseY, partialTick);
        graphics.fill(left, top, left + panelWidth, top + panelHeight, CentreStyle.FRAME);
        graphics.renderOutline(left, top, panelWidth, panelHeight, CentreStyle.FRAME_BORDER);
        graphics.fill(left + 1, top + 1, left + panelWidth - 1, top + HEADER, CentreStyle.HEADER);
        graphics.drawString(font, title, left + MARGIN, top + 5, CentreStyle.TEXT, true);

        int panelLeft = textLeft() - MARGIN;
        int panelTop = textTop() - MARGIN;
        int right = left + panelWidth - GAP;
        CentreStyle.drawPanel(graphics, font, panelLeft, panelTop, right - panelLeft, visibleHeight() + 2 * MARGIN, null);
        graphics.enableScissor(panelLeft, panelTop + 1, right, panelTop + visibleHeight() + 2 * MARGIN - 1);
        for (Line line : lines)
            graphics.drawString(font, line.text(), textLeft(), textTop() + line.y() - scroll, line.colour(), true);
        graphics.disableScissor();
        if (textHeight > visibleHeight())
        {
            int track = visibleHeight() + 2 * MARGIN - 2;
            int bar = Math.max(12, track * visibleHeight() / textHeight);
            int barTop = panelTop + 1 + (track - bar) * scroll / (textHeight - visibleHeight());
            graphics.fill(right - 3, barTop, right - 1, barTop + bar, CentreStyle.MUTED);
        }
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean isPauseScreen()
    {
        return false;
    }

    @Override
    public void onClose()
    {
        if (minecraft != null)
            minecraft.setScreen(parent);
    }
}
