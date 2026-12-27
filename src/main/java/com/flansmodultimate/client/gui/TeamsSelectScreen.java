package com.flansmodultimate.client.gui;

import com.flansmodultimate.FlansModTextures;
import com.flansmodultimate.api.teams.ArmourVariant;
import com.flansmodultimate.client.teams.TeamFlagTextures;
import com.flansmodultimate.client.teams.TeamsClientState;
import com.flansmodultimate.common.types.ArmourVariants;
import com.flansmodultimate.common.types.PlayerClass;
import com.flansmodultimate.common.types.Team;
import com.flansmodultimate.network.PacketHandler;
import com.flansmodultimate.network.client.teams.PacketTeamsState;
import com.flansmodultimate.network.server.teams.PacketTeamsAction;
import com.flansmodultimate.platform.client.ClientPlatform;
import org.jetbrains.annotations.NotNull;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Modern recreation of the legacy team and class selection window. */
public final class TeamsSelectScreen extends Screen
{
    /** Box of the team flag drawn inside a team button. */
    private static final int TEAM_FLAG_WIDTH = 24;
    private static final int TEAM_FLAG_HEIGHT = 16;
    private static final int CLASS_WIDTH = 73;
    private static final int UNIFORM_WIDTH = 20;
    /** Left border of the panel, which stays outside the part repeated to widen it. */
    private static final int BORDER_WIDTH = 9;
    private static final int SCREEN_MARGIN = 8;
    /** Space left free beside the name inside a class button. */
    private static final int NAME_MARGIN = 3;
    /** Class names never get smaller than this. A name still too long is shortened, and its tooltip has it whole. */
    private static final float MIN_NAME_SCALE = 0.6F;
    private static final List<EquipmentSlot> ICON_SLOTS = List.of(EquipmentSlot.CHEST, EquipmentSlot.HEAD, EquipmentSlot.LEGS);

    private final boolean classMenu;
    /**
     * Choices of the update that opened this screen. Only that update carries them; the periodic syncs that follow send
     * empty lists, so the screen keeps its own copy.
     */
    private final List<PacketTeamsState.TeamChoice> teamChoices;
    private final List<PacketTeamsState.ClassChoice> classChoices;
    /** The uniform picked for a class in this screen, by class id. */
    private final Map<String, String> uniforms = new HashMap<>();
    private int panelHeight;
    /** Pixels the class menu is wider than its texture, so that class names fit beside the uniform buttons. */
    private int extraWidth;
    private int page;
    private int pageCount;
    private int firstRow;
    private int visibleRows;

    public TeamsSelectScreen(boolean classMenu)
    {
        super(Component.translatable(classMenu ? "gui.flansmod.teams.choose_class" : "gui.flansmod.teams.choose_team"));
        this.classMenu = classMenu;
        PacketTeamsState state = TeamsClientState.get();
        teamChoices = state == null ? List.of() : state.getTeamChoices();
        classChoices = state == null ? List.of() : state.getClassChoices();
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
        // Leave eight pixels above and below the panel, reserving one row for navigation when needed.
        int availableRows = Math.max(1, (height - 45) / 24);
        int rowsPerPage = count > availableRows ? Math.max(1, (height - 69) / 24) : availableRows;
        pageCount = Math.max(1, (count + rowsPerPage - 1) / rowsPerPage);
        page = Math.min(page, pageCount - 1);
        firstRow = page * rowsPerPage;
        visibleRows = Math.min(rowsPerPage, count - firstRow);
        panelHeight = 29 + 24 * visibleRows + (pageCount > 1 ? 24 : 0);
        extraWidth = classMenu ? extraWidth() : 0;
        int left = left();
        int top = height / 2 - panelHeight / 2;

        if (classMenu)
        {
            float nameScale = nameScale();
            for (int i = 0; i < visibleRows; i++)
            {
                PacketTeamsState.ClassChoice choice = classChoices.get(firstRow + i);
                Button button = new ClassButton(left + BORDER_WIDTH, top + 24 + 24 * i, classWidth(choice), choice.displayName().copy(), nameScale, ignored -> chooseClass(choice));
                button.active = state.getPlayerRank() >= choice.unlockLevel() && state.getPlayerPrestige() >= choice.requiredPrestige() && !choice.isFull() && !choice.isEraBlocked();
                addRenderableWidget(button);
                if (hasUniformChoice(choice))
                {
                    Button uniform = Button.builder(Component.empty(), ignored -> uniforms.put(choice.id(), nextUniform(choice, hasShiftDown() ? -1 : 1)))
                        .bounds(left + BORDER_WIDTH + classWidth(choice) + 1, top + 24 + 24 * i, UNIFORM_WIDTH, 20).build();
                    uniform.active = button.active;
                    addRenderableWidget(uniform);
                }
            }
        }
        else
        {
            for (int i = 0; i < visibleRows; i++)
            {
                PacketTeamsState.TeamChoice choice = teamChoices.get(firstRow + i);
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
            Button next = Button.builder(Component.literal(">"), ignored -> changePage(1)).bounds(left + extraWidth + 217, navigationY, 30, 20).build();
            next.active = page < pageCount - 1;
            addRenderableWidget(next);
        }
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

    private int classWidth(PacketTeamsState.ClassChoice choice)
    {
        return CLASS_WIDTH + extraWidth - (hasUniformChoice(choice) ? UNIFORM_WIDTH + 1 : 0);
    }

    /** Enough for the longest name at the smallest even size, as far as the screen has room. */
    private int extraWidth()
    {
        double guiScale = minecraft.getWindow().getGuiScale();
        double scale = Math.min(1D, Math.ceil(MIN_NAME_SCALE * guiScale) / guiScale);
        int longest = classChoices.stream().mapToInt(choice -> font.width(choice.displayName())).max().orElse(0);
        int needed = (int) Math.ceil(longest * scale) + 2 * NAME_MARGIN + UNIFORM_WIDTH + 1 - CLASS_WIDTH;
        return Math.max(0, Math.min(Math.max(CLASS_WIDTH, needed), width - 256 - 2 * SCREEN_MARGIN));
    }

    /** One size for all names, at which the longest one fits. */
    private float nameScale()
    {
        float scale = 1F;
        for (PacketTeamsState.ClassChoice choice : classChoices)
            scale = Math.min(scale, (classWidth(choice) - 2F * NAME_MARGIN) / Math.max(1, font.width(choice.displayName())));
        // Letters look even only if each of their dots covers whole pixels of the window.
        float guiScale = (float) minecraft.getWindow().getGuiScale();
        float even = (float) Math.floor(scale * guiScale + 0.001F) / guiScale;
        return Math.max(MIN_NAME_SCALE, even >= MIN_NAME_SCALE ? even : scale);
    }

    private int left()
    {
        return (width - 256 - extraWidth) / 2;
    }

    private String uniform(PacketTeamsState.ClassChoice choice)
    {
        return uniforms.getOrDefault(choice.id(), choice.uniforms().selected());
    }

    private String nextUniform(PacketTeamsState.ClassChoice choice, int step)
    {
        List<String> names = choice.uniforms().names();
        return names.get(Math.floorMod(names.indexOf(uniform(choice)) + step, names.size()));
    }

    private void chooseClass(PacketTeamsState.ClassChoice choice)
    {
        String uniform = uniform(choice);
        // The issued uniform is not named, so that it follows the team when that is issued another one.
        boolean issued = choice.uniforms().names().isEmpty() || choice.uniforms().names().get(0).equals(uniform);
        PacketHandler.sendToServer(PacketTeamsAction.selectClass(ArmourVariants.reference(choice.id(), issued ? "" : uniform)));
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
        renderPanel(graphics, left, top, 0, 22);
        int count = visibleRows + (pageCount > 1 ? 1 : 0);
        for (int row = 0; row < count; row++)
            renderPanel(graphics, left, top + 22 + 24 * row, classMenu && row < visibleRows ? 23 : 48, 24);
        renderPanel(graphics, left, top + 22 + 24 * count, 73, 7);
        graphics.drawString(font, title, left + 8, top + 7, 0xFFFFFF, true);
        if (pageCount > 1)
            graphics.drawCenteredString(font, (page + 1) + " / " + pageCount, width / 2, top + 30 + 24 * visibleRows, 0xFFFFFF);
        super.render(graphics, mouseX, mouseY, partialTick);

        if (classMenu)
            renderLoadouts(graphics, left, top, mouseX, mouseY);
        else
            renderTeamFlags(graphics, left, top);
    }

    /** Draws a band of the panel. The plain part under the class buttons is repeated for the extra width. */
    private void renderPanel(GuiGraphics graphics, int x, int y, int v, int bandHeight)
    {
        graphics.blit(FlansModTextures.TEXTURE_GUI_TEAMS, x, y, 0, v, BORDER_WIDTH, bandHeight, 256, 256);
        for (int drawn = 0; drawn < extraWidth; drawn += CLASS_WIDTH)
            graphics.blit(FlansModTextures.TEXTURE_GUI_TEAMS, x + BORDER_WIDTH + drawn, y, BORDER_WIDTH, v, Math.min(CLASS_WIDTH, extraWidth - drawn), bandHeight, 256, 256);
        graphics.blit(FlansModTextures.TEXTURE_GUI_TEAMS, x + BORDER_WIDTH + extraWidth, y, BORDER_WIDTH, v, 256 - BORDER_WIDTH, bandHeight, 256, 256);
    }

    /** The flag of each team at the left end of its button. */
    private void renderTeamFlags(GuiGraphics graphics, int left, int top)
    {
        for (int i = 0; i < visibleRows; i++)
        {
            TeamFlagTextures.FlagTexture flag = TeamFlagTextures.get(Team.getTeam(teamChoices.get(firstRow + i).id()));
            if (flag != null)
                TeamFlagTextures.draw(graphics, flag, left + 14, top + 26 + 24 * i, TEAM_FLAG_WIDTH, TEAM_FLAG_HEIGHT);
        }
    }

    private void renderLoadouts(GuiGraphics graphics, int left, int top, int mouseX, int mouseY)
    {
        for (int row = 0; row < visibleRows; row++)
        {
            PacketTeamsState.ClassChoice choice = classChoices.get(firstRow + row);
            List<ItemStack> loadout = choice.loadout();
            for (int slot = 0; slot < Math.min(9, loadout.size()); slot++)
            {
                int x = left + extraWidth + 85 + 18 * slot;
                int y = top + 26 + 24 * row;
                ItemStack stack = loadout.get(slot);
                graphics.renderItem(stack, x, y);
                graphics.renderItemDecorations(font, stack, x, y);
                if (mouseX >= x && mouseX < x + 16 && mouseY >= y && mouseY < y + 16)
                    graphics.renderTooltip(font, stack, mouseX, mouseY);
            }
            int y = top + 24 + 24 * row;
            int uniformX = left + BORDER_WIDTH + classWidth(choice) + 1;
            boolean hoveredRow = mouseY >= y && mouseY < y + 20;
            if (hasUniformChoice(choice))
            {
                graphics.renderItem(uniformIcon(choice), uniformX + 2, y + 2);
                if (hoveredRow && mouseX >= uniformX && mouseX < uniformX + UNIFORM_WIDTH)
                    graphics.renderComponentTooltip(font, uniformTooltip(choice), mouseX, mouseY);
            }
            if (hoveredRow && mouseX >= left + BORDER_WIDTH && mouseX < left + BORDER_WIDTH + classWidth(choice))
                graphics.renderComponentTooltip(font, classTooltip(choice), mouseX, mouseY);
        }
    }

    /** The piece that shows the chosen uniform best: the first one that is not the same in every uniform. */
    private ItemStack uniformIcon(PacketTeamsState.ClassChoice choice)
    {
        PlayerClass playerClass = PlayerClass.getPlayerClass(choice.id());
        if (playerClass == null)
            return ItemStack.EMPTY;
        String uniform = uniform(choice);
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
        String worn = uniform(choice);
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
