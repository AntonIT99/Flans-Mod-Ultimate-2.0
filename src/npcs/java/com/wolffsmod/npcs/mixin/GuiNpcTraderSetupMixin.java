package com.wolffsmod.npcs.mixin;

import com.wolffsmod.npcs.trade.TraderStock;
import com.wolffsmod.npcs.trade.TraderStockHolder;
import noppes.npcs.client.gui.roles.GuiNpcTraderSetup;
import noppes.npcs.roles.RoleTrader;
import noppes.npcs.shared.client.gui.components.GuiLabel;
import noppes.npcs.shared.client.gui.components.GuiTextFieldNop;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.gui.components.AbstractWidget;

/**
 * Custom NPCs' trader setup page.
 *
 * <ul>
 * <li>Stock: a stock field beside each offer, empty for an unlimited one, and the restock interval below the trade
 * switches, which move right to make room for the last column of fields.</li>
 * </ul>
 */
@Mixin(value = GuiNpcTraderSetup.class, remap = false)
@SuppressWarnings({"DataFlowIssue", "UnresolvedMixinReference"}) // Mixin merges this class into the target, so the self-cast is valid.
public abstract class GuiNpcTraderSetupMixin
{
    /** Id of the first offer's stock field; the page's own market field is 0. */
    @Unique
    private static final int WOLFFSMODNPCS_FIRST_FIELD = 10;
    @Unique
    private static final int WOLFFSMODNPCS_RESTOCK_FIELD = WOLFFSMODNPCS_FIRST_FIELD + TraderStock.OFFERS;
    /** Ids of the trade switches and their labels. */
    @Unique
    private static final int WOLFFSMODNPCS_FIRST_SWITCH = 1;
    @Unique
    private static final int WOLFFSMODNPCS_LAST_SWITCH = 4;
    /** How far the trade switches move right. */
    @Unique
    private static final int WOLFFSMODNPCS_SWITCH_SHIFT = 28;

    @Shadow
    private RoleTrader role;

    @Inject(method = {"init", "m_7856_"}, at = @At("TAIL"))
    private void wolffsmodnpcsAddStock(CallbackInfo callback)
    {
        GuiNpcTraderSetup page = (GuiNpcTraderSetup) (Object) this;
        for (int id = WOLFFSMODNPCS_FIRST_SWITCH; id <= WOLFFSMODNPCS_LAST_SWITCH; id++)
        {
            wolffsmodnpcsShift(page.getLabel(id));
            wolffsmodnpcsShift(page.getButton(id));
        }
        TraderStock stock = TraderStockHolder.of(role);
        int left = page.guiLeft;
        int top = page.guiTop;
        for (int offer = 0; offer < TraderStock.OFFERS; offer++)
        {
            // Right of the offer's sold item, as the page draws its slots.
            int x = left + offer % 3 * 94 + 70;
            int y = top + offer / 3 * 22 + 14;
            page.addTextField(wolffsmodnpcsNumber(page, WOLFFSMODNPCS_FIRST_FIELD + offer, x, y, 22, stock.limit(offer), TraderStock.MAX_LIMIT));
        }
        // Above the switches, clear of the last column of fields.
        page.addLabel(new GuiLabel(WOLFFSMODNPCS_FIRST_FIELD, "wolffsmodnpcs.trader.stock", left + 284, top + 9));
        page.addLabel(new GuiLabel(WOLFFSMODNPCS_RESTOCK_FIELD, "wolffsmodnpcs.trader.restock", left + 260 + WOLFFSMODNPCS_SWITCH_SHIFT, top + 117));
        page.addTextField(wolffsmodnpcsNumber(page, WOLFFSMODNPCS_RESTOCK_FIELD, left + 382, top + 112, 36, stock.getRestockMinutes(), TraderStock.MAX_RESTOCK_MINUTES));
    }

    @Inject(method = "unFocused", at = @At("HEAD"), cancellable = true)
    private void wolffsmodnpcsSetStock(GuiTextFieldNop field, CallbackInfo callback)
    {
        if (field.id < WOLFFSMODNPCS_FIRST_FIELD)
            return;
        // The page's own handler would take any other field for its market name.
        callback.cancel();
        TraderStock stock = TraderStockHolder.of(role);
        int value = field.getInteger();
        if (field.id == WOLFFSMODNPCS_RESTOCK_FIELD)
            stock.setRestockMinutes(value);
        else
            stock.setLimit(field.id - WOLFFSMODNPCS_FIRST_FIELD, value);
        if (value == 0)
            field.setValue("");
    }

    /** @return a field for a whole number up to the maximum, empty for 0 */
    @Unique
    private static GuiTextFieldNop wolffsmodnpcsNumber(GuiNpcTraderSetup page, int id, int x, int y, int width, int value, int max)
    {
        GuiTextFieldNop field = new GuiTextFieldNop(id, page, x, y, width, 18, value == 0 ? "" : Integer.toString(value));
        field.setMinMaxDefault(0, max, 0);
        return field;
    }

    @Unique
    private static void wolffsmodnpcsShift(AbstractWidget widget)
    {
        if (widget != null)
            widget.setX(widget.getX() + WOLFFSMODNPCS_SWITCH_SHIFT);
    }
}
