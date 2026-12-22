package com.flansmodultimate.client.input;

import net.minecraft.world.InteractionHand;

import java.util.EnumMap;
import java.util.Map;

/** Remembers the gun in each hand, to tell when one has just been drawn. */
public final class HeldGunTracker<T>
{
    private final Map<InteractionHand, T> heldGuns = new EnumMap<>(InteractionHand.class);
    private int mainHandSlot = -1;

    /** @return whether the gun was drawn since the last call, from another gun, hotbar slot or item or from an empty hand */
    public boolean hold(InteractionHand hand, T gun, int selectedSlot)
    {
        boolean drawn = heldGuns.put(hand, gun) != gun;
        if (hand == InteractionHand.MAIN_HAND)
        {
            drawn |= selectedSlot != mainHandSlot;
            mainHandSlot = selectedSlot;
        }
        return drawn;
    }

    /** The hand holds no gun, so the next one in it is drawn anew, even the same gun in the same slot. */
    public void release(InteractionHand hand)
    {
        heldGuns.remove(hand);
    }
}
