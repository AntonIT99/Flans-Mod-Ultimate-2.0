package com.flansmodultimate.client.world;

import com.flansmodultimate.api.world.WorldAddition;
import com.flansmodultimate.client.gui.centre.CentreStyle;
import com.flansmodultimate.platform.client.ClientPlatform;
import com.flansmodultimate.platform.client.ScrollableScreen;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;

import java.util.*;
import java.util.function.Consumer;

/**
 * Lets the player switch the optional dimensions of a world on or off, and says that a world with them can no longer be opened
 * once their mod is removed.
 */
public final class WorldSetupScreen extends ScrollableScreen
{
    private static final String KEY = "gui.flansmodultimate.world_setup.";
    private static final int MAX_WIDTH = 310;
    private static final int BUTTON_HEIGHT = 16;
    private static final int BUTTON_GAP = 10;
    private static final int LINE_HEIGHT = 10;
    private static final int TITLE_HEIGHT = 14;
    private static final int GAP = 8;
    /** Between a switch and its description. */
    private static final int TEXT_GAP = 3;
    private static final int MARGIN = 10;
    private static final int SCROLL_STEP = 2 * LINE_HEIGHT;
    private static final int SCROLL_BAR_DISTANCE = 4;

    /** An addition in the list, and how far below the top of the list it begins. */
    private record Row(CycleButton<Boolean> button, List<FormattedCharSequence> description, int y)
    {}

    private final Component intro;
    private final Component confirmLabel;
    private final Map<WorldAddition, Boolean> choices;
    private final Consumer<Map<WorldAddition, Boolean>> onConfirm;
    private final Runnable onCancel;
    private final List<Row> rows = new ArrayList<>();
    private List<FormattedCharSequence> introLines = List.of();
    private List<FormattedCharSequence> warningLines = List.of();
    /** Size of the descriptions and the warning. */
    private float smallText = 1F;
    private int smallLineHeight = LINE_HEIGHT;
    private int left;
    private int top;
    private int contentWidth;
    private int listTop;
    private int listHeight;
    private int rowsHeight;
    private int scroll;

    private WorldSetupScreen(String situation, Component confirmLabel, Map<WorldAddition, Boolean> choices, Consumer<Map<WorldAddition, Boolean>> onConfirm, Runnable onCancel)
    {
        super(title());
        intro = Component.translatable(KEY + situation);
        this.confirmLabel = confirmLabel;
        this.choices = new LinkedHashMap<>(choices);
        this.onConfirm = onConfirm;
        this.onCancel = onCancel;
    }

    /** Shown when a new world is about to be created. */
    public static WorldSetupScreen forNewWorld(Map<WorldAddition, Boolean> choices, Consumer<Map<WorldAddition, Boolean>> onConfirm, Runnable onCancel)
    {
        return new WorldSetupScreen("new_world", Component.translatable("selectWorld.create"), choices, onConfirm, onCancel);
    }

    /** Shown once when a saved world is opened that could have something it was never asked about. */
    public static WorldSetupScreen forExistingWorld(Map<WorldAddition, Boolean> choices, Consumer<Map<WorldAddition, Boolean>> onConfirm, Runnable onCancel)
    {
        return new WorldSetupScreen("existing_world", Component.translatable(KEY + "open"), choices, onConfirm, onCancel);
    }

    public static Component title()
    {
        return Component.translatable(KEY + "title");
    }

    public static Component saveFailed(Exception exception)
    {
        return Component.translatable(KEY + "save_failed", exception.getMessage());
    }

    @Override
    protected void init()
    {
        contentWidth = Math.min(MAX_WIDTH, width - 4 * MARGIN);
        left = (width - contentWidth) / 2;
        smallText = smallTextAt(minecraft == null ? 1 : (int) minecraft.getWindow().getGuiScale());
        smallLineHeight = Mth.ceil(LINE_HEIGHT * smallText);
        introLines = font.split(intro, contentWidth);
        warningLines = splitSmall(Component.translatable(KEY + "permanent"));
        rows.clear();
        rowsHeight = 0;
        choices.forEach(this::addRow);
        rowsHeight -= GAP;

        int above = TITLE_HEIGHT + introLines.size() * LINE_HEIGHT + GAP;
        int below = GAP + warningLines.size() * smallLineHeight + GAP + BUTTON_HEIGHT;
        listHeight = Math.min(rowsHeight, Math.max(BUTTON_HEIGHT, height - 2 * MARGIN - above - below));
        top = Math.max(MARGIN, (height - above - listHeight - below) / 2);
        listTop = top + above;

        int buttonWidth = (contentWidth - BUTTON_GAP) / 2;
        int buttonY = listTop + listHeight + below - BUTTON_HEIGHT;
        addRenderableWidget(Button.builder(confirmLabel, button -> onConfirm.accept(Collections.unmodifiableMap(choices))).bounds(left, buttonY, buttonWidth, BUTTON_HEIGHT).build());
        addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, button -> onCancel.run()).bounds(left + contentWidth - buttonWidth, buttonY, buttonWidth, BUTTON_HEIGHT).build());
        scrollTo(scroll);
    }

    private void addRow(WorldAddition addition, boolean isChosen)
    {
        // Only listens: the list draws it itself, cut off at its edges.
        CycleButton<Boolean> button = addWidget(
            CycleButton.onOffBuilder(isChosen).create(left, 0, contentWidth, BUTTON_HEIGHT, addition.title(), (pressed, value) -> choices.put(addition, value)));
        List<FormattedCharSequence> description = splitSmall(addition.description());
        rows.add(new Row(button, description, rowsHeight));
        rowsHeight += BUTTON_HEIGHT + TEXT_GAP + description.size() * smallLineHeight + GAP;
    }

    /** One screen pixel less per pixel of a letter, which keeps small text sharp. At GUI scales below 3 it would be too small to read. */
    private static float smallTextAt(int guiScale)
    {
        return guiScale < 3 ? 1F : (guiScale - 1F) / guiScale;
    }

    private List<FormattedCharSequence> splitSmall(Component text)
    {
        return font.split(text, (int) (contentWidth / smallText));
    }

    private void scrollTo(int position)
    {
        scroll = Mth.clamp(position, 0, Math.max(0, rowsHeight - listHeight));
        for (Row row : rows)
        {
            int y = listTop + row.y() - scroll;
            row.button().setY(y);
            row.button().visible = y + BUTTON_HEIGHT > listTop && y < listTop + listHeight;
        }
    }

    @Override
    protected boolean onScroll(double mouseX, double mouseY, double amount)
    {
        scrollTo(scroll - (int) Math.round(amount * SCROLL_STEP));
        return true;
    }

    /** Brings a switch into view that is reached with the keyboard. */
    @Override
    public void setFocused(@Nullable GuiEventListener listener)
    {
        super.setFocused(listener);
        for (Row row : rows)
        {
            if (row.button() == listener)
                scrollTo(Mth.clamp(scroll, row.y() + BUTTON_HEIGHT - listHeight, row.y()));
        }
    }

    @Override
    public void render(@NotNull GuiGraphics graphics, int mouseX, int mouseY, float partialTick)
    {
        ClientPlatform.renderBackground(this, graphics, mouseX, mouseY, partialTick);
        graphics.drawCenteredString(font, title, width / 2, top, CentreStyle.TEXT);
        int introY = top + TITLE_HEIGHT;
        for (FormattedCharSequence line : introLines)
        {
            graphics.drawCenteredString(font, line, width / 2, introY, CentreStyle.TEXT);
            introY += LINE_HEIGHT;
        }

        int listBottom = listTop + listHeight;
        graphics.enableScissor(left, listTop, left + contentWidth, listBottom);
        for (Row row : rows)
        {
            row.button().render(graphics, mouseX, mouseY, partialTick);
            int y = listTop + row.y() - scroll + BUTTON_HEIGHT + TEXT_GAP;
            for (FormattedCharSequence line : row.description())
            {
                drawSmall(graphics, line, left, y, CentreStyle.DIM);
                y += smallLineHeight;
            }
        }
        graphics.disableScissor();
        if (rowsHeight > listHeight)
        {
            int bar = Math.max(12, listHeight * listHeight / rowsHeight);
            int barTop = listTop + (listHeight - bar) * scroll / (rowsHeight - listHeight);
            int barLeft = left + contentWidth + SCROLL_BAR_DISTANCE;
            graphics.fill(barLeft, barTop, barLeft + 2, barTop + bar, CentreStyle.MUTED);
        }

        int warningY = listBottom + GAP;
        for (FormattedCharSequence line : warningLines)
        {
            drawSmall(graphics, line, width / 2 - (int) (font.width(line) * smallText / 2F), warningY, CentreStyle.ACCENT);
            warningY += smallLineHeight;
        }
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    private void drawSmall(GuiGraphics graphics, FormattedCharSequence line, int x, int y, int colour)
    {
        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 0F);
        graphics.pose().scale(smallText, smallText, 1F);
        graphics.drawString(font, line, 0, 0, colour);
        graphics.pose().popPose();
    }

    @Override
    public void onClose()
    {
        onCancel.run();
    }
}
