package com.wolffsmod.npcs.client;

import com.flansmodultimate.api.FlansModApi;
import com.flansmodultimate.api.content.IContentPack;
import com.flansmodultimate.api.content.IContentType;
import com.flansmodultimate.api.entity.IBotType;
import com.flansmodultimate.api.species.FlansSpecies;
import com.flansmodultimate.api.teams.*;
import com.mojang.blaze3d.platform.NativeImage;
import com.wolffsmod.npcs.NpcsMod;
import com.wolffsmod.npcs.network.*;
import com.wolffsmod.npcs.soldier.FlanSoldierSelection;
import com.wolffsmod.npcs.soldier.NpcSpecies;
import com.wolffsmod.npcs.soldier.SoldierCloneNames;
import noppes.npcs.CustomEntities;
import noppes.npcs.client.gui.model.GuiCreationScreenInterface;
import noppes.npcs.shared.client.gui.components.*;
import org.jetbrains.annotations.Nullable;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.util.RandomSource;

import java.io.IOException;
import java.io.InputStream;
import java.util.*;

/**
 * The "Flan's Soldier" folder of the Custom NPCs model picker: content packs, their teams, then a team's classes. A pack
 * also lists its classes without a team and its bot types, the soldiers of its {@code bots} folder, each as a class.
 * Choosing a class gives the NPC the human model and, unless the builder turned the class skin off, the class skin, and
 * remembers the choice. A toggle applies the class loadout, in the uniform the builder picks from those of the class; a class
 * with several species has one picked or drawn the same way;
 * the naming controls generate a name on explicit request.
 */
@SuppressWarnings("unused") // Reached only from the model picker mixin, which IntelliJ does not follow.
public final class FlanSoldierBrowser
{
    public static final String LABEL = "Flan's Soldier";
    private static final int LOADOUT_TOGGLE_ID = 9120;
    private static final int SKIN_TOGGLE_ID = 9121;
    private static final int NAME_APPLY_ID = 9123;
    private static final int FACTION_APPLY_ID = 9124;
    private static final int UNIFORM_ID = 9125;
    private static final int HORSE_TOGGLE_ID = 9126;
    private static final int SPECIES_ID = 9127;
    private static final int SKIN_WIDTH = 64;
    /** Whether choosing a class also gives the NPC its loadout; the builder's choice lasts for the session. */
    private static boolean applyClassLoadout = true;
    /** Whether choosing a class or applying its loadout also gives the NPC the class skin; the builder's choice lasts for the session. */
    private static boolean applyClassSkin = true;
    /** Whether an NPC of a mounted class also rides its horse; the builder's choice lasts for the session. */
    private static boolean applyClassHorse = true;
    /** Whether each class chosen gets a uniform picked at random; the builder's choice lasts for the session. */
    private static boolean randomUniform = true;
    /** The uniform the builder picked last, by name and by set; the next class wears it too if it can. */
    private static String chosenUniform = "";
    private static String chosenUniformSet = "";
    /** Whether each class chosen gets one of its species at random; the builder's choice lasts for the session. */
    private static boolean randomSpecies = true;
    /** The species the builder picked last; the next class that has it gets it too. */
    private static String chosenSpecies = "";

    @Nullable
    private IContentPack pack;
    @Nullable
    private ITeam team;
    private List<IContentPack> packs = List.of();
    private List<ITeam> teams = List.of();
    private List<? extends IPlayerClass> classes = List.of();
    @Nullable
    private IPlayerClass variantClass;
    private List<SkinOverrideVariant> skins = List.of();
    private boolean unassigned;
    /** Whether the level lists the bot types of {@link #pack}. */
    private boolean botTypes;

    /** How a class skin is laid out, which decides the human model it fits. */
    enum SkinLayout
    {
        /** A square sheet, as the default human model samples it. */
        MODERN,
        /** The old 2:1 sheet, which Custom NPCs' 64x32 human model samples. */
        LEGACY,
        /** No usable skin. */
        NONE
    }

    /** @return the rows of the current level, below the back row */
    public List<String> labels()
    {
        if (variantClass != null)
            return skins.stream().map(SkinOverrideVariant::name).toList();
        if (botTypes)
        {
            classes = botTypes(pack);
            return classes.stream().map(type -> type.getNameComponent().getString()).toList();
        }
        if (unassigned)
        {
            classes = FlansModApi.getPlayerClasses().stream().filter(candidate -> Objects.equals(candidate.getContentPack(), pack))
                .filter(candidate -> FlansModApi.getTeams().stream().noneMatch(owner -> owner.getClasses().contains(candidate)))
                .sorted(Comparator.comparing(IPlayerClass::getName, String.CASE_INSENSITIVE_ORDER)).toList();
            return classes.stream().map(type -> type.getNameComponent().getString()).toList();
        }
        if (team != null)
        {
            classes = team.getClasses();
            return classes.stream().map(type -> type.getNameComponent().getString()).toList();
        }
        if (pack != null)
        {
            teams = FlansModApi.getTeams().stream().filter(candidate -> Objects.equals(candidate.getContentPack(), pack) && !candidate.getClasses().isEmpty())
                .sorted(Comparator.comparing(ITeam::getName, String.CASE_INSENSITIVE_ORDER).thenComparing(ITeam::getShortName)).toList();
            List<String> labels = new ArrayList<>(teams.stream().map(type -> type.getNameComponent().getString()).toList());
            if (hasUnassigned(pack))
                labels.add(Component.translatable("wolffsmodnpcs.soldier.unassigned_classes").getString());
            if (!botTypes(pack).isEmpty())
                labels.add(Component.translatable("wolffsmodnpcs.soldier.bot_types").getString());
            return List.copyOf(labels);
        }
        packs = java.util.stream.Stream
            .concat(FlansModApi.getTeams().stream().filter(candidate -> !candidate.getClasses().isEmpty()).map(IContentType::getContentPack),
                java.util.stream.Stream.concat(FlansModApi.getPlayerClasses().stream(), FlansModApi.getBotTypes().stream()).map(IContentType::getContentPack))
            .filter(Objects::nonNull).distinct().sorted(Comparator.comparing(IContentPack::getName, String.CASE_INSENSITIVE_ORDER).thenComparing(candidate -> candidate.getPath().toString())).toList();
        return packs.stream().map(IContentPack::getName).toList();
    }

    /** @return whether the browser is still inside the folder; false when the back row left it */
    public boolean back()
    {
        if (variantClass != null)
            variantClass = null;
        else if (botTypes)
            botTypes = false;
        else if (unassigned)
            unassigned = false;
        else if (team != null)
            team = null;
        else if (pack != null)
            pack = null;
        else
            return false;
        return true;
    }

    /**
     * Opens a row of the current level.
     *
     * @param row
     *            index below the back row
     * @return the class a class row stands for, or empty after entering a pack or a team
     */
    public Optional<FlanSoldierSelection> open(int row)
    {
        if (row < 0)
            return Optional.empty();
        if (variantClass != null)
            return row < skins.size() ? Optional.of(new FlanSoldierSelection(team, variantClass, row)) : Optional.empty();
        if (team != null || unassigned || botTypes)
        {
            if (row >= classes.size())
                return Optional.empty();
            IPlayerClass selected = classes.get(row);
            if (selected.getSkinOverrideVariants().size() > 1)
            {
                variantClass = selected;
                skins = selected.getSkinOverrideVariants();
            }
            return Optional.of(new FlanSoldierSelection(team, selected));
        }
        if (pack != null)
            openPackRow(pack, row);
        else if (row < packs.size())
            pack = packs.get(row);
        return Optional.empty();
    }

    /** Enters a team of the pack, then its classes without a team, then its bot types, in the order the rows list them. */
    private void openPackRow(IContentPack opened, int row)
    {
        int nextRow = teams.size();
        if (row < nextRow)
        {
            team = teams.get(row);
            return;
        }
        if (hasUnassigned(opened))
        {
            if (row == nextRow)
            {
                unassigned = true;
                return;
            }
            nextRow++;
        }
        if (row == nextRow && !botTypes(opened).isEmpty())
            botTypes = true;
    }

    /** @return the row of the selected class at the level listing it, or -1 */
    public int selectedRow(@Nullable FlanSoldierSelection selection)
    {
        if ((!unassigned && !botTypes && team == null) || selection == null || selection.team() != team)
            return -1;
        if (variantClass == null)
            return classes.indexOf(selection.playerClass());
        return selection.playerClass() == variantClass ? selection.skin() : -1;
    }

    /** Whether this level lists the skins of one class, as the vehicle picker lists paintjobs. */
    public boolean browsingSkins()
    {
        return variantClass != null;
    }

    /** @return the pack's bot types by name */
    private static List<IBotType> botTypes(@Nullable IContentPack pack)
    {
        return FlansModApi.getBotTypes().stream().filter(candidate -> Objects.equals(candidate.getContentPack(), pack))
            .sorted(Comparator.comparing(IBotType::getName, String.CASE_INSENSITIVE_ORDER).thenComparing(IBotType::getShortName)).toList();
    }

    private static boolean hasUnassigned(IContentPack pack)
    {
        return FlansModApi.getPlayerClasses().stream().filter(candidate -> Objects.equals(candidate.getContentPack(), pack))
            .anyMatch(candidate -> FlansModApi.getTeams().stream().noneMatch(owner -> owner.getClasses().contains(candidate)));
    }

    /**
     * Gives the NPC the looks of a class. A class without a usable skin, or any class while the class skin is turned off,
     * keeps the current skin, and with it the human model that skin was laid out for. A species, of the class or else the
     * NPC's own, needs the default human model and covers the skin with its own.
     */
    public static void select(GuiCreationScreenInterface screen, FlanSoldierSelection selection)
    {
        String species = selection.playerClass().getSpeciesChoices().isEmpty() ? NpcSpecies.read(screen.playerdata.extra) : selection.species();
        boolean human = FlansSpecies.isHuman(species);
        List<SkinOverrideVariant> variants = selection.playerClass().getSkinOverrideVariants();
        ResourceLocation skin = applyClassSkin && human && selection.skin() < variants.size() ? variants.get(selection.skin()).texture() : null;
        SkinLayout layout = layout(skin);
        ResourceLocation legacyModel = BuiltInRegistries.ENTITY_TYPE.getKey(CustomEntities.entityNPC64x32);
        boolean legacy = layout == SkinLayout.LEGACY || human && layout == SkinLayout.NONE && Objects.equals(screen.playerdata.getEntityName(), legacyModel);
        // Selecting a model also empties its extra data, so the choice is recorded afterwards.
        boolean regenerate = screen.playerdata.extra.getBoolean(SoldierCloneNames.REGENERATE);
        int gender = SoldierCloneNames.selectedGender(screen.playerdata.extra);
        screen.playerdata.setEntity(legacy ? legacyModel : null);
        screen.playerdata.extra.putBoolean(SoldierCloneNames.REGENERATE, regenerate);
        screen.playerdata.extra.putInt(SoldierCloneNames.GENDER, gender);
        selection.write(screen.playerdata.extra);
        NpcSpecies.write(screen.playerdata.extra, species);
        if (skin != null && layout != SkinLayout.NONE)
            screen.npc.display.setSkinTexture(skin.toString());
    }

    /**
     * Gives the NPC the looks of a chosen class and optionally its loadout. Naming requires the Apply button.
     */
    public static void choose(GuiCreationScreenInterface screen, FlanSoldierSelection selection)
    {
        FlanSoldierSelection dressed = dress(selection, FlanSoldierSelection.read(screen.playerdata.extra).orElse(null), screen.npc.getRandom());
        select(screen, dressed);
        if (applyClassLoadout || applyClassHorse)
        {
            screen.save();
            request(screen, dressed);
        }
        // Without the loadout a droid stays the armour that is left out; any other species belongs to the looks.
        if (!applyClassLoadout && !dressed.playerClass().getSpeciesChoices().isEmpty())
        {
            screen.save();
            FlanSpeciesBrowser.send(screen, NpcSpecies.isWorn(dressed.species()) ? NpcSpecies.NONE : dressed.species());
        }
    }

    /**
     * Another skin of the same class keeps the uniform and species worn. Any other choice gets the builder's last ones, or any
     * while on random. The species is drawn here rather than on the server, as the picker saves the model it shows.
     */
    private static FlanSoldierSelection dress(FlanSoldierSelection selection, @Nullable FlanSoldierSelection worn, RandomSource random)
    {
        FlanSoldierSelection same = worn != null && worn.playerClass() == selection.playerClass() ? worn : null;
        boolean otherSkin = same != null && same.skin() != selection.skin();
        String uniform;
        if (same != null && (!randomUniform || otherSkin))
            uniform = same.uniform();
        else
            uniform = selection.playerClass().chooseUniform(chosenUniform, chosenUniformSet, randomUniform ? random : null);
        String species;
        if (same != null && (!randomSpecies || otherSkin))
            species = same.species();
        else
            species = randomSpecies ? "" : chosenSpecies;
        return selection.withUniform(FlansSpecies.withSpecies(uniform, species)).drawSpecies(random);
    }

    /**
     * The button beside the preview that lists the uniforms of the chosen class and "random". The NPC changes at once,
     * and the choice also holds for the classes chosen after it.
     */
    private static void addUniformButton(GuiCreationScreenInterface screen, @Nullable FlanSoldierSelection selection)
    {
        List<ArmourVariant> variants = selection == null ? List.of() : selection.playerClass().getArmourVariants();
        boolean choice = selection != null && variants.size() > 1;
        Component help = Component.translatable("wolffsmodnpcs.soldier.uniform.none");
        Component worn = Component.empty();
        if (choice)
        {
            worn = ArmourVariant.displayName(selection.uniform());
            if (randomUniform)
                worn = Component.translatable("wolffsmodnpcs.soldier.uniform.random", worn);
            help = Component.translatable("wolffsmodnpcs.soldier.uniform.help", worn);
        }
        Component heading = worn;
        GuiButtonNop button = new GuiButtonNop(screen, UNIFORM_ID, screen.guiLeft + 292, screen.guiTop + 115, 96, 20, "wolffsmodnpcs.soldier.uniform",
            pressed -> screen.setSubGui(new SoldierChoiceMenu("wolffsmodnpcs.soldier.uniform", heading, variants.stream().map(variant -> variant.displayName().getString()).toList(),
                chosen -> wearUniform(screen, selection, chosen == SoldierChoiceMenu.ANY ? null : variants.get(chosen)))));
        button.setTooltip(Tooltip.create(help));
        button.setEnabled(applyClassLoadout && choice);
        screen.addButton(button);
    }

    /** @param chosen the uniform to wear, or null for a random one */
    private static void wearUniform(GuiCreationScreenInterface screen, FlanSoldierSelection selection, @Nullable ArmourVariant chosen)
    {
        randomUniform = chosen == null;
        chosenUniform = chosen == null ? "" : chosen.name();
        chosenUniformSet = chosen == null ? "" : chosen.set();
        String uniform = chosen == null ? selection.playerClass().chooseUniform("", "", screen.npc.getRandom()) : chosen.name();
        applyLoadout(screen, selection.withUniform(FlansSpecies.withSpecies(uniform, selection.species())));
        screen.init();
    }

    /** The button below the horse that lists the species of the chosen class and "random", and works as the one for uniforms does. */
    private static void addSpeciesButton(GuiCreationScreenInterface screen, @Nullable FlanSoldierSelection selection)
    {
        List<String> choices = selection == null ? List.of() : selection.playerClass().getSpeciesChoices();
        boolean choice = selection != null && choices.size() > 1;
        Component help = Component.translatable("wolffsmodnpcs.soldier.species.none");
        Component current = Component.empty();
        if (choice)
        {
            current = FlansSpecies.getDisplayName(selection.species());
            if (randomSpecies)
                current = Component.translatable("wolffsmodnpcs.soldier.species.random", current);
            help = Component.translatable("wolffsmodnpcs.soldier.species.help", current);
        }
        Component heading = current;
        GuiButtonNop button = new GuiButtonNop(screen, SPECIES_ID, screen.guiLeft + 292, screen.guiTop + 161, 96, 20, "wolffsmodnpcs.soldier.species",
            pressed -> screen.setSubGui(new SoldierChoiceMenu("wolffsmodnpcs.soldier.species", heading, choices.stream().map(species -> FlansSpecies.getDisplayName(species).getString()).toList(),
                chosen -> wearSpecies(screen, selection, chosen == SoldierChoiceMenu.ANY ? "" : choices.get(chosen)))));
        button.setTooltip(Tooltip.create(help));
        button.setEnabled(choice);
        screen.addButton(button);
    }

    /** @param chosen the species to be, or an empty string for a random one */
    private static void wearSpecies(GuiCreationScreenInterface screen, FlanSoldierSelection selection, String chosen)
    {
        randomSpecies = chosen.isEmpty();
        chosenSpecies = chosen;
        FlanSoldierSelection changed = selection.withSpecies(chosen).drawSpecies(screen.npc.getRandom());
        applyLoadout(screen, changed);
        // Asked for by name, a droid gets its armour even without the rest of the loadout.
        if (!applyClassLoadout)
            FlanSpeciesBrowser.send(screen, changed.species());
        screen.init();
    }

    /**
     * Adds loadout, skin and horse toggles, the uniform choice and the NPC naming menu.
     *
     * @param browsing
     *            whether the picker is inside the soldier folder
     */
    public static void addLoadoutControls(GuiCreationScreenInterface screen, boolean browsing)
    {
        Optional<FlanSoldierSelection> selection = FlanSoldierSelection.read(screen.playerdata.extra);
        if (!browsing && selection.isEmpty())
            return;
        screen.addLabel(new GuiLabel(LOADOUT_TOGGLE_ID, "wolffsmodnpcs.soldier.apply_loadout", screen.guiLeft + 124, screen.guiTop + 28, 0xFF0000));
        screen.addButton(new GuiButtonYesNo(screen, LOADOUT_TOGGLE_ID, screen.guiLeft + 260, screen.guiTop + 23, applyClassLoadout,
            button -> setApplyClassLoadout(screen, selection.orElse(null), ((GuiButtonYesNo) button).getBoolean())));
        screen.addLabel(new GuiLabel(SKIN_TOGGLE_ID, "wolffsmodnpcs.soldier.apply_skin", screen.guiLeft + 124, screen.guiTop + 51, 0xFF0000));
        screen.addButton(new GuiButtonYesNo(screen, SKIN_TOGGLE_ID, screen.guiLeft + 260, screen.guiTop + 46, applyClassSkin, button -> setApplyClassSkin(((GuiButtonYesNo) button).getBoolean())));
        GuiButtonNop naming = new GuiButtonNop(screen, NAME_APPLY_ID, screen.guiLeft + 292, screen.guiTop + 69, 96, 20, "wolffsmodnpcs.soldier.name.menu",
            button -> selection.ifPresent(chosen -> screen.setSubGui(new SoldierNameMenu(screen, chosen))));
        naming.setEnabled(selection.isPresent());
        screen.addButton(naming);
        GuiButtonNop faction = new GuiButtonNop(screen, FACTION_APPLY_ID, screen.guiLeft + 292, screen.guiTop + 92, 96, 20, "wolffsmodnpcs.team_faction.apply",
            button -> selection.filter(chosen -> chosen.team() != null).ifPresent(chosen ->
            {
                screen.save();
                NpcNetwork.sendToServer(new TeamFactionPacket(screen.npc.getId(), chosen.team().getShortName(), chosen.playerClass().getShortName(), true));
            }));
        faction.setEnabled(selection.filter(chosen -> chosen.team() != null).isPresent());
        screen.addButton(faction);
        addUniformButton(screen, selection.orElse(null));
        addHorseButton(screen, selection.orElse(null));
        addSpeciesButton(screen, selection.orElse(null));
    }

    /** The button below the uniforms that puts the NPC on the horse of a mounted class or takes it off again. */
    private static void addHorseButton(GuiCreationScreenInterface screen, @Nullable FlanSoldierSelection selection)
    {
        Component state = Component.translatable(applyClassHorse ? "gui.yes" : "gui.no");
        GuiButtonNop button = new GuiButtonNop(screen, HORSE_TOGGLE_ID, screen.guiLeft + 292, screen.guiTop + 138, 96, 20, Component.translatable("wolffsmodnpcs.soldier.horse", state).getString(), pressed ->
        {
            setApplyClassHorse(screen, selection, !applyClassHorse);
            screen.init();
        });
        button.setTooltip(Tooltip.create(Component.translatable("wolffsmodnpcs.soldier.horse.help")));
        button.setEnabled(selection != null && selection.playerClass().getHorse().isPresent());
        screen.addButton(button);
    }

    private static void setApplyClassSkin(boolean apply)
    {
        applyClassSkin = apply;
    }

    /** Turning the toggle on also equips the NPC with the class already chosen. */
    private static void setApplyClassLoadout(GuiCreationScreenInterface screen, @Nullable FlanSoldierSelection selection, boolean apply)
    {
        applyClassLoadout = apply;
        if (apply && selection != null)
            applyLoadout(screen, selection);
        screen.init();
    }

    /** The class skin is applied again with the loadout, in case the skin was changed since the class was chosen. */
    private static void applyLoadout(GuiCreationScreenInterface screen, FlanSoldierSelection selection)
    {
        select(screen, selection);
        // The server takes the skin and its model from the screen's own save, then equips the NPC.
        screen.save();
        request(screen, selection);
    }

    private static void request(GuiCreationScreenInterface screen, FlanSoldierSelection selection)
    {
        NpcNetwork.sendToServer(ApplyLoadoutPacket.of(screen.npc.getId(), selection, applyClassLoadout, applyClassHorse));
    }

    /** Puts the NPC on the horse of the class already chosen, or takes the horse away. */
    private static void setApplyClassHorse(GuiCreationScreenInterface screen, @Nullable FlanSoldierSelection selection, boolean apply)
    {
        applyClassHorse = apply;
        if (selection != null)
            NpcNetwork.sendToServer(ApplyLoadoutPacket.of(screen.npc.getId(), selection, false, apply));
    }

    /** The layout of a skin image, read from the client's resources. */
    static SkinLayout layout(@Nullable ResourceLocation skin)
    {
        if (skin == null || skin.getPath().isEmpty())
            return SkinLayout.NONE;
        Optional<Resource> resource = Minecraft.getInstance().getResourceManager().getResource(skin);
        if (resource.isEmpty())
            return SkinLayout.NONE;
        try (InputStream stream = resource.get().open(); NativeImage image = NativeImage.read(stream))
        {
            return layout(image.getWidth(), image.getHeight());
        }
        catch (IOException | IllegalArgumentException exception)
        {
            NpcsMod.log.warn("Ignoring class skin {}: {}", skin, exception.getMessage());
            return SkinLayout.NONE;
        }
    }

    /** Player skins are sized in multiples of 64 pixels: square, or twice as wide as high in the old format. */
    static SkinLayout layout(int width, int height)
    {
        if (width < SKIN_WIDTH || width % SKIN_WIDTH != 0)
            return SkinLayout.NONE;
        if (height == width)
            return SkinLayout.MODERN;
        return height * 2 == width ? SkinLayout.LEGACY : SkinLayout.NONE;
    }
}
