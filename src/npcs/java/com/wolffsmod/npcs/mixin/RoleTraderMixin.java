package com.wolffsmod.npcs.mixin;

import com.wolffsmod.npcs.trade.TraderSales;
import com.wolffsmod.npcs.trade.TraderStock;
import com.wolffsmod.npcs.trade.TraderStockHolder;
import noppes.npcs.roles.RoleTrader;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;

/**
 * Custom NPCs' trader role.
 *
 * <ul>
 * <li>Stock: keeps the stock of its offers with the rest of the trader, in its market's file too, and fills it up when it is
 * due before a trade window opens.</li>
 * </ul>
 */
@Mixin(value = RoleTrader.class, remap = false)
@SuppressWarnings("DataFlowIssue") // Mixin merges this class into the target, so the self-cast is valid.
public abstract class RoleTraderMixin implements TraderStockHolder
{
    @Unique
    private static final String WOLFFSMODNPCS_STOCK = "WolffsModStock";

    @Unique
    private final TraderStock wolffsmodnpcsStock = new TraderStock();

    @Override
    public TraderStock wolffsmodnpcsStock()
    {
        return wolffsmodnpcsStock;
    }

    @Inject(method = "writeNBT", at = @At("RETURN"))
    private void wolffsmodnpcsSaveStock(CompoundTag tag, CallbackInfoReturnable<CompoundTag> callback)
    {
        callback.getReturnValue().remove(WOLFFSMODNPCS_STOCK);
        if (wolffsmodnpcsStock.limited() || wolffsmodnpcsStock.getRestockMinutes() > 0)
            callback.getReturnValue().put(WOLFFSMODNPCS_STOCK, wolffsmodnpcsStock.save());
    }

    @Inject(method = "readNBT", at = @At("TAIL"))
    private void wolffsmodnpcsLoadStock(CompoundTag tag, CallbackInfo callback)
    {
        wolffsmodnpcsStock.load(tag.getCompound(WOLFFSMODNPCS_STOCK));
    }

    // After the market is loaded from its file, before the trade window opens.
    @Inject(method = "interact", at = @At(value = "INVOKE", target = "Lnoppes/npcs/NoppesUtilServer;sendOpenGui(Lnet/minecraft/world/entity/player/Player;Lnoppes/npcs/constants/EnumGuiType;Lnoppes/npcs/entity/EntityNPCInterface;)V"))
    private void wolffsmodnpcsRestock(Player player, CallbackInfo callback)
    {
        TraderSales.restock((RoleTrader) (Object) this);
    }
}
