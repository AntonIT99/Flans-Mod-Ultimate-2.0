package com.flansmodultimate.client.gui.centre;

import com.flansmodultimate.FlansModEntities;
import com.flansmodultimate.api.client.commandcentre.CommandCentreRow;
import com.flansmodultimate.api.teams.ArmourVariant;
import com.flansmodultimate.common.entity.bot.BotOrder;
import com.flansmodultimate.common.entity.bot.BotProfile;
import com.flansmodultimate.common.entity.bot.BotSkill;
import com.flansmodultimate.common.entity.bot.FlanBot;
import com.flansmodultimate.common.species.SpeciesChoice;
import com.flansmodultimate.common.species.SpeciesSize;
import com.flansmodultimate.common.types.ArmourVariants;
import com.flansmodultimate.common.types.PlayerClass;
import com.flansmodultimate.common.types.Team;
import com.flansmodultimate.network.PacketHandler;
import com.flansmodultimate.network.server.recruitment.PacketRecruitmentOrder;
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
import net.minecraft.world.InteractionHand;

import java.util.*;
import java.util.function.IntConsumer;
import java.util.stream.Stream;

/** Picks what recruitment orders place: a team, one of its classes or a squad of it, and how they fight. Client only. */
public final class RecruitmentScreen extends Screen
{
    private static final String KEY = "gui.flansmodultimate.recruitment.";
    /** The entry of the classes no team has. */
    private static final String NO_TEAM = "";
    private static final int[] SQUAD_SIZES = {2, 4, 6, 8, 10, 12, 16, BotOrder.MAX_SQUAD};
    private static final int DEFAULT_SQUAD_SIZE = 6;
    private static final int MARGIN = 10;
    private static final int TOP = 26;
    private static final int OPTION_HEIGHT = 20;
    private static final int OPTIONS = 5;
    /** Soldiers of a squad shown in the preview. */
    private static final int SHOWN = 3;
    /** A smaller species is not drawn any larger than next to a human. */
    private static final double HUMAN_HEIGHT = 1.8D;
    /** Room above the tallest soldier for what it wears on its head, in blocks. */
    private static final double HEADGEAR = 0.5D;

    private final InteractionHand hand;
    private final List<Team> teams;
    private final List<PlayerClass> teamless;
    private final List<FlanBot> preview = new ArrayList<>();
    private String query = StringUtils.EMPTY;
    private String team;
    private String playerClass;
    private String uniform;
    /** The species of a single soldier as {@link SpeciesChoice#text} writes it, or an empty string for any. */
    private String species;
    private BotSkill skill;
    private boolean squad;
    private int squadSize;
    private boolean independent;
    private int teamScroll;
    private int classScroll;

    private RecruitmentScreen(InteractionHand hand, BotOrder order)
    {
        super(tr("title"));
        this.hand = hand;
        teams = Team.values().stream().filter(type -> type != Team.SPECTATORS && !type.getClasses().isEmpty()).sorted(Comparator.comparing(type -> type.getDisplayComponent().getString(), String.CASE_INSENSITIVE_ORDER))
            .toList();
        Set<String> enlisted = new HashSet<>();
        teams.forEach(type -> type.getClasses().forEach(member -> enlisted.add(member.getShortName())));
        teamless = PlayerClass.values().stream().filter(type -> !enlisted.contains(type.getShortName())).sorted(Comparator.comparing(type -> type.getNameComponent().getString(), String.CASE_INSENSITIVE_ORDER)).toList();
        boolean known = order.isValid();
        team = known ? order.team() : teams.stream().findFirst().map(Team::getShortName).orElse(NO_TEAM);
        playerClass = known ? order.playerClass() : StringUtils.EMPTY;
        uniform = known ? ArmourVariant.nameOf(order.uniform()) : StringUtils.EMPTY;
        SpeciesChoice ordered = known ? ArmourVariants.speciesOf(order.uniform()) : null;
        species = ordered == null ? StringUtils.EMPTY : ordered.text();
        skill = order.skill();
        squad = order.isSquad();
        squadSize = squad ? order.squadSize() : DEFAULT_SQUAD_SIZE;
        independent = order.independent();
        teamScroll = scrollTo(teams.stream().map(Team::getShortName).toList().indexOf(team));
        repair();
        classScroll = scrollTo(classes().stream().map(PlayerClass::getShortName).toList().indexOf(playerClass));
    }

    /** Opens the screen for the orders in the player's hand, showing what they say. */
    public static void open(InteractionHand hand, @Nullable BotOrder order)
    {
        Minecraft.getInstance().setScreen(new RecruitmentScreen(hand, order == null ? new BotOrder(NO_TEAM, StringUtils.EMPTY, StringUtils.EMPTY, BotSkill.REGULAR, 0, false) : order));
    }

    private static Component tr(String key, Object... args)
    {
        return Component.translatable(KEY + key, args);
    }

    private static int scrollTo(int index)
    {
        return Math.max(0, index - 1) * CentreList.ROW_HEIGHT;
    }

    @Nullable
    private Team chosenTeam()
    {
        return team.isEmpty() ? null : Team.getTeam(team);
    }

    private List<PlayerClass> classes()
    {
        Team chosen = chosenTeam();
        return chosen == null ? teamless : chosen.getClasses();
    }

    private BotOrder order()
    {
        return new BotOrder(team, squad ? StringUtils.EMPTY : playerClass, ArmourVariants.withSpecies(uniform, species.isEmpty() ? null : SpeciesChoice.parse(species)), skill, squad ? squadSize : 0, independent);
    }

    /** The uniforms that can be asked for: those of the class, else the sets of the team; the first entry stands for any. */
    private List<String> uniforms()
    {
        List<String> uniforms = new ArrayList<>(List.of(StringUtils.EMPTY));
        PlayerClass chosenClass = squad ? null : PlayerClass.getPlayerClass(playerClass);
        List<ArmourVariant> variants = chosenClass == null ? List.of() : chosenClass.getArmourVariants();
        Team chosen = chosenTeam();
        if (variants.size() > 1)
            variants.forEach(variant -> uniforms.add(variant.name()));
        else if (chosen != null)
            uniforms.addAll(chosen.getUniforms());
        return uniforms;
    }

    /** The species the class can be; the first entry stands for any. */
    private List<String> species()
    {
        List<String> choices = new ArrayList<>(List.of(StringUtils.EMPTY));
        PlayerClass chosenClass = squad ? null : PlayerClass.getPlayerClass(playerClass);
        if (chosenClass != null)
            chosenClass.getSpecies().getChoices().forEach(choice -> choices.add(choice.text()));
        return choices;
    }

    /** Brings the choices back in line after one of them changed what the others can be. */
    private void repair()
    {
        if (chosenTeam() == null)
        {
            team = NO_TEAM;
            squad = false;
        }
        List<PlayerClass> classes = classes();
        if (classes.stream().noneMatch(type -> type.getShortName().equals(playerClass)))
            playerClass = classes.isEmpty() ? StringUtils.EMPTY : classes.get(0).getShortName();
        if (uniforms().stream().noneMatch(uniform::equalsIgnoreCase))
            uniform = StringUtils.EMPTY;
        if (!species().contains(species))
            species = StringUtils.EMPTY;
    }

    @Override
    protected void init()
    {
        int column = (width - 4 * MARGIN) / 3;
        int bottom = height - 34;
        EditBox search = new EditBox(font, MARGIN, TOP, column, 16, tr("search"));
        search.setHint(tr("search"));
        search.setMaxLength(64);
        search.setValue(query);
        search.setResponder(text ->
        {
            if (text.equals(query))
                return;
            query = text;
            teamScroll = 0;
            rebuild();
        });
        addRenderableWidget(search);
        // Typing rebuilds the screen, and must be able to go on.
        if (!query.isEmpty())
            setInitialFocus(search);
        addRenderableWidget(new CentreList(new ScreenRectangle(MARGIN, TOP + 20, column, bottom - TOP - 20), teamRows(), tr("no_teams"), teamScroll, key -> change(() ->
        {
            team = key;
            classScroll = 0;
        }), value -> teamScroll = value));

        int middle = 2 * MARGIN + column;
        Button single = addRenderableWidget(Button.builder(tr("single"), ignored -> change(() -> squad = false)).bounds(middle, TOP - 2, (column - 4) / 2, OPTION_HEIGHT).build());
        Button group = addRenderableWidget(Button.builder(tr("squad"), ignored -> change(() -> squad = true)).bounds(middle + (column + 4) / 2, TOP - 2, (column - 4) / 2, OPTION_HEIGHT).build());
        single.active = squad;
        group.active = !squad && !team.isEmpty();
        List<CommandCentreRow> rows = classes().stream()
            .map(type -> CommandCentreRow.of(type.getShortName(), type.getNameComponent(), Component.empty()).selected(!squad && type.getShortName().equals(playerClass))).toList();
        addRenderableWidget(new CentreList(new ScreenRectangle(middle, TOP + 20, column, bottom - TOP - 20), rows, tr("no_classes"), classScroll, key -> change(() ->
        {
            playerClass = key;
            squad = false;
        }), value -> classScroll = value));

        int right = 3 * MARGIN + 2 * column;
        int y = optionsTop();
        List<String> uniforms = uniforms();
        option(right, y, column, tr("uniform", uniform.isEmpty() ? tr("uniform.any") : ArmourVariant.displayName(uniform)), uniforms.size() > 1, step -> uniform = next(uniforms, uniform, step));
        List<String> choices = species();
        option(right, y + OPTION_HEIGHT + 2, column, tr("species", species.isEmpty() ? tr("species.any") : SpeciesChoice.parse(species).displayName()), choices.size() > 2,
            step -> species = next(choices, species, step));
        option(right, y + 2 * (OPTION_HEIGHT + 2), column, tr("skill", skill.getDisplayName()), true, step -> skill = next(List.of(BotSkill.values()), skill, step));
        option(right, y + 3 * (OPTION_HEIGHT + 2), column, tr("size", squad ? squadSize : 1), squad, step -> squadSize = next(Arrays.stream(SQUAD_SIZES).boxed().toList(), squadSize, step));
        option(right, y + 4 * (OPTION_HEIGHT + 2), column, tr(independent ? "independent" : "yours"), true, step -> independent = !independent);

        int half = Math.min(120, (width - 3 * MARGIN) / 2);
        Button done = addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, ignored -> finish()).bounds(width / 2 - half - 2, height - 26, half, OPTION_HEIGHT).build());
        done.active = order().isValid();
        addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, ignored -> onClose()).bounds(width / 2 + 2, height - 26, half, OPTION_HEIGHT).build());
        dressPreview();
    }

    private int optionsTop()
    {
        return height - 34 - OPTIONS * (OPTION_HEIGHT + 2);
    }

    private List<CommandCentreRow> teamRows()
    {
        String wanted = query.toLowerCase(Locale.ROOT).trim();
        List<CommandCentreRow> rows = new ArrayList<>();
        for (Team type : teams)
        {
            Component name = type.getDisplayComponent();
            Component pack = Component.literal(type.getContentPack() == null ? StringUtils.EMPTY : type.getContentPack().getName());
            if ((name.getString() + ' ' + type.getShortName() + ' ' + pack.getString()).toLowerCase(Locale.ROOT).contains(wanted))
                rows.add(CommandCentreRow.of(type.getShortName(), name, pack).withColour(type.getTeamColour()).selected(type.getShortName().equals(team)));
        }
        if (!teamless.isEmpty() && tr("no_team").getString().toLowerCase(Locale.ROOT).contains(wanted))
            rows.add(CommandCentreRow.of(NO_TEAM, tr("no_team"), Component.empty()).selected(team.isEmpty()));
        return rows;
    }

    /** A button that steps through the values of an option, backwards with Shift. */
    private void option(int x, int y, int buttonWidth, Component label, boolean enabled, IntConsumer onStep)
    {
        Button button = addRenderableWidget(Button.builder(label, ignored -> change(() -> onStep.accept(hasShiftDown() ? -1 : 1))).bounds(x, y, buttonWidth, OPTION_HEIGHT).build());
        button.active = enabled;
    }

    private static <T> T next(List<T> values, T current, int step)
    {
        int index = values.indexOf(current);
        return values.get(index < 0 ? 0 : Math.floorMod(index + step, values.size()));
    }

    private void change(Runnable choice)
    {
        choice.run();
        repair();
        rebuild();
    }

    private void rebuild()
    {
        clearWidgets();
        init();
    }

    private void finish()
    {
        PacketHandler.sendToServer(new PacketRecruitmentOrder(hand, order()));
        onClose();
    }

    /** Dresses the soldiers shown: the chosen one, or the first few of the squad's classes. */
    private void dressPreview()
    {
        Minecraft game = Minecraft.getInstance();
        preview.clear();
        if (game.level == null)
            return;
        BotOrder order = order();
        Team dressed = order.resolveTeam();
        PlayerClass chosen = order.resolveClass();
        List<PlayerClass> shown = squad ? classes().stream().limit(SHOWN).toList() : Stream.ofNullable(chosen).toList();
        for (PlayerClass type : shown)
        {
            FlanBot soldier = FlansModEntities.botEntity.get().create(game.level);
            if (soldier == null)
                continue;
            String worn = type.showSpecies(type.chooseUniform(order.uniform(), dressed == null ? StringUtils.EMPTY : dressed.getUniform(), null));
            int skin = type.getSkinOverrideVariants().isEmpty() ? BotProfile.NO_SKIN : 0;
            soldier.setAppearance(new BotProfile.OfClass(type, dressed, worn, skill, skin, independent));
            SpeciesSize.fitFigure(soldier);
            preview.add(soldier);
        }
    }

    @Override
    public void render(@NotNull GuiGraphics graphics, int mouseX, int mouseY, float partialTick)
    {
        ClientPlatform.renderBackground(this, graphics, mouseX, mouseY, partialTick);
        graphics.drawCenteredString(font, title, width / 2, 9, CentreStyle.TEXT);
        int column = (width - 4 * MARGIN) / 3;
        int right = 3 * MARGIN + 2 * column;
        int panelBottom = optionsTop() - 4;
        CentreStyle.drawPanel(graphics, font, right, TOP - 2, column, panelBottom - TOP + 2, null);
        super.render(graphics, mouseX, mouseY, partialTick);
        int feet = panelBottom - 8;
        double tallest = preview.stream().mapToDouble(FlanBot::getBbHeight).reduce(HUMAN_HEIGHT, Math::max);
        int scale = Math.max(8, Math.min((int) ((feet - TOP) / (tallest + HEADGEAR)), column / (preview.size() + 1)));
        for (int i = 0; i < preview.size(); i++)
        {
            int x = right + column * (i + 1) / (preview.size() + 1);
            ClientPlatform.renderEntityInInventory(graphics, x, feet, scale, (float) x - mouseX, feet - scale * 1.6F - mouseY, preview.get(i));
        }
    }

    @Override
    public boolean isPauseScreen()
    {
        return false;
    }
}
