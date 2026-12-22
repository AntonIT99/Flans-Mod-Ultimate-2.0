package com.wolffsmod.npcs.trade;

import org.jetbrains.annotations.Nullable;

import net.minecraft.world.inventory.DataSlot;

import java.util.function.IntUnaryOperator;

/** One value of the stock a trade window sends its buyer: the server's window reads it from the trader, the buyer's stores it. */
public class TraderStockSlot extends DataSlot
{
    private final int[] shown;
    private final int index;
    @Nullable
    private final IntUnaryOperator server;

    /**
     * @param shown
     *            the buyer's copy of the stock
     * @param server
     *            reads a value by its index from the trader on the server, or null in the buyer's window
     */
    public TraderStockSlot(int[] shown, int index, @Nullable IntUnaryOperator server)
    {
        this.shown = shown;
        this.index = index;
        this.server = server;
    }

    @Override
    public int get()
    {
        return server == null ? shown[index] : server.applyAsInt(index);
    }

    @Override
    public void set(int value)
    {
        shown[index] = value;
    }
}
