package com.wolffsmod.npcs.client;

import com.flansmodultimate.api.FlansModApi;
import com.flansmodultimate.api.teams.ArmourVariant;
import com.flansmodultimate.api.teams.IPlayerClass;
import com.flansmodultimate.api.teams.ITeam;
import com.flansmodultimate.api.teams.SkinOverrideVariant;
import com.wolffsmod.npcs.crew.CrewSource;
import com.wolffsmod.npcs.network.CrewClonePreviewPacket;
import com.wolffsmod.npcs.network.NpcNetwork;
import com.wolffsmod.npcs.platform.client.NpcClientPlatform;
import com.wolffsmod.npcs.soldier.ContentNames;
import com.wolffsmod.npcs.soldier.FlanSoldierSelection;
import noppes.npcs.entity.EntityNPCInterface;
import noppes.npcs.packets.Packets;
import noppes.npcs.packets.server.SPacketCloneList;
import noppes.npcs.shared.client.gui.components.*;
import noppes.npcs.shared.client.gui.listeners.ICustomScrollListener;
import noppes.npcs.shared.client.gui.listeners.IGuiData;
import org.jetbrains.annotations.Nullable;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Browses server clones or loaded teams and classes without changing the crew source until Done is pressed. */
final class CrewSelectionMenu extends GuiBasic implements IGuiData, ICustomScrollListener
{
    private static final String PREFIX = "wolffsmodnpcs.crew.select.";
    private static final int DONE = 0;
    private static final int CANCEL = 1;
    private static final int TAB = 2;
    private static final int SKIN = 3;
    private static final int UNIFORM = 4;
    private static final int LIST_TOP = 32;
    private static final int LIST_HEIGHT = 136;
    private static final int PREVIEW_LEFT = 280;
    private final int entityId;
    private final CrewSource original;
    private final List<ITeam> teams;
    private final GuiCustomScrollNop choices;
    private final GuiCustomScrollNop classes;
    private List<? extends IPlayerClass> playerClasses = List.of();
    private int cloneTab;
    private int teamIndex;
    private boolean loading;
    private boolean clonesRequested;
    private String chosenClass;
    private final List<String> chosenClasses = new ArrayList<>();
    private int chosenSkin;
    /** A uniform, a uniform set for several classes, {@link CrewSource#RANDOM_UNIFORM}, or empty for the usual one. */
    private String chosenUniform;
    private CrewSource selected;
    @Nullable
    private EntityNPCInterface preview;
    @Nullable
    private UUID previewToken;

    CrewSelectionMenu(int entityId, CrewSource source)
    {
        this.entityId = entityId;
        original = source;
        // Classes merged into another since the source was saved are listed under that one, in the uniform they wore.
        chosenClasses.addAll(source.classes().stream().map(ContentNames::playerClass).distinct().toList());
        chosenUniform = source.uniform();
        if (chosenUniform.isEmpty() && !chosenClasses.equals(source.classes()))
            chosenUniform = FlanSoldierSelection.resolve(source.team(), source.classes().get(0)).map(FlanSoldierSelection::uniform).orElse("");
        chosenClass = chosenClasses.isEmpty() ? "" : chosenClasses.get(0);
        chosenSkin = source.skin();
        cloneTab = source.cloneTab();
        imageWidth = 400;
        imageHeight = 222;
        setBackground("menubg.png");
        choices = new GuiCustomScrollNop(this, 0);
        classes = new GuiCustomScrollNop(this, 1, true);
        teams = FlansModApi.getTeams().stream().filter(team -> !team.getClasses().isEmpty())
            .sorted(Comparator.comparing(ITeam::getName, String.CASE_INSENSITIVE_ORDER).thenComparing(ITeam::getShortName)).toList();
        teamIndex = -1;
        String team = ContentNames.baseTeam(source.team());
        for (int i = 0; i < teams.size(); i++)
            if (teams.get(i).getShortName().equals(team))
                teamIndex = i;
    }

    @Override
    public void init()
    {
        super.init();
        boolean clones = original.kind() == CrewSource.Kind.CLONE;
        addLabel(new GuiLabel(0, PREFIX + (clones ? "clone" : "class"), guiLeft + 8, guiTop + 8));
        choices.setSize(clones ? 264 : 130, LIST_HEIGHT);
        choices.guiLeft = guiLeft + 8;
        choices.guiTop = guiTop + LIST_TOP;
        addScroll(choices);
        if (clones)
        {
            String[] tabs = new String[CrewSource.MAX_CLONE_TAB];
            for (int i = 0; i < tabs.length; i++)
                tabs[i] = Component.translatable(PREFIX + "tab", i + 1).getString();
            addButton(new GuiButtonNop(this, TAB, guiLeft + 280, guiTop + 4, 112, 20, tabs, cloneTab - 1));
            if (!clonesRequested)
                requestClones();
        }
        else
        {
            List<String> labels = new ArrayList<>();
            labels.add(Component.translatable(PREFIX + "all_classes").getString());
            labels.addAll(teams.stream().map(team -> team.getNameComponent().getString() + " [" + team.getShortName() + "]").toList());
            choices.setUnsortedList(labels);
            choices.setSelectedIndex(teamIndex + 1);
            classes.setSize(130, LIST_HEIGHT);
            classes.guiLeft = guiLeft + 142;
            classes.guiTop = guiTop + LIST_TOP;
            addScroll(classes);
            addButton(new GuiButtonNop(this, SKIN, guiLeft + 8, guiTop + 172, 130, 20, ""));
            addButton(new GuiButtonNop(this, UNIFORM, guiLeft + 142, guiTop + 172, 130, 20, ""));
            showClasses();
            showLooks();
        }
        addButton(new GuiButtonNop(this, DONE, guiLeft + 202, guiTop + 196, 92, 20, "gui.done"));
        addButton(new GuiButtonNop(this, CANCEL, guiLeft + 300, guiTop + 196, 92, 20, "gui.cancel"));
        updateButtons();
        if (!clones)
            updatePreview();
    }

    private void requestClones()
    {
        clonesRequested = true;
        loading = true;
        choices.clear();
        preview = null;
        previewToken = null;
        Packets.sendServer(new SPacketCloneList(cloneTab));
    }

    private void showClasses()
    {
        playerClasses = (teamIndex < 0 ? FlansModApi.getPlayerClasses() : teams.get(teamIndex).getClasses()).stream()
            .sorted(Comparator.comparing(IPlayerClass::getName, String.CASE_INSENSITIVE_ORDER).thenComparing(IPlayerClass::getShortName)).toList();
        classes.clear();
        classes.setUnsortedList(playerClasses.stream().map(CrewSelectionMenu::classLabel).toList());
        for (int i = 0; i < playerClasses.size(); i++)
            if (playerClasses.get(i).getShortName().equals(chosenClass))
                classes.setSelectedIndex(i);
        classes.setSelectedList(playerClasses.stream().filter(playerClass -> chosenClasses.contains(playerClass.getShortName()))
            .map(CrewSelectionMenu::classLabel).toList());
    }

    private void showLooks()
    {
        showSkins();
        showUniforms();
    }

    /** The variants of a single class; for several, the sets any of them has, since each keeps its usual uniform without the set. */
    private List<String> offeredUniforms()
    {
        List<? extends IPlayerClass> chosen = playerClasses.stream().filter(playerClass -> chosenClasses.contains(playerClass.getShortName())).toList();
        return chosen.stream().flatMap(playerClass -> playerClass.getArmourVariants().stream()).map(chosen.size() == 1 ? ArmourVariant::name : ArmourVariant::set).distinct().toList();
    }

    private void showUniforms()
    {
        List<String> offered = offeredUniforms();
        if (!chosenUniform.equals(CrewSource.RANDOM_UNIFORM))
            chosenUniform = offered.stream().filter(chosenUniform::equalsIgnoreCase).findFirst().orElse("");
        Component shown = Component.translatable(PREFIX + "usual_uniform");
        if (chosenUniform.equals(CrewSource.RANDOM_UNIFORM))
            shown = Component.translatable(PREFIX + "random_skin");
        else if (!chosenUniform.isEmpty())
            shown = ArmourVariant.displayName(chosenUniform);
        GuiButtonNop uniform = getButton(UNIFORM);
        Component name = Component.translatable(PREFIX + "uniform", shown);
        uniform.setMessage(name);
        uniform.setTooltip(Tooltip.create(name.copy().append("\n").append(Component.translatable(PREFIX + "uniform.help"))));
        uniform.setEnabled(offered.size() > 1);
    }

    /** Steps from the usual uniform through the offered ones to random. */
    private void cycleUniform()
    {
        List<String> steps = new ArrayList<>(List.of(""));
        steps.addAll(offeredUniforms());
        steps.add(CrewSource.RANDOM_UNIFORM);
        chosenUniform = steps.get((steps.indexOf(chosenUniform) + 1) % steps.size());
        showUniforms();
        updatePreview();
    }

    private void showSkins()
    {
        int index = classes.getSelectedIndex();
        List<String> labels = new ArrayList<>();
        labels.add(Component.translatable(PREFIX + "random_skin").getString());
        if (index >= 0 && index < playerClasses.size())
            labels.addAll(playerClasses.get(index).getSkinOverrideVariants().stream().map(SkinOverrideVariant::name).toList());
        if (labels.size() == 1)
            labels.add(Component.translatable(PREFIX + "default_skin").getString());
        if (chosenSkin >= labels.size() - 1)
            chosenSkin = CrewSource.RANDOM_SKIN;
        // addButton replaces the ID lookup but leaves the old widget in Screen's render and input lists.
        // Update the one button made by init, including when the selected class changes.
        GuiButtonNop skin = getButton(SKIN);
        Component name = Component.translatable(PREFIX + "skin", labels.get(chosenSkin + 1));
        skin.setMessage(name);
        skin.setTooltip(Tooltip.create(name.copy().append("\n").append(Component.translatable(PREFIX + "skin.help"))));
        skin.setEnabled(chosenClasses.size() == 1 && index >= 0 && index < playerClasses.size() && playerClasses.get(index).getSkinOverrideVariants().size() > 1);
    }

    private void updateButtons()
    {
        if (getButton(DONE) != null)
            getButton(DONE).setEnabled(original.kind() == CrewSource.Kind.CLONE ? !loading && choices.getSelected() != null : !chosenClasses.isEmpty());
        if (getButton(TAB) != null)
            getButton(TAB).setEnabled(!loading);
        if (loading || choices.getList().isEmpty() || original.kind() == CrewSource.Kind.CLASS && playerClasses.isEmpty())
            addLabel(new GuiLabel(1, PREFIX + (loading ? "loading" : "empty"), guiLeft + 8, guiTop + 197));
        else
            addLabel(new GuiLabel(1, "", guiLeft + 8, guiTop + 197));
    }

    @Override
    public void buttonEvent(GuiButtonNop button)
    {
        switch (button.id)
        {
            case CANCEL -> close();
            case TAB -> {
                if (!loading)
                {
                    cloneTab = button.getValue() + 1;
                    requestClones();
                    updateButtons();
                }
            }
            case SKIN -> cycleSkin();
            case UNIFORM -> cycleUniform();
            case DONE -> confirmSelection();
            default -> {
                // The scrolls have their own listeners.
            }
        }
    }

    private void cycleSkin()
    {
        int index = classes.getSelectedIndex();
        if (index < 0 || index >= playerClasses.size())
            return;
        int variants = playerClasses.get(index).getSkinOverrideVariants().size();
        chosenSkin = (chosenSkin + 2) % (variants + 1) - 1;
        showSkins();
        updatePreview();
    }

    private void confirmSelection()
    {
        if (original.kind() == CrewSource.Kind.CLONE)
        {
            if (loading || choices.getSelected() == null)
                return;
            selected = original.withClone(cloneTab, choices.getSelected());
        }
        else
        {
            if (chosenClasses.isEmpty())
                return;
            selected = original.withClass(teamIndex < 0 ? "" : teams.get(teamIndex).getShortName(), String.join("|", chosenClasses)).withSkin(chosenSkin).withUniform(chosenUniform);
        }
        close();
    }

    @Override
    public void setGuiData(CompoundTag tag)
    {
        if (original.kind() != CrewSource.Kind.CLONE || !loading || !tag.contains("List"))
            return;
        ListTag list = tag.getList("List", 8);
        List<String> names = new ArrayList<>();
        for (int i = 0; i < list.size(); i++)
            names.add(list.getString(i));
        choices.setList(names);
        if (cloneTab == original.cloneTab())
            choices.setSelected(original.cloneName());
        loading = false;
        updateButtons();
        updatePreview();
    }

    @Override
    public void scrollClicked(double mouseX, double mouseY, int button, GuiCustomScrollNop scroll)
    {
        if (original.kind() == CrewSource.Kind.CLASS && scroll == choices)
        {
            teamIndex = choices.getSelectedIndex() - 1;
            List<? extends IPlayerClass> available = teamIndex < 0 ? FlansModApi.getPlayerClasses().stream().toList() : teams.get(teamIndex).getClasses();
            chosenClasses.removeIf(name -> available.stream().noneMatch(playerClass -> playerClass.getShortName().equals(name)));
            if (!chosenClasses.contains(chosenClass))
                chosenClass = chosenClasses.isEmpty() ? "" : chosenClasses.get(0);
            showClasses();
            showLooks();
        }
        else if (original.kind() == CrewSource.Kind.CLASS && scroll == classes)
        {
            List<String> selectedNames = classes.getSelectedList();
            String focused = playerClasses.stream().filter(playerClass -> selectedNames.contains(classLabel(playerClass)))
                .map(IPlayerClass::getShortName).filter(name -> !chosenClasses.contains(name)).findFirst().orElse(chosenClass);
            chosenClasses.clear();
            for (int i = 0; i < playerClasses.size(); i++)
                if (selectedNames.contains(classLabel(playerClasses.get(i))))
                    chosenClasses.add(playerClasses.get(i).getShortName());
            if (!chosenClasses.contains(focused))
                focused = chosenClasses.isEmpty() ? "" : chosenClasses.get(0);
            for (int i = 0; i < playerClasses.size(); i++)
                if (playerClasses.get(i).getShortName().equals(focused))
                    classes.setSelectedIndex(i);
            if (focused.isEmpty())
                classes.setSelectedIndex(-1);
            int index = classes.getSelectedIndex();
            if (index >= 0 && index < playerClasses.size())
            {
                String name = playerClasses.get(index).getShortName();
                if (!name.equals(chosenClass))
                    chosenSkin = CrewSource.RANDOM_SKIN;
                chosenClass = name;
            }
            if (chosenClasses.size() != 1)
                chosenSkin = CrewSource.RANDOM_SKIN;
            showLooks();
        }
        updateButtons();
        updatePreview();
    }

    private static String classLabel(IPlayerClass playerClass)
    {
        return playerClass.getNameComponent().getString() + " [" + playerClass.getShortName() + "]";
    }

    /** Builds an isolated client entity. Browsing never equips or spawns the NPC being edited. */
    private void updatePreview()
    {
        preview = null;
        previewToken = null;
        if (minecraft == null || minecraft.level == null)
            return;
        if (original.kind() == CrewSource.Kind.CLONE)
        {
            String name = choices.getSelected();
            if (!loading && name != null)
            {
                previewToken = UUID.randomUUID();
                NpcNetwork.sendToServer(CrewClonePreviewPacket.request(entityId, cloneTab, name, previewToken));
            }
            return;
        }
        int index = classes.getSelectedIndex();
        if (index < 0 || index >= playerClasses.size())
            return;
        // Random previews the first skin and uniform, while the setting still randomizes each server-side spawn.
        String uniform = chosenUniform.equals(CrewSource.RANDOM_UNIFORM) ? "" : chosenUniform;
        preview = NpcPreviews.ofClass(minecraft.level, new FlanSoldierSelection(teamIndex < 0 ? null : teams.get(teamIndex), playerClasses.get(index), chosenSkin, uniform));
    }

    void receive(CrewClonePreviewPacket packet)
    {
        if (packet.request() || packet.entityId() != entityId || !packet.token().equals(previewToken) || packet.tab() != cloneTab || !packet.name().equals(choices.getSelected()) || minecraft == null
            || minecraft.level == null)
            return;
        previewToken = null;
        preview = NpcPreviews.ofClone(minecraft.level, packet.data()).orElse(null);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks)
    {
        super.render(graphics, mouseX, mouseY, partialTicks);
        int left = guiLeft + PREVIEW_LEFT;
        int top = guiTop + LIST_TOP;
        graphics.fill(left, top, guiLeft + 392, top + LIST_HEIGHT, 0x40303030);
        if (preview == null)
        {
            graphics.drawCenteredString(font, Component.translatable(PREFIX + "preview"), left + 56, top + 58, 0xFFFFFF);
            return;
        }
        graphics.enableScissor(left, top, guiLeft + 392, top + LIST_HEIGHT);
        try
        {
            NpcClientPlatform.drawNpc(this, graphics, preview, PREVIEW_LEFT + 56, LIST_TOP + LIST_HEIGHT - 8, 1.6F, 0, false);
        }
        finally
        {
            graphics.disableScissor();
        }
    }

    @Override
    public void scrollDoubleClicked(String selection, GuiCustomScrollNop scroll)
    {
        if (original.kind() == CrewSource.Kind.CLONE)
            buttonEvent(getButton(DONE));
    }

    Optional<CrewSource> selection()
    {
        return Optional.ofNullable(selected);
    }
}
