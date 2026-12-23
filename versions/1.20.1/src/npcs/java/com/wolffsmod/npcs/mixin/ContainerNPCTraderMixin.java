package com.wolffsmod.npcs.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.wolffsmod.npcs.trade.TraderSales;
import com.wolffsmod.npcs.trade.TraderStock;
import com.wolffsmod.npcs.trade.TraderStockHolder;
import com.wolffsmod.npcs.trade.TraderStockSlot;
import com.wolffsmod.npcs.trade.TraderStockView;
import noppes.npcs.containers.ContainerNPCTrader;
import noppes.npcs.containers.ContainerNpcInterface;
import noppes.npcs.roles.RoleTrader;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;

import java.util.Arrays;

/**
 * Custom NPCs' trade window, as its buyer uses it.
 *
 * <ul>
 * <li>Stock: an offer that is sold out cannot be bought, each sale of a limited offer takes one from the stock, and the
 * window keeps its buyer's copy of the stock and of the time to the next restock up to date.</li>
 * </ul>
 */
@Mixin(value = ContainerNPCTrader.class, remap = false)
@SuppressWarnings({"java:S110", "UnresolvedMixinReference"}) // Uses the target's menu hierarchy.
public abstract class ContainerNPCTraderMixin extends ContainerNpcInterface implements TraderStockView
{
    /** Index of the time to the next restock among the stock the window sends, after the offers. */
    @Unique
    private static final int WOLFFSMODNPCS_RESTOCK = TraderStock.OFFERS;

    @Shadow
    public RoleTrader role;

    /** The buyer's copy of the stock; the server's window reads the trader's. */
    @Unique
    private final int[] wolffsmodnpcsShown = new int[TraderStock.OFFERS + 1];

    protected ContainerNPCTraderMixin(MenuType<?> type, int containerId, Inventory playerInventory)
    {
        super(type, containerId, playerInventory);
    }

    @Override
    public int wolffsmodnpcsLeft(int offer)
    {
        return wolffsmodnpcsShown[offer];
    }

    @Override
    public int wolffsmodnpcsMinutesToRestock()
    {
        return wolffsmodnpcsShown[WOLFFSMODNPCS_RESTOCK];
    }

    @Inject(method = "<init>", at = @At("TAIL"))
    private void wolffsmodnpcsSendStock(int containerId, Inventory playerInventory, int entityId, CallbackInfo callback)
    {
        Arrays.fill(wolffsmodnpcsShown, TraderStock.UNLIMITED);
        boolean server = !playerInventory.player.level().isClientSide;
        for (int index = 0; index <= TraderStock.OFFERS; index++)
            addDataSlot(new TraderStockSlot(wolffsmodnpcsShown, index, server ? this::wolffsmodnpcsServerValue : null));
    }

    @Unique
    private int wolffsmodnpcsServerValue(int index)
    {
        if (index == WOLFFSMODNPCS_RESTOCK)
        {
            // Asked every tick while the window is open, so a stock that comes due while it is fills up at once.
            TraderSales.restock(role);
            return TraderStockHolder.of(role).minutesToRestock(TraderSales.now(role));
        }
        return TraderStockHolder.of(role).left(index);
    }

    // Asked before the first sale and again before each further one of a shift-click.
    @WrapOperation(method = {"clicked", "m_150399_"}, at = @At(value = "INVOKE", target = "Lnoppes/npcs/containers/ContainerNPCTrader;canGivePlayer(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/player/Player;)Z"))
    private boolean wolffsmodnpcsInStock(ContainerNPCTrader container, ItemStack item, Player player, Operation<Boolean> canGive, @Local(ordinal = 0, argsOnly = true) int offer)
    {
        boolean canTake = canGive.call(container, item, player);
        if (!canTake)
            return false;
        // The buyer's window goes by its copy, so that it does not show a sale the server refuses.
        return player.level().isClientSide ? wolffsmodnpcsShown[offer] != 0 : TraderSales.available(role, offer);
    }

    @Inject(method = {"clicked", "m_150399_"}, at = @At(value = "INVOKE", target = "Lnoppes/npcs/NoppesUtilPlayer;consumeItem(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/item/ItemStack;ZZZZ)V", ordinal = 0))
    private void wolffsmodnpcsTakeFromStock(int offer, int button, ClickType type, Player player, CallbackInfo callback)
    {
        if (!player.level().isClientSide)
            TraderSales.sold(role, offer);
        else if (wolffsmodnpcsShown[offer] > 0)
            wolffsmodnpcsShown[offer]--;
    }
}
