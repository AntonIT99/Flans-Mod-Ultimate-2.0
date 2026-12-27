package com.flansmodultimate.common;

import com.flansmodultimate.FlansMod;
import com.flansmodultimate.common.item.CustomArmorItem;
import com.flansmodultimate.common.types.EnumType;
import com.flansmodultimate.common.types.Team;
import com.flansmodultimate.config.CommonConfigSnapshot;
import com.flansmodultimate.config.ModCommonConfig;
import com.flansmodultimate.platform.entity.EntityPlatform;
import com.flansmodultimate.platform.registry.RegistryEntry;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;

import java.util.*;
import java.util.concurrent.atomic.AtomicReference;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class AmbientMobArmor
{
    private static final List<EquipmentSlot> ARMOR_SLOTS = List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET);

    private static final String NBT_PENDING = "flansmodultimate:ambient_armor_pending";
    private static final String NBT_ARMOR_SLOTS = "flansmodultimate:ambient_armor_slots";

    private static final AtomicReference<EquipmentPool> equipmentPool = new AtomicReference<>();

    public static void equip(Mob mob)
    {
        EquipmentPool pool = getEquipmentPool();
        if (pool.armorPieces().isEmpty() && pool.teamOutfits().isEmpty())
            return;

        RandomSource random = mob.getRandom();
        boolean equipPiece = pool.teamOutfits().isEmpty() || (!pool.armorPieces().isEmpty() && random.nextBoolean());
        if (equipPiece)
        {
            ItemStack armor = pool.armorPieces().get(random.nextInt(pool.armorPieces().size()));
            setArmor(mob, EntityPlatform.equipmentSlotFor(mob, armor), armor);
            return;
        }

        Map<EquipmentSlot, ItemStack> outfit = pool.teamOutfits().get(random.nextInt(pool.teamOutfits().size()));
        outfit.forEach((slot, armor) -> setArmor(mob, slot, armor));
    }

    private static void setArmor(Mob mob, EquipmentSlot slot, ItemStack armor)
    {
        mob.setItemSlot(slot, armor.copy());
        // Vanilla never drops this armor; dropArmor rolls ambientMobArmorDropRate instead
        mob.setDropChance(slot, 0.0F);
        CompoundTag data = mob.getPersistentData();
        data.putByte(NBT_ARMOR_SLOTS, (byte) ((data.getByte(NBT_ARMOR_SLOTS) & 0xFF) | 1 << slot.getIndex()));
    }

    /** Marks a mob to receive ambient armor once it joins the level; survives chunk-generation serialization. */
    public static void markPending(Mob mob)
    {
        mob.getPersistentData().putBoolean(NBT_PENDING, true);
    }

    /** Equips a mob previously marked by {@link #markPending}. */
    public static void equipIfPending(Mob mob)
    {
        CompoundTag data = mob.getPersistentData();
        if (!data.getBoolean(NBT_PENDING))
            return;
        data.remove(NBT_PENDING);
        equip(mob);
    }

    /** Adds the ambient armor still worn by a dying mob to its drops, each piece rolling ambientMobArmorDropRate. */
    public static void dropArmor(Mob mob, Collection<ItemEntity> drops)
    {
        int slots = mob.getPersistentData().getByte(NBT_ARMOR_SLOTS);
        CommonConfigSnapshot config = ModCommonConfig.get();
        int dropRate = config.ambientMobArmorDropRate();
        int minDurability = Math.min(config.ambientMobArmorDropDurabilityMin(), config.ambientMobArmorDropDurabilityMax());
        int maxDurability = Math.max(config.ambientMobArmorDropDurabilityMin(), config.ambientMobArmorDropDurabilityMax());
        if (slots == 0 || dropRate <= 0)
            return;

        for (EquipmentSlot slot : ARMOR_SLOTS)
        {
            ItemStack armor = mob.getItemBySlot(slot);
            if ((slots & 1 << slot.getIndex()) == 0 || armor.isEmpty() || mob.getRandom().nextInt(100) >= dropRate)
                continue;
            ItemEntity drop = new ItemEntity(mob.level(), mob.getX(), mob.getY(), mob.getZ(), wear(armor.copy(), minDurability, maxDurability, mob.getRandom()));
            drop.setDefaultPickUpDelay();
            drops.add(drop);
        }
    }

    /** Leaves a breakable dropped piece with a random share of its durability between the percentages; at least one point always remains. */
    private static ItemStack wear(ItemStack armor, int minPercent, int maxPercent, RandomSource random)
    {
        if (!armor.isDamageableItem() || minPercent >= 100)
            return armor;
        int max = armor.getMaxDamage();
        int remaining = Math.max(1, Math.round(max * (minPercent + random.nextInt(maxPercent - minPercent + 1)) / 100F));
        armor.setDamageValue(Math.max(armor.getDamageValue(), max - remaining));
        return armor;
    }

    private static EquipmentPool getEquipmentPool()
    {
        EquipmentPool result = equipmentPool.get();
        if (result == null)
        {
            synchronized (AmbientMobArmor.class)
            {
                result = equipmentPool.get();
                if (result == null)
                {
                    result = buildEquipmentPool();
                    equipmentPool.set(result);
                }
            }
        }
        return result;
    }

    private static EquipmentPool buildEquipmentPool()
    {
        List<ItemStack> armorPieces = FlansMod.getItems(EnumType.ARMOR).stream().map(RegistryEntry::get).filter(CustomArmorItem.class::isInstance).map(CustomArmorItem.class::cast)
            .flatMap(item -> item.getConfigType().getPaintjobs().values().stream().map(paintjob -> paintjob.isDefault() ? new ItemStack(item) : item.makePaintjobStack(paintjob))).toList();

        List<Map<EquipmentSlot, ItemStack>> teamOutfits = new ArrayList<>();
        for (Team team : Team.references().map(Team::getTeam).filter(Objects::nonNull).toList())
        {
            Map<EquipmentSlot, ItemStack> outfit = new EnumMap<>(EquipmentSlot.class);
            for (EquipmentSlot slot : ARMOR_SLOTS)
            {
                ItemStack armor = team.getArmour(slot);
                if (!armor.isEmpty())
                    outfit.put(slot, armor.copy());
            }
            if (!outfit.isEmpty())
                teamOutfits.add(Map.copyOf(outfit));
        }
        return new EquipmentPool(List.copyOf(armorPieces), List.copyOf(teamOutfits));
    }

    private record EquipmentPool(List<ItemStack> armorPieces, List<Map<EquipmentSlot, ItemStack>> teamOutfits)
    {}
}
