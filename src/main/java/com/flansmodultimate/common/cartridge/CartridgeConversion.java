package com.flansmodultimate.common.cartridge;

import com.flansmodultimate.common.item.CartridgeItem;
import com.flansmodultimate.common.item.ShootableItem;
import com.flansmodultimate.common.types.BulletType;
import com.flansmodultimate.common.types.ShootableType;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

/**
 * How many cartridges an ammunition item is worth. Neither direction may ever create rounds.
 *
 * <p>
 * The round count of a stack belongs to each of its magazines when a gun takes one, but only to the first when a vehicle
 * fires from the stack. The former is never more, so it is the one that counts here.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class CartridgeConversion
{
    /**
     * What unloading takes out of a stack.
     *
     * @param emptied
     *            magazines used up entirely
     * @param partialRounds
     *            rounds taken from the last magazine, which keeps the rest
     */
    public record Unloading(int emptied, int partialRounds)
    {
        public int cartridges(int roundsEach)
        {
            return emptied * roundsEach + partialRounds;
        }
    }

    /** @return the ammunition the stack holds if it can be converted from and to cartridges, else null */
    @Nullable
    public static BulletType convertibleType(ItemStack stack)
    {
        return !stack.isEmpty() && stack.getItem() instanceof ShootableItem item && item.getConfigType() instanceof BulletType type && type.getCartridge() != null ? type : null;
    }

    /** @return the cartridge the stack is, or is filled with, else null */
    @Nullable
    public static EnumCartridge cartridgeOf(ItemStack stack)
    {
        if (stack.getItem() instanceof CartridgeItem item)
            return item.getCartridge();
        BulletType type = convertibleType(stack);
        return type == null ? null : type.getCartridge();
    }

    /** @return the cartridges needed for one full item of this ammunition, a loose round being its own cartridge */
    public static int cartridgesPerItem(ShootableType type)
    {
        return Math.max(1, type.getRoundsPerItem());
    }

    /** @return the rounds left in each item of a stack of this ammunition */
    public static int roundsEach(ItemStack stack, BulletType type)
    {
        int capacity = cartridgesPerItem(type);
        return capacity == 1 ? 1 : Mth.clamp(ShootableItem.getRoundsRemaining(stack), 0, capacity);
    }

    /**
     * Plans the unloading of a stack into limited room. Only a magazine on its own can be left partly unloaded, because
     * the magazines of a stack share one round count.
     */
    public static Unloading planUnloading(int items, int roundsEach, int room, boolean all)
    {
        if (items <= 0 || roundsEach <= 0 || room <= 0)
            return new Unloading(0, 0);
        int emptied = Math.min(all ? items : 1, room / roundsEach);
        boolean lastOne = items - emptied == 1 && (all || emptied == 0);
        return new Unloading(emptied, lastOne ? Math.min(roundsEach, room - emptied * roundsEach) : 0);
    }

    /** @return the rounds that can be added to each item of the stack from this many cartridges */
    public static int planFilling(int items, int roundsEach, int capacity, int cartridges)
    {
        if (items <= 0)
            return 0;
        return Mth.clamp(cartridges / items, 0, Math.max(0, capacity - roundsEach));
    }
}
