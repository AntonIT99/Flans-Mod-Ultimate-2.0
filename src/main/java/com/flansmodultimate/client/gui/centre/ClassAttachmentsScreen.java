package com.flansmodultimate.client.gui.centre;

import com.flansmodultimate.FlansModEntities;
import com.flansmodultimate.api.client.commandcentre.CommandCentreRow;
import com.flansmodultimate.client.eras.EraClientState;
import com.flansmodultimate.common.entity.bot.BotProfile;
import com.flansmodultimate.common.entity.bot.BotSkill;
import com.flansmodultimate.common.entity.bot.FlanBot;
import com.flansmodultimate.common.item.ArmorAttachments;
import com.flansmodultimate.common.item.CustomArmorItem;
import com.flansmodultimate.common.paintjob.Paintjob;
import com.flansmodultimate.common.species.SpeciesSize;
import com.flansmodultimate.common.types.ArmorAttachmentType;
import com.flansmodultimate.common.types.ArmorType;
import com.flansmodultimate.common.types.ArmourOption;
import com.flansmodultimate.common.types.ArmourVariants;
import com.flansmodultimate.common.types.PlayerClass;
import com.flansmodultimate.common.types.Team;
import com.flansmodultimate.platform.client.ClientPlatform;
import com.flansmodultimate.util.ModUtils;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Lets a player choose what the uniform of a class wears on its attachment points, opened from the class menu. A soldier shows
 * the result; every change counts at once, and the class menu sends it with the class. Client only.
 */
public final class ClassAttachmentsScreen extends Screen
{
    private static final String KEY = "gui.flansmod.teams.attachments.";
    private static final List<EquipmentSlot> SLOTS = List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET);
    /** The height in blocks a close-up of a piece looks at. */
    private static final Map<EquipmentSlot, Float> FOCUS = Map.of(EquipmentSlot.HEAD, 1.7F, EquipmentSlot.CHEST, 1.15F, EquipmentSlot.LEGS, 0.6F, EquipmentSlot.FEET, 0.15F);
    private static final float BODY_CENTRE = 1F;
    private static final float HUMAN_HEIGHT = 1.8F;
    private static final int MAX_ZOOM = 4;
    private static final int MARGIN = 8;
    private static final int TOP = 24;
    private static final int BUTTON_HEIGHT = 20;
    private static final int ZOOM_BUTTON_WIDTH = 20;
    /** What a list row needs besides its text, with a scroll bar. */
    private static final int ROW_PADDING = 18;
    private static final String ROW_DEFAULT = "default";
    private static final String ROW_NONE = "none";
    /** Stands before the short name of an attachment in the key of its row. */
    private static final String ROW_ATTACHMENT = "+";

    /** A point of a piece the player can change. */
    private record Point(EquipmentSlot slot, String name, ArmorType piece, @Nullable Paintjob paintjob, List<ArmorAttachmentType> choices)
    {
        private String key()
        {
            return slot.getName() + '.' + name;
        }

        private Component title()
        {
            return pointTitle(slot, name);
        }
    }

    private final Screen parent;
    private final PlayerClass playerClass;
    @Nullable
    private final Team team;
    private final Consumer<String> onChange;
    private String uniform;
    private boolean edited;
    private List<Point> points = List.of();
    private String selectedPoint = StringUtils.EMPTY;
    private int pointScroll;
    private int choiceScroll;
    @Nullable
    private FlanBot soldier;
    /** How far the soldier is turned away from the player, in degrees. */
    private float turn = 20F;
    private int zoom = 1;
    private boolean turning;

    /**
     * @param uniform
     *            what the class menu has chosen so far
     * @param onChange
     *            takes the uniform with the attachments when the screen closes, if the player changed it
     */
    public ClassAttachmentsScreen(Screen parent, PlayerClass playerClass, @Nullable Team team, String uniform, Consumer<String> onChange)
    {
        super(Component.translatable(KEY + "title", playerClass.getNameComponent()));
        this.parent = parent;
        this.playerClass = playerClass;
        this.team = team;
        this.uniform = uniform;
        this.onChange = onChange;
    }

    private static Component pointTitle(EquipmentSlot slot, String point)
    {
        return Component.translatable(KEY + "point", Component.translatable(KEY + "piece." + slot.getName()), StringUtils.capitalize(point.replace('_', ' ')));
    }

    private static BotProfile.OfClass wearer(PlayerClass playerClass, @Nullable Team team, String uniform)
    {
        return new BotProfile.OfClass(playerClass, team, playerClass.showSpecies(uniform), BotSkill.REGULAR, playerClass.getSkinOverrideVariants().isEmpty() ? BotProfile.NO_SKIN : 0, false);
    }

    private static List<Point> findPoints(PlayerClass playerClass, @Nullable Team team, String uniform)
    {
        List<Point> found = new ArrayList<>();
        BotProfile.OfClass wearer = wearer(playerClass, team, uniform);
        for (EquipmentSlot slot : SLOTS)
            found.addAll(findPoints(playerClass, slot, wearer.armour(slot)));
        return found;
    }

    private static List<Point> findPoints(PlayerClass playerClass, EquipmentSlot slot, ItemStack worn)
    {
        if (!(worn.getItem() instanceof CustomArmorItem item))
            return List.of();
        ArmorType piece = item.getConfigType();
        Paintjob paintjob = item.getPaintjob(worn);
        return piece.getAttachmentPointNames().stream().map(point -> new Point(slot, point, piece, paintjob, choices(playerClass, piece, paintjob, point))).filter(point -> !point.choices().isEmpty()).toList();
    }

    private static List<ArmorAttachmentType> choices(PlayerClass playerClass, ArmorType piece, @Nullable Paintjob paintjob, String point)
    {
        return playerClass.getAttachmentChoices(piece, paintjob, point).stream().filter(attachment -> EraClientState.check(attachment).allowed())
            .sorted(Comparator.comparing(attachment -> ModUtils.getDisplayName(attachment).getString(), String.CASE_INSENSITIVE_ORDER)).toList();
    }

    /**
     * @param uniforms
     *            the variants of the class a player can wear
     * @return an attachment a player can choose for one of them or for a piece worn with them, or an empty stack when there is none
     */
    public static ItemStack findIcon(PlayerClass playerClass, @Nullable Team team, List<String> uniforms)
    {
        Set<ArmorType> seen = new HashSet<>();
        for (EquipmentSlot slot : List.of(EquipmentSlot.CHEST, EquipmentSlot.HEAD, EquipmentSlot.LEGS, EquipmentSlot.FEET))
        {
            List<ItemStack> pieces = new ArrayList<>();
            uniforms.forEach(uniform -> pieces.add(wearer(playerClass, team, uniform).armour(slot)));
            playerClass.getArmourOptions().stream().filter(option -> option.slot() == slot).map(ArmourOption::createStack).forEach(pieces::add);
            for (ItemStack piece : pieces)
            {
                if (!(piece.getItem() instanceof CustomArmorItem item) || !seen.add(item.getConfigType()))
                    continue;
                Optional<ItemStack> icon = findPoints(playerClass, slot, piece).stream().flatMap(point -> point.choices().stream())
                    .map(choice -> ModUtils.getItemStack(choice).orElse(ItemStack.EMPTY)).filter(stack -> !stack.isEmpty()).findFirst();
                if (icon.isPresent())
                    return icon.get();
            }
        }
        return ItemStack.EMPTY;
    }

    /** What a uniform wears on its points other than the class does, a line for each. */
    public static List<Component> describeChanges(PlayerClass playerClass, @Nullable Team team, String uniform)
    {
        BotProfile.OfClass wearer = wearer(playerClass, team, uniform);
        List<Component> changes = new ArrayList<>();
        for (EquipmentSlot slot : SLOTS)
        {
            ItemStack worn = wearer.armour(slot);
            if (worn.getItem() instanceof CustomArmorItem item)
                playerClass.getChosenAttachments(item.getConfigType(), item.getPaintjob(worn), uniform).forEach((point, chosen) -> changes.add(Component.empty().append(pointTitle(slot, point)).append(": ").append(names(chosen))));
        }
        return changes;
    }

    private static Component names(List<ArmorAttachmentType> attachments)
    {
        if (attachments.isEmpty())
            return Component.translatable(KEY + ROW_NONE);
        return attachments.stream().<Component>map(ModUtils::getDisplayName).reduce((first, second) -> Component.empty().append(first).append(", ").append(second)).orElse(Component.empty());
    }

    /** What is worn at a point in a uniform. */
    private List<ArmorAttachmentType> worn(Point point, String wornUniform)
    {
        return ArmorAttachments.getAttached(wearer(playerClass, team, wornUniform).armour(point.slot())).stream().filter(attachment -> attachment.getPoint().equals(point.name())).toList();
    }

    @Nullable
    private List<ArmorAttachmentType> chosen(Point point)
    {
        return playerClass.getChosenAttachments(point.piece(), point.paintjob(), uniform).get(point.name());
    }

    @Nullable
    private Point point()
    {
        return points.stream().filter(point -> point.key().equals(selectedPoint)).findFirst().orElse(null);
    }

    @Override
    protected void init()
    {
        points = findPoints(playerClass, team, uniform);
        if (point() == null)
            selectedPoint = points.isEmpty() ? StringUtils.EMPTY : points.get(0).key();
        dressSoldier();
        int column = column();
        int listHeight = listBottom() - TOP;
        addRenderableWidget(new CentreList(new ScreenRectangle(MARGIN, TOP, column, listHeight), points.stream().map(this::pointRow).toList(), Component.translatable(KEY + "empty"), pointScroll, key ->
        {
            selectedPoint = key;
            choiceScroll = 0;
            rebuildWidgets();
        }, scroll -> pointScroll = scroll));
        Point point = point();
        addRenderableWidget(new CentreList(new ScreenRectangle(2 * MARGIN + column, TOP, column, listHeight), point == null ? List.of() : choiceRows(point), Component.empty(), choiceScroll,
            this::choose, scroll -> choiceScroll = scroll));

        int y = height - MARGIN - BUTTON_HEIGHT;
        Button reset = addRenderableWidget(Button.builder(Component.translatable(KEY + "reset"), ignored -> change(ArmourVariants.withoutAttachments(uniform))).bounds(MARGIN, y, column, BUTTON_HEIGHT).build());
        reset.active = !ArmourVariants.attachmentsOf(uniform).isEmpty();
        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, ignored -> onClose()).bounds(2 * MARGIN + column, y, column, BUTTON_HEIGHT).build());
        addZoomButton("-", previewLeft(), y, -1);
        addZoomButton("+", previewLeft() + ZOOM_BUTTON_WIDTH + 2, y, 1);
    }

    private void addZoomButton(String label, int x, int y, int step)
    {
        Button button = addRenderableWidget(Button.builder(Component.literal(label), ignored ->
        {
            zoom = Mth.clamp(zoom + step, 1, MAX_ZOOM);
            rebuildWidgets();
        }).bounds(x, y, ZOOM_BUTTON_WIDTH, BUTTON_HEIGHT).build());
        button.active = Mth.clamp(zoom + step, 1, MAX_ZOOM) != zoom;
    }

    private int column()
    {
        return (width - 4 * MARGIN) / 3;
    }

    private int previewLeft()
    {
        return 3 * MARGIN + 2 * column();
    }

    private int listBottom()
    {
        return height - 2 * MARGIN - BUTTON_HEIGHT;
    }

    /** A point with what is worn there; its stripe shows whether the player changed it. */
    private CommandCentreRow pointRow(Point point)
    {
        List<ArmorAttachmentType> chosen = chosen(point);
        return CommandCentreRow.of(point.key(), point.title(), names(chosen == null ? worn(point, uniform) : chosen)).withColour(chosen == null ? CentreStyle.MUTED : CommandCentreRow.GOOD)
            .selected(point.key().equals(selectedPoint));
    }

    private List<CommandCentreRow> choiceRows(Point point)
    {
        List<ArmorAttachmentType> chosen = chosen(point);
        List<CommandCentreRow> rows = new ArrayList<>();
        rows.add(CommandCentreRow.of(ROW_DEFAULT, Component.translatable(KEY + ROW_DEFAULT), names(worn(point, ArmourVariants.withoutAttachments(uniform)))).selected(chosen == null));
        rows.add(CommandCentreRow.of(ROW_NONE, Component.translatable(KEY + ROW_NONE), Component.empty()).selected(chosen != null && chosen.isEmpty()));
        for (ArmorAttachmentType choice : point.choices())
        {
            CommandCentreRow row = choiceRow(choice).selected(chosen != null && chosen.contains(choice));
            // A row takes 0 for no colour.
            rows.add(choice.getTint() == null ? row : row.withColour(Math.max(choice.getTint(), 1)));
        }
        return rows;
    }

    /** An attachment under its whole name, which goes on in the second line when it is long. */
    private CommandCentreRow choiceRow(ArmorAttachmentType choice)
    {
        String name = ModUtils.getDisplayName(choice).getString();
        String start = font.getSplitter().splitLines(name, column() - ROW_PADDING, Style.EMPTY).stream().findFirst().map(FormattedText::getString).orElse(name);
        return CommandCentreRow.of(ROW_ATTACHMENT + choice.getShortName(), Component.literal(start.strip()), Component.literal(name.substring(start.length()).strip()));
    }

    private void choose(String row)
    {
        Point point = point();
        if (point == null)
            return;
        List<String> names = switch (row)
        {
            case ROW_DEFAULT -> null;
            case ROW_NONE -> List.of();
            default -> toggle(worn(point, uniform).stream().filter(point.choices()::contains).map(ArmorAttachmentType::getShortName).toList(), chosen(point) != null, row.substring(ROW_ATTACHMENT.length()),
                point.piece().getAttachmentRoom(point.name()));
        };
        change(ArmourVariants.withAttachments(uniform, point.slot(), point.name(), names));
    }

    /**
     * What is worn at a point after a click on an attachment: a point for one takes the new one, a point for more adds it, or takes
     * it off when it was chosen before. When the point is full, the first one makes way.
     *
     * @param changed
     *            whether the player chose what is worn, instead of the class
     */
    static List<String> toggle(List<String> worn, boolean changed, String name, int room)
    {
        List<String> result = new ArrayList<>(worn);
        boolean removed = result.remove(name);
        if (removed && changed && room > 1)
            return result;
        while (!result.isEmpty() && result.size() >= room)
            result.remove(0);
        result.add(name);
        return result;
    }

    private void change(String changed)
    {
        uniform = changed;
        edited = true;
        rebuildWidgets();
    }

    private void dressSoldier()
    {
        if (minecraft.level == null)
            return;
        if (soldier == null)
            soldier = FlansModEntities.botEntity.get().create(minecraft.level);
        if (soldier == null)
            return;
        soldier.setAppearance(wearer(playerClass, team, uniform));
        SpeciesSize.fitFigure(soldier);
        // A weapon would hide what is worn on the chest.
        soldier.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        soldier.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
    }

    @Override
    public void render(@NotNull GuiGraphics graphics, int mouseX, int mouseY, float partialTick)
    {
        ClientPlatform.renderBackground(this, graphics, mouseX, mouseY, partialTick);
        graphics.drawCenteredString(font, title, width / 2, 9, CentreStyle.TEXT);
        CentreStyle.drawPanel(graphics, font, previewLeft(), TOP, column(), listBottom() - TOP, null);
        super.render(graphics, mouseX, mouseY, partialTick);
        int hintLeft = previewLeft() + 2 * ZOOM_BUTTON_WIDTH + 8;
        CentreStyle.drawText(graphics, font, Component.translatable(KEY + "turn"), hintLeft, height - MARGIN - 14, width - MARGIN - hintLeft, CentreStyle.DIM);
        renderSoldier(graphics);
    }

    private void renderSoldier(GuiGraphics graphics)
    {
        if (soldier == null)
            return;
        int left = previewLeft() + 1;
        int right = previewLeft() + column() - 1;
        int bottom = listBottom() - 1;
        // A human is a little under two blocks tall, the headgear reaching above that. A taller species is drawn as tall as a human.
        int scale = Math.max(8, Math.min((bottom - TOP) * 10 / 23, (right - left) * 10 / 12)) * zoom;
        Point point = point();
        float centre = zoom == 1 || point == null ? BODY_CENTRE : FOCUS.getOrDefault(point.slot(), BODY_CENTRE);
        soldier.yBodyRot = 180F + turn;
        soldier.yBodyRotO = soldier.yBodyRot;
        soldier.yHeadRot = soldier.yBodyRot;
        soldier.yHeadRotO = soldier.yBodyRot;
        soldier.setYRot(soldier.yBodyRot);
        soldier.setXRot(0F);
        graphics.enableScissor(left, TOP + 1, right, bottom);
        ClientPlatform.renderStandingEntity(graphics, (left + right) / 2, (TOP + bottom) / 2 + Math.round(centre * scale), Math.round(scale / Math.max(1F, soldier.getBbHeight() / HUMAN_HEIGHT)), soldier);
        graphics.disableScissor();
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button)
    {
        turning = button == 0 && mouseX >= previewLeft() && mouseX < previewLeft() + column() && mouseY >= TOP && mouseY < listBottom();
        return turning || super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY)
    {
        if (!turning)
            return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
        turn = Mth.wrapDegrees(turn - (float) dragX * 1.5F);
        return true;
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button)
    {
        turning = false;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    /** Also called when another screen takes over, as on death, so that no choice is lost. */
    @Override
    public void removed()
    {
        super.removed();
        if (edited)
            onChange.accept(uniform);
        edited = false;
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
