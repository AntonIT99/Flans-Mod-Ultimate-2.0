package com.flansmodultimate.common.item;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

/**
 * Armor with {@code ProtectsAlone}, such as a droid that is worn as a single piece: while it works, the other worn pieces give no protection,
 * so that their values do not add up to more than the droid itself has. They keep their look and their bonuses.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class SoleProtection
{
    /** @return whether the worn piece, of any mod, gives no protection because another worn piece protects alone. Pieces with the key count together. */
    public static boolean isOverridden(ItemStack stack, LivingEntity wearer)
    {
        if (protectsAlone(stack))
            return false;
        for (ItemStack worn : wearer.getArmorSlots())
        {
            if (protectsAlone(worn) && !((CustomArmorItem) worn.getItem()).isInactive(worn, wearer))
                return true;
        }
        return false;
    }

    /** @return whether the worn piece protects its wearer at the moment */
    public static boolean protects(ItemStack stack, LivingEntity wearer)
    {
        return stack.getItem() instanceof CustomArmorItem armor && !armor.isInactive(stack, wearer) && !isOverridden(stack, wearer);
    }

    private static boolean protectsAlone(ItemStack stack)
    {
        return stack.getItem() instanceof CustomArmorItem armor && armor.getConfigType().isProtectsAlone();
    }
}
