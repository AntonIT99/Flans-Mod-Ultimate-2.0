package com.wolffsmod.npcs.mixin;

import com.wolffsmod.npcs.client.SkinOverlaysMenu;
import com.wolffsmod.npcs.model.SkinOverlays;
import com.wolffsmod.npcs.names.ContentNameBinding;
import com.wolffsmod.npcs.names.NpcDisplayNames;
import noppes.npcs.client.gui.mainmenu.GuiNpcDisplay;
import noppes.npcs.client.gui.util.GuiNPCInterface2;
import noppes.npcs.entity.EntityNPCInterface;
import noppes.npcs.shared.client.gui.components.GuiButtonNop;
import noppes.npcs.shared.client.gui.components.GuiTextFieldNop;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;

/**
 * Custom NPCs' Display page.
 *
 * <ul>
 * <li>Names: the Name and Title fields show the translated team or class name of a bound name, and an untouched translation
 * is saved back as the bound literal so the binding survives the edit.</li>
 * <li>Skin overlays: a button beside the Overlay field opens the NPC's overlay layers.</li>
 * </ul>
 */
// The mixin extends the target's superclass to reach its text fields, so it inherits Custom NPCs' screen hierarchy.
@SuppressWarnings({"java:S110", "AddedMixinMembersNamePattern", "UnresolvedMixinReference"})
@Mixin(value = GuiNpcDisplay.class, remap = false)
public abstract class GuiNpcDisplayMixin extends GuiNPCInterface2
{
    @Unique
    private static final int WOLFFSMODNPCS_NAME_FIELD = 0;
    @Unique
    private static final int WOLFFSMODNPCS_TITLE_FIELD = 11;
    @Unique
    private static final int WOLFFSMODNPCS_OVERLAY_FIELD = 9;
    /** Id of the overlay layers button, which the page's own buttons leave free. */
    @Unique
    private static final int WOLFFSMODNPCS_OVERLAYS = 30;

    protected GuiNpcDisplayMixin(EntityNPCInterface npc)
    {
        super(npc);
    }

    @Inject(method = {"init", "m_7856_"}, at = @At("TAIL"))
    private void wolffsmodnpcsShowTranslatedNames(CallbackInfo callback)
    {
        wolffsmodnpcsShowTranslated(WOLFFSMODNPCS_NAME_FIELD);
        wolffsmodnpcsShowTranslated(WOLFFSMODNPCS_TITLE_FIELD);
    }

    @Inject(method = "unFocused", at = @At("HEAD"))
    private void wolffsmodnpcsRestoreBoundLiteral(GuiTextFieldNop textfield, CallbackInfo callback)
    {
        ContentNameBinding binding = wolffsmodnpcsBinding(textfield.id);
        if (binding != null && textfield.getValue().equals(wolffsmodnpcsTranslated(textfield.id)))
            textfield.setValue(binding.literal());
    }

    @Inject(method = "unFocused", at = @At("TAIL"))
    private void wolffsmodnpcsReshowTranslated(GuiTextFieldNop textfield, CallbackInfo callback)
    {
        wolffsmodnpcsShowTranslated(textfield.id);
    }

    // Skin overlays

    @Inject(method = {"init", "m_7856_"}, at = @At("TAIL"))
    private void wolffsmodnpcsAddOverlays(CallbackInfo callback)
    {
        GuiTextFieldNop field = getTextField(WOLFFSMODNPCS_OVERLAY_FIELD);
        if (field == null)
            return;
        // The field gives up room for the button, which sits before the page's Select button, as the Name row's buttons do.
        field.setWidth(176);
        GuiButtonNop button = new GuiButtonNop(this, WOLFFSMODNPCS_OVERLAYS, field.getX() + 179, field.getY(), 22, 20, Character.toString('\u22EE'));
        button.setTooltip(Tooltip.create(Component.translatable("wolffsmodnpcs.overlays.open")));
        addButton(button);
    }

    @Inject(method = "buttonEvent", at = @At("TAIL"))
    private void wolffsmodnpcsOpenOverlays(GuiButtonNop button, CallbackInfo callback)
    {
        if (button.id == WOLFFSMODNPCS_OVERLAYS)
            setSubGui(new SkinOverlaysMenu(SkinOverlays.of(npc.display)));
    }

    @Unique
    private void wolffsmodnpcsShowTranslated(int id)
    {
        GuiTextFieldNop field = getTextField(id);
        if (field != null && wolffsmodnpcsBinding(id) != null)
            field.setValue(wolffsmodnpcsTranslated(id));
    }

    /** The active binding of the Name or Title field; null for other fields or literal text. */
    @Unique
    @Nullable
    private ContentNameBinding wolffsmodnpcsBinding(int id)
    {
        NpcDisplayNames names = NpcDisplayNames.of(npc.display);
        if (id == WOLFFSMODNPCS_NAME_FIELD)
            return names.getName();
        return id == WOLFFSMODNPCS_TITLE_FIELD ? names.getTitle() : null;
    }

    @Unique
    private String wolffsmodnpcsTranslated(int id)
    {
        return (id == WOLFFSMODNPCS_NAME_FIELD ? NpcDisplayNames.name(npc.display) : NpcDisplayNames.title(npc.display)).getString();
    }
}
