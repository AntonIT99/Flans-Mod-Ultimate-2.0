package com.wolffsmod.npcs.trade;

import noppes.npcs.roles.RoleTrader;

/** Added to Custom NPCs' trader role: the stock of its offers. */
public interface TraderStockHolder
{
    TraderStock wolffsmodnpcsStock();

    static TraderStock of(RoleTrader trader)
    {
        return ((TraderStockHolder) trader).wolffsmodnpcsStock();
    }
}
