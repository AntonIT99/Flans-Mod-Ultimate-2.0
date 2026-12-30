package com.flansmodultimate.client.gui;

import com.flansmodultimate.FlansModTextures;
import com.flansmodultimate.api.teams.ArmourVariant;
import com.flansmodultimate.client.gui.centre.ClassAttachmentsScreen;
import com.flansmodultimate.client.model.SpeciesModels;
import com.flansmodultimate.client.teams.TeamFlagTextures;
import com.flansmodultimate.client.teams.TeamsClientState;
import com.flansmodultimate.common.item.IPaintableItem;
import com.flansmodultimate.common.species.SpeciesChoice;
import com.flansmodultimate.common.species.SpeciesLook;
import com.flansmodultimate.common.types.ArmourOption;
import com.flansmodultimate.common.types.ArmourVariants;
import com.flansmodultimate.common.types.PlayerClass;
import com.flansmodultimate.common.types.Team;
import com.flansmodultimate.config.ModClientConfig;
import com.flansmodultimate.network.PacketHandler;
import com.flansmodultimate.network.client.teams.PacketTeamsState;
import com.flansmodultimate.network.server.teams.PacketTeamsAction;
import com.flansmodultimate.platform.client.ClientPlatform;
import com.flansmodultimate.util.ModUtils;
import com.mojang.blaze3d.platform.Window;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;

/** Modern recreation of the legacy team and class selection window. */
public final class TeamsSelectScreen extends Screen
{
    /** Box of the team flag drawn inside a team button. */
    private static final int TEAM_FLAG_WIDTH = 24;
    private static final int TEAM_FLAG_HEIGHT = 16;
    /** How many species of a class its tooltip lists. */
    private static final int SPECIES_LINES = 12;
    private static final int CLASS_WIDTH = 73;
    /** Where the band with the equipment slots starts in the panel texture. */
    private static final int SLOTS_V = 23;
    private static final int UNIFORM_WIDTH = 20;
    /** The uniform buttons get this narrow before a class name is shortened. */
    private static final int NARROW_UNIFORM_WIDTH = 16;
    /** The part of the class names that has to fit for another column. The few longer ones are shortened then. */
    private static final double WHOLE_NAMES = 0.8;
    private static final int BORDER_WIDTH = ClassMenuLayout.BORDER_WIDTH;
    /** Height of the class skin switch, which fits into the title bar. */
    private static final int SKIN_SWITCH_HEIGHT = 14;
    /** Space left free beside the name inside a class button. */
    private static final int NAME_MARGIN = 3;
    /** Class names never get smaller than this. A name still too long is shortened, and its tooltip has it whole. */
    private static final float MIN_NAME_SCALE = 0.6F;
    /** A class name keeps this much room before the uniform buttons get narrower. */
    private static final int MIN_NAME_WIDTH = 40;
    private static final List<EquipmentSlot> PIECE_SLOTS = List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET);
    private static final List<EquipmentSlot> ICON_SLOTS = List.of(EquipmentSlot.CHEST, EquipmentSlot.HEAD, EquipmentSlot.LEGS);

    private final boolean classMenu;
    /**
     * Choices of the update that opened this screen. Only that update carries them; the periodic syncs that follow send
     * empty lists, so the screen keeps its own copy.
     */
    private final List<PacketTeamsState.TeamChoice> teamChoices;
    private final List<PacketTeamsState.ClassChoice> classChoices;
    /** The uniform picked for a class in this screen with the pieces and species chosen for it, by class id. */
    private final Map<String, String> uniforms = new HashMap<>();
    /** Classes whose changed uniform the server does not know yet. */
    private final Set<String> unsentUniforms = new LinkedHashSet<>();
    /** What the attachment button of a class shows, by class id; only classes with attachments to choose from have one. */
    private final Map<String, ItemStack> attachmentIcons = new HashMap<>();
    private int panelHeight;
    /** Pixels a column of the class menu is wider than its texture, so that class names fit beside the uniform buttons. */
    private int extraWidth;
    private int columns = 1;
    private int uniformWidth = UNIFORM_WIDTH;
    private int page;
    private int pageCount;
    private int firstChoice;
    private int visibleChoices;
    private int visibleRows;

    public TeamsSelectScreen(boolean classMenu)
    {
        super(Component.translatable(classMenu ? "gui.flansmod.teams.choose_class" : "gui.flansmod.teams.choose_team"));
        this.classMenu = classMenu;
        PacketTeamsState state = TeamsClientState.get();
        teamChoices = state == null ? List.of() : state.getTeamChoices();
        classChoices = state == null ? List.of() : state.getClassChoices();
        for (PacketTeamsState.ClassChoice choice : classChoices)
        {
            PlayerClass playerClass = choice.uniforms().attachments() ? PlayerClass.getPlayerClass(choice.id()) : null;
            ItemStack icon = playerClass == null ? ItemStack.EMPTY : ClassAttachmentsScreen.findIcon(playerClass, ownTeam(), variantNames(choice));
            if (!icon.isEmpty())
                attachmentIcons.put(choice.id(), icon);
        }
    }

    /** The team the classes to choose from belong to. */
    @Nullable
    private static Team ownTeam()
    {
        PacketTeamsState state = TeamsClientState.get();
        return state == null ? null : Team.getTeam(state.getSelectedTeam());
    }

    private static List<String> variantNames(PacketTeamsState.ClassChoice choice)
    {
        return choice.uniforms().names().isEmpty() ? List.of("") : choice.uniforms().names();
    }

    @Override
    protected void init()
    {
        PacketTeamsState state = TeamsClientState.get();
        if (state == null)
        {
            onClose();
            return;
        }
        int count = classMenu ? classChoices.size() : teamChoices.size();
        int rowsPerPage;
        if (classMenu)
            rowsPerPage = spreadOverWindow(count);
        else
        {
            // Leave eight pixels above and below the panel, reserving one row for navigation when needed.
            int availableRows = Math.max(1, (height - 45) / 24);
            rowsPerPage = count > availableRows ? Math.max(1, (height - 69) / 24) : availableRows;
        }
        int choicesPerPage = rowsPerPage * columns;
        pageCount = Math.max(1, (count + choicesPerPage - 1) / choicesPerPage);
        page = Math.min(page, pageCount - 1);
        firstChoice = page * choicesPerPage;
        visibleChoices = Math.min(choicesPerPage, count - firstChoice);
        visibleRows = (visibleChoices + columns - 1) / columns;
        panelHeight = 29 + 24 * visibleRows + (pageCount > 1 ? 24 : 0);
        int left = left();
        int top = height / 2 - panelHeight / 2;

        if (classMenu)
        {
            addSkinSwitch(left, top);
            float nameScale = nameScale();
            for (int i = 0; i < visibleChoices; i++)
            {
                PacketTeamsState.ClassChoice choice = classChoices.get(firstChoice + i);
                int x = columnLeft(left, i / visibleRows);
                int y = top + 24 + 24 * (i % visibleRows);
                Button button = new ClassButton(x, y, classWidth(choice), choice.displayName().copy(), nameScale, ignored -> chooseClass(choice));
                button.active = state.getPlayerRank() >= choice.unlockLevel() && state.getPlayerPrestige() >= choice.requiredPrestige() && !choice.isFull() && !choice.isEraBlocked();
                addRenderableWidget(button);
                addUniformButtons(choice, x + classWidth(choice) + 1, y, button.active);
            }
        }
        else
        {
            for (int i = 0; i < visibleRows; i++)
            {
                PacketTeamsState.TeamChoice choice = teamChoices.get(firstChoice + i);
                Component label = choice.displayName().copy().withStyle(style -> style.withColor(choice.colour()));
                addRenderableWidget(Button.builder(label, ignored -> chooseTeam(choice.id())).bounds(left + 10, top + 24 + 24 * i, 236, 20).build());
            }
        }
        if (pageCount > 1)
        {
            int navigationY = top + 24 + 24 * visibleRows;
            Button previous = Button.builder(Component.literal("<"), ignored -> changePage(-1)).bounds(left + BORDER_WIDTH, navigationY, 30, 20).build();
            previous.active = page > 0;
            addRenderableWidget(previous);
            Button next = Button.builder(Component.literal(">"), ignored -> changePage(1)).bounds(left + panelWidth() - 39, navigationY, 30, 20).build();
            next.active = page < pageCount - 1;
            addRenderableWidget(next);
        }
    }

    /** Lets the player keep their own skin, for everyone to see, instead of wearing the one of their class. */
    private void addSkinSwitch(int left, int top)
    {
        int titleEnd = left + 8 + font.width(title) + 6;
        int right = left + panelWidth() - BORDER_WIDTH;
        int needed = Math.max(font.width(skinSwitchLabel(true)), font.width(skinSwitchLabel(false))) + 8;
        int switchWidth = Math.min(needed, right - titleEnd);
        addRenderableWidget(Button.builder(skinSwitchLabel(ModClientConfig.WEAR_CLASS_SKIN.get()), button ->
        {
            boolean worn = !ModClientConfig.WEAR_CLASS_SKIN.get();
            ModClientConfig.setAndSave(ModClientConfig.WEAR_CLASS_SKIN, worn);
            button.setMessage(skinSwitchLabel(worn));
        }).bounds(right - switchWidth, top + 4, switchWidth, SKIN_SWITCH_HEIGHT).tooltip(Tooltip.create(Component.translatable("gui.flansmod.teams.class_skin.tooltip"))).build());
    }

    private static Component skinSwitchLabel(boolean worn)
    {
        return CommonComponents.optionStatus(Component.translatable("gui.flansmod.teams.class_skin"), worn);
    }

    private void addUniformButtons(PacketTeamsState.ClassChoice choice, int left, int y, boolean active)
    {
        int x = left;
        if (hasUniformChoice(choice))
        {
            addUniformButton(x, y, active, () -> nextUniform(choice, hasShiftDown() ? -1 : 1), choice);
            x += uniformWidth + 1;
        }
        for (EquipmentSlot slot : choiceSlots(choice))
        {
            addUniformButton(x, y, active && !options(choice, slot).isEmpty(), () -> nextPiece(choice, slot, hasShiftDown() ? -1 : 1), choice);
            x += uniformWidth + 1;
        }
        if (hasSpeciesChoice(choice))
        {
            addUniformButton(x, y, active, () -> nextSpecies(choice, hasShiftDown() ? -1 : 1), choice);
            x += uniformWidth + 1;
        }
        if (attachmentIcons.containsKey(choice.id()))
        {
            Button button = Button.builder(Component.empty(), ignored -> chooseAttachments(choice)).bounds(x, y, uniformWidth, 20).build();
            button.active = active;
            addRenderableWidget(button);
        }
    }

    private void chooseAttachments(PacketTeamsState.ClassChoice choice)
    {
        PlayerClass playerClass = PlayerClass.getPlayerClass(choice.id());
        if (playerClass != null)
            minecraft.setScreen(new ClassAttachmentsScreen(this, playerClass, ownTeam(), uniform(choice), uniform ->
            {
                changeUniform(choice, uniform);
                sendUniforms();
            }));
    }

    /** A button that changes the uniform of a class. Changing it can open or close the choice of a piece. */
    private void addUniformButton(int x, int y, boolean active, Supplier<String> next, PacketTeamsState.ClassChoice choice)
    {
        Button button = Button.builder(Component.empty(), ignored ->
        {
            changeUniform(choice, next.get());
            rebuildWidgets();
        }).bounds(x, y, uniformWidth, 20).build();
        button.active = active;
        addRenderableWidget(button);
    }

    private void changePage(int offset)
    {
        page = Math.max(0, Math.min(pageCount - 1, page + offset));
        rebuildWidgets();
    }

    private void chooseTeam(String id)
    {
        PacketHandler.sendToServer(PacketTeamsAction.selectTeam(id));
        minecraft.setScreen(null);
    }

    private static boolean hasUniformChoice(PacketTeamsState.ClassChoice choice)
    {
        return choice.uniforms().names().size() > 1;
    }

    private static boolean hasSpeciesChoice(PacketTeamsState.ClassChoice choice)
    {
        return choice.uniforms().species().size() > 1;
    }

    private int classWidth(PacketTeamsState.ClassChoice choice)
    {
        return CLASS_WIDTH + extraWidth - uniformButtons(choice) * (uniformWidth + 1);
    }

    private int uniformButtons(PacketTeamsState.ClassChoice choice)
    {
        return choiceSlots(choice).size() + (hasUniformChoice(choice) ? 1 : 0) + (hasSpeciesChoice(choice) ? 1 : 0) + (attachmentIcons.containsKey(choice.id()) ? 1 : 0);
    }

    /** The slots that have a choice in at least one uniform, so that the buttons stay in place when the uniform changes. */
    private static List<EquipmentSlot> choiceSlots(PacketTeamsState.ClassChoice choice)
    {
        PlayerClass playerClass = choice.uniforms().pieces().isEmpty() ? null : PlayerClass.getPlayerClass(choice.id());
        if (playerClass == null)
            return List.of();
        List<String> names = variantNames(choice);
        return PIECE_SLOTS.stream().filter(slot -> names.stream().anyMatch(name -> !options(choice, playerClass, slot, name).isEmpty())).toList();
    }

    private static List<ArmourOption> options(PacketTeamsState.ClassChoice choice, PlayerClass playerClass, EquipmentSlot slot, String uniform)
    {
        return playerClass.getArmourOptions(slot, uniform).stream().filter(option -> choice.uniforms().pieces().contains(option.piece())).toList();
    }

    /** What the chosen uniform of a class can be worn with in a slot instead of its own piece. */
    private List<ArmourOption> options(PacketTeamsState.ClassChoice choice, EquipmentSlot slot)
    {
        PlayerClass playerClass = PlayerClass.getPlayerClass(choice.id());
        return playerClass == null ? List.of() : options(choice, playerClass, slot, uniform(choice));
    }

    /**
     * Takes as many columns as the classes need, and a finer GUI scale if they do not fit at the one of the player. The scale
     * is put back when the menu closes.
     *
     * @return the rows of a page
     */
    private int spreadOverWindow(int count)
    {
        Window window = minecraft.getWindow();
        int buttons = Math.max(1, classChoices.stream().mapToInt(this::uniformButtons).max().orElse(0));
        ClassMenuLayout layout = ClassMenuLayout.choose(window.getWidth(), window.getHeight(), playerScale(), count, scale -> extraWidth(1D, smallestNameScale(scale), NARROW_UNIFORM_WIDTH),
            scale -> extraWidth(WHOLE_NAMES, smallestNameScale(scale), NARROW_UNIFORM_WIDTH), Math.max(CLASS_WIDTH, extraWidth(1D, 1D, UNIFORM_WIDTH)));
        window.setGuiScale(layout.guiScale());
        width = window.getGuiScaledWidth();
        height = window.getGuiScaledHeight();
        columns = layout.columns();
        extraWidth = layout.extraWidth();
        uniformWidth = UNIFORM_WIDTH;
        while (uniformWidth > NARROW_UNIFORM_WIDTH && extraWidth(1D, smallestNameScale(layout.guiScale()), uniformWidth) > extraWidth)
            uniformWidth--;
        uniformWidth = Math.min(uniformWidth, (CLASS_WIDTH + extraWidth - MIN_NAME_WIDTH) / buttons - 1);
        return layout.rowsPerPage();
    }

    /** The GUI scale the player has set. */
    private double playerScale()
    {
        return minecraft.getWindow().calculateScale(minecraft.options.guiScale().get(), minecraft.isEnforceUnicode());
    }

    /** The extra width at which this part of the classes has room for the whole name beside the uniform buttons. */
    private int extraWidth(double part, double nameScale, int buttonWidth)
    {
        int[] widths = classChoices.stream()
            .mapToInt(choice -> (int) Math.ceil(font.width(choice.displayName()) * nameScale) + 2 * NAME_MARGIN + uniformButtons(choice) * (buttonWidth + 1) - CLASS_WIDTH).sorted().toArray();
        return widths.length == 0 ? 0 : widths[(int) Math.ceil(part * widths.length) - 1];
    }

    /** The smallest size of class names at which each of their dots covers whole pixels of the window. */
    private static double smallestNameScale(double guiScale)
    {
        return Math.min(1D, Math.ceil(MIN_NAME_SCALE * guiScale) / guiScale);
    }

    /** One size for all names, at which the longest one fits unless it is shortened in favor of another column. */
    private float nameScale()
    {
        float scale = 1F;
        for (PacketTeamsState.ClassChoice choice : classChoices)
            scale = Math.min(scale, (classWidth(choice) - 2F * NAME_MARGIN) / Math.max(1, font.width(choice.displayName())));
        // Letters look even only if each of their dots covers whole pixels of the window.
        float guiScale = (float) minecraft.getWindow().getGuiScale();
        float even = (float) Math.floor(scale * guiScale + 0.001F) / guiScale;
        if (even >= MIN_NAME_SCALE)
            return even;
        return columns > 1 ? (float) smallestNameScale(guiScale) : Math.max(MIN_NAME_SCALE, scale);
    }

    private int left()
    {
        return (width - panelWidth()) / 2;
    }

    private int panelWidth()
    {
        return ClassMenuLayout.panelWidth(columns, extraWidth);
    }

    /** Where the class buttons of a column start. */
    private int columnLeft(int left, int column)
    {
        return left + BORDER_WIDTH + column * (ClassMenuLayout.COLUMN_WIDTH + extraWidth + ClassMenuLayout.COLUMN_GAP);
    }

    private String uniform(PacketTeamsState.ClassChoice choice)
    {
        return uniforms.getOrDefault(choice.id(), choice.uniforms().selected());
    }

    private String nextUniform(PacketTeamsState.ClassChoice choice, int step)
    {
        List<String> names = choice.uniforms().names();
        String worn = uniform(choice);
        String next = names.get(Math.floorMod(names.indexOf(ArmourVariant.nameOf(worn)) + step, names.size()));
        // Pieces that go with the next uniform too stay on, and attachments wait for a piece they fit.
        PlayerClass playerClass = PlayerClass.getPlayerClass(choice.id());
        return playerClass == null ? next : playerClass.chooseUniform(ArmourVariants.withSpecies(ArmourVariants.uniform(next, ArmourVariants.piecesOf(worn), ArmourVariants.attachmentsOf(worn)), ArmourVariants.speciesOf(worn)), "", null);
    }

    /** Steps from the uniform's own piece through the other ones. */
    private String nextPiece(PacketTeamsState.ClassChoice choice, EquipmentSlot slot, int step)
    {
        String worn = uniform(choice);
        Map<EquipmentSlot, String> pieces = ArmourVariants.piecesOf(worn);
        List<String> options = options(choice, slot).stream().map(ArmourOption::piece).toList();
        int next = Math.floorMod(options.indexOf(pieces.get(slot)) + 1 + step, options.size() + 1);
        if (next == 0)
            pieces.remove(slot);
        else
            pieces.put(slot, options.get(next - 1));
        return ArmourVariants.withSpecies(ArmourVariants.uniform(ArmourVariant.nameOf(worn), pieces, ArmourVariants.attachmentsOf(worn)), ArmourVariants.speciesOf(worn));
    }

    /** Steps from a species drawn for every spawn through those of the class. */
    private String nextSpecies(PacketTeamsState.ClassChoice choice, int step)
    {
        List<String> species = choice.uniforms().species();
        int next = Math.floorMod(speciesIndex(choice) + 1 + step, species.size() + 1);
        return ArmourVariants.withSpecies(uniform(choice), next == 0 ? null : SpeciesChoice.parse(species.get(next - 1)));
    }

    /** The species chosen for a class, or an empty string when it is drawn. */
    private String species(PacketTeamsState.ClassChoice choice)
    {
        SpeciesChoice chosen = ArmourVariants.speciesOf(uniform(choice));
        return chosen == null ? "" : chosen.text();
    }

    /** Which species of the class is chosen, whatever its look, or -1 when it is drawn. */
    private int speciesIndex(PacketTeamsState.ClassChoice choice)
    {
        SpeciesChoice chosen = ArmourVariants.speciesOf(uniform(choice));
        return chosen == null ? -1 : choice.uniforms().species().indexOf(chosen.withLook(SpeciesLook.DEFAULT).text());
    }

    private void changeUniform(PacketTeamsState.ClassChoice choice, String uniform)
    {
        uniforms.put(choice.id(), uniform);
        unsentUniforms.add(choice.id());
    }

    /** The reference that tells the server the class and what to wear as it. */
    private String reference(PacketTeamsState.ClassChoice choice)
    {
        String uniform = uniform(choice);
        String name = ArmourVariant.nameOf(uniform);
        // The issued uniform is not named, so that it follows the team when that is issued another one.
        boolean issued = choice.uniforms().names().isEmpty() || choice.uniforms().names().get(0).equals(name);
        String wish = ArmourVariants.uniform(issued ? "" : name, ArmourVariants.piecesOf(uniform), ArmourVariants.attachmentsOf(uniform));
        return ArmourVariants.reference(choice.id(), ArmourVariants.withSpecies(wish, ArmourVariants.speciesOf(uniform)));
    }

    /** Has the server remember what was changed, also for classes the player does not choose now. */
    private void sendUniforms()
    {
        if (minecraft != null && minecraft.getConnection() != null)
            classChoices.stream().filter(choice -> unsentUniforms.contains(choice.id())).forEach(choice -> PacketHandler.sendToServer(PacketTeamsAction.rememberUniform(reference(choice))));
        unsentUniforms.clear();
    }

    @Override
    public void removed()
    {
        super.removed();
        sendUniforms();
        if (classMenu && minecraft != null)
            minecraft.getWindow().setGuiScale(playerScale());
    }

    private void chooseClass(PacketTeamsState.ClassChoice choice)
    {
        sendUniforms();
        PacketHandler.sendToServer(PacketTeamsAction.selectClass(reference(choice)));
        minecraft.setScreen(null);
    }

    @Override
    public void render(@NotNull GuiGraphics graphics, int mouseX, int mouseY, float partialTick)
    {
        ClientPlatform.renderBackground(this, graphics, mouseX, mouseY, partialTick);
        if (TeamsClientState.get() == null)
            return;
        int left = left();
        int top = height / 2 - panelHeight / 2;
        renderPanel(graphics, left, top, 0, 22, 0);
        int count = visibleRows + (pageCount > 1 ? 1 : 0);
        for (int row = 0; row < count; row++)
            renderPanel(graphics, left, top + 22 + 24 * row, 48, 24, classMenu && row < visibleRows ? (visibleChoices - row + visibleRows - 1) / visibleRows : 0);
        renderPanel(graphics, left, top + 22 + 24 * count, 73, 7, 0);
        graphics.drawString(font, title, left + 8, top + 7, 0xFFFFFF, true);
        if (pageCount > 1)
            graphics.drawCenteredString(font, (page + 1) + " / " + pageCount, width / 2, top + 30 + 24 * visibleRows, 0xFFFFFF);
        super.render(graphics, mouseX, mouseY, partialTick);

        if (classMenu)
            renderLoadouts(graphics, left, top, mouseX, mouseY);
        else
            renderTeamFlags(graphics, left, top);
    }

    /**
     * Draws a band of the panel. The plain part under the class buttons is repeated for the extra width.
     *
     * @param classes how many columns, from the left, have a class in this band and so get the equipment slots
     */
    private void renderPanel(GuiGraphics graphics, int left, int y, int v, int bandHeight, int classes)
    {
        blitPanel(graphics, left, y, 0, v, BORDER_WIDTH, bandHeight);
        for (int column = 0; column < columns; column++)
        {
            int x = columnLeft(left, column);
            int columnV = column < classes ? SLOTS_V : v;
            for (int drawn = 0; drawn < extraWidth; drawn += CLASS_WIDTH)
                blitPanel(graphics, x + drawn, y, BORDER_WIDTH, columnV, Math.min(CLASS_WIDTH, extraWidth - drawn), bandHeight);
            blitPanel(graphics, x + extraWidth, y, BORDER_WIDTH, columnV, ClassMenuLayout.COLUMN_WIDTH, bandHeight);
            if (column < columns - 1)
                blitPanel(graphics, x + extraWidth + ClassMenuLayout.COLUMN_WIDTH, y, BORDER_WIDTH, v, ClassMenuLayout.COLUMN_GAP, bandHeight);
        }
        blitPanel(graphics, left + panelWidth() - BORDER_WIDTH, y, 256 - BORDER_WIDTH, v, BORDER_WIDTH, bandHeight);
    }

    private static void blitPanel(GuiGraphics graphics, int x, int y, int u, int v, int bandWidth, int bandHeight)
    {
        graphics.blit(FlansModTextures.TEXTURE_GUI_TEAMS, x, y, u, v, bandWidth, bandHeight, 256, 256);
    }

    /** The flag of each team at the left end of its button. */
    private void renderTeamFlags(GuiGraphics graphics, int left, int top)
    {
        for (int i = 0; i < visibleRows; i++)
        {
            TeamFlagTextures.FlagTexture flag = TeamFlagTextures.get(Team.getTeam(teamChoices.get(firstChoice + i).id()));
            if (flag != null)
                TeamFlagTextures.draw(graphics, flag, left + 14, top + 26 + 24 * i, TEAM_FLAG_WIDTH, TEAM_FLAG_HEIGHT);
        }
    }

    private void renderLoadouts(GuiGraphics graphics, int left, int top, int mouseX, int mouseY)
    {
        for (int i = 0; i < visibleChoices; i++)
        {
            PacketTeamsState.ClassChoice choice = classChoices.get(firstChoice + i);
            int columnLeft = columnLeft(left, i / visibleRows);
            int row = i % visibleRows;
            List<ItemStack> loadout = choice.loadout();
            for (int slot = 0; slot < Math.min(9, loadout.size()); slot++)
            {
                int x = columnLeft + extraWidth + 76 + 18 * slot;
                int y = top + 26 + 24 * row;
                ItemStack stack = loadout.get(slot);
                graphics.renderItem(stack, x, y);
                graphics.renderItemDecorations(font, stack, x, y);
                if (mouseX >= x && mouseX < x + 16 && mouseY >= y && mouseY < y + 16)
                    graphics.renderTooltip(font, stack, mouseX, mouseY);
            }
            int y = top + 24 + 24 * row;
            boolean hoveredRow = mouseY >= y && mouseY < y + 20;
            renderUniform(graphics, choice, columnLeft + classWidth(choice) + 1, y, mouseX, hoveredRow ? mouseY : -1);
            if (hoveredRow && mouseX >= columnLeft && mouseX < columnLeft + classWidth(choice))
                graphics.renderComponentTooltip(font, classTooltip(choice), mouseX, mouseY);
        }
    }

    /** Draws the pieces on the uniform buttons of a class. A negative mouse height stands for a mouse on another row. */
    private void renderUniform(GuiGraphics graphics, PacketTeamsState.ClassChoice choice, int left, int y, int mouseX, int mouseY)
    {
        int x = left;
        if (hasUniformChoice(choice))
        {
            renderPiece(graphics, uniformIcon(choice), x, y);
            if (mouseY >= 0 && mouseX >= x && mouseX < x + uniformWidth)
                graphics.renderComponentTooltip(font, uniformTooltip(choice), mouseX, mouseY);
            x += uniformWidth + 1;
        }
        for (EquipmentSlot slot : choiceSlots(choice))
        {
            renderPiece(graphics, wornPiece(choice, slot), x, y);
            if (mouseY >= 0 && mouseX >= x && mouseX < x + uniformWidth)
                graphics.renderComponentTooltip(font, pieceTooltip(choice, slot), mouseX, mouseY);
            x += uniformWidth + 1;
        }
        if (hasSpeciesChoice(choice))
        {
            renderSpecies(graphics, species(choice), x, y);
            if (mouseY >= 0 && mouseX >= x && mouseX < x + uniformWidth)
                graphics.renderComponentTooltip(font, speciesTooltip(choice), mouseX, mouseY);
            x += uniformWidth + 1;
        }
        ItemStack attachment = attachmentIcons.get(choice.id());
        if (attachment == null)
            return;
        renderPiece(graphics, attachment, x, y);
        if (mouseY >= 0 && mouseX >= x && mouseX < x + uniformWidth)
            graphics.renderComponentTooltip(font, attachmentTooltip(choice), mouseX, mouseY);
    }

    /** Draws the armor or the face of a species on its button, else the first letter of its name. */
    private void renderSpecies(GuiGraphics graphics, String chosen, int x, int y)
    {
        boolean drawn = chosen.isEmpty();
        SpeciesChoice species = SpeciesChoice.parse(chosen);
        ItemStack icon = ItemStack.EMPTY;
        if (!drawn)
            icon = species.isHuman() ? new ItemStack(Items.PLAYER_HEAD) : Optional.ofNullable(species.findArmor()).flatMap(ModUtils::getItemStack).orElse(ItemStack.EMPTY);
        ResourceLocation face = drawn ? null : SpeciesModels.getFace(species);
        if (!icon.isEmpty())
            renderPiece(graphics, icon, x, y);
        else if (face != null)
        {
            int size = Math.min(12, uniformWidth - 4);
            PlayerFaceRenderer.draw(graphics, face, x + (uniformWidth - size) / 2, y + 10 - size / 2, size);
        }
        else
            graphics.drawCenteredString(font, drawn ? "?" : species.displayName().getString(1), x + uniformWidth / 2, y + 6, 0xFFFFFF);
    }

    /** The species of a class with the chosen one marked; of many only those around it. */
    private List<Component> speciesTooltip(PacketTeamsState.ClassChoice choice)
    {
        List<Component> lines = new ArrayList<>();
        lines.add(Component.translatable("gui.flansmod.teams.species"));
        List<String> species = choice.uniforms().species();
        int chosen = speciesIndex(choice);
        lines.add(Component.translatable("gui.flansmod.teams.species.random").withStyle(chosen < 0 ? ChatFormatting.YELLOW : ChatFormatting.GRAY));
        int first = Math.max(0, Math.min(chosen - SPECIES_LINES / 2, species.size() - SPECIES_LINES));
        int last = Math.min(species.size(), first + SPECIES_LINES);
        if (first > 0)
            lines.add(Component.literal("...").withStyle(ChatFormatting.GRAY));
        for (int i = first; i < last; i++)
            lines.add(Component.empty().append(SpeciesChoice.parse(species.get(i)).displayName()).withStyle(i == chosen ? ChatFormatting.YELLOW : ChatFormatting.GRAY));
        if (last < species.size())
            lines.add(Component.literal("...").withStyle(ChatFormatting.GRAY));
        return lines;
    }

    /** What the player changed on the pieces of the chosen uniform. */
    private List<Component> attachmentTooltip(PacketTeamsState.ClassChoice choice)
    {
        List<Component> lines = new ArrayList<>();
        lines.add(Component.translatable("gui.flansmod.teams.attachments.tooltip"));
        PlayerClass playerClass = PlayerClass.getPlayerClass(choice.id());
        if (playerClass != null)
            ClassAttachmentsScreen.describeChanges(playerClass, ownTeam(), uniform(choice)).forEach(change -> lines.add(change.copy().withStyle(ChatFormatting.YELLOW)));
        if (lines.size() == 1)
            lines.add(Component.translatable("gui.flansmod.teams.attachments.default").withStyle(ChatFormatting.GRAY));
        return lines;
    }

    /** Draws an item in the middle of a uniform button, smaller on a button that had to get narrower. */
    private void renderPiece(GuiGraphics graphics, ItemStack stack, int x, int y)
    {
        float scale = Math.min(1F, (uniformWidth - 4) / 16F);
        graphics.pose().pushPose();
        graphics.pose().translate(x + (uniformWidth - 16 * scale) / 2F, y + 10 - 8 * scale, 0F);
        graphics.pose().scale(scale, scale, 1F);
        graphics.renderItem(stack, 0, 0);
        graphics.pose().popPose();
    }

    private ItemStack wornPiece(PacketTeamsState.ClassChoice choice, EquipmentSlot slot)
    {
        PlayerClass playerClass = PlayerClass.getPlayerClass(choice.id());
        return playerClass == null ? ItemStack.EMPTY : playerClass.getArmour(slot, uniform(choice));
    }

    /** The piece of the uniform itself and what can be worn instead, with the chosen one marked. */
    private List<Component> pieceTooltip(PacketTeamsState.ClassChoice choice, EquipmentSlot slot)
    {
        List<Component> lines = new ArrayList<>();
        lines.add(Component.translatable("gui.flansmod.teams.uniform_piece." + slot.getName()));
        PlayerClass playerClass = PlayerClass.getPlayerClass(choice.id());
        if (playerClass == null)
            return lines;
        String uniform = uniform(choice);
        ArmourOption chosen = playerClass.getChosenOption(slot, uniform);
        lines.add(pieceName(playerClass.getArmour(slot, ArmourVariant.nameOf(uniform)), chosen == null));
        options(choice, slot).forEach(option -> lines.add(pieceName(option.createStack(), option.equals(chosen))));
        return lines;
    }

    private static Component pieceName(ItemStack stack, boolean worn)
    {
        MutableComponent name = stack.isEmpty() ? Component.translatable("gui.flansmod.teams.uniform_piece.none") : stack.getHoverName().copy();
        // Pieces that differ only in their colour share their name.
        if (stack.getItem() instanceof IPaintableItem<?> paintable && !paintable.getPaintjob(stack).getDisplayName().isBlank())
            name.append(" (").append(paintable.getPaintjob(stack).getDisplayText()).append(")");
        return name.withStyle(worn ? ChatFormatting.YELLOW : ChatFormatting.GRAY);
    }

    /** The piece that shows the chosen uniform best: the first one that is not the same in every uniform. */
    private ItemStack uniformIcon(PacketTeamsState.ClassChoice choice)
    {
        PlayerClass playerClass = PlayerClass.getPlayerClass(choice.id());
        if (playerClass == null)
            return ItemStack.EMPTY;
        String uniform = ArmourVariant.nameOf(uniform(choice));
        ItemStack icon = ItemStack.EMPTY;
        for (EquipmentSlot slot : ICON_SLOTS)
        {
            ItemStack piece = playerClass.getArmour(slot, uniform);
            if (choice.uniforms().names().stream().anyMatch(other -> !ItemStack.isSameItem(piece, playerClass.getArmour(slot, other))) && !piece.isEmpty())
                return piece;
            if (icon.isEmpty())
                icon = piece;
        }
        return icon;
    }

    private List<Component> uniformTooltip(PacketTeamsState.ClassChoice choice)
    {
        List<Component> lines = new ArrayList<>();
        lines.add(Component.translatable("gui.flansmod.teams.uniform"));
        String worn = ArmourVariant.nameOf(uniform(choice));
        choice.uniforms().names().forEach(name -> lines.add(ArmourVariant.displayName(name).withStyle(name.equals(worn) ? ChatFormatting.YELLOW : ChatFormatting.GRAY)));
        return lines;
    }

    /** The full class name, its requirements, and how many of its limited slots are taken. */
    private static List<Component> classTooltip(PacketTeamsState.ClassChoice choice)
    {
        List<Component> lines = new ArrayList<>();
        lines.add(choice.displayName().copy());
        lines.add(Component.translatable("gui.flansmod.teams.required_rank", choice.unlockLevel()));
        if (choice.requiredPrestige() > 0)
            lines.add(Component.translatable("gui.flansmod.teams.required_prestige", choice.requiredPrestige()));
        if (choice.capacity() != PacketTeamsState.UNLIMITED_CLASS)
            lines.add(Component.translatable("gui.flansmod.teams.class_slots", choice.used(), choice.capacity()));
        if (choice.isEraBlocked())
            lines.add(Component.translatable("gui.flansmod.teams.class_era_blocked", choice.eraBlocked()).withStyle(ChatFormatting.RED));
        return lines;
    }

    @Override
    public boolean isPauseScreen()
    {
        return false;
    }

    /** A button whose name is drawn smaller instead of scrolling. */
    private static final class ClassButton extends Button
    {
        private final float nameScale;

        private ClassButton(int x, int y, int width, Component name, float nameScale, OnPress onPress)
        {
            super(x, y, width, 20, name, onPress, DEFAULT_NARRATION);
            this.nameScale = nameScale;
        }

        @Override
        public void renderString(@NotNull GuiGraphics graphics, @NotNull Font font, int colour)
        {
            String name = getMessage().getString();
            int available = (int) ((getWidth() - 2 * NAME_MARGIN) / nameScale);
            if (font.width(name) > available)
                name = font.plainSubstrByWidth(name, available - font.width("...")) + "...";
            graphics.pose().pushPose();
            graphics.pose().translate(getX() + Math.round((getWidth() - font.width(name) * nameScale) / 2F), getY() + getHeight() / 2F, 0F);
            graphics.pose().scale(nameScale, nameScale, 1F);
            graphics.drawString(font, name, 0, -4, colour);
            graphics.pose().popPose();
        }
    }
}
