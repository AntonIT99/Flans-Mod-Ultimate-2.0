package com.flansmodultimate.client.gui.centre;

import com.flansmodultimate.api.client.commandcentre.CommandCentreRow;
import com.flansmodultimate.client.abilities.AbilityClient;
import com.flansmodultimate.client.input.KeyInputHandler;
import com.flansmodultimate.client.model.ChosenSkins;
import com.flansmodultimate.common.species.*;
import com.flansmodultimate.common.types.ArmorType;
import com.flansmodultimate.common.types.InfoType;
import com.flansmodultimate.common.types.SpeciesType;
import com.flansmodultimate.config.EnumSpeciesChanges;
import com.flansmodultimate.config.ModCommonConfig;
import com.flansmodultimate.network.PacketHandler;
import com.flansmodultimate.network.client.PacketSpeciesSelection;
import com.flansmodultimate.network.server.PacketSpeciesRequest;
import com.flansmodultimate.platform.client.ClientPlatform;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import java.util.*;

/** Picks what the player is: a species, and one of its skins or of the armors that are its body. Client only. */
public final class SpeciesScreen extends Screen
{
    private static final String KEY = "gui.flansmodultimate.species.";
    private static final int MARGIN = 10;
    private static final int TOP = 26;
    private static final int BUTTON_HEIGHT = 20;
    private static final int LINE = 10;
    /** Below the lists: what the player is told, over the buttons. */
    private static final int FOOTER = 46;
    private static final int TOOLTIP_WIDTH = 180;
    /** What the border and the scroll bar of a list leave less for the names in it. */
    private static final int ROW_MARGIN = 16;
    private static final float DEGREES_PER_MILLISECOND = 0.045F;
    /** The figure keeps a little room above it, and a body no taller than this is not drawn any larger. */
    private static final float HEADROOM = 1.2F;
    private static final float SMALLEST_FRAME = 1.2F;
    static final int UNAVAILABLE = 0x4A5260;
    static final int AVAILABLE = 0x6FD08C;

    private final List<SpeciesType> species = SpeciesType.values().stream().sorted(Comparator.comparing(type -> type.getNameComponent().getString(), String.CASE_INSENSITIVE_ORDER)).toList();
    private PacketSpeciesSelection state;
    /** Short name of the species shown, or that of humans. */
    private String shown;
    /** Its skin or armor. */
    private String detail;
    /** What else was chosen about its look. */
    private SpeciesLook look;
    private String query = StringUtils.EMPTY;
    private final SkinMenu skinMenu = new SkinMenu();
    private int speciesScroll;
    private int detailScroll;
    private List<CommandCentreRow> speciesRows = List.of();
    private List<CommandCentreRow> detailRows = List.of();
    /** What is said about the last choice, or null before one was made. */
    @Nullable
    private Component refusal;
    private boolean waiting;
    /** Whether the skin picked from the web was there when the lists were made. */
    private ChosenSkins.State skinState = ChosenSkins.State.READY;
    @Nullable
    private SpeciesFigure figure;

    private SpeciesScreen(PacketSpeciesSelection state)
    {
        super(tr("title"));
        this.state = state;
        BodyState now = now();
        shown = now.species() == null ? SpeciesType.HUMAN : now.species().getShortName();
        look = now.look();
        detail = now.armor() == null ? now.skin() : now.armor().getShortName();
        repair();
        speciesScroll = scrollTo(now.isHuman() ? 0 : species.indexOf(now.species()) + 1);
        detailScroll = scrollTo(detailRows().stream().map(CommandCentreRow::selected).toList().indexOf(true));
    }

    /** Takes over what the server says: opens the screen, or tells the open one what came of the choice made on it. */
    public static void accept(PacketSpeciesSelection state)
    {
        Minecraft game = Minecraft.getInstance();
        if (state.isOpen())
            game.setScreen(new SpeciesScreen(state));
        else if (game.screen instanceof SpeciesScreen screen)
            screen.update(state);
    }

    private void update(PacketSpeciesSelection answer)
    {
        if (waiting && answer.getRefusal() == null)
        {
            onClose();
            return;
        }
        state = answer;
        refusal = answer.getRefusal();
        waiting = false;
        rebuild();
    }

    private static Component tr(String key, Object... args)
    {
        return Component.translatable(KEY + key, args);
    }

    private static int scrollTo(int index)
    {
        return Math.max(0, index - 1) * CentreList.ROW_HEIGHT;
    }

    private static BodyState now()
    {
        Minecraft game = Minecraft.getInstance();
        return game.player == null ? BodyState.HUMAN : Species.of(game.player);
    }

    @Nullable
    private SpeciesType shownSpecies()
    {
        return new SpeciesChoice(shown, StringUtils.EMPTY).findType();
    }

    @Nullable
    private ArmorType shownArmor()
    {
        SpeciesType type = shownSpecies();
        return type == null || !type.isArmorBody() ? null : SpeciesArmors.of(type).stream().filter(armor -> armor.getShortName().equals(detail)).findFirst().orElse(null);
    }

    /** The names of the skins or armors of the species shown. */
    private List<String> details()
    {
        SpeciesType type = shownSpecies();
        if (type == null)
            return List.of();
        if (type.isArmorBody())
            return SpeciesArmors.of(type).stream().map(InfoType::getShortName).toList();
        List<String> skins = new ArrayList<>(type.getSkinNames());
        // Humans can keep the skin the player brings along.
        if (type == SpeciesType.human())
            skins.add(0, StringUtils.EMPTY);
        return skins;
    }

    private EnumArmorOffer offer(String armor)
    {
        return state.getArmors().getOrDefault(armor, EnumArmorOffer.ITEM_NEEDED);
    }

    /** Why nobody can be the species now, or null when the player can. */
    @Nullable
    private Component obstacle(SpeciesType type)
    {
        if (!type.isArmorBody())
            return null;
        List<EnumArmorOffer> offers = SpeciesArmors.of(type).stream().map(armor -> offer(armor.getShortName())).toList();
        if (offers.isEmpty())
            return tr("none_installed");
        if (offers.contains(EnumArmorOffer.AVAILABLE))
            return null;
        return tr(offers.contains(EnumArmorOffer.ITEM_NEEDED) ? "needs_any_item" : "wrong_era");
    }

    @Nullable
    private Component obstacle(ArmorType armor)
    {
        return switch (offer(armor.getShortName()))
        {
            case AVAILABLE -> null;
            case ITEM_NEEDED -> tr("needs_item", armor.getNameComponent());
            case WRONG_ERA -> tr("wrong_era");
        };
    }

    /** Whether the choice shown can be made. */
    private boolean isReady()
    {
        if (waiting || state.getVerdict() != EnumChangeVerdict.ALLOWED)
            return false;
        SpeciesType type = shownSpecies();
        if (type == null || !type.isArmorBody())
            return true;
        ArmorType armor = shownArmor();
        return armor != null && obstacle(armor) == null;
    }

    /** Picks the first skin or armor of the species when it has none of the name chosen before. */
    private void repair()
    {
        List<String> details = details();
        if (!details.contains(detail))
            detail = details.stream().filter(name -> offer(name) == EnumArmorOffer.AVAILABLE).findFirst().or(() -> details.stream().findFirst()).orElse(StringUtils.EMPTY);
    }

    @Override
    protected void init()
    {
        int column = columnWidth();
        int bottom = height - FOOTER;
        speciesRows = speciesRows();
        addRenderableWidget(new CentreList(new ScreenRectangle(MARGIN, TOP, column, bottom - TOP), speciesRows, Component.empty(), speciesScroll, this::showSpecies, value -> speciesScroll = value));

        SpeciesType type = shownSpecies();
        int middle = 2 * MARGIN + column;
        boolean armors = type != null && type.isArmorBody();
        if (hasSearch(type))
        {
            Component hint = armors ? tr("search") : SkinChoices.hint();
            EditBox search = new EditBox(font, middle, TOP, column, 16, hint);
            search.setHint(hint);
            search.setMaxLength(SkinChoices.maxQuery());
            search.setValue(query);
            search.setResponder(this::search);
            addRenderableWidget(search);
            // Typing rebuilds the screen, and must be able to go on.
            if (!query.isEmpty())
                setInitialFocus(search);
        }
        detailRows = detailRows();
        ScreenRectangle area = detailArea();
        CommandCentreRow back = skinMenu.back();
        if (back != null)
            addRenderableWidget(new CentreList(new ScreenRectangle(area.left(), area.top() - CentreList.ROW_HEIGHT, area.width(), CentreList.ROW_HEIGHT - 2), List.of(back), Component.empty(), 0, this::showDetail, value ->
            {
            }));
        addRenderableWidget(new CentreList(area, detailRows, tr(hasSearch(type) ? "none_found" : "no_skins"), detailScroll, this::showDetail, value -> detailScroll = value));

        int third = Math.min(120, (width - 2 * MARGIN - 8) / 3);
        int left = width / 2 - third * 3 / 2 - 4;
        Button choose = addRenderableWidget(Button.builder(tr("choose"), ignored -> choose()).bounds(left, height - 26, third, BUTTON_HEIGHT).build());
        choose.active = isReady();
        Button customize = addRenderableWidget(Button.builder(tr("customize"), ignored -> customize()).bounds(left + third + 4, height - 26, third, BUTTON_HEIGHT).build());
        customize.active = !waiting && SpeciesLookScreen.isOffered(type);
        addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, ignored -> onClose()).bounds(left + 2 * (third + 4), height - 26, third, BUTTON_HEIGHT).build());
        dressFigure();
        skinState = SkinChoices.state(look);
    }

    /** Whether the skins or armors of a species can be searched: there are many armors, and any player skin fits the body of a player. */
    private static boolean hasSearch(@Nullable SpeciesType type)
    {
        return type != null && type.isArmorBody() || SkinChoices.isOffered(type);
    }

    /** Tells when the skin from the web has come, or that it could not be loaded. */
    @Override
    public void tick()
    {
        if (skinState != SkinChoices.state(look))
            rebuild();
    }

    private int columnWidth()
    {
        return (width - 4 * MARGIN) / 3;
    }

    private ScreenRectangle detailArea()
    {
        int top = (hasSearch(shownSpecies()) ? TOP + 20 : TOP) + (skinMenu.back() == null ? 0 : CentreList.ROW_HEIGHT);
        return new ScreenRectangle(2 * MARGIN + columnWidth(), top, columnWidth(), height - FOOTER - top);
    }

    private List<CommandCentreRow> speciesRows()
    {
        SpeciesType current = now().species();
        List<CommandCentreRow> rows = new ArrayList<>();
        rows.add(row(SpeciesType.HUMAN, tr("human"), Component.empty(), true, SpeciesType.HUMAN.equalsIgnoreCase(shown), now().isHuman()));
        for (SpeciesType type : species)
        {
            Component pack = Component.literal(type.getContentPack() == null ? StringUtils.EMPTY : type.getContentPack().getName());
            rows.add(row(type.getShortName(), type.getNameComponent(), pack, obstacle(type) == null, type.getShortName().equals(shown), type == current));
        }
        return rows;
    }

    private List<CommandCentreRow> detailRows()
    {
        SpeciesType type = shownSpecies();
        if (type == null)
            return new ArrayList<>();
        return type.isArmorBody() ? armorRows(type) : skinRows(type);
    }

    private List<CommandCentreRow> armorRows(SpeciesType type)
    {
        List<CommandCentreRow> rows = new ArrayList<>();
        String wanted = query.toLowerCase(Locale.ROOT).trim();
        ArmorType worn = now().armor();
        for (ArmorType armor : SpeciesArmors.of(type))
        {
            String name = armor.getShortName();
            if ((armor.getNameComponent().getString() + ' ' + name).toLowerCase(Locale.ROOT).contains(wanted))
                rows.add(row(name, armor.getNameComponent(), Component.empty(), obstacle(armor) == null, name.equals(detail), armor == worn));
        }
        // What can be picked comes first, or it would be lost among the droids of a whole pack.
        rows.sort(Comparator.comparing(line -> line.colour() == UNAVAILABLE));
        return rows;
    }

    private List<CommandCentreRow> skinRows(SpeciesType type)
    {
        List<CommandCentreRow> rows = new ArrayList<>();
        BodyState now = now();
        boolean current = type == now.species() || type == SpeciesType.human() && now.isHuman();
        String worn = current && !now.hasTexture() ? now.skin() : null;
        for (String skin : details())
        {
            Component name = skin.isEmpty() ? tr("own_skin") : SpeciesChoice.skinName(skin);
            rows.add(row(skin, name, Component.empty(), true, skin.equals(detail) && look.texture().isEmpty(), skin.equals(worn)));
        }
        return SkinChoices.rows(skinMenu, type, rows, look, current ? now.look() : SpeciesLook.DEFAULT, query);
    }

    private static CommandCentreRow row(String key, Component name, Component line, boolean available, boolean selected, boolean current)
    {
        Component title = available ? name : name.copy().withStyle(style -> style.withColor(CentreStyle.MUTED & 0xFFFFFF));
        CommandCentreRow row = CommandCentreRow.of(key, title, line).withColour(available ? AVAILABLE : UNAVAILABLE).selected(selected);
        return current ? row.withBadge(tr("now"), CommandCentreRow.GOOD) : row;
    }

    private void showSpecies(String name)
    {
        shown = name;
        BodyState now = now();
        // Going back to what one is brings back how one looks.
        boolean own = shownSpecies() == (now.isHuman() ? SpeciesType.human() : now.species());
        look = own ? now.look() : SpeciesLook.DEFAULT;
        if (own && now.armor() == null)
            detail = now.skin();
        query = StringUtils.EMPTY;
        repair();
        skinMenu.reset();
        detailScroll = 0;
        refusal = null;
        rebuild();
    }

    private void showDetail(String name)
    {
        SpeciesType type = shownSpecies();
        if (SkinMenu.isSubmenu(name))
        {
            detailScroll = skinMenu.click(name, detailScroll);
            rebuild();
            return;
        }
        if (type != null && SkinChoices.isTexture(name))
        {
            if (SkinChoices.obstacleOf(name) != null)
                return;
            look = SkinChoices.pick(type, look, name);
            // Under it a human is themselves; others keep the skin that is seen where the picked one is missing.
            if (type == SpeciesType.human())
                detail = StringUtils.EMPTY;
        }
        else
        {
            detail = name;
            look = look.withTexture(StringUtils.EMPTY);
        }
        refusal = null;
        rebuild();
    }

    private void search(String text)
    {
        if (text.equals(query))
            return;
        query = text;
        detailScroll = 0;
        rebuild();
    }

    private void rebuild()
    {
        clearWidgets();
        init();
    }

    private void choose()
    {
        waiting = true;
        PacketHandler.sendToServer(PacketSpeciesRequest.choose(new SpeciesChoice(shown, detail, look), state.getBlock()));
        rebuild();
    }

    /** Opens the screen that makes the look, which comes back here with it. */
    private void customize()
    {
        Minecraft.getInstance().setScreen(new SpeciesLookScreen(this, new SpeciesChoice(shown, detail, look), AbilityClient.progress().getAlignment(), made ->
        {
            detail = made.skin();
            look = made.look();
        }));
    }

    private void dressFigure()
    {
        Minecraft game = Minecraft.getInstance();
        if (game.level == null || game.player == null)
            return;
        if (figure == null)
            figure = new SpeciesFigure(game.level, game.player);
        ArmorType armor = shownArmor();
        figure.dress(armor == null ? new SpeciesChoice(shown, detail, look) : SpeciesChoice.HUMAN, armor);
    }

    /** The whole name of what is shown, which the lists may have to cut. */
    private Component shownName()
    {
        SpeciesType type = shownSpecies();
        ArmorType armor = shownArmor();
        if (armor != null)
            return armor.getNameComponent();
        return type == null ? tr("human") : type.getNameComponent();
    }

    /** What sets the species apart from a human, each on a line of its own. */
    private List<Component> traits()
    {
        List<Component> lines = new ArrayList<>();
        SpeciesType type = shownSpecies();
        if (type == null || type == SpeciesType.human() && detail.isEmpty() && look.isDefault())
            return List.of(tr("human.description"));
        ArmorType armor = shownArmor();
        SpeciesBody body = armor == null || armor.getBodyState() == null ? type.withSize(type.clean(look).size()) : armor.getBodyState().body();
        lines.add(tr("trait.height", String.format(Locale.ROOT, "%.1f", body.height())));
        addPercent(lines, "trait.health", type.getHealthModifier() - 1F);
        addPercent(lines, "trait.speed", type.getMoveSpeedModifier() - 1F);
        addPercent(lines, "trait.jump", type.getJumpModifier() - 1F);
        addPercent(lines, "trait.knockback", type.getKnockbackModifier());
        addIf(lines, "trait.no_fall_damage", type.isNegateFallDamage());
        addIf(lines, "trait.fire_resistance", type.isFireResistance());
        addIf(lines, "trait.water_breathing", type.isWaterBreathing());
        addIf(lines, "trait.no_air", !type.isNeedsAir());
        addIf(lines, "trait.night_vision", type.isNightVision());
        addIf(lines, "trait.bloodless", type.isBloodless());
        addIf(lines, "trait.no_headshots", type.isHeadHitsAsBody());
        return lines;
    }

    private static void addPercent(List<Component> lines, String key, float share)
    {
        int percent = Math.round(share * 100F);
        if (percent != 0)
            lines.add(tr(key, String.format(Locale.ROOT, "%+d%%", percent)));
    }

    private static void addIf(List<Component> lines, String key, boolean has)
    {
        if (has)
            lines.add(tr(key));
    }

    @Override
    public void render(@NotNull GuiGraphics graphics, int mouseX, int mouseY, float partialTick)
    {
        ClientPlatform.renderBackground(this, graphics, mouseX, mouseY, partialTick);
        graphics.drawCenteredString(font, title, width / 2, 9, CentreStyle.TEXT);
        int column = columnWidth();
        int right = 3 * MARGIN + 2 * column;
        int bottom = height - FOOTER;
        CentreStyle.drawPanel(graphics, font, right, TOP, column, bottom - TOP, null);
        super.render(graphics, mouseX, mouseY, partialTick);

        List<FormattedCharSequence> name = font.split(shownName(), column - 10);
        for (int i = 0; i < name.size(); i++)
            graphics.drawCenteredString(font, name.get(i), right + column / 2, TOP + 4 + i * LINE, CentreStyle.TEXT);
        List<FormattedCharSequence> traits = traits().stream().flatMap(trait -> font.split(trait, column - 10).stream()).toList();
        int textTop = bottom - 4 - traits.size() * LINE;
        for (int i = 0; i < traits.size(); i++)
            graphics.drawString(font, traits.get(i), right + 5, textTop + i * LINE, CentreStyle.DIM);
        int figureTop = TOP + 4 + name.size() * LINE;
        renderFigure(graphics, new ScreenRectangle(right + 1, figureTop, column - 2, Math.max(8, textTop - figureTop - 4)));
        renderStatus(graphics);
        renderRowTooltip(graphics, mouseX, mouseY);
    }

    private void renderFigure(GuiGraphics graphics, ScreenRectangle area)
    {
        if (figure == null)
            return;
        float tall = Math.max(SMALLEST_FRAME, Species.of(figure).body().hitHeight() * HEADROOM);
        int scale = Math.max(4, (int) Math.min((area.height() - 4) / tall, area.width() / Math.max(1.2F, tall * 0.55F)));
        figure.turnTo((Util.getMillis() % 8000L) * DEGREES_PER_MILLISECOND);
        graphics.enableScissor(area.left(), area.top(), area.right(), area.bottom());
        ClientPlatform.renderStandingEntity(graphics, area.left() + area.width() / 2, area.bottom() - 4, scale, figure);
        graphics.disableScissor();
    }

    /** Tells above the buttons why nothing can be chosen, what went wrong, or what the choice means. */
    private void renderStatus(GuiGraphics graphics)
    {
        Component text;
        int colour = CentreStyle.BAD;
        ArmorType worn = now().armor();
        if (state.getVerdict() != EnumChangeVerdict.ALLOWED)
            text = state.getVerdict().text();
        else if (refusal != null)
            text = refusal;
        else if (worn != null && shownArmor() == null)
        {
            text = tr("armor_first", worn.getNameComponent());
            colour = CentreStyle.ACCENT;
        }
        else
        {
            text = limitNote();
            colour = CentreStyle.DIM;
        }
        List<FormattedCharSequence> lines = font.split(text, width - 2 * MARGIN);
        for (int i = 0; i < Math.min(2, lines.size()); i++)
            graphics.drawCenteredString(font, lines.get(i), width / 2, height - FOOTER + (lines.size() > 1 ? 0 : 5) + 1 + i * 9, colour);
    }

    /** Warns that the choice uses up a change, when it does. */
    private Component limitNote()
    {
        Minecraft game = Minecraft.getInstance();
        if (state.getBlock() != null || game.player == null || game.player.hasPermissions(2))
            return Component.empty();
        EnumSpeciesChanges rule = ModCommonConfig.speciesChanges();
        if (rule == EnumSpeciesChanges.AFTER_DEATH)
            return tr("until_death");
        return rule == EnumSpeciesChanges.FIRST_JOIN ? tr("only_once") : Component.empty();
    }

    /** Tells what is missing for the greyed out line under the mouse, or its name when the list had to cut it. */
    private void renderRowTooltip(GuiGraphics graphics, int mouseX, int mouseY)
    {
        CommandCentreRow row = rowAt(new ScreenRectangle(MARGIN, TOP, columnWidth(), height - FOOTER - TOP), speciesRows, speciesScroll, mouseX, mouseY);
        SpeciesType type = row == null ? null : SpeciesType.find(row.key());
        Component reason = type == null ? null : obstacle(type);
        SpeciesType open = shownSpecies();
        if (row == null)
        {
            row = rowAt(detailArea(), detailRows, detailScroll, mouseX, mouseY);
            if (row != null && SkinChoices.isTexture(row.key()))
                reason = SkinChoices.obstacleOf(row.key());
            else if (row != null && open != null && open.isArmorBody())
            {
                String armor = row.key();
                reason = SpeciesArmors.of(open).stream().filter(piece -> piece.getShortName().equals(armor)).findFirst().map(this::obstacle).orElse(null);
            }
        }
        if (row == null)
            return;
        int room = columnWidth() - ROW_MARGIN - (row.badge().getString().isEmpty() ? 0 : font.width(row.badge()) + ROW_MARGIN / 2);
        if (reason == null && font.width(row.title()) > room)
            reason = row.title();
        if (reason != null)
            graphics.renderTooltip(font, font.split(reason, TOOLTIP_WIDTH), mouseX, mouseY);
    }

    /** The line of a list that is under the mouse, or null. */
    @Nullable
    static CommandCentreRow rowAt(ScreenRectangle area, List<CommandCentreRow> rows, int scroll, int mouseX, int mouseY)
    {
        if (mouseX < area.left() || mouseX >= area.right() || mouseY < area.top() || mouseY >= area.bottom())
            return null;
        int index = (mouseY - area.top() + scroll) / CentreList.ROW_HEIGHT;
        return index < rows.size() ? rows.get(index) : null;
    }

    /** The key that opened the screen closes it again, unless it is typed into the search. */
    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers)
    {
        if (!(getFocused() instanceof EditBox) && KeyInputHandler.isSpeciesKey(keyCode, scanCode))
        {
            onClose();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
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
