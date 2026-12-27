package com.flansmodultimate.common.entity;

import com.flansmodultimate.FlansMod;
import com.flansmodultimate.api.equipment.FlansEquipment;
import com.flansmodultimate.common.eras.EraEnforcement;
import com.flansmodultimate.common.item.BulletItem;
import com.flansmodultimate.common.item.GunItem;
import com.flansmodultimate.common.types.BulletType;
import com.flansmodultimate.common.types.EnumType;
import com.flansmodultimate.common.types.GunType;
import com.flansmodultimate.platform.registry.RegistryEntry;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.Util;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.monster.Pillager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class PillagerGuns
{
    private static final String PENDING_GUN = "flansmodultimate:pillager_gun_pending";

    public static void onSpawn(Pillager pillager, MobSpawnType reason, int chance)
    {
        boolean eligible = switch (reason)
        {
            case NATURAL, CHUNK_GENERATION, STRUCTURE, PATROL -> true;
            case EVENT -> pillager.getCurrentRaid() != null;
            default -> false;
        };
        if (eligible && chance > 0 && pillager.getRandom().nextInt(100) < chance)
            pillager.getPersistentData().putBoolean(PENDING_GUN, true);
    }

    /** Raid buffs can replace the crossbow after spawn finalization. Wait until the pillager joins the level. */
    public static void equipIfPending(Pillager pillager)
    {
        CompoundTag data = pillager.getPersistentData();
        if (!data.getBoolean(PENDING_GUN))
            return;
        data.remove(PENDING_GUN);
        if (!pillager.getMainHandItem().is(Items.CROSSBOW))
            return;

        var guns = FlansMod.getItems(EnumType.GUN).stream().map(RegistryEntry::get).filter(GunItem.class::isInstance).map(GunItem.class::cast)
            .filter(gun -> isSupported(gun.getConfigType()) && gun.getConfigType().isUsableByPlayers() && EraEnforcement.permits(pillager, gun.getConfigType()));
        for (GunItem gun : Util.toShuffledList(guns, pillager.getRandom()))
        {
            ItemStack weapon = new ItemStack(gun);
            if (gun.getConfigType().isPoweredOff(weapon) || !gun.getGunItemHandler().gunCanBeHandled(pillager))
                continue;
            ItemStack magazine = magazineFor(pillager, weapon);
            if (FlansEquipment.loadMagazine(pillager, weapon, magazine))
            {
                pillager.setItemSlot(EquipmentSlot.MAINHAND, weapon);
                return;
            }
        }
    }

    static ItemStack magazineFor(Pillager pillager, ItemStack weapon)
    {
        return FlansEquipment.createDefaultAmmunitionChoices(weapon).stream()
            .filter(stack -> stack.getItem() instanceof BulletItem bullet && isNonExplosive(bullet.getConfigType()))
            .filter(stack -> FlansEquipment.acceptsAmmunition(weapon, stack) && EraEnforcement.permits(pillager, stack))
            .findFirst().orElse(ItemStack.EMPTY);
    }

    private static boolean isNonExplosive(BulletType bullet)
    {
        return bullet.getExplosiveMass() <= 0F && bullet.getExplosionRadius() <= 0F;
    }

    public static boolean isHoldingGun(Pillager pillager)
    {
        return pillager.getMainHandItem().getItem() instanceof GunItem gun && isSupported(gun.getConfigType());
    }

    static boolean isSupported(GunType gun)
    {
        return gun.hasAmmoTypes() && !gun.isDeployable() && !gun.isShield() && !gun.isThrowable() && !gun.isDrawn();
    }
}
