package com.wolffsmod.npcs.client;

import com.wolffsmod.npcs.platform.client.NpcClientPlatform;
import com.wolffsmod.npcs.services.*;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import java.util.*;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.IntConsumer;
import java.util.function.UnaryOperator;

/**
 * Sets up a service NPC: one page with what it offers, one with its rules and places. It works on a copy, which reaches the
 * NPC on Done only.
 */
public final class ServiceEditorScreen extends Screen
{
    private static final String PREFIX = "wolffsmodnpcs.service.edit.";
    private static final int PAGE_WIDTH = 396;
    private static final int ROW = 22;
    private static final int TOP = 60;
    private static final int TEXT_WIDTH = 86;
    private static final int GREY = 0xA0A0A0;
    private static final int WHITE = 0xFFFFFF;
    private static final int RED = 0xFF5555;
    private static final String PRICE_ITEM = "price_item";
    private static final String VEHICLE = "vehicle";

    private record Caption(Component text, int x, int y, int colour)
    {}

    private final Screen parent;
    private final ServiceSettings settings;
    private final Consumer<CompoundTag> save;
    private final List<Caption> captions = new ArrayList<>();
    private boolean rules;
    private int page;

    /**
     * @param settings
     *            what the NPC has now, which stays as it is
     * @param save
     *            sends the changed settings to the server
     */
    public ServiceEditorScreen(Screen parent, ServiceSettings settings, Consumer<CompoundTag> save)
    {
        super(Component.translatable(settings.getKind().key()));
        this.parent = parent;
        this.settings = settings.copy();
        this.save = save;
    }

    private int left()
    {
        return Math.max(2, width / 2 - PAGE_WIDTH / 2);
    }

    private int perPage()
    {
        return Math.max(1, (height - TOP - 58) / ROW);
    }

    /** Lines that are paged through: the offers, or the marked spots beside the rules. */
    private int lines()
    {
        return rules ? settings.getSpots().size() : settings.getOffers().size();
    }

    private int pages()
    {
        return Math.max(1, Mth.positiveCeilDiv(lines(), perPage()));
    }

    @Override
    protected void init()
    {
        captions.clear();
        page = Mth.clamp(page, 0, pages() - 1);
        addRenderableWidget(Button.builder(Component.translatable(PREFIX + "help"), pressed -> {}).bounds(left() + PAGE_WIDTH - 20, 22, 20, 18)
            .tooltip(Tooltip.create(Component.translatable(settings.getKind().key() + ".help"))).build());
        tab("offers", false, width / 2 - 102);
        tab("rules", true, width / 2 + 2);
        if (rules)
        {
            rules();
            if (settings.getKind().usesSpots())
                spots();
        }
        else
            offers();
        if (pages() > 1)
        {
            addRenderableWidget(Button.builder(Component.literal("<"), pressed -> turn(-1)).bounds(width / 2 - 60, height - 50, 20, 20).build()).active = page > 0;
            addRenderableWidget(Button.builder(Component.literal(">"), pressed -> turn(1)).bounds(width / 2 + 40, height - 50, 20, 20).build()).active = page < pages() - 1;
            captions.add(new Caption(Component.translatable("wolffsmodnpcs.picker.page", page + 1, pages()), width / 2 - 22, height - 44, GREY));
        }
        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, pressed ->
        {
            save.accept(settings.save(new CompoundTag()));
            onClose();
        }).bounds(width / 2 - 152, height - 26, 150, 20).build());
        addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, pressed -> onClose()).bounds(width / 2 + 2, height - 26, 150, 20).build());
    }

    private void tab(String name, boolean opensRules, int x)
    {
        Button button = Button.builder(Component.translatable(PREFIX + name), pressed ->
        {
            rules = opensRules;
            page = 0;
            rebuildWidgets();
        }).bounds(x, 22, 100, 18).tooltip(tip(name)).build();
        button.active = rules != opensRules;
        addRenderableWidget(button);
    }

    private static Tooltip tip(String name)
    {
        return Tooltip.create(Component.translatable(PREFIX + name + ".tip"));
    }

    private void turn(int pagesOn)
    {
        page += pagesOn;
        rebuildWidgets();
    }

    // Offers

    private void offers()
    {
        ServiceKind kind = settings.getKind();
        for (int index = page * perPage(); index < Math.min(lines(), (page + 1) * perPage()); index++)
            offer(kind, index, TOP + (index - page * perPage()) * ROW);
        if (!kind.fixedOffers())
        {
            Button add = Button.builder(Component.translatable(PREFIX + "add"), pressed ->
            {
                settings.getOffers().add(ServiceOffer.empty());
                page = pages() - 1;
                rebuildWidgets();
            }).bounds(left() + PAGE_WIDTH - 90, height - 50, 90, 20).tooltip(tip("add")).build();
            add.active = lines() < ServiceSettings.MAX_OFFERS;
            addRenderableWidget(add);
        }
    }

    private void offer(ServiceKind kind, int index, int y)
    {
        ServiceOffer offer = settings.getOffers().get(index);
        boolean first = index == page * perPage();
        int x = left();
        if (kind.fixedOffers())
        {
            captions.add(new Caption(Component.translatable(WorkshopTask.values()[index].key()), x, y + 6, WHITE));
            x += TEXT_WIDTH * 2 + 26;
        }
        else
        {
            heading(first, "label", x);
            text(x, y, TEXT_WIDTH, offer.label(), "label", value -> change(index, old -> old.withLabel(value)));
            x += TEXT_WIDTH + 4;
            String contentKey = "content." + kind.name().toLowerCase(Locale.ROOT);
            heading(first, contentKey, x);
            if (kind == ServiceKind.CHAUFFEUR)
                place(x, y, TEXT_WIDTH + 20, offer.spot(), contentKey, spot -> change(index, old -> old.withSpot(spot)));
            else
            {
                text(x, y, TEXT_WIDTH, offer.content(), contentKey, value -> change(index, old -> old.withContent(value)));
                picker(x + TEXT_WIDTH + 1, y, contentKey, choose -> ServiceChoices.content(kind, () -> settings.getOffers().get(index).content(), choose),
                    value -> change(index, old -> old.withContent(value)));
            }
            x += TEXT_WIDTH + 24;
        }
        if (kind == ServiceKind.FIRE_SUPPORT)
        {
            heading(first, "amount", x);
            number(x, y, 24, offer.amount(), "amount", value -> change(index, old -> old.withAmount(value)));
        }
        x += 28;
        if (!kind.isJob())
        {
            heading(first, PRICE_ITEM, x);
            text(x, y, TEXT_WIDTH, offer.priceItem(), PRICE_ITEM, value -> change(index, old -> old.withPriceItem(value)));
            picker(x + TEXT_WIDTH + 1, y, PRICE_ITEM, choose -> ServiceChoices.items(stack -> true, choose), value -> change(index, old -> old.withPrice(value, Math.max(1, old.priceCount()))));
            x += TEXT_WIDTH + 22;
            heading(first, "price_count", x);
            number(x, y, 32, offer.priceCount(), "price_count", value -> change(index, old -> old.withPrice(old.priceItem(), value)));
        }
        if (!kind.fixedOffers())
            delete(left() + PAGE_WIDTH - 18, y, () -> settings.getOffers().remove(index));
    }

    private void change(int index, UnaryOperator<ServiceOffer> change)
    {
        settings.getOffers().set(index, change.apply(settings.getOffers().get(index)));
    }

    private void heading(boolean first, String name, int x)
    {
        if (first)
            captions.add(new Caption(Component.translatable(PREFIX + name), x + 1, TOP - 11, GREY));
    }

    // Rules and places

    private void rules()
    {
        int x = left();
        int y = TOP;
        for (ServiceValue value : settings.getKind().getDefaults().keySet())
        {
            Tooltip tooltip = Tooltip.create(Component.translatable(value.key() + ".tip"));
            if (value == ServiceValue.CUSTOMERS)
            {
                CycleButton<Integer> button = CycleButton.<Integer>builder(choice -> Component.translatable(value.key() + "." + choice)).withValues(0, 1).withInitialValue(settings.get(value)).create(x,
                    y, 186, 20, Component.translatable(value.key()), (pressed, choice) -> settings.set(value, choice));
                button.setTooltip(tooltip);
                addRenderableWidget(button);
            }
            else
            {
                captions.add(new Caption(Component.translatable(value.key()), x, y + 6, WHITE));
                number(x + 146, y, 40, settings.get(value), number -> settings.set(value, number)).setTooltip(tooltip);
            }
            y += ROW;
        }
        if (settings.getKind() == ServiceKind.CHAUFFEUR)
        {
            captions.add(new Caption(Component.translatable(PREFIX + VEHICLE), x, y + 6, WHITE));
            text(x + 60, y, 107, settings.getVehicle(), VEHICLE, settings::setVehicle);
            picker(x + 168, y, VEHICLE, choose -> ServiceChoices.vehicles(ServiceKind.CHAUFFEUR, choose), settings::setVehicle);
        }
    }

    @SuppressWarnings("java:S5413") // The spots are a list and the int is an index: removing by index is meant.
    private void spots()
    {
        int x = left() + 200;
        heading(true, "spots." + settings.getKind().name().toLowerCase(Locale.ROOT), x);
        for (int index = page * perPage(); index < Math.min(lines(), (page + 1) * perPage()); index++)
        {
            int spot = index;
            int y = TOP + (index - page * perPage()) * ROW;
            place(x, y, PAGE_WIDTH - 200 - 22, settings.getSpots().get(index), "spot", place ->
            {
                if (place != null)
                    settings.getSpots().set(spot, place);
            });
            delete(left() + PAGE_WIDTH - 18, y, () -> settings.getSpots().remove(spot));
        }
        Button add = Button.builder(Component.translatable(PREFIX + "add_spot"), pressed ->
        {
            here().ifPresent(settings.getSpots()::add);
            page = pages() - 1;
            rebuildWidgets();
        }).bounds(left() + PAGE_WIDTH - 90, height - 50, 90, 20).tooltip(tip("add_spot")).build();
        // A chauffeur has a single vehicle, and so a single parking spot.
        add.active = lines() < (settings.getKind() == ServiceKind.CHAUFFEUR ? 1 : ServiceSettings.MAX_SPOTS);
        addRenderableWidget(add);
    }

    /** Where the builder stands and looks, to the middle of the block. */
    private static Optional<ServiceSpot> here()
    {
        LocalPlayer player = Minecraft.getInstance().player;
        return player == null ? Optional.empty() : Optional.of(new ServiceSpot(player.getBlockX() + 0.5D, player.getBlockY(), player.getBlockZ() + 0.5D, Math.round(Mth.wrapDegrees(player.getYRot()))));
    }

    // Controls

    private EditBox text(int x, int y, int boxWidth, String value, String name, Consumer<String> changed)
    {
        EditBox box = new EditBox(font, x, y, boxWidth, 18, Component.translatable(PREFIX + name));
        box.setMaxLength(512);
        box.setValue(value);
        NpcClientPlatform.moveCursorToStart(box);
        box.setResponder(changed);
        box.setTooltip(tip(name));
        return addRenderableWidget(box);
    }

    private void number(int x, int y, int boxWidth, int value, String name, IntConsumer changed)
    {
        number(x, y, boxWidth, value, changed).setTooltip(tip(name));
    }

    private AbstractWidget number(int x, int y, int boxWidth, int value, IntConsumer changed)
    {
        EditBox box = new EditBox(font, x, y, boxWidth, 18, Component.empty());
        box.setMaxLength(5);
        box.setValue(Integer.toString(value));
        box.setFilter(text -> text.chars().allMatch(Character::isDigit));
        box.setResponder(text -> changed.accept(text.isEmpty() ? 0 : Integer.parseInt(text)));
        return addRenderableWidget(box);
    }

    /** A box with the coordinates of a place, and a button that writes the builder's own into it. */
    private void place(int x, int y, int boxWidth, @Nullable ServiceSpot spot, String name, Consumer<ServiceSpot> changed)
    {
        EditBox box = text(x, y, boxWidth - 36, spot == null ? "" : spot.text(), name, value -> {});
        box.setResponder(value ->
        {
            Optional<ServiceSpot> read = ServiceSpot.parse(value);
            box.setTextColor(read.isPresent() || value.isBlank() ? WHITE : RED);
            if (read.isPresent() || value.isBlank())
                changed.accept(read.orElse(null));
        });
        addRenderableWidget(Button.builder(Component.translatable(PREFIX + "here"), pressed -> here().ifPresent(place -> box.setValue(place.text()))).bounds(x + boxWidth - 35, y - 1, 35, 20)
            .tooltip(tip("here")).build());
    }

    private void picker(int x, int y, String name, Function<Consumer<String>, List<ServicePickerScreen.Entry>> entries, Consumer<String> chosen)
    {
        addRenderableWidget(Button.builder(Component.literal("…"), pressed -> Minecraft.getInstance().setScreen(new ServicePickerScreen(this, Component.translatable(PREFIX + name), entries.apply(chosen))))
            .bounds(x, y - 1, 18, 20).tooltip(tip("pick")).build());
    }

    private void delete(int x, int y, Runnable delete)
    {
        addRenderableWidget(Button.builder(Component.literal("x"), pressed ->
        {
            delete.run();
            rebuildWidgets();
        }).bounds(x, y - 1, 18, 20).tooltip(tip("delete")).build());
    }

    @Override
    public void onClose()
    {
        Minecraft.getInstance().setScreen(parent);
    }

    @Override
    public void render(@NotNull GuiGraphics graphics, int mouseX, int mouseY, float partialTick)
    {
        NpcClientPlatform.renderBackground(this, graphics, mouseX, mouseY, partialTick);
        super.render(graphics, mouseX, mouseY, partialTick);
        graphics.drawCenteredString(font, title, width / 2, 8, WHITE);
        for (Caption caption : captions)
            graphics.drawString(font, caption.text(), caption.x(), caption.y(), caption.colour());
        if (!rules && settings.getOffers().isEmpty())
            graphics.drawCenteredString(font, Component.translatable(PREFIX + "no_offers"), width / 2, TOP + 6, GREY);
    }

    @Override
    public boolean isPauseScreen()
    {
        return false;
    }
}
