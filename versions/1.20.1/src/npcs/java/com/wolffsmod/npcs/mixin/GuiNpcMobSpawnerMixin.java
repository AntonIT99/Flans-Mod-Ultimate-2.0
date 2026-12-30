package com.wolffsmod.npcs.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.wolffsmod.npcs.client.CloneEditing;
import com.wolffsmod.npcs.client.CloneFolderControls;
import com.wolffsmod.npcs.client.CloneFolderScreen;
import com.wolffsmod.npcs.client.CloneMoveMenu;
import com.wolffsmod.npcs.client.CloneTextMenu;
import com.wolffsmod.npcs.model.FlanModelEntityType;
import com.wolffsmod.npcs.platform.NpcPlatform;
import com.wolffsmod.npcs.presets.CloneCatalog;
import com.wolffsmod.npcs.presets.CloneFolders;
import noppes.npcs.client.EntityUtil;
import noppes.npcs.client.gui.GuiNpcMobSpawner;
import noppes.npcs.client.gui.util.GuiNPCInterface;
import noppes.npcs.shared.client.gui.components.GuiButtonNop;
import noppes.npcs.shared.client.gui.components.GuiCustomScrollNop;
import noppes.npcs.shared.client.gui.components.GuiMenuSideButton;
import noppes.npcs.shared.client.gui.components.GuiTextFieldNop;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.stream.IntStream;

/**
 * The cloner's screen.
 *
 * <ul>
 * <li>Hides generated Flan NPC model types from the Entities tab.</li>
 * <li>Adds a button that opens the NPC editor on the selected clone without spawning it. CNPC-plus-Fix fills the column of
 * buttons with its own, one that edits a copy of the clone included; the button then sits below the tabs.</li>
 * <li>Folders and tags: shows the tabs by the names given to them, filters the list by name and tag, and adds buttons below
 * the list that tag the selected clone, move it to another tab and name the tab.</li>
 * </ul>
 */
@Mixin(value = GuiNpcMobSpawner.class, remap = false)
public abstract class GuiNpcMobSpawnerMixin extends GuiNPCInterface implements CloneFolderScreen
{
    /** Free among Custom NPCs' ids, of which those above 20 are the clone tabs. */
    @Unique
    private static final int WOLFFSMODNPCS_EDIT = 7;
    /** What {@code showingClones} holds on the Entities tab and on the tab of the server's clones. */
    @Unique
    private static final int WOLFFSMODNPCS_ENTITIES = 1;
    @Unique
    private static final int WOLFFSMODNPCS_SERVER = 2;
    /** Ids of the folder buttons and the filter, also free among Custom NPCs' own. */
    @Unique
    private static final int WOLFFSMODNPCS_TAGS = 8;
    @Unique
    private static final int WOLFFSMODNPCS_MOVE = 9;
    @Unique
    private static final int WOLFFSMODNPCS_NAME_TAB = 10;
    @Unique
    private static final int WOLFFSMODNPCS_FILTER = 50;
    /** Ids of Custom NPCs' tab buttons are this plus the tab. */
    @Unique
    private static final int WOLFFSMODNPCS_TAB_BUTTONS = 20;
    @Unique
    private static final String WOLFFSMODNPCS_PREFIX = "wolffsmodnpcs.clone_folders.";

    /** The filter, kept while the game runs, as Custom NPCs keeps the tab shown. */
    @Unique
    private static String wolffsmodnpcsFilter = "";
    /** Everything the list would show without the filter. */
    @Unique
    private List<String> wolffsmodnpcsUnfiltered = new ArrayList<>();

    @Shadow
    private static int showingClones;
    @Shadow
    private GuiCustomScrollNop scroll;
    @Shadow
    private int activeTab;

    @Shadow
    private CompoundTag getCompound()
    {
        throw new AssertionError();
    }

    @Redirect(method = "showEntities", at = @At(value = "INVOKE", target = "Lnoppes/npcs/client/EntityUtil;getAllEntities(Lnet/minecraft/world/level/Level;Z)Ljava/util/HashMap;"))
    private HashMap<String, ResourceLocation> wolffsmodnpcsClonableEntities(Level level, boolean includeNpcs)
    {
        HashMap<String, ResourceLocation> entities = EntityUtil.getAllEntities(level, includeNpcs);
        entities.values().removeIf(id -> BuiltInRegistries.ENTITY_TYPE.get(id) instanceof FlanModelEntityType);
        return entities;
    }

    @Inject(method = {"init", "m_7856_"}, at = @At("TAIL"))
    private void wolffsmodnpcsAddEdit(CallbackInfo callback)
    {
        if (showingClones == WOLFFSMODNPCS_ENTITIES)
            return;
        boolean belowTabs = NpcPlatform.hasCnpcPlus();
        addButton(new GuiButtonNop(this, WOLFFSMODNPCS_EDIT, guiLeft + (belowTabs ? -69 : 170), guiTop + (belowTabs ? 193 : 54), belowTabs ? 68 : 82, 20, "wolffsmodnpcs.clone_edit.button"));
    }

    @Inject(method = "buttonEvent", at = @At("HEAD"), cancellable = true)
    private void wolffsmodnpcsEdit(GuiButtonNop button, CallbackInfo callback)
    {
        if (button.id != WOLFFSMODNPCS_EDIT)
            return;
        callback.cancel();
        String name = scroll.getSelected();
        if (name == null)
            return;
        CompoundTag own = showingClones == WOLFFSMODNPCS_SERVER ? null : getCompound();
        if (own != null || showingClones == WOLFFSMODNPCS_SERVER)
            CloneEditing.request(activeTab, name, own);
    }

    // Folders and tags

    @Inject(method = {"init", "m_7856_"}, at = @At("TAIL"))
    private void wolffsmodnpcsAddFolders(CallbackInfo callback)
    {
        // The list gives up a row at its bottom for the filter and the folder buttons.
        scroll.setSize(165, 186);
        GuiTextFieldNop filter = new GuiTextFieldNop(WOLFFSMODNPCS_FILTER, this, guiLeft + 4, guiTop + 192, 61, 20, wolffsmodnpcsFilter);
        filter.setTooltip(Tooltip.create(Component.translatable(WOLFFSMODNPCS_PREFIX + "filter")));
        addTextField(filter);
        if (showingClones == WOLFFSMODNPCS_ENTITIES)
            return;
        wolffsmodnpcsFolderButton(WOLFFSMODNPCS_TAGS, 67, "#", "tags");
        wolffsmodnpcsFolderButton(WOLFFSMODNPCS_MOVE, 101, "\u21C4", "move");
        wolffsmodnpcsFolderButton(WOLFFSMODNPCS_NAME_TAB, 135, "\u270E", "name_tab");
        wolffsmodnpcsShowTabNames();
        CloneFolderControls.refresh(wolffsmodnpcsServerTab());
    }

    @Unique
    private void wolffsmodnpcsFolderButton(int id, int x, String symbol, String key)
    {
        GuiButtonNop button = new GuiButtonNop(this, id, guiLeft + x, guiTop + 192, 32, 20, "");
        // Custom NPCs would look the caption up as a translation key, and Minecraft Comes Alive crashes on the key "#".
        button.setMessage(Component.literal(symbol));
        button.setTooltip(Tooltip.create(Component.translatable(WOLFFSMODNPCS_PREFIX + key)));
        addButton(button);
    }

    @WrapOperation(method = {"showClones", "showEntities", "setGuiData"}, at = @At(value = "INVOKE", target = "Lnoppes/npcs/shared/client/gui/components/GuiCustomScrollNop;setList(Ljava/util/List;)V"))
    private void wolffsmodnpcsFilterList(GuiCustomScrollNop list, List<String> names, Operation<Void> setList)
    {
        wolffsmodnpcsUnfiltered = new ArrayList<>(names);
        setList.call(list, wolffsmodnpcsFiltered());
    }

    @Inject(method = "buttonEvent", at = @At("HEAD"), cancellable = true)
    private void wolffsmodnpcsFolderButtons(GuiButtonNop button, CallbackInfo callback)
    {
        if (button.id < WOLFFSMODNPCS_TAGS || button.id > WOLFFSMODNPCS_NAME_TAB || showingClones == WOLFFSMODNPCS_ENTITIES)
            return;
        callback.cancel();
        boolean server = wolffsmodnpcsServerTab();
        int tab = activeTab;
        if (button.id == WOLFFSMODNPCS_NAME_TAB)
        {
            setSubGui(new CloneTextMenu(Component.translatable(WOLFFSMODNPCS_PREFIX + "name_tab.title", tab).getString(), Component.translatable(WOLFFSMODNPCS_PREFIX + "name_tab.hint").getString(),
                CloneFolderControls.catalog(server).tabName(tab), CloneCatalog.MAX_TAB_NAME, name -> CloneFolderControls.nameTab(server, tab, name)));
            return;
        }
        String clone = scroll.getSelected();
        if (clone == null)
            return;
        if (button.id == WOLFFSMODNPCS_TAGS)
            setSubGui(new CloneTextMenu(Component.translatable(WOLFFSMODNPCS_PREFIX + "tags.title", clone).getString(), Component.translatable(WOLFFSMODNPCS_PREFIX + "tags.hint").getString(),
                String.join(", ", CloneFolderControls.catalog(server).tags(tab, clone)), 200, tags -> CloneFolderControls.setTags(server, tab, clone, tags)));
        else
            setSubGui(new CloneMoveMenu(clone, tab, IntStream.rangeClosed(1, CloneFolders.TABS).mapToObj(index -> CloneFolderControls.tabLabel(server, index)).toList(),
                target -> CloneFolderControls.move(server, tab, clone, target)));
    }

    @Override
    @SuppressWarnings("java:S2696") // The filter outlives the screen on purpose, as Custom NPCs' static tab choice does.
    public void tick()
    {
        super.tick();
        GuiTextFieldNop filter = getTextField(WOLFFSMODNPCS_FILTER);
        if (filter != null && !filter.getValue().equals(wolffsmodnpcsFilter))
        {
            wolffsmodnpcsFilter = filter.getValue();
            scroll.setList(wolffsmodnpcsFiltered());
        }
    }

    @Override
    public void wolffsmodnpcsFoldersChanged(boolean relist)
    {
        if (relist)
        {
            init();
            return;
        }
        wolffsmodnpcsShowTabNames();
        scroll.setList(wolffsmodnpcsFiltered());
    }

    @Unique
    private void wolffsmodnpcsShowTabNames()
    {
        for (int tab = 1; tab <= CloneFolders.TABS; tab++)
        {
            GuiMenuSideButton button = getSideButton(WOLFFSMODNPCS_TAB_BUTTONS + tab);
            if (button != null)
                button.setMessage(Component.literal(CloneFolderControls.tabLabel(wolffsmodnpcsServerTab(), tab)));
        }
    }

    @Unique
    private List<String> wolffsmodnpcsFiltered()
    {
        boolean entities = showingClones == WOLFFSMODNPCS_ENTITIES;
        return CloneFolderControls.filter(wolffsmodnpcsUnfiltered, wolffsmodnpcsServerTab(), entities ? 0 : activeTab, wolffsmodnpcsFilter);
    }

    @Unique
    private boolean wolffsmodnpcsServerTab()
    {
        return showingClones == WOLFFSMODNPCS_SERVER;
    }
}
