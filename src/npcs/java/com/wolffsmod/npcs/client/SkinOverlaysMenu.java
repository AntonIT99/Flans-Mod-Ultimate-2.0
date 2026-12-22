package com.wolffsmod.npcs.client;

import com.wolffsmod.npcs.model.SkinOverlay;
import com.wolffsmod.npcs.model.SkinOverlays;
import noppes.npcs.shared.client.gui.components.GuiBasic;
import noppes.npcs.shared.client.gui.components.GuiButtonNop;
import noppes.npcs.shared.client.gui.components.GuiButtonYesNo;
import noppes.npcs.shared.client.gui.components.GuiLabel;
import noppes.npcs.shared.client.gui.components.GuiTextFieldNop;
import noppes.npcs.shared.client.gui.listeners.ITextfieldListener;

import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * Edits an NPC's overlay layers, one at a time, on its client copy of the display data; the Display page sends them to the
 * server with the rest of the page.
 */
public final class SkinOverlaysMenu extends GuiBasic implements ITextfieldListener
{
    private static final String PREFIX = "wolffsmodnpcs.overlays.";
    private static final int PREVIOUS = 0;
    private static final int NEXT = 1;
    private static final int ADD = 2;
    private static final int REMOVE = 3;
    private static final int GLOWING = 4;
    private static final int CLOSE = 5;
    private static final int TEXTURE = 0;
    private static final int COLOR = 1;
    private static final int OPACITY = 2;
    private static final int SIZE = 3;
    private static final int OFFSET_X = 4;
    private static final int OFFSET_Y = 5;
    private static final int OFFSET_Z = 6;
    private static final int SCROLL_X = 7;
    private static final int SCROLL_Y = 8;
    private static final int SCALE_X = 9;
    private static final int SCALE_Y = 10;
    private static final int FIELDS = 92;
    private static final int ROW = 23;

    private final SkinOverlays overlays;
    private int selected;

    public SkinOverlaysMenu(SkinOverlays overlays)
    {
        this.overlays = overlays;
        imageWidth = 256;
        imageHeight = 216;
        setBackground("menubg.png");
    }

    @Override
    public void init()
    {
        super.init();
        List<SkinOverlay> layers = overlays.layers();
        selected = Math.max(0, Math.min(selected, layers.size() - 1));
        int left = guiLeft + 8;
        int top = guiTop + 8;
        addLabel(new GuiLabel(0, layers.isEmpty() ? Component.translatable(PREFIX + "none").getString() : Component.translatable(PREFIX + "layer", selected + 1, layers.size()).getString(),
            left, top + 5));
        addButton(button(PREVIOUS, guiLeft + 160, top, 20, "<", !layers.isEmpty() && selected > 0));
        addButton(button(NEXT, guiLeft + 182, top, 20, ">", selected < layers.size() - 1));
        addButton(button(ADD, guiLeft + 204, top, 20, "+", layers.size() < SkinOverlays.MAX_LAYERS));
        addButton(button(REMOVE, guiLeft + 226, top, 20, "-", !layers.isEmpty()));
        addButton(new GuiButtonNop(this, CLOSE, guiLeft + 168, guiTop + 188, 80, 20, "gui.close"));
        if (layers.isEmpty())
            return;
        SkinOverlay layer = layers.get(selected);
        int y = top + ROW;
        label(1, "texture", left, y);
        addTextField(new GuiTextFieldNop(TEXTURE, this, guiLeft + FIELDS, y, 156, 20, layer.getTexture()));
        getTextField(TEXTURE).setMaxLength(256);
        y += ROW;
        label(2, "glowing", left, y);
        addButton(new GuiButtonYesNo(this, GLOWING, guiLeft + FIELDS, y, 45, 20, layer.isGlowing()));
        label(3, "color", guiLeft + 146, y);
        addTextField(new GuiTextFieldNop(COLOR, this, guiLeft + 188, y, 60, 20, String.format("%06X", layer.getColor())));
        y += ROW;
        label(4, "opacity", left, y);
        number(OPACITY, guiLeft + FIELDS, y, layer.getOpacity(), 0, 100, 100);
        label(5, "size", guiLeft + 146, y);
        number(SIZE, guiLeft + 188, y, layer.getSize(), SkinOverlay.MIN_SIZE, SkinOverlay.MAX_SIZE, 100);
        y += ROW;
        label(6, "offset", left, y);
        signed(OFFSET_X, guiLeft + FIELDS, y, layer.getOffsetX());
        signed(OFFSET_Y, guiLeft + FIELDS + 44, y, layer.getOffsetY());
        signed(OFFSET_Z, guiLeft + FIELDS + 88, y, layer.getOffsetZ());
        y += ROW;
        label(7, "scroll", left, y);
        signed(SCROLL_X, guiLeft + FIELDS, y, layer.getScrollX());
        signed(SCROLL_Y, guiLeft + FIELDS + 44, y, layer.getScrollY());
        y += ROW;
        label(8, "texture_scale", left, y);
        number(SCALE_X, guiLeft + FIELDS, y, layer.getTextureScaleX(), SkinOverlay.MIN_TEXTURE_SCALE, SkinOverlay.MAX_TEXTURE_SCALE, 100);
        number(SCALE_Y, guiLeft + FIELDS + 44, y, layer.getTextureScaleY(), SkinOverlay.MIN_TEXTURE_SCALE, SkinOverlay.MAX_TEXTURE_SCALE, 100);
    }

    @Override
    public void buttonEvent(GuiButtonNop button)
    {
        switch (button.id)
        {
            case PREVIOUS -> selected--;
            case NEXT -> selected++;
            case ADD ->
            {
                if (overlays.add() != null)
                    selected = overlays.layers().size() - 1;
            }
            case REMOVE -> overlays.remove(selected);
            case GLOWING ->
            {
                current().setGlowing(((GuiButtonYesNo) button).getBoolean());
                return;
            }
            case CLOSE ->
            {
                close();
                return;
            }
            default ->
            {
                return;
            }
        }
        init();
    }

    @Override
    public void unFocused(GuiTextFieldNop field)
    {
        if (overlays.layers().isEmpty())
            return;
        SkinOverlay layer = current();
        switch (field.id)
        {
            case TEXTURE -> layer.setTexture(field.getValue().trim());
            case COLOR -> layer.setColor(parseColor(field.getValue(), layer.getColor()));
            case OPACITY -> layer.setOpacity(field.getInteger());
            case SIZE -> layer.setSize(field.getInteger());
            case OFFSET_X, OFFSET_Y, OFFSET_Z ->
            {
                layer.setOffset(value(OFFSET_X, layer.getOffsetX()), value(OFFSET_Y, layer.getOffsetY()), value(OFFSET_Z, layer.getOffsetZ()));
                show(OFFSET_X, layer.getOffsetX());
                show(OFFSET_Y, layer.getOffsetY());
                show(OFFSET_Z, layer.getOffsetZ());
            }
            case SCROLL_X, SCROLL_Y ->
            {
                layer.setScroll(value(SCROLL_X, layer.getScrollX()), value(SCROLL_Y, layer.getScrollY()));
                show(SCROLL_X, layer.getScrollX());
                show(SCROLL_Y, layer.getScrollY());
            }
            case SCALE_X, SCALE_Y -> layer.setTextureScale(getTextField(SCALE_X).getInteger(), getTextField(SCALE_Y).getInteger());
            default ->
            {
                // No other fields.
            }
        }
        if (field.id == COLOR)
            field.setValue(String.format("%06X", layer.getColor()));
    }

    /** @return the colour the text names in hexadecimal, with or without a leading #, or the fallback */
    static int parseColor(String text, int fallback)
    {
        String hex = text.trim().replaceFirst("^#", "");
        try
        {
            return hex.isEmpty() || hex.length() > 6 ? fallback : Integer.parseInt(hex, 16);
        }
        catch (NumberFormatException exception)
        {
            return fallback;
        }
    }

    private SkinOverlay current()
    {
        return overlays.layers().get(selected);
    }

    /** @return the whole number in a field that takes a sign, or the fallback when it holds none */
    private int value(int id, int fallback)
    {
        return parseInt(getTextField(id).getValue(), fallback);
    }

    static int parseInt(String text, int fallback)
    {
        try
        {
            return Integer.parseInt(text.trim());
        }
        catch (NumberFormatException exception)
        {
            return fallback;
        }
    }

    private void show(int id, int value)
    {
        getTextField(id).setValue(Integer.toString(value));
    }

    private GuiButtonNop button(int id, int x, int y, int width, String text, boolean enabled)
    {
        GuiButtonNop button = new GuiButtonNop(this, id, x, y, width, 20, text);
        button.setEnabled(enabled);
        return button;
    }

    private void label(int id, String key, int x, int y)
    {
        GuiLabel label = new GuiLabel(id, PREFIX + key, x, y + 5);
        label.setTooltip(Tooltip.create(Component.translatable(PREFIX + key + ".help")));
        addLabel(label);
    }

    /** Adds a field for a whole number that may be negative, which Custom NPCs' number fields do not let be typed. */
    private void signed(int id, int x, int y, int value)
    {
        addTextField(new GuiTextFieldNop(id, this, x, y, 40, 20, Integer.toString(value)));
    }

    private void number(int id, int x, int y, int value, int min, int max, int fallback)
    {
        GuiTextFieldNop field = new GuiTextFieldNop(id, this, x, y, 40, 20, Integer.toString(value));
        field.setMinMaxDefault(min, max, fallback);
        addTextField(field);
    }
}
