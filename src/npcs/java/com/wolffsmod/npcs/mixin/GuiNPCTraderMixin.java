package com.wolffsmod.npcs.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import com.wolffsmod.npcs.trade.TraderStock;
import com.wolffsmod.npcs.trade.TraderStockView;
import noppes.npcs.client.gui.player.GuiNPCTrader;
import noppes.npcs.client.gui.util.GuiContainerNPCInterface;
import noppes.npcs.containers.ContainerNPCTrader;
import noppes.npcs.entity.EntityNPCInterface;
import noppes.npcs.roles.RoleTrader;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/**
 * Custom NPCs' trade window, as its buyer sees it.
 *
 * <ul>
 * <li>Stock: each limited offer shows what is left of it, a sold-out one is dimmed, and the line below the offers, which
 * tells whether the buyer can afford the offer under the cursor, also tells what is left of it and when it is back.</li>
 * </ul>
 */
@Mixin(value = GuiNPCTrader.class, remap = false)
@SuppressWarnings({"java:S110", "UnresolvedMixinReference"}) // Uses the target's screen hierarchy.
public abstract class GuiNPCTraderMixin extends GuiContainerNPCInterface<ContainerNPCTrader>
{
    @Unique
    private static final int WOLFFSMODNPCS_SOLD_OUT_COLOR = 0xDD0000;
    @Unique
    private static final int WOLFFSMODNPCS_LEFT_COLOR = 0xFFFF55;
    @Unique
    private static final int WOLFFSMODNPCS_DIM = 0xA0303030;

    @Shadow
    private RoleTrader role;
    @Shadow
    private ContainerNPCTrader container;

    protected GuiNPCTraderMixin(EntityNPCInterface npc, ContainerNPCTrader container, Inventory inventory, Component title)
    {
        super(npc, container, inventory, title);
    }

    @Inject(method = {"renderLabels", "m_280003_"}, at = @At("TAIL"))
    private void wolffsmodnpcsShowStock(GuiGraphics graphics, int mouseX, int mouseY, CallbackInfo callback)
    {
        TraderStockView stock = (TraderStockView) container;
        PoseStack pose = graphics.pose();
        for (int offer = 0; offer < TraderStock.OFFERS; offer++)
        {
            int left = stock.wolffsmodnpcsLeft(offer);
            if (left == TraderStock.UNLIMITED || role.inventorySold.getItem(offer).isEmpty())
                continue;
            // Where the window draws the offer's sold item.
            int x = offer % 3 * 72 + 53;
            int y = offer / 3 * 21 + 7;
            pose.pushPose();
            pose.translate(0F, 0F, 300F);
            if (left == 0)
                graphics.fillGradient(x, y, x + 16, y + 16, WOLFFSMODNPCS_DIM, WOLFFSMODNPCS_DIM);
            pose.translate(x, y, 0F);
            pose.scale(0.5F, 0.5F, 1F);
            graphics.drawString(font, Integer.toString(left), 0, 0, left == 0 ? WOLFFSMODNPCS_SOLD_OUT_COLOR : WOLFFSMODNPCS_LEFT_COLOR, true);
            pose.popPose();
        }
    }

    @WrapOperation(method = {"renderLabels", "m_280003_"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphics;drawString(Lnet/minecraft/client/gui/Font;Ljava/lang/String;III)I", remap = true))
    @SuppressWarnings("java:S107") // The wrapped call's parameters and the captured mouse position.
    private int wolffsmodnpcsStockLine(GuiGraphics graphics, Font textFont, String text, int x, int y, int color, Operation<Integer> draw, @Local(ordinal = 0, argsOnly = true) int mouseX,
        @Local(ordinal = 1, argsOnly = true) int mouseY)
    {
        int offer = wolffsmodnpcsHoveredOffer(mouseX, mouseY);
        int left = offer < 0 ? TraderStock.UNLIMITED : ((TraderStockView) container).wolffsmodnpcsLeft(offer);
        if (left == TraderStock.UNLIMITED)
            return draw.call(graphics, textFont, text, x, y, color);
        String line;
        if (left > 0)
            line = text + " " + I18n.get("wolffsmodnpcs.trader.left", left);
        else
        {
            int minutes = ((TraderStockView) container).wolffsmodnpcsMinutesToRestock();
            line = minutes == TraderStock.UNLIMITED ? I18n.get("wolffsmodnpcs.trader.sold_out") : I18n.get("wolffsmodnpcs.trader.sold_out_until", Math.max(1, minutes));
            color = WOLFFSMODNPCS_SOLD_OUT_COLOR;
        }
        return draw.call(graphics, textFont, line, (imageWidth - textFont.width(line)) / 2, y, color);
    }

    /** @return the offer whose sold item is under the cursor, or -1 */
    @Unique
    private int wolffsmodnpcsHoveredOffer(int mouseX, int mouseY)
    {
        for (int offer = 0; offer < TraderStock.OFFERS; offer++)
            if (isHovering(offer % 3 * 72 + 53, offer / 3 * 21 + 7, 16, 16, mouseX, mouseY))
                return offer;
        return -1;
    }
}
