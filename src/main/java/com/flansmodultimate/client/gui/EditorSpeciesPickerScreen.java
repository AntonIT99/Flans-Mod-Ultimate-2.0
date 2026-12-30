package com.flansmodultimate.client.gui;

import com.flansmodultimate.common.species.SpeciesArmors;
import com.flansmodultimate.common.species.SpeciesChoice;
import com.flansmodultimate.common.teams.editor.SpeciesFields;
import com.flansmodultimate.common.types.ArmorType;
import com.flansmodultimate.common.types.SpeciesType;
import com.flansmodultimate.platform.client.ClientPlatform;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Predicate;

/** Picks a species for a class in the Teams editor, or the skins or armors one is drawn with and how many of them have implants or the like. */
@SuppressWarnings("DataFlowIssue") // Screen initializes minecraft before init, callbacks and rendering.
public final class EditorSpeciesPickerScreen extends Screen
{
    private static final int TOP = 65;
    private static final int ROW_HEIGHT = 22;
    /** What a click on the button of an option set goes through; before the first one the species decides. */
    private static final List<Integer> CHANCES = List.of(0, 5, 10, 15, 20, 30, 50, 75, 100);

    private record Row(String id, String name)
    {}

    private final Screen parent;
    private final List<Row> choices;
    private final Predicate<String> chosen;
    private final Consumer<String> onPick;
    private final boolean closes;
    /** The option sets of the species whose looks are marked. */
    private final List<String> sets;
    /** The line of the class the looks belong to. */
    private final JsonObject entry;
    private String query = "";
    private int page;
    private int rows;
    private int left;
    private int panelWidth;

    private EditorSpeciesPickerScreen(Screen parent, Component title, List<Row> choices, Predicate<String> chosen, Consumer<String> onPick, List<String> sets, @Nullable JsonObject entry)
    {
        super(title);
        this.parent = parent;
        this.choices = choices;
        this.chosen = chosen;
        this.onPick = onPick;
        this.sets = sets;
        this.entry = Objects.requireNonNullElseGet(entry, JsonObject::new);
        closes = entry == null;
    }

    /** Lets the player pick one species, human included. */
    public static EditorSpeciesPickerScreen forSpecies(Screen parent, Consumer<String> onPick)
    {
        List<Row> species = new ArrayList<>();
        species.add(new Row(SpeciesType.HUMAN, name(SpeciesType.HUMAN)));
        SpeciesType.values().stream().map(type -> new Row(type.getShortName(), type.getNameComponent().getString())).sorted(Comparator.comparing(Row::name, String.CASE_INSENSITIVE_ORDER)).forEach(species::add);
        return new EditorSpeciesPickerScreen(parent, TeamsEditorScreen.tr("add_species"), species, id -> false, onPick, List.of(), null);
    }

    /** Lets the player mark which skins or armors a species of a class is drawn with. */
    public static EditorSpeciesPickerScreen forLooks(Screen parent, JsonObject entry)
    {
        String species = entry.get(SpeciesFields.NAME).getAsString();
        JsonArray looks = entry.getAsJsonArray(SpeciesFields.LOOKS);
        SpeciesType type = new SpeciesChoice(species, "").findType();
        List<Row> choices = new ArrayList<>();
        if (type != null && type.isArmorBody())
            SpeciesArmors.of(type).forEach(armor -> choices.add(new Row(armor.getShortName(), armor.getNameComponent().getString())));
        else if (type != null)
            type.getSkinNames().forEach(skin -> choices.add(new Row(skin, SpeciesChoice.skinName(skin).getString())));
        return new EditorSpeciesPickerScreen(parent, TeamsEditorScreen.tr("species_looks", name(species)), choices, id -> looks.contains(new JsonPrimitive(id)), id ->
        {
            if (!looks.remove(new JsonPrimitive(id)))
                looks.add(id);
        }, type == null ? List.of() : List.copyOf(type.getOptions().sets().keySet()), entry);
    }

    /** Whether there is more than one skin or armor to choose from. */
    static boolean hasLooks(String species)
    {
        SpeciesType type = new SpeciesChoice(species, "").findType();
        // Without a skin named, humans keep their own, so even a single one is a choice.
        return type != null && (type.isArmorBody() ? SpeciesArmors.of(type) : type.getSkinNames()).size() > (type == SpeciesType.human() ? 0 : 1);
    }

    /** Whether anyone can be drawn as this species with the content that is installed. */
    static boolean isInstalled(String species)
    {
        SpeciesType type = SpeciesType.find(species);
        return SpeciesType.HUMAN.equalsIgnoreCase(species) || type != null && (!type.isArmorBody() || !SpeciesArmors.of(type).isEmpty());
    }

    /** The name of a species as players read it. */
    static String name(String species)
    {
        return new SpeciesChoice(species, "").displayName().getString();
    }

    /** What a species is drawn with, in words. */
    static String describe(JsonArray looks, String species)
    {
        if (looks.isEmpty())
            return name(species);
        List<String> names = new ArrayList<>();
        looks.forEach(look ->
        {
            ArmorType armor = new SpeciesChoice(species, look.getAsString()).findArmor();
            names.add(armor == null ? SpeciesChoice.skinName(look.getAsString()).getString() : armor.getNameComponent().getString());
        });
        return name(species) + ": " + String.join(", ", names);
    }

    @Override
    protected void init()
    {
        panelWidth = Math.min(420, width - 24);
        left = (width - panelWidth) / 2;
        rows = Math.max(1, (height - TOP - 50) / ROW_HEIGHT);
        EditBox search = new EditBox(font, left, 35, panelWidth, 20, TeamsEditorScreen.tr("search"));
        search.setMaxLength(256);
        search.setHint(TeamsEditorScreen.tr("search"));
        search.setValue(query);
        search.setResponder(text ->
        {
            query = text;
            page = 0;
        });
        addRenderableWidget(search);
        addRenderableWidget(Button.builder(Component.literal("<"), button -> page = Math.max(0, page - 1)).bounds(left, height - 42, 25, 20).build());
        addRenderableWidget(Button.builder(Component.literal(">"), button ->
        {
            if ((page + 1) * rows < filtered().size())
                page++;
        }).bounds(left + 30, height - 42, 25, 20).build());
        int setWidth = Math.min(140, (panelWidth - 150) / Math.max(1, sets.size()));
        for (int i = 0; i < sets.size(); i++)
        {
            String set = sets.get(i);
            addRenderableWidget(Button.builder(chanceText(set), button ->
            {
                nextChance(set);
                button.setMessage(chanceText(set));
            }).bounds(left + 60 + i * setWidth, height - 42, setWidth - 5, 20).build());
        }
        addRenderableWidget(Button.builder(TeamsEditorScreen.tr("back"), button -> onClose()).bounds(left + panelWidth - 85, height - 42, 85, 20).build());
    }

    /** How many of those drawn have something of an option set, or -1 when the class leaves it to the species. */
    private int chance(String set)
    {
        JsonObject chances = entry.getAsJsonObject(SpeciesFields.CHANCES);
        return chances == null || !chances.has(set) ? -1 : chances.get(set).getAsInt();
    }

    private Component chanceText(String set)
    {
        int chance = chance(set);
        Component name = Component.translatableWithFallback("gui.flansmodultimate.species.set." + set, SpeciesChoice.skinName(set).getString());
        return name.copy().append(": ").append(chance < 0 ? TeamsEditorScreen.tr("species_usual") : Component.literal(chance + "%"));
    }

    private void nextChance(String set)
    {
        int chance = chance(set);
        JsonObject chances = entry.has(SpeciesFields.CHANCES) ? entry.getAsJsonObject(SpeciesFields.CHANCES) : new JsonObject();
        CHANCES.stream().filter(next -> next > chance).findFirst().ifPresentOrElse(next -> chances.addProperty(set, next), () -> chances.remove(set));
        if (chances.size() == 0)
            entry.remove(SpeciesFields.CHANCES);
        else
            entry.add(SpeciesFields.CHANCES, chances);
    }

    private List<Row> filtered()
    {
        String wanted = query.toLowerCase(Locale.ROOT).trim();
        return choices.stream().filter(row -> (row.name() + ' ' + row.id()).toLowerCase(Locale.ROOT).contains(wanted)).toList();
    }

    @Override
    public boolean mouseClicked(double x, double y, int button)
    {
        if (x >= left && x < left + panelWidth && y >= TOP && y < TOP + rows * ROW_HEIGHT)
        {
            int index = page * rows + ((int) y - TOP) / ROW_HEIGHT;
            List<Row> shown = filtered();
            if (index < shown.size())
            {
                onPick.accept(shown.get(index).id());
                if (closes)
                    onClose();
            }
            return true;
        }
        return super.mouseClicked(x, y, button);
    }

    @Override
    public void render(@NotNull GuiGraphics graphics, int mouseX, int mouseY, float partialTick)
    {
        ClientPlatform.renderBackground(this, graphics, mouseX, mouseY, partialTick);
        graphics.drawCenteredString(font, title, width / 2, 9, 0xFFFFFF);
        if (!closes)
            graphics.drawCenteredString(font, TeamsEditorScreen.tr("species_looks_hint"), width / 2, 21, 0xAABBDD);
        super.render(graphics, mouseX, mouseY, partialTick);
        List<Row> shown = filtered();
        for (int index = page * rows; index < Math.min(shown.size(), (page + 1) * rows); index++)
        {
            Row row = shown.get(index);
            int y = TOP + index % rows * ROW_HEIGHT;
            boolean hovered = mouseX >= left && mouseX < left + panelWidth && mouseY >= y && mouseY < y + ROW_HEIGHT - 2;
            graphics.fill(left, y, left + panelWidth, y + ROW_HEIGHT - 2, hovered ? 0xFF42516A : 0xFF2D394C);
            boolean marked = chosen.test(row.id());
            graphics.drawString(font, font.plainSubstrByWidth((marked ? "✔ " : "") + row.name(), panelWidth - 16), left + 8, y + 6, marked ? 0xFFDD77 : 0xFFFFFF);
        }
    }

    @Override
    public void onClose()
    {
        minecraft.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen()
    {
        return false;
    }
}
