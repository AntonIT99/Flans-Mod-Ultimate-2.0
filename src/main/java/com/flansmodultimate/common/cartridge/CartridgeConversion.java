package com.flansmodultimate.common.cartridge;

import com.flansmodultimate.common.item.ShootableItem;
import com.flansmodultimate.common.types.BulletType;
import com.flansmodultimate.common.types.ShootableType;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

/** How many cartridges an ammunition item is worth. Neither direction may ever create rounds. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class CartridgeConversion
{
    /** @return the cartridges needed for one full item of this ammunition, a loose round being its own cartridge */
    public static int cartridgesPerItem(ShootableType type)
    {
        return Math.max(1, type.getRoundsPerItem());
    }

    /** @return the cartridges the whole stack gives when unloaded, zero for ammunition without a cartridge */
    public static int cartridgesIn(ItemStack stack)
    {
        if (stack.isEmpty() || !(stack.getItem() instanceof ShootableItem item) || !(item.getConfigType() instanceof BulletType type) || type.getCartridge() == null)
            return 0;
        int capacity = cartridgesPerItem(type);
        return cartridgesIn(stack.getCount(), capacity == 1 ? 1 : ShootableItem.getRoundsRemaining(stack), capacity);
    }

    /**
     * The round count of a stack belongs to each of its magazines when a gun takes one, but only to the first when a
     * vehicle fires from the stack. The former is never more, so it is the one that counts here.
     */
    static int cartridgesIn(int items, int roundsRemaining, int capacity)
    {
        return Math.max(0, items) * Mth.clamp(roundsRemaining, 0, capacity);
    }
}
