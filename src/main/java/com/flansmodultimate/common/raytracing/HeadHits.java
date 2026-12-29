package com.flansmodultimate.common.raytracing;

import com.flansmodultimate.common.item.CustomArmorItem;
import com.flansmodultimate.common.item.SoleProtection;
import com.flansmodultimate.common.species.Species;
import com.flansmodultimate.common.types.SpeciesType;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

/** Armor with {@code HeadHitsAsBody}, such as a droid that fights on without its head: shots at the head of its wearer do no more than shots at the body. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class HeadHits
{
    /**
     * @return the hit zone whose damage modifier a round gets that strikes the entity here. It is no headshot if this is not a head zone. What the
     *         armor resists still follows the zone that was struck.
     */
    public static EnumHitboxType damageZone(EnumHitboxType struck, LivingEntity entity)
    {
        return struck.isHead() && countAsBody(entity) ? EnumHitboxType.BODY : struck;
    }

    private static boolean countAsBody(LivingEntity wearer)
    {
        for (ItemStack worn : wearer.getArmorSlots())
        {
            if (worn.getItem() instanceof CustomArmorItem armor && armor.getConfigType().isHeadHitsAsBody() && SoleProtection.protects(worn, wearer))
                return true;
        }
        return Species.has(wearer, SpeciesType::isHeadHitsAsBody);
    }
}
