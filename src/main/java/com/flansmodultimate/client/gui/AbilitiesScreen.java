package com.flansmodultimate.client.gui;

import com.flansmodultimate.client.abilities.AbilityClient;
import com.flansmodultimate.client.gui.centre.CentreStyle;
import com.flansmodultimate.client.input.AbilityKeys;
import com.flansmodultimate.common.abilities.AbilityAlignment;
import com.flansmodultimate.common.abilities.AbilityBehaviour;
import com.flansmodultimate.common.abilities.AbilityHolds;
import com.flansmodultimate.common.abilities.AbilityProgress;
import com.flansmodultimate.common.abilities.AbilityRules;
import com.flansmodultimate.common.abilities.AbilitySide;
import com.flansmodultimate.common.abilities.AbilitySupport;
import com.flansmodultimate.common.types.AbilityType;
import com.flansmodultimate.platform.client.ClientPlatform;
import com.flansmodultimate.util.ModUtils;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The player's abilities: what they do at which level, the slots they sit in, the points that raise them, and how far the player
 * leans to one side. Everything done here is asked of the server, whose answer the screen then shows.
 */
public final class AbilitiesScreen extends Screen
{
    private static final int MAX_WIDTH = 400;
    private static final int MAX_HEIGHT = 236;
    private static final int HEADER = 20;
    private static final int SLOT_BAR = 38;
    private static final int ROW_HEIGHT = 24;
    private static final int SLOT_SIZE = 24;
    private static final int SLOT_SPACING = 28;
    private static final int LEVEL_SIZE = 16;
    private static final int LEVEL_SPACING = 19;
    private static final int GAP = 6;
    private static final int LINE = 11;
    private static final float ALL_AROUND = 180F;
    private static final String TARGETS_KEY = "targets";
    private static final String RANGE_KEY = "range";
    private static final String RANGE_AROUND_KEY = "range_around";
    private static final String HOLD_TIME_KEY = "hold_time";

    @Nullable
    private final Screen parent;
    @Nullable
    private AbilityType selected;
    private int page;
    /** Whether the next press of the unlearn button is the one that counts. */
    private boolean confirming;
    private int left;
    private int top;
    private int panelWidth;
    private int panelHeight;
    private int listWidth;
    private int rows;
    private Button upgradeButton;
    private Button unlearnButton;
    private Button previousButton;
    private Button nextButton;

    public AbilitiesScreen(@Nullable Screen parent)
    {
        super(Component.translatable("gui.flansmodultimate.abilities.title"));
        this.parent = parent;
    }

    private static MutableComponent text(String key, Object... arguments)
    {
        return Component.translatable("gui.flansmodultimate.abilities." + key, arguments);
    }

    @Override
    protected void init()
    {
        panelWidth = Math.min(MAX_WIDTH, width - 12);
        panelHeight = Math.min(MAX_HEIGHT, height - 12);
        left = (width - panelWidth) / 2;
        top = (height - panelHeight) / 2;
        listWidth = Mth.clamp(panelWidth * 2 / 5, 100, 150);
        rows = Math.max(1, (bodyHeight() - 4) / ROW_HEIGHT);
        boolean paged = AbilityClient.progress().getAbilities().size() > rows;
        if (paged)
            rows = Math.max(1, (bodyHeight() - 22) / ROW_HEIGHT);
        int listBottom = bodyTop() + bodyHeight() - 18;
        previousButton = addRenderableWidget(Button.builder(Component.literal("<"), button -> page--).bounds(left + GAP + 2, listBottom, 20, 16).build());
        nextButton = addRenderableWidget(Button.builder(Component.literal(">"), button -> page++).bounds(left + GAP + listWidth - 22, listBottom, 20, 16).build());

        int buttonWidth = (detailWidth() - 14) / 2;
        int buttonTop = bodyTop() + bodyHeight() - 22;
        upgradeButton = addRenderableWidget(Button.builder(text("upgrade"), button -> edit(AbilitySupport.Edit.UPGRADE, 0)).bounds(detailLeft() + 5, buttonTop, buttonWidth, 18).build());
        unlearnButton = addRenderableWidget(Button.builder(text("unlearn"), button -> unlearn()).bounds(detailLeft() + 9 + buttonWidth, buttonTop, buttonWidth, 18).build());
        addRenderableWidget(Button.builder(Component.literal("x"), button -> onClose()).bounds(left + panelWidth - 18, top + 3, 14, 14).build());
        refresh();
    }

    private int bodyTop()
    {
        return top + HEADER + 4;
    }

    private int bodyHeight()
    {
        return panelHeight - HEADER - SLOT_BAR - 10;
    }

    private int detailLeft()
    {
        return left + GAP * 2 + listWidth;
    }

    private int detailWidth()
    {
        return panelWidth - GAP * 3 - listWidth;
    }

    private int slotLeft(int slot)
    {
        return left + (panelWidth - AbilityRules.slotCount() * SLOT_SPACING + SLOT_SPACING - SLOT_SIZE) / 2 + slot * SLOT_SPACING;
    }

    private int slotTop()
    {
        return top + panelHeight - SLOT_BAR;
    }

    private int levelsTop()
    {
        return bodyTop() + 30;
    }

    private void edit(AbilitySupport.Edit edit, int value)
    {
        if (selected != null)
            AbilityClient.edit(edit, selected, value);
        confirming = false;
    }

    private void unlearn()
    {
        if (confirming)
            edit(AbilitySupport.Edit.UNLEARN, 0);
        else
            confirming = true;
    }

    /** Follows the server's answers, which can change everything shown here. */
    private void refresh()
    {
        AbilityProgress progress = AbilityClient.progress();
        List<AbilityType> abilities = progress.getAbilities();
        if (selected == null || !progress.knows(selected))
        {
            selected = abilities.isEmpty() ? null : abilities.get(0);
            confirming = false;
        }
        int pages = Math.max(1, Mth.positiveCeilDiv(abilities.size(), rows));
        page = Mth.clamp(page, 0, pages - 1);
        previousButton.visible = pages > 1;
        nextButton.visible = pages > 1;
        previousButton.active = page > 0;
        nextButton.active = page < pages - 1;

        boolean editable = selected != null && !AbilityClient.isRound();
        int level = selected == null ? 0 : progress.getLevel(selected);
        upgradeButton.visible = editable && level < selected.getMaxLevel();
        upgradeButton.active = editable && progress.canUpgrade(selected);
        if (upgradeButton.visible)
            upgradeButton.setMessage(text("upgrade_for", selected.getUpgradeCost(level)));
        unlearnButton.visible = editable;
        unlearnButton.setMessage(unlearnText(level));
    }

    private Component unlearnText(int level)
    {
        if (confirming)
            return text("confirm");
        return text(level > 1 ? "unlearn" : "forget");
    }

    @Override
    public void tick()
    {
        refresh();
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button)
    {
        if (super.mouseClicked(mouseX, mouseY, button))
            return true;
        AbilityProgress progress = AbilityClient.progress();
        int slot = slotAt(mouseX, mouseY);
        if (slot >= 0)
        {
            clickSlot(progress, slot, button);
            return true;
        }
        AbilityType row = rowAt(progress, mouseX, mouseY);
        if (row != null)
        {
            selected = row;
            confirming = false;
            refresh();
            return true;
        }
        int level = levelAt(mouseX, mouseY);
        if (selected != null && level >= 1 && level <= progress.getLevel(selected))
        {
            AbilityClient.chooseLevel(selected, level);
            return true;
        }
        return false;
    }

    private void clickSlot(AbilityProgress progress, int slot, int button)
    {
        if (button == 1)
            AbilityClient.edit(AbilitySupport.Edit.CLEAR_SLOT, null, slot);
        else if (selected != null && progress.slotOf(selected) != slot)
            edit(AbilitySupport.Edit.ASSIGN, slot);
    }

    private int slotAt(double mouseX, double mouseY)
    {
        for (int slot = 0; slot < AbilityRules.slotCount(); slot++)
            if (isInside(mouseX, mouseY, slotLeft(slot), slotTop(), SLOT_SIZE, SLOT_SIZE))
                return slot;
        return -1;
    }

    @Nullable
    private AbilityType rowAt(AbilityProgress progress, double mouseX, double mouseY)
    {
        List<AbilityType> abilities = progress.getAbilities();
        for (int row = 0; row < rows && page * rows + row < abilities.size(); row++)
            if (isInside(mouseX, mouseY, left + GAP + 2, bodyTop() + 2 + row * ROW_HEIGHT, listWidth - 4, ROW_HEIGHT - 1))
                return abilities.get(page * rows + row);
        return null;
    }

    /** @return the level whose button is there, or 0 */
    private int levelAt(double mouseX, double mouseY)
    {
        if (selected != null)
            for (int level = 1; level <= selected.getMaxLevel(); level++)
                if (isInside(mouseX, mouseY, levelLeft(level), levelsTop(), LEVEL_SIZE, LEVEL_SIZE))
                    return level;
        return 0;
    }

    private int levelLeft(int level)
    {
        return detailLeft() + 6 + (level - 1) * LEVEL_SPACING;
    }

    private static boolean isInside(double mouseX, double mouseY, int x, int y, int width, int height)
    {
        return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
    }

    @Override
    public void render(@NotNull GuiGraphics graphics, int mouseX, int mouseY, float partialTick)
    {
        ClientPlatform.renderBackground(this, graphics, mouseX, mouseY, partialTick);
        graphics.fill(left, top, left + panelWidth, top + panelHeight, CentreStyle.FRAME);
        graphics.renderOutline(left, top, panelWidth, panelHeight, CentreStyle.FRAME_BORDER);
        graphics.fill(left + 1, top + 1, left + panelWidth - 1, top + HEADER, CentreStyle.HEADER);
        graphics.drawString(font, title, left + 8, top + 7, CentreStyle.ACCENT);

        AbilityProgress progress = AbilityClient.progress();
        renderPoints(graphics, progress);
        renderList(graphics, progress, mouseX, mouseY);
        renderDetails(graphics, progress, mouseX, mouseY);
        renderSlots(graphics, progress, mouseX, mouseY);
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltips(graphics, progress, mouseX, mouseY);
    }

    /** The points of both sides and between them the bar that shows which side the player leans to. */
    private void renderPoints(GuiGraphics graphics, AbilityProgress progress)
    {
        int right = left + panelWidth - 24;
        if (AbilityClient.isRound())
        {
            Component round = text("round");
            graphics.drawString(font, round, right - font.width(round), top + 7, CentreStyle.DIM);
            return;
        }
        String dark = Mth.floor(progress.getDarkPoints()) + "";
        String light = Mth.floor(progress.getLightPoints()) + "";
        right -= font.width(dark);
        graphics.drawString(font, dark, right, top + 7, CentreStyle.opaque(AbilitySide.DARK.getColour()));
        right -= 5;
        int barLeft = right - 60;
        AbilityAlignment alignment = progress.getAlignment();
        graphics.fill(barLeft - 1, top + 8, right + 1, top + 14, 0xFF05080C);
        float light01 = alignment.share(AbilitySide.LIGHT);
        float dark01 = alignment.share(AbilitySide.DARK);
        int middle = barLeft + (light01 + dark01 <= 0F ? 30 : Math.round(60F * light01));
        if (light01 + dark01 > 0F)
        {
            graphics.fill(barLeft, top + 9, middle, top + 13, CentreStyle.opaque(AbilitySide.LIGHT.getColour()));
            graphics.fill(middle, top + 9, right, top + 13, CentreStyle.opaque(AbilitySide.DARK.getColour()));
        }
        graphics.fill(middle, top + 7, middle + 1, top + 15, CentreStyle.TEXT);
        graphics.drawString(font, light, barLeft - 5 - font.width(light), top + 7, CentreStyle.opaque(AbilitySide.LIGHT.getColour()));
    }

    private void renderList(GuiGraphics graphics, AbilityProgress progress, int mouseX, int mouseY)
    {
        int x = left + GAP;
        CentreStyle.drawPanel(graphics, font, x, bodyTop(), listWidth, bodyHeight(), null);
        List<AbilityType> abilities = progress.getAbilities();
        AbilityType hovered = rowAt(progress, mouseX, mouseY);
        for (int row = 0; row < rows && page * rows + row < abilities.size(); row++)
        {
            AbilityType type = abilities.get(page * rows + row);
            int y = bodyTop() + 2 + row * ROW_HEIGHT;
            int colour = type == hovered ? CentreStyle.ROW_HOVER : CentreStyle.ROW;
            graphics.fill(x + 2, y, x + listWidth - 2, y + ROW_HEIGHT - 1, type == selected ? CentreStyle.ROW_SELECTED : colour);
            graphics.fill(x + 2, y, x + 4, y + ROW_HEIGHT - 1, CentreStyle.opaque(type.getSide().getColour()));
            renderIcon(graphics, type, x + 7, y + 3);
            CentreStyle.drawText(graphics, font, type.getNameComponent(), x + 27, y + 3, listWidth - 32, CentreStyle.TEXT);
            for (int level = 1; level <= type.getMaxLevel(); level++)
                graphics.fill(x + 27 + (level - 1) * 8, y + 15, x + 33 + (level - 1) * 8, y + 18, level <= progress.getLevel(type) ? CentreStyle.opaque(type.getSide().getColour()) : CentreStyle.PANEL_BORDER);
        }
        if (abilities.isEmpty())
            renderWrapped(graphics, text("none"), x + 6, bodyTop() + 6, listWidth - 12, bodyTop() + bodyHeight(), CentreStyle.DIM);
    }

    private void renderDetails(GuiGraphics graphics, AbilityProgress progress, int mouseX, int mouseY)
    {
        int x = detailLeft();
        CentreStyle.drawPanel(graphics, font, x, bodyTop(), detailWidth(), bodyHeight(), null);
        AbilityType type = selected;
        if (type == null)
            return;
        CentreStyle.drawText(graphics, font, type.getNameComponent(), x + 6, bodyTop() + 6, detailWidth() - 90, CentreStyle.TEXT);
        CentreStyle.badge(graphics, font, type.getSideComponent(), x + detailWidth() - 5, bodyTop() + 5, type.getSide().getColour());
        graphics.drawString(font, text("level"), x + 6, bodyTop() + 19, CentreStyle.MUTED);

        int hovered = levelAt(mouseX, mouseY);
        int known = progress.getLevel(type);
        int chosen = progress.getChosenLevel(type);
        renderLevels(graphics, type, known, chosen, hovered);

        // The numbers are those of the level under the mouse, else of the one in use.
        int shown = hovered > 0 ? hovered : chosen;
        int y = levelsTop() + LEVEL_SIZE + 5;
        List<Component> lines = statistics(type, shown, progress.getAlignment());
        if (AbilityClient.isRound() && progress.getLevel(type) < type.getMaxLevel())
            lines.add(text("round_points", Mth.floor(progress.getEarned(type)), type.getRoundUpgradeCost(progress.getLevel(type))));
        for (Component line : lines)
        {
            CentreStyle.drawText(graphics, font, line, x + 6, y, detailWidth() - 12, CentreStyle.DIM);
            y += LINE;
        }
        Component description = Component.literal(type.getDescription().replace('_', ' '));
        int bottom = bodyTop() + bodyHeight() - 24;
        boolean complete = renderWrapped(graphics, description, x + 6, y + 3, detailWidth() - 12, bottom, CentreStyle.MUTED);
        if (!complete && mouseX >= x && mouseX < x + detailWidth() && mouseY >= y && mouseY < bottom)
            setTooltipForNextRenderPass(font.split(description, 220));
    }

    private void renderLevels(GuiGraphics graphics, AbilityType type, int known, int chosen, int hovered)
    {
        for (int level = 1; level <= type.getMaxLevel(); level++)
        {
            int button = levelLeft(level);
            int fill = level == hovered && level <= known ? CentreStyle.ROW_HOVER : CentreStyle.ROW;
            graphics.fill(button, levelsTop(), button + LEVEL_SIZE, levelsTop() + LEVEL_SIZE, level == chosen ? CentreStyle.ROW_SELECTED : fill);
            graphics.renderOutline(button, levelsTop(), LEVEL_SIZE, LEVEL_SIZE, level == chosen ? CentreStyle.ACCENT : CentreStyle.PANEL_BORDER);
            graphics.drawCenteredString(font, Integer.toString(level), button + LEVEL_SIZE / 2, levelsTop() + 4, level <= known ? CentreStyle.TEXT : CentreStyle.MUTED);
        }
    }

    /** What an ability does at a level and what it costs somebody with this alignment. */
    static List<Component> statistics(AbilityType type, int level, AbilityAlignment alignment)
    {
        boolean storm = type.hasStorm(level) && AbilityRules.hasStorms();
        int shown = storm ? level : type.getStreamLevel(level);
        List<Component> lines = new ArrayList<>();
        lines.add(text(type.getBehaviour().isHeld() ? "cost_held" : "cost", number(AbilityRules.cost(type, shown, alignment)), seconds(AbilityRules.cooldownTicks(type.getCooldownTicks(shown)))));
        switch (type.getBehaviour())
        {
            case LEAP -> addLeap(lines, type, shown);
            case BARRIER -> addBarrier(lines, type, shown);
            case TUTAMINIS -> addTutaminis(lines, type, shown);
            case SPEED, RAGE, MEDITATION -> addStrength(lines, type, shown);
            case MIND_TRICK -> addMindTrick(lines, type, shown);
            case PROJECTION -> addProjection(lines, type, shown);
            case FEAR -> addFear(lines, type, shown);
            case CLOAK -> addCloak(lines, type, shown);
            case PHASE_WALK -> addPhaseWalk(lines, type, shown);
            case RESCUE -> addRescue(lines, type, shown);
            case PLANT_SURGE -> addPlantSurge(lines, type, shown);
            case FORCE_SENSE -> addForceSense(lines, type, shown);
            case SHIELD_SWITCH -> lines.add(text("shield_switch"));
            default ->
            {
                if (type.getHeal(shown) > 0F)
                    addHeal(lines, type, shown);
                else
                    addAttack(lines, type, shown, storm, alignment);
            }
        }
        return lines;
    }

    private static void addAttack(List<Component> lines, AbilityType type, int shown, boolean storm, AbilityAlignment alignment)
    {
        if (storm)
            lines.add(text("storm", seconds(AbilityHolds.CHARGE_TICKS), number(AbilityRules.stormCost(type, alignment)), seconds(AbilityRules.cooldownTicks(type.getStormCooldownTicks()))));
        if (type.getDamage(shown) > 0F)
            lines.add(text(type.getBehaviour().isHeld() && !storm ? "damage_held" : "damage", number(type.getDamage(shown))));
        lines.add(text(storm || type.getAngle(shown) >= ALL_AROUND ? RANGE_AROUND_KEY : RANGE_KEY, number(type.getRange(shown))));
        if (type.getBehaviour() == AbilityBehaviour.SABER_THROW)
            addSaberThrow(lines, type, shown);
        else
            addOnTargets(lines, type, shown);
    }

    private static void addLeap(List<Component> lines, AbilityType type, int shown)
    {
        lines.add(text("leap", Math.round(type.getLeapReach(shown))));
        if (type.hasLanding(shown))
            lines.add(text("landing", number(type.getDamage(shown)), number(type.getRange(shown))));
    }

    private static void addBarrier(List<Component> lines, AbilityType type, int shown)
    {
        lines.add(text("hits", number(type.getHits(shown))));
        lines.add(text(type.getAngle(shown) >= ALL_AROUND ? "shell_around" : "shell", number(type.getRadius(shown))));
        if (type.throwsAtEnd(shown))
            lines.add(text("burst", number(type.getRange(shown))));
    }

    private static void addTutaminis(List<Component> lines, AbilityType type, int shown)
    {
        lines.add(text("catches", number(type.getHits(shown))));
        lines.add(text(type.getAngle(shown) >= ALL_AROUND ? "shell_around" : "shell", number(type.getRadius(shown))));
        if (type.catchesLightning(shown))
            lines.add(text("catch_lightning"));
        if (type.getEnergyPerHit(shown) > 0F)
            lines.add(text("energy_per_hit", number(type.getEnergyPerHit(shown))));
        if (type.throwsAtEnd(shown))
            lines.add(text("throw_back", number(type.getDamage(shown)), number(type.getRange(shown))));
    }

    private static void addStrength(List<Component> lines, AbilityType type, int shown)
    {
        lines.add(text(HOLD_TIME_KEY, seconds(type.getDurationTicks(shown))));
        if (type.getSpeedBonus(shown) > 0F)
            lines.add(text("faster", percent(type.getSpeedBonus(shown))));
        if (type.getDamageBonus(shown) > 0F)
            lines.add(text("stronger", percent(type.getDamageBonus(shown))));
        if (type.getResistance(shown) > 0F)
            lines.add(text("tougher", percent(type.getResistance(shown))));
        if (type.getBehaviour() == AbilityBehaviour.MEDITATION)
        {
            boolean allies = type.getAllyRange(shown) > 0F && type.getTargets(shown) > 1;
            lines.add(allies ? text("allies", type.getTargets(shown) - 1, number(type.getAllyRange(shown))) : text("self"));
            if (type.weakens(shown))
                lines.add(text("weakens", number(type.getRange(shown)), percent(type.getWeakness(shown))));
            return;
        }
        if (type.isUnstoppable(shown))
            lines.add(text("unstoppable"));
        if (type.getWeakTicks(shown) > 0)
            lines.add(text("weak_after", seconds(type.getWeakTicks(shown)), percent(type.getWeakness(shown))));
    }

    private static void addMindTrick(List<Component> lines, AbilityType type, int shown)
    {
        lines.add(text(type.getAngle(shown) >= ALL_AROUND ? RANGE_AROUND_KEY : RANGE_KEY, number(type.getRange(shown))));
        lines.add(text(TARGETS_KEY, type.getTargets(shown)));
        lines.add(text("forget", seconds(type.getDurationTicks(shown))));
        if (type.turnsMinds(shown))
            lines.add(text("turn_minds"));
        lines.add(text("blur"));
    }

    private static void addProjection(List<Component> lines, AbilityType type, int shown)
    {
        lines.add(text("images", type.getTargets(shown), number(type.getHits(shown))));
        lines.add(text(HOLD_TIME_KEY, seconds(type.getDurationTicks(shown))));
        lines.add(text(type.worksInMotion(shown) ? "images_walk" : "images_stand"));
        if (type.imagesFight(shown))
            lines.add(text("images_fight", number(type.getDamage(shown))));
    }

    private static void addFear(List<Component> lines, AbilityType type, int shown)
    {
        lines.add(text(type.getAngle(shown) >= ALL_AROUND ? RANGE_AROUND_KEY : RANGE_KEY, number(type.getRange(shown))));
        lines.add(text(TARGETS_KEY, type.getTargets(shown)));
        lines.add(text("flee", seconds(type.getDurationTicks(shown))));
        if (type.getWeakness(shown) > 0F)
            lines.add(text("fear_weakness", percent(type.getWeakness(shown))));
        lines.add(text("darken"));
    }

    private static void addCloak(List<Component> lines, AbilityType type, int shown)
    {
        lines.add(text(type.worksInMotion(shown) ? "hidden_moving" : "hidden_still"));
        lines.add(text("noticed", number(type.getRange(shown))));
        if (type.getDamageBonus(shown) > 0F)
            lines.add(text("ambush", percent(type.getDamageBonus(shown))));
        lines.add(text("reveals"));
    }

    private static void addPhaseWalk(List<Component> lines, AbilityType type, int shown)
    {
        lines.add(text("mark_time", seconds(type.getMarkTicks(shown))));
        lines.add(text("mark_return", number(type.getRange(shown))));
        if (type.getResistance(shown) > 0F)
            lines.add(text("mark_guard", percent(type.getResistance(shown)), seconds(type.getDurationTicks(shown))));
        if (type.hasLanding(shown))
            lines.add(text("landing", number(type.getDamage(shown)), number(type.getRadius(shown))));
    }

    private static void addRescue(List<Component> lines, AbilityType type, int shown)
    {
        lines.add(text("rescue", type.getTargets(shown)));
        lines.add(text(type.getAngle(shown) >= ALL_AROUND ? RANGE_AROUND_KEY : RANGE_KEY, number(type.getRange(shown))));
        if (type.quenches(shown))
            lines.add(text("quench"));
        if (type.frees(shown))
            lines.add(text("free"));
        if (type.getResistance(shown) > 0F)
            lines.add(text("guard", percent(type.getResistance(shown)), seconds(type.getDurationTicks(shown))));
    }

    private static void addPlantSurge(List<Component> lines, AbilityType type, int shown)
    {
        lines.add(text(type.getAngle(shown) >= ALL_AROUND ? RANGE_AROUND_KEY : RANGE_KEY, number(type.getRange(shown))));
        lines.add(text(TARGETS_KEY, type.getTargets(shown)));
        lines.add(type.roots(shown) ? text("root", seconds(type.getDurationTicks(shown))) : text("slow_by", percent(type.getWeakness(shown)), seconds(type.getDurationTicks(shown))));
        if (type.getDamage(shown) > 0F)
            lines.add(text("root_damage", number(type.getDamage(shown))));
        if (type.getHeal(shown) > 0F)
            lines.add(text("root_heal", number(type.getHeal(shown))));
    }

    private static void addForceSense(List<Component> lines, AbilityType type, int shown)
    {
        lines.add(text(RANGE_AROUND_KEY, number(type.getRange(shown))));
        lines.add(text("sense", seconds(type.getDurationTicks(shown))));
        if (type.givesNightSight(shown))
            lines.add(text("night_sight"));
        if (type.seesHidden(shown))
            lines.add(text("sees_hidden"));
        if (type.warns(shown))
            lines.add(text("warns"));
        if (type.getAllyRange(shown) > 0F)
            lines.add(text("sense_share", number(type.getAllyRange(shown))));
        lines.add(text("sense_rounds", seconds(type.getPulseTicks(shown))));
    }

    private static void addHeal(List<Component> lines, AbilityType type, int shown)
    {
        lines.add(text("heal", number(type.getHeal(shown))));
        boolean allies = type.getAllyRange(shown) > 0F && type.getTargets(shown) > 1;
        lines.add(allies ? text("allies", type.getTargets(shown) - 1, number(type.getAllyRange(shown))) : text("self"));
    }

    private static void addSaberThrow(List<Component> lines, AbilityType type, int shown)
    {
        lines.add(type.getAngle(shown) >= ALL_AROUND ? text("circle", seconds(type.getDurationTicks(shown))) : text(TARGETS_KEY, type.getTargets(shown)));
        lines.add(text("needs_blade"));
    }

    /** The lines of an ability that acts on targets. */
    private static void addOnTargets(List<Component> lines, AbilityType type, int shown)
    {
        lines.add(text(TARGETS_KEY, type.getTargets(shown)));
        if (type.getBehaviour() == AbilityBehaviour.STASIS)
            addStasis(lines, type, shown);
        if (type.getBehaviour() == AbilityBehaviour.DRAIN)
            addDrain(lines, type, shown);
        if (type.getBehaviour() == AbilityBehaviour.LIGHT)
            addLight(lines, type, shown);
        if (type.getBehaviour() == AbilityBehaviour.SCREAM)
            addScream(lines, type, shown);
        if (type.getBehaviour() == AbilityBehaviour.QUAKE)
            lines.add(text(type.throwsAtEnd(shown) ? "throw_up" : "trip"));
        if (type.getBehaviour() == AbilityBehaviour.DESTRUCTION)
            lines.add(text("orb", number(type.getRadius(shown)), seconds(type.getDurationTicks(shown))));
        if (type.getVehicleMassKg(shown) > 0D)
            lines.add(text("vehicle_mass", number((float) (type.getVehicleMassKg(shown) / 1000D))));
        if (type.getHoldTicks(shown) > 0)
            lines.add(text(HOLD_TIME_KEY, seconds(type.getHoldTicks(shown))));
        if ((type.getBehaviour() == AbilityBehaviour.CHOKE || type.getBehaviour() == AbilityBehaviour.TELEKINESIS) && type.throwsAtEnd(shown))
            lines.add(text("hurl"));
    }

    private static void addStasis(List<Component> lines, AbilityType type, int shown)
    {
        lines.add(text(type.freezes(shown) ? "freeze" : "slow", seconds(type.getDurationTicks(shown))));
        if (type.turnsProjectiles(shown))
            lines.add(text("freeze_shots"));
        if (type.throwsAtEnd(shown))
            lines.add(text("hurl_away"));
    }

    private static void addScream(List<Component> lines, AbilityType type, int shown)
    {
        if (type.getDurationTicks(shown) > 0)
            lines.add(text("daze", seconds(type.getDurationTicks(shown))));
        if (type.breaksHeld(shown))
            lines.add(text("break_held"));
        if (type.breaksHeld(shown) && type.getEnergyLoss(shown) > 0F)
            lines.add(text("take_energy", number(type.getEnergyLoss(shown))));
    }

    private static void addDrain(List<Component> lines, AbilityType type, int shown)
    {
        lines.add(text("drain", Math.round(type.getLifeShare(shown) * 100F)));
        if (type.getEnergyLoss(shown) > 0F)
            lines.add(text("drain_energy", number(type.getEnergyLoss(shown))));
    }

    private static void addLight(List<Component> lines, AbilityType type, int shown)
    {
        lines.add(text("seal", seconds(type.getDurationTicks(shown)), number(type.getEnergyLoss(shown))));
        lines.add(type.getAllyRange(shown) > 0F ? text("cleanse_allies", number(type.getAllyRange(shown))) : text("cleanse"));
    }

    private static int percent(float share)
    {
        return Math.round(share * 100F);
    }

    private static String seconds(int ticks)
    {
        return number(ticks / 20F);
    }

    private static String number(float value)
    {
        return Math.abs(value - Math.round(value)) < 0.05F ? Integer.toString(Math.round(value)) : String.format(Locale.ROOT, "%.1f", value);
    }

    /** @return whether all of the text had room; if not, it ends in dots */
    private boolean renderWrapped(GuiGraphics graphics, Component text, int x, int y, int textWidth, int bottom, int colour)
    {
        List<FormattedCharSequence> parts = font.split(text, textWidth);
        int shown = Mth.clamp((bottom - y + 1) / (font.lineHeight + 1), 0, parts.size());
        for (int i = 0; i < shown; i++)
            graphics.drawString(font, parts.get(i), x, y + i * (font.lineHeight + 1), colour, false);
        if (shown > 0 && shown < parts.size())
            graphics.drawString(font, "...", x + font.width(parts.get(shown - 1)), y + (shown - 1) * (font.lineHeight + 1), colour, false);
        return shown == parts.size();
    }

    private void renderSlots(GuiGraphics graphics, AbilityProgress progress, int mouseX, int mouseY)
    {
        int hovered = slotAt(mouseX, mouseY);
        for (int slot = 0; slot < AbilityRules.slotCount(); slot++)
        {
            int x = slotLeft(slot);
            int y = slotTop();
            AbilityType type = progress.getSlot(slot, AbilityRules.slotCount());
            graphics.fill(x, y, x + SLOT_SIZE, y + SLOT_SIZE, slot == hovered ? CentreStyle.ROW_HOVER : CentreStyle.ROW);
            graphics.renderOutline(x, y, SLOT_SIZE, SLOT_SIZE, type != null && type == selected ? CentreStyle.ACCENT : CentreStyle.PANEL_BORDER);
            if (type != null)
                renderIcon(graphics, type, x + 4, y + 4);
            if (AbilityKeys.isBound(slot))
            {
                FormattedCharSequence key = CentreStyle.fit(font, AbilityKeys.slotKeyName(slot), SLOT_SPACING - 2);
                graphics.drawString(font, key, x + (SLOT_SIZE - font.width(key)) / 2, y + SLOT_SIZE + 2, CentreStyle.DIM, false);
            }
        }
    }

    private static void renderIcon(GuiGraphics graphics, AbilityType type, int x, int y)
    {
        ModUtils.getItemStack(type).ifPresent(stack -> graphics.renderItem(stack, x, y));
    }

    private void renderTooltips(GuiGraphics graphics, AbilityProgress progress, int mouseX, int mouseY)
    {
        if (slotAt(mouseX, mouseY) >= 0)
            graphics.renderTooltip(font, font.split(text("slot_hint"), 180), mouseX, mouseY);
        else if (upgradeButton.visible && upgradeButton.isHovered())
            renderPreview(graphics, progress, 1, mouseX, mouseY);
        else if (unlearnButton.visible && unlearnButton.isHovered())
            renderPreview(graphics, progress, -1, mouseX, mouseY);
    }

    /** What the other abilities cost once the selected one has gained or lost a level. */
    private void renderPreview(GuiGraphics graphics, AbilityProgress progress, int levels, int mouseX, int mouseY)
    {
        AbilityType type = selected;
        if (type == null)
            return;
        AbilityAlignment now = progress.getAlignment();
        AbilityAlignment then = now.with(type.getSide(), levels);
        List<Component> lines = new ArrayList<>();
        for (AbilityType other : progress.getAbilities())
        {
            int level = progress.getChosenLevel(other);
            String before = number(AbilityRules.cost(other, level, now));
            String after = number(AbilityRules.cost(other, level, then));
            if (!before.equals(after))
                lines.add(text("cost_change", other.getNameComponent(), before, after));
        }
        if (lines.isEmpty())
            return;
        lines.add(0, text("cost_changes"));
        graphics.renderComponentTooltip(font, lines, mouseX, mouseY);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers)
    {
        if (AbilityKeys.isScreenKey(keyCode, scanCode))
        {
            onClose();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    @SuppressWarnings("DataFlowIssue") // An open screen always has its client.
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
