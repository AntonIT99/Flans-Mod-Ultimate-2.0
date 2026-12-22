package com.wolffsmod.npcs.trade;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import noppes.npcs.roles.RoleTrader;

import net.minecraft.server.MinecraftServer;

/** A trader's sales against its stock. Server side. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class TraderSales
{
    /** @return the game time stock is counted in, the same in every dimension */
    public static long now(RoleTrader trader)
    {
        MinecraftServer server = trader.npc.getServer();
        return server == null ? trader.npc.level().getGameTime() : server.overworld().getGameTime();
    }

    /** Fills the stock up when it is due, and saves the market of a trader that has one so that its other traders see it. */
    public static void restock(RoleTrader trader)
    {
        if (TraderStockHolder.of(trader).restock(now(trader)))
            saveMarket(trader);
    }

    /** @return whether the offer can be sold once more, after a restock that is due */
    public static boolean available(RoleTrader trader, int offer)
    {
        restock(trader);
        return TraderStockHolder.of(trader).available(offer);
    }

    /** Takes one sale of a limited offer from the stock. */
    public static void sold(RoleTrader trader, int offer)
    {
        TraderStock stock = TraderStockHolder.of(trader);
        if (stock.limit(offer) == 0)
            return;
        stock.take(offer);
        saveMarket(trader);
    }

    private static void saveMarket(RoleTrader trader)
    {
        // A market is reloaded from its file whenever one of its traders is talked to.
        if (!trader.marketName.isEmpty())
            RoleTrader.save(trader, trader.marketName);
    }
}
