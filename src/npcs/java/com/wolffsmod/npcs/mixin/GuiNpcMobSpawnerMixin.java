package com.wolffsmod.npcs.mixin;

import com.wolffsmod.npcs.client.CloneEditing;
import com.wolffsmod.npcs.model.FlanModelEntityType;
import com.wolffsmod.npcs.platform.NpcPlatform;
import noppes.npcs.client.EntityUtil;
import noppes.npcs.client.gui.GuiNpcMobSpawner;
import noppes.npcs.client.gui.util.GuiNPCInterface;
import noppes.npcs.shared.client.gui.components.GuiButtonNop;
import noppes.npcs.shared.client.gui.components.GuiCustomScrollNop;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;

import java.util.HashMap;

/**
 * The cloner's screen.
 *
 * <ul>
 * <li>Hides generated Flan NPC model types from the Entities tab.</li>
 * <li>Adds a button that opens the NPC editor on the selected clone without spawning it. CNPC-plus-Fix fills the column of
 * buttons with its own, one that edits a copy of the clone included; the button then sits below the tabs.</li>
 * </ul>
 */
@Mixin(value = GuiNpcMobSpawner.class, remap = false)
public abstract class GuiNpcMobSpawnerMixin extends GuiNPCInterface
{
    /** Free among Custom NPCs' ids, of which those above 20 are the clone tabs. */
    @Unique
    private static final int WOLFFSMODNPCS_EDIT = 7;
    /** What {@code showingClones} holds on the Entities tab and on the tab of the server's clones. */
    @Unique
    private static final int WOLFFSMODNPCS_ENTITIES = 1;
    @Unique
    private static final int WOLFFSMODNPCS_SERVER = 2;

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
}
