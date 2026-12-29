package com.flansmodultimate.mixin;

import com.flansmodultimate.client.creative.CreativePackButton;
import com.flansmodultimate.client.creative.CreativeTabContents;
import com.flansmodultimate.client.creative.CreativeTabScreen;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.EffectRenderingInventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.CreativeModeTab;

/** Shows the mod's own tabs as {@link CreativeTabContents} arranges them, and adds the {@link CreativePackButton} that chooses a content pack. */
@Mixin(CreativeModeInventoryScreen.class)
public abstract class CreativeModeInventoryScreenMixin extends EffectRenderingInventoryScreen<CreativeModeInventoryScreen.ItemPickerMenu> implements CreativeTabScreen
{
    @Shadow
    private static CreativeModeTab selectedTab;
    @Shadow
    private float scrollOffs;
    @Shadow
    private EditBox searchBox;

    @Unique @Nullable
    private CreativePackButton flansmodultimatePackButton;

    protected CreativeModeInventoryScreenMixin(CreativeModeInventoryScreen.ItemPickerMenu menu, Inventory inventory, Component title)
    {
        super(menu, inventory, title);
    }

    @Shadow
    protected abstract void refreshSearchResults();

    /** The window may have moved, so the button is made anew, with its list closed. */
    @Inject(method = "init", at = @At("HEAD"))
    private void flansmodultimateForgetPackButton(CallbackInfo ci)
    {
        flansmodultimatePackButton = null;
    }

    @Inject(method = "init", at = @At("TAIL"))
    private void flansmodultimateAddPackButton(CallbackInfo ci)
    {
        // Outside creative mode the screen has just opened the normal inventory instead
        if (minecraft != null && minecraft.gameMode != null && minecraft.gameMode.hasInfiniteItems())
            flansmodultimatePackButton = addRenderableWidget(new CreativePackButton(this, leftPos, topPos));
    }

    @Inject(method = "selectTab", at = @At("HEAD"))
    private void flansmodultimateClosePackList(CreativeModeTab tab, CallbackInfo ci)
    {
        if (flansmodultimatePackButton != null)
            flansmodultimatePackButton.close();
    }

    @Inject(method = "selectTab", at = @At("TAIL"))
    private void flansmodultimateFollowTab(CreativeModeTab tab, CallbackInfo ci)
    {
        if (flansmodultimatePackButton != null)
            flansmodultimatePackButton.followTab();
    }

    /** Every tab of the mod has a search box, so all their items pass here, with or without a search. */
    @Inject(method = "refreshSearchResults", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/inventory/CreativeModeInventoryScreen$ItemPickerMenu;scrollTo(F)V"))
    private void flansmodultimateArrangeItems(CallbackInfo ci)
    {
        if (CreativeTabContents.isOwnTab(selectedTab) && (flansmodultimatePackButton == null || !flansmodultimatePackButton.fillList(menu.items)))
            CreativeTabContents.arrange(selectedTab, !searchBox.getValue().isEmpty(), menu.items);
    }

    @Inject(method = "renderLabels", at = @At("TAIL"))
    private void flansmodultimateRenderPackList(GuiGraphics graphics, int mouseX, int mouseY, CallbackInfo ci)
    {
        if (flansmodultimatePackButton != null)
            flansmodultimatePackButton.renderList(graphics, mouseX - leftPos, mouseY - topPos);
    }

    @Override
    public CreativeModeTab flansmodultimateSelectedTab()
    {
        return selectedTab;
    }

    @Override
    public float flansmodultimateScroll()
    {
        return scrollOffs;
    }

    @Override
    public String flansmodultimateSearchText()
    {
        return searchBox.getValue();
    }

    @Override
    public void flansmodultimateResetItems()
    {
        searchBox.setValue("");
        refreshSearchResults();
    }
}
