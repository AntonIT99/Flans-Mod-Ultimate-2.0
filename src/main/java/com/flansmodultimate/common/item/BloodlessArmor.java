package com.flansmodultimate.common.item;

import com.flansmodultimate.common.species.Species;
import com.flansmodultimate.common.types.SpeciesType;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

/** Armor with {@code Bloodless}, such as a droid: players and NPCs do not bleed while they wear it and it works. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class BloodlessArmor
{
    public static boolean isWornBy(LivingEntity wearer)
    {
        for (ItemStack worn : wearer.getArmorSlots())
        {
            if (worn.getItem() instanceof CustomArmorItem armor && armor.getConfigType().isBloodless() && !armor.isInactive(worn, wearer))
                return true;
        }
        return Species.has(wearer, SpeciesType::isBloodless);
    }
}
