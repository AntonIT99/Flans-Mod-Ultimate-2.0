package com.flansmodultimate.client.gui.centre;

import com.flansmodultimate.api.client.commandcentre.CommandCentreRow;
import com.flansmodultimate.client.model.ChosenSkins;
import com.flansmodultimate.common.abilities.AbilityAlignment;
import com.flansmodultimate.common.species.Species;
import com.flansmodultimate.common.species.SpeciesChoice;
import com.flansmodultimate.common.species.SpeciesLook;
import com.flansmodultimate.common.species.SpeciesOptions;
import com.flansmodultimate.common.types.SpeciesType;
import com.flansmodultimate.compat.customnpcs.CustomNpcsParts;
import com.flansmodultimate.platform.client.ClientPlatform;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Makes the look of someone within their species: the skin, a male or a female body, the size, and one entry of every group of
 * options, with a figure that can be turned and seen from nearby. Hands the look back to the screen that opened it. Client only.
 */
public final class SpeciesLookScreen extends Screen
{
    private static final String KEY = "gui.flansmodultimate.species.";
    private static final int MARGIN = 10;
    private static final int TOP = 26;
    private static final int FOOTER = 34;
    private static final int BUTTON_HEIGHT = 20;
    private static final int SMALL_BUTTON = 16;
    private static final int SWATCH = 14;
    private static final int GAP = 4;
    private static final int LINE_SPACE = 12;
    private static final int SEARCH_HEIGHT = 16;
    private static final int SEARCH_SPACE = 20;
    private static final int TOOLTIP_WIDTH = 180;
    private static final String SKIN_GROUP = "skin";
    private static final String OWN_SKIN = "own_skin";
    private static final String NOTHING = "nothing";
    private static final String BODY = "body";
    private static final String MALE = "male";
    private static final String FEMALE = "female";
    /** The size is set between the rows of the body and the bottom. */
    private static final int BODY_ROWS = 2;
    /** Turned a little, so that the face and one side are seen. */
    private static final float FIRST_ANGLE = 155F;
    private static final float DEGREES_PER_PIXEL = 1.5F;
    private static final float HEADROOM = 1.15F;
    private static final int NEAREST = 3;
    /** Colours to give the parts of another mod, which names none. */
    private static final Map<String, Integer> PLAIN_COLOURS = plainColours();

    private final Screen parent;
    private final SpeciesType species;
    private final Consumer<SpeciesChoice> onDone;
    private final List<CustomNpcsParts.PartGroup> parts;
    private final RandomSource random = RandomSource.create();
    private String skin;
    private SpeciesLook look;
    /** The side of the one who gets the look, or null when that does not matter, as for an NPC. */
    @Nullable
    private final AbilityAlignment alignment;
    /** The group whose entries are listed. */
    private String shown;
    private int groupScroll;
    private int entryScroll;
    private float angle = FIRST_ANGLE;
    private int zoom = 1;
    @Nullable
    private SpeciesFigure figure;
    private List<Swatch> swatches = List.of();
    private String query = StringUtils.EMPTY;
    private final SkinMenu skinMenu = new SkinMenu();
    private List<CommandCentreRow> skinRows = List.of();
    /** Whether the skin picked from the web was there when the lists were made. */
    private ChosenSkins.State skinState = ChosenSkins.State.READY;

    /**
     * A colour to click on.
     *
     * @param rgb
     *            the colour, or null for the one that is there without a choice
     */
    private record Swatch(String name, @Nullable Integer rgb, int x, int y, boolean selected)
    {
        boolean contains(double mouseX, double mouseY)
        {
            return mouseX >= x && mouseX < x + SWATCH && mouseY >= y && mouseY < y + SWATCH;
        }
    }

    /**
     * @param parent
     *            the screen to go back to
     * @param choice
     *            what is shown at first, of a species that {@link #isOffered} has something for
     * @param alignment
     *            the side of the player who gets the look, which some options need, or null for someone who can have all of them
     * @param onDone
     *            takes the look that was made; not called when the player goes back without one
     */
    public SpeciesLookScreen(Screen parent, SpeciesChoice choice, @Nullable AbilityAlignment alignment, Consumer<SpeciesChoice> onDone)
    {
        super(Component.translatable(KEY + "customize.title"));
        this.parent = parent;
        this.onDone = onDone;
        this.alignment = alignment;
        species = choice.findType() == null ? SpeciesType.human() : choice.findType();
        skin = species.getSkinNames().contains(choice.skin()) || ownSkin() ? choice.skin() : species.getSkinNames().stream().findFirst().orElse(StringUtils.EMPTY);
        look = species.clean(choice.look());
        if (alignment != null)
            look = species.getOptions().allowed(look, () -> alignment);
        parts = species.isHumanoidBody() ? CustomNpcsParts.groups() : List.of();
        shown = groupNames().stream().findFirst().orElse(SKIN_GROUP);
    }

    /** Whether there is more to choose for a species than one of its skins. */
    public static boolean isOffered(@Nullable SpeciesType species)
    {
        return species != null && !species.isArmorBody()
            && (species.hasFemaleBody() || species.getSizeRange() > 0 || !species.getOptions().groups().isEmpty() || SkinChoices.isOffered(species));
    }

    private static Map<String, Integer> plainColours()
    {
        Map<String, Integer> colours = new LinkedHashMap<>();
        for (String colour : "1c1a19 3b2417 5a3b1c 8a5a2b b98a4a e0c27a c8c8c8 f4f4f4 7a1f1a c23b22 d9782d e8c832 3f7d3a 2e6f8e 2b3f8c 6a3a8c d77fa1".split(" "))
            colours.put(colour, SpeciesOptions.parseColour(colour));
        return colours;
    }

    private static Component tr(String key, Object... args)
    {
        return Component.translatable(KEY + key, args);
    }

    /** Whether the skin of the player is one of the choices. */
    private boolean ownSkin()
    {
        return species == SpeciesType.human();
    }

    /** Whether the options of the species are painted on the skin; one the player brings along or picked stays as it is. */
    private boolean isPainted()
    {
        return look.texture().isEmpty() && (!ownSkin() || !skin.isEmpty());
    }

    /** Whether anything of a group is seen: painted on the skin, worn, or painted on the parts the species adds. */
    private boolean isSeen(SpeciesOptions.Group group)
    {
        return isPainted() || group.isWorn() || !ownSkin() && group.entries().values().stream().anyMatch(entry -> entry.modelTexture() != null);
    }

    private List<String> groupNames()
    {
        List<String> names = new ArrayList<>();
        if (SkinChoices.isOffered(species) || species.getSkinNames().size() > 1)
            names.add(SKIN_GROUP);
        if (species.getSizeRange() > 0 || species.hasFemaleBody())
            names.add(BODY);
        species.getOptions().groups().stream().filter(group -> isSeen(group) && (alignment == null || alignment.leansTo(group.side())) && !group.entries(look.female()).isEmpty()).map(SpeciesOptions.Group::name).forEach(names::add);
        parts.stream().map(CustomNpcsParts.PartGroup::option).forEach(names::add);
        return names;
    }

    @Nullable
    private SpeciesOptions.Group shownGroup()
    {
        return species.getOptions().group(shown);
    }

    @Nullable
    private CustomNpcsParts.PartGroup partGroup(String name)
    {
        return parts.stream().filter(group -> group.option().equals(name)).findFirst().orElse(null);
    }

    /** The name of a group. Those only one content pack has are shown as the pack writes them. */
    private Component groupName(String name)
    {
        CustomNpcsParts.PartGroup group = partGroup(name);
        return group == null ? Component.translatableWithFallback(KEY + "group." + name, SpeciesChoice.skinName(name).getString()) : Component.translatable(KEY + "group.cnpc", group.name());
    }

    private static Component entryName(String name)
    {
        return Component.translatableWithFallback(KEY + "entry." + name, SpeciesChoice.skinName(name).getString());
    }

    /** What is chosen in a group, for the line below its name. */
    private Component chosenName(String name)
    {
        if (name.equals(SKIN_GROUP))
        {
            if (!look.texture().isEmpty())
                return SkinChoices.name(species, look.texture());
            return skin.isEmpty() ? tr(OWN_SKIN) : entryName(skin);
        }
        if (name.equals(BODY))
        {
            if (!species.hasFemaleBody())
                return sizeText();
            return tr(look.female() ? FEMALE : MALE);
        }
        CustomNpcsParts.PartGroup foreign = partGroup(name);
        if (foreign != null)
        {
            String picked = pickedPart(name);
            return foreign.parts().stream().filter(part -> part.id().equals(picked)).findFirst().map(CustomNpcsParts.Part::name).orElse(tr(NOTHING));
        }
        SpeciesOptions.Group group = species.getOptions().group(name);
        SpeciesOptions.Entry entry = group == null ? null : species.getOptions().entry(look, group);
        return entry == null ? tr(NOTHING) : entryName(entry.name());
    }

    private String pickedPart(String group)
    {
        SpeciesLook.Pick pick = look.options().get(group);
        return pick == null ? SpeciesLook.NONE : pick.name();
    }

    /** The colour a group has now, as the stripe beside its name, or 0 when it has none. */
    private int chosenColour(String name)
    {
        SpeciesLook.Pick pick = look.options().get(name);
        if (partGroup(name) != null)
        {
            Integer colour = pick == null || pick.colour().isEmpty() ? null : SpeciesOptions.parseColour(pick.colour());
            return colour == null ? 0 : colour;
        }
        SpeciesOptions.Group group = species.getOptions().group(name);
        if (group == null || group.colours().isEmpty() || species.getOptions().entry(look, group) == null)
            return 0;
        return group.colours().get(species.getOptions().colour(look, group));
    }

    @Override
    protected void init()
    {
        List<String> groups = groupNames();
        showOneOf(groups);
        int column = columnWidth();
        int bottom = height - FOOTER;
        List<CommandCentreRow> groupRows = groups.stream().map(name -> CommandCentreRow.of(name, groupName(name), chosenName(name)).withColour(chosenColour(name)).selected(name.equals(shown))).toList();
        addRenderableWidget(new CentreList(new ScreenRectangle(MARGIN, TOP, column, bottom - TOP), groupRows, Component.empty(), groupScroll, this::showGroup, value -> groupScroll = value));

        int middle = 2 * MARGIN + column;
        swatches = swatches(middle, column);
        int top = swatches.isEmpty() ? TOP : swatches.get(swatches.size() - 1).y() + SWATCH + GAP;
        boolean searched = shown.equals(SKIN_GROUP) && SkinChoices.isOffered(species);
        List<CommandCentreRow> rows = entryRows();
        skinRows = searched ? rows : List.of();
        if (searched)
        {
            addSearch(middle, column);
            top += SEARCH_SPACE;
            top += addBackRow(middle, top, column);
        }
        int listBottom = shown.equals(BODY) ? Math.min(bottom, top + BODY_ROWS * CentreList.ROW_HEIGHT) : bottom;
        if (!shown.equals(BODY) || !rows.isEmpty())
            addRenderableWidget(new CentreList(new ScreenRectangle(middle, top, column, listBottom - top), rows, searched ? tr("none_found") : Component.empty(), entryScroll, this::pick, value -> entryScroll = value));
        if (shown.equals(BODY) && species.getSizeRange() > 0)
        {
            int y = rows.isEmpty() ? top : listBottom + GAP;
            addSmallButton("-", middle, y + LINE_SPACE, () -> resize(-1)).active = look.size() > -species.getSizeRange();
            addSmallButton("+", middle + column - SMALL_BUTTON, y + LINE_SPACE, () -> resize(1)).active = look.size() < species.getSizeRange();
        }

        int right = 3 * MARGIN + 2 * column;
        addSmallButton("-", right + column - 2 * SMALL_BUTTON - GAP, bottom - SMALL_BUTTON - 3, () -> zoom--).active = zoom > 1;
        addSmallButton("+", right + column - SMALL_BUTTON - 3, bottom - SMALL_BUTTON - 3, () -> zoom++).active = zoom < NEAREST;

        int button = Math.min(100, (width - 2 * MARGIN - 3 * GAP) / 4);
        int x = width / 2 - 2 * button - GAP * 3 / 2;
        addFooterButton(tr("random"), x, button, this::randomize);
        addFooterButton(tr("reset"), x + button + GAP, button, this::reset);
        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, ignored -> finish()).bounds(x + 2 * (button + GAP), height - 26, button, BUTTON_HEIGHT).build());
        addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, ignored -> onClose()).bounds(x + 3 * (button + GAP), height - 26, button, BUTTON_HEIGHT).build());
        dressFigure();
        skinState = SkinChoices.state(look);
    }

    /** Leaves a group that is no longer offered. */
    private void showOneOf(List<String> groups)
    {
        if (!groups.contains(shown))
            shown = groups.isEmpty() ? SKIN_GROUP : groups.get(0);
    }

    /** Adds the line that leads out of a submenu of skins, and returns the room it takes. */
    private int addBackRow(int left, int top, int room)
    {
        CommandCentreRow back = skinMenu.back();
        if (back == null)
            return 0;
        addRenderableWidget(new CentreList(new ScreenRectangle(left, top, room, CentreList.ROW_HEIGHT - 2), List.of(back), Component.empty(), 0, this::pick, value ->
        {
        }));
        return CentreList.ROW_HEIGHT;
    }

    private void addSearch(int left, int room)
    {
        EditBox search = new EditBox(font, left, TOP, room, SEARCH_HEIGHT, SkinChoices.hint());
        search.setHint(SkinChoices.hint());
        search.setMaxLength(SkinChoices.maxQuery());
        search.setValue(query);
        search.setResponder(text ->
        {
            if (text.equals(query))
                return;
            query = text;
            entryScroll = 0;
            rebuild();
        });
        addRenderableWidget(search);
        // Typing rebuilds the screen, and must be able to go on.
        if (!query.isEmpty())
            setInitialFocus(search);
    }

    /** Tells when the skin from the web has come, or that it could not be loaded. */
    @Override
    public void tick()
    {
        if (skinState != SkinChoices.state(look))
            rebuild();
    }

    private Button addSmallButton(String text, int x, int y, Runnable action)
    {
        return addRenderableWidget(Button.builder(Component.literal(text), ignored ->
        {
            action.run();
            rebuild();
        }).bounds(x, y, SMALL_BUTTON, SMALL_BUTTON).build());
    }

    private void addFooterButton(Component text, int x, int buttonWidth, Runnable action)
    {
        addRenderableWidget(Button.builder(text, ignored ->
        {
            action.run();
            rebuild();
        }).bounds(x, height - 26, buttonWidth, BUTTON_HEIGHT).build());
    }

    private int columnWidth()
    {
        return (width - 4 * MARGIN) / 3;
    }

    private void rebuild()
    {
        clearWidgets();
        init();
    }

    private List<CommandCentreRow> skinRows()
    {
        List<CommandCentreRow> rows = new ArrayList<>();
        boolean usual = look.texture().isEmpty();
        if (ownSkin())
            rows.add(row(StringUtils.EMPTY, tr(OWN_SKIN), usual && skin.isEmpty()).withColour(SpeciesScreen.AVAILABLE));
        species.getSkinNames().forEach(name -> rows.add(row(name, entryName(name), usual && name.equals(skin)).withColour(SpeciesScreen.AVAILABLE)));
        return SkinChoices.rows(skinMenu, species, rows, look, SpeciesLook.DEFAULT, query);
    }

    private List<CommandCentreRow> entryRows()
    {
        List<CommandCentreRow> rows = new ArrayList<>();
        if (shown.equals(SKIN_GROUP))
            return skinRows();
        if (shown.equals(BODY))
        {
            if (species.hasFemaleBody())
            {
                rows.add(row(MALE, tr(MALE), !look.female()));
                rows.add(row(FEMALE, tr(FEMALE), look.female()));
            }
            return rows;
        }
        CustomNpcsParts.PartGroup foreign = partGroup(shown);
        if (foreign != null)
        {
            String picked = pickedPart(shown);
            rows.add(row(SpeciesLook.NONE, tr(NOTHING), picked.equals(SpeciesLook.NONE)));
            foreign.parts().forEach(part -> rows.add(row(part.id(), part.name(), part.id().equals(picked))));
            return rows;
        }
        SpeciesOptions.Group group = shownGroup();
        if (group == null)
            return rows;
        SpeciesOptions.Entry worn = species.getOptions().entry(look, group);
        if (!group.required())
            rows.add(row(SpeciesLook.NONE, tr(NOTHING), worn == null));
        group.entries(look.female()).forEach(entry -> rows.add(row(entry.name(), entryName(entry.name()), entry.equals(worn))));
        return rows;
    }

    private static CommandCentreRow row(String key, Component name, boolean selected)
    {
        return CommandCentreRow.of(key, name, Component.empty()).selected(selected);
    }

    /** The colours of the group shown, in lines above its entries. Nothing that is not worn has one. */
    private List<Swatch> swatches(int left, int room)
    {
        SpeciesOptions.Group group = shownGroup();
        boolean foreign = partGroup(shown) != null;
        SpeciesLook.Pick pick = look.options().get(shown);
        Map<String, Integer> colours;
        String current;
        // Something that has the colour of another group, as a beard that of the hair, can go back to it.
        boolean loose;
        if (foreign)
        {
            if (pick == null || pick.isNothing())
                return List.of();
            colours = PLAIN_COLOURS;
            current = pick.colour();
            loose = true;
        }
        else
        {
            if (group == null || group.colours().isEmpty() || species.getOptions().entry(look, group) == null)
                return List.of();
            colours = group.colours();
            loose = species.getOptions().group(group.coloursOf()) != null;
            current = loose && (pick == null || pick.colour().isEmpty()) ? StringUtils.EMPTY : species.getOptions().colour(look, group);
        }
        List<Swatch> found = new ArrayList<>();
        int perLine = Math.max(1, (room + 2) / (SWATCH + 2));
        if (loose)
            found.add(new Swatch(StringUtils.EMPTY, null, left, TOP, current.isEmpty()));
        colours.forEach((name, rgb) ->
        {
            int index = found.size();
            found.add(new Swatch(name, rgb, left + index % perLine * (SWATCH + 2), TOP + index / perLine * (SWATCH + 2), name.equals(current)));
        });
        return found;
    }

    private void showGroup(String name)
    {
        shown = name;
        entryScroll = 0;
        rebuild();
    }

    private void pick(String name)
    {
        if (shown.equals(SKIN_GROUP))
            pickSkin(name);
        else if (shown.equals(BODY))
            look = species.clean(look.withFemale(name.equals(FEMALE)));
        else
        {
            SpeciesLook.Pick before = look.options().get(shown);
            setPick(new SpeciesLook.Pick(name, before == null || name.equals(SpeciesLook.NONE) ? StringUtils.EMPTY : before.colour()));
        }
        rebuild();
    }

    private void pickSkin(String name)
    {
        if (SkinMenu.isSubmenu(name))
            entryScroll = skinMenu.click(name, entryScroll);
        else if (!SkinChoices.isTexture(name))
        {
            skin = name;
            look = look.withTexture(StringUtils.EMPTY);
        }
        else if (SkinChoices.obstacleOf(name) == null)
        {
            look = SkinChoices.pick(species, look, name);
            // Under it a human is themselves; others keep the skin that is seen where the picked one is missing.
            if (ownSkin())
                skin = StringUtils.EMPTY;
        }
    }

    private void pickColour(String colour)
    {
        SpeciesOptions.Group group = shownGroup();
        SpeciesOptions.Entry worn = group == null ? null : species.getOptions().entry(look, group);
        setPick(new SpeciesLook.Pick(worn == null ? pickedPart(shown) : worn.name(), colour));
        rebuild();
    }

    /** What a species has by itself is not written down, so that a look stays short. */
    private void setPick(SpeciesLook.Pick pick)
    {
        SpeciesOptions.Group group = shownGroup();
        boolean usual = group == null ? pick.isNothing() : pick.equals(group.usual());
        look = look.with(shown, usual ? null : pick);
    }

    private void resize(int step)
    {
        look = look.withSize(Mth.clamp(look.size() + step, -species.getSizeRange(), species.getSizeRange()));
    }

    /** Draws a new look. The size and the parts of other mods stay, and so does the skin of a human who brings one along. */
    private void randomize()
    {
        List<String> skins = List.copyOf(species.getSkinNames());
        boolean brought = ownSkin() && skin.isEmpty();
        if (!brought && !skins.isEmpty())
            skin = skins.get(random.nextInt(skins.size()));
        SpeciesLook drawn = species.randomLook(random).withSize(look.size());
        for (Map.Entry<String, SpeciesLook.Pick> option : look.options().entrySet())
            if (option.getKey().startsWith(SpeciesOptions.FOREIGN_PREFIX))
                drawn = drawn.with(option.getKey(), option.getValue());
        look = brought ? drawn.withTexture(look.texture()) : drawn;
    }

    private void reset()
    {
        look = SpeciesLook.DEFAULT;
    }

    private SpeciesChoice choice()
    {
        return new SpeciesChoice(species.getShortName(), skin, look);
    }

    private void finish()
    {
        // Leaves out what does not belong to the skin and body chosen last.
        SpeciesLook cleaned = species.withLook(skin, look).look();
        onDone.accept(new SpeciesChoice(species.getShortName(), skin, cleaned));
        onClose();
    }

    private void dressFigure()
    {
        Minecraft game = Minecraft.getInstance();
        if (game.level == null || game.player == null)
            return;
        if (figure == null)
            figure = new SpeciesFigure(game.level, game.player);
        figure.show(choice());
    }

    private Component sizeText()
    {
        return Component.literal(String.format(Locale.ROOT, "%.2f m (%+d%%)", species.withSize(look.size()).height(), look.size()));
    }

    @Override
    public void render(@NotNull GuiGraphics graphics, int mouseX, int mouseY, float partialTick)
    {
        ClientPlatform.renderBackground(this, graphics, mouseX, mouseY, partialTick);
        graphics.drawCenteredString(font, Component.empty().append(title).append(": ").append(species.getNameComponent()), width / 2, 9, CentreStyle.TEXT);
        int column = columnWidth();
        int right = 3 * MARGIN + 2 * column;
        int bottom = height - FOOTER;
        CentreStyle.drawPanel(graphics, font, right, TOP, column, bottom - TOP, null);
        renderFigure(graphics, new ScreenRectangle(right + 1, TOP + 1, column - 2, bottom - TOP - 2));
        super.render(graphics, mouseX, mouseY, partialTick);
        CentreStyle.drawText(graphics, font, tr("drag_to_turn"), right + 5, bottom - 14, column - 2 * SMALL_BUTTON - GAP - 12, CentreStyle.MUTED);
        if (shown.equals(BODY) && species.getSizeRange() > 0)
            renderSize(graphics, 2 * MARGIN + column, column);
        renderSwatches(graphics, mouseX, mouseY);
        int listTop = TOP + SEARCH_SPACE + (skinMenu.back() == null ? 0 : CentreList.ROW_HEIGHT);
        renderSkinTooltip(graphics, new ScreenRectangle(2 * MARGIN + column, listTop, column, bottom - listTop), mouseX, mouseY);
    }

    /** Tells why the greyed out skin under the mouse cannot be picked. */
    private void renderSkinTooltip(GuiGraphics graphics, ScreenRectangle area, int mouseX, int mouseY)
    {
        CommandCentreRow row = SpeciesScreen.rowAt(area, skinRows, entryScroll, mouseX, mouseY);
        Component reason = row == null || !SkinChoices.isTexture(row.key()) ? null : SkinChoices.obstacleOf(row.key());
        if (reason != null)
            graphics.renderTooltip(font, font.split(reason, TOOLTIP_WIDTH), mouseX, mouseY);
    }

    private void renderSize(GuiGraphics graphics, int left, int column)
    {
        int y = species.hasFemaleBody() ? TOP + BODY_ROWS * CentreList.ROW_HEIGHT + GAP : TOP;
        graphics.drawString(font, tr("size"), left, y + 2, CentreStyle.DIM);
        graphics.drawCenteredString(font, sizeText(), left + column / 2, y + LINE_SPACE + 4, CentreStyle.TEXT);
    }

    private void renderSwatches(GuiGraphics graphics, int mouseX, int mouseY)
    {
        for (Swatch swatch : swatches)
        {
            boolean hovered = swatch.contains(mouseX, mouseY);
            int frame = CentreStyle.PANEL_BORDER;
            if (swatch.selected())
                frame = CentreStyle.ACCENT;
            else if (hovered)
                frame = CentreStyle.TEXT;
            graphics.fill(swatch.x(), swatch.y(), swatch.x() + SWATCH, swatch.y() + SWATCH, frame);
            int inside = swatch.rgb() == null ? CentreStyle.ROW : CentreStyle.opaque(swatch.rgb());
            graphics.fill(swatch.x() + 2, swatch.y() + 2, swatch.x() + SWATCH - 2, swatch.y() + SWATCH - 2, inside);
            if (swatch.rgb() == null)
                graphics.drawCenteredString(font, "=", swatch.x() + SWATCH / 2, swatch.y() + 3, CentreStyle.DIM);
            if (hovered)
                graphics.renderTooltip(font, swatchName(swatch), mouseX, mouseY);
        }
    }

    private Component swatchName(Swatch swatch)
    {
        SpeciesOptions.Group group = shownGroup();
        if (swatch.rgb() != null)
            return group == null ? Component.literal('#' + swatch.name()) : entryName(swatch.name());
        return group == null ? tr("own_colour") : tr("same_colour", groupName(group.coloursOf()));
    }

    private void renderFigure(GuiGraphics graphics, ScreenRectangle area)
    {
        if (figure == null)
            return;
        float tall = Species.of(figure).body().hitHeight();
        float scale = Math.min((area.height() - 24) / (tall * HEADROOM), area.width() / Math.max(1.2F, tall * 0.6F));
        // From nearby the head stays where it was, and the feet leave the picture.
        int feet = area.bottom() - 18;
        int nearFeet = Math.round(feet + tall * scale * (zoom - 1));
        figure.turnTo(angle);
        graphics.enableScissor(area.left(), area.top(), area.right(), area.bottom());
        ClientPlatform.renderStandingEntity(graphics, area.left() + area.width() / 2, nearFeet, Math.max(4, Math.round(scale * zoom)), figure);
        graphics.disableScissor();
    }

    private boolean isOverFigure(double mouseX, double mouseY)
    {
        return mouseX >= 3 * MARGIN + 2 * columnWidth() && mouseX < width - MARGIN && mouseY >= TOP && mouseY < height - FOOTER;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button)
    {
        if (super.mouseClicked(mouseX, mouseY, button))
            return true;
        for (Swatch swatch : swatches)
        {
            if (button == 0 && swatch.contains(mouseX, mouseY))
            {
                pickColour(swatch.name());
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY)
    {
        if (button == 0 && isOverFigure(mouseX, mouseY))
        {
            angle -= (float) dragX * DEGREES_PER_PIXEL;
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public void onClose()
    {
        Minecraft.getInstance().setScreen(parent);
    }

    @Override
    public void removed()
    {
        if (figure != null)
            figure.leave();
        super.removed();
    }

    @Override
    public boolean isPauseScreen()
    {
        return false;
    }
}
