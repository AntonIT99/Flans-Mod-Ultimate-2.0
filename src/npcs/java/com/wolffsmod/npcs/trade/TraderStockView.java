package com.wolffsmod.npcs.trade;

/** Added to Custom NPCs' trade window: the stock its buyer is shown, which the server keeps up to date. */
public interface TraderStockView
{
    /** @return what is left of the offer, or {@link TraderStock#UNLIMITED} */
    int wolffsmodnpcsLeft(int offer);

    /** @return whole minutes until the stock is filled up again, or {@link TraderStock#UNLIMITED} when it never is */
    int wolffsmodnpcsMinutesToRestock();
}
