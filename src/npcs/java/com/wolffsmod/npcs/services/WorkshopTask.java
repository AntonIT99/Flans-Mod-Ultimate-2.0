package com.wolffsmod.npcs.services;

import java.util.Locale;

/** What a workshop does to a vehicle, in the order of its three offers. */
public enum WorkshopTask
{
    REPAIR, REFUEL, REARM;

    public String key()
    {
        return "wolffsmodnpcs.service.workshop." + name().toLowerCase(Locale.ROOT);
    }

    /**
     * @param full
     *            the price of the whole work
     * @param missing
     *            the share there is to do, from 0 to 1
     * @return the price of that share, rounded up so that no paid work is ever free
     */
    static int price(int full, double missing)
    {
        return full <= 0 || missing <= 0D ? 0 : (int) Math.ceil(full * Math.min(1D, missing) - 1.0E-6D);
    }
}
