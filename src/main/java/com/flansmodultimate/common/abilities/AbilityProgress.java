package com.flansmodultimate.common.abilities;

import com.flansmodultimate.common.types.AbilityType;
import lombok.Getter;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.Nullable;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The abilities one player has learned, their levels, the slots they sit in, the points to spend, and the energy. Abilities no
 * loaded pack knows are kept as they are, so that they come back with their pack; everything asked about here leaves them out.
 */
public final class AbilityProgress
{
    public static final int MAX_SLOTS = 8;
    public static final int MAX_LEVEL = 5;
    private static final String NBT_ABILITIES = "abilities";
    private static final String NBT_LEVEL = "level";
    private static final String NBT_CHOSEN = "chosen";
    private static final String NBT_EARNED = "earned";
    private static final String NBT_SLOTS = "slots";
    private static final String NBT_LIGHT = "light";
    private static final String NBT_DARK = "dark";
    private static final String NBT_ENERGY = "energy";

    private final Map<String, Learned> learned = new LinkedHashMap<>();
    /** The short name of the ability in each slot, empty for none. */
    private final String[] slots = new String[MAX_SLOTS];
    @Getter
    private double lightPoints;
    @Getter
    private double darkPoints;
    @Getter
    private AbilityEnergy energy = new AbilityEnergy();

    /** The level an ability was raised to, the level it is used at, and in a round what it earned towards the next one. */
    private record Learned(int level, int chosen, double earned)
    {
        private Learned
        {
            level = Mth.clamp(level, 1, MAX_LEVEL);
            chosen = Mth.clamp(chosen, 1, level);
            earned = Double.isFinite(earned) ? Math.max(0D, earned) : 0D;
        }
    }

    public AbilityProgress()
    {
        Arrays.fill(slots, StringUtils.EMPTY);
    }

    /** @return whether there is nothing here worth keeping */
    public boolean isEmpty()
    {
        return learned.isEmpty() && lightPoints <= 0D && darkPoints <= 0D;
    }

    public boolean knows(AbilityType type)
    {
        return learned.containsKey(type.getShortName());
    }

    /** The learned abilities a loaded pack knows, in the order they were learned. */
    public List<AbilityType> getAbilities()
    {
        if (learned.isEmpty())
            return Collections.emptyList();
        List<AbilityType> result = new ArrayList<>(learned.size());
        for (String name : learned.keySet())
        {
            AbilityType type = AbilityType.get(name);
            if (type != null)
                result.add(type);
        }
        return result;
    }

    /** @return the level the ability was raised to, 0 when it is not learned */
    public int getLevel(AbilityType type)
    {
        Learned entry = learned.get(type.getShortName());
        return entry == null ? 0 : Math.min(entry.level, type.getMaxLevel());
    }

    /** @return the level the ability is used at, 0 when it is not learned */
    public int getChosenLevel(AbilityType type)
    {
        Learned entry = learned.get(type.getShortName());
        return entry == null ? 0 : Math.min(entry.chosen, type.getMaxLevel());
    }

    /**
     * Learns an ability at level 1 and puts it into the first free slot.
     *
     * @return the slot it went into, or -1 when all are taken; nothing changes when it is known already
     */
    public int learn(AbilityType type, int slotCount)
    {
        if (knows(type))
            return slotOf(type);
        learned.put(type.getShortName(), new Learned(1, 1, 0D));
        int slot = freeSlot(slotCount);
        if (slot >= 0)
            slots[slot] = type.getShortName();
        return slot;
    }

    /** Sets the level; an ability used at its highest level stays at the highest. A level below 1 forgets the ability. */
    public void setLevel(AbilityType type, int level)
    {
        String name = type.getShortName();
        if (level < 1)
        {
            learned.remove(name);
            for (int i = 0; i < MAX_SLOTS; i++)
                if (slots[i].equals(name))
                    slots[i] = StringUtils.EMPTY;
            return;
        }
        int limited = Math.min(level, type.getMaxLevel());
        Learned old = learned.get(name);
        learned.put(name, new Learned(limited, old == null || old.chosen >= Math.min(old.level, type.getMaxLevel()) ? limited : old.chosen, 0D));
    }

    /** @return what the ability earned towards its next level, which counts for one granted for a round */
    public double getEarned(AbilityType type)
    {
        Learned entry = learned.get(type.getShortName());
        return entry == null ? 0D : entry.earned;
    }

    /**
     * Counts what an ability granted for a round did, and raises it by itself for every level that is paid for.
     *
     * @return whether it reached a new level
     */
    public boolean earnLevels(AbilityType type, double amount)
    {
        if (!knows(type) || !Double.isFinite(amount) || amount <= 0D)
            return false;
        int before = getLevel(type);
        int level = before;
        double earned = getEarned(type) + amount;
        while (level < type.getMaxLevel() && earned >= type.getRoundUpgradeCost(level))
        {
            earned -= type.getRoundUpgradeCost(level);
            level++;
        }
        if (level > before)
            setLevel(type, level);
        double left = level < type.getMaxLevel() ? earned : 0D;
        learned.computeIfPresent(type.getShortName(), (name, entry) -> new Learned(entry.level, entry.chosen, left));
        return level > before;
    }

    public void setChosenLevel(AbilityType type, int level)
    {
        Learned old = learned.get(type.getShortName());
        if (old != null)
            learned.put(type.getShortName(), new Learned(old.level, Math.min(level, type.getMaxLevel()), old.earned));
    }

    /** @return the ability in the slot, or null for an empty slot, one no loaded pack knows, or a slot beyond the count */
    @Nullable
    public AbilityType getSlot(int slot, int slotCount)
    {
        if (slot < 0 || slot >= Math.min(slotCount, MAX_SLOTS) || slots[slot].isEmpty() || !learned.containsKey(slots[slot]))
            return null;
        return AbilityType.get(slots[slot]);
    }

    /** @return whether at least one slot shows an ability */
    public boolean hasFilledSlot(int slotCount)
    {
        for (int i = 0; i < slotCount; i++)
            if (getSlot(i, slotCount) != null)
                return true;
        return false;
    }

    /** @return the slot the ability sits in, or -1 */
    public int slotOf(AbilityType type)
    {
        for (int i = 0; i < MAX_SLOTS; i++)
            if (slots[i].equals(type.getShortName()))
                return i;
        return -1;
    }

    /** Puts a learned ability into a slot. If it sat in another one, the two slots swap what they hold. */
    public void assign(AbilityType type, int slot, int slotCount)
    {
        if (slot < 0 || slot >= Math.min(slotCount, MAX_SLOTS) || !knows(type))
            return;
        int from = slotOf(type);
        if (from >= 0)
            slots[from] = slots[slot];
        slots[slot] = type.getShortName();
    }

    /** Empties a slot; the ability stays learned. */
    public void clearSlot(int slot)
    {
        if (slot >= 0 && slot < MAX_SLOTS)
            slots[slot] = StringUtils.EMPTY;
    }

    /** Puts the abilities into the slots they sit in there. What sits in none there gets none here, and the rest fills up the free ones. */
    public void arrangeLike(AbilityProgress other)
    {
        for (int i = 0; i < MAX_SLOTS; i++)
            slots[i] = learned.containsKey(other.slots[i]) ? other.slots[i] : StringUtils.EMPTY;
        List<String> placed = Arrays.asList(slots);
        for (String name : learned.keySet())
        {
            int free = placed.indexOf(StringUtils.EMPTY);
            if (free >= 0 && !other.learned.containsKey(name))
                slots[free] = name;
        }
    }

    private int freeSlot(int slotCount)
    {
        int count = Math.min(slotCount, MAX_SLOTS);
        for (int i = 0; i < count; i++)
            if (slots[i].isEmpty())
                return i;
        // Only a slot that looks empty is left: its ability has no pack at the moment and stays learned.
        for (int i = 0; i < count; i++)
            if (getSlot(i, slotCount) == null)
                return i;
        return -1;
    }

    public AbilityAlignment getAlignment()
    {
        int light = 0;
        int dark = 0;
        for (AbilityType type : getAbilities())
        {
            if (type.getSide() == AbilitySide.LIGHT)
                light += getLevel(type);
            else if (type.getSide() == AbilitySide.DARK)
                dark += getLevel(type);
        }
        return new AbilityAlignment(light, dark);
    }

    public double getPoints(AbilitySide side)
    {
        return switch (side)
        {
            case LIGHT -> lightPoints;
            case DARK -> darkPoints;
            case NEUTRAL -> 0D;
        };
    }

    public void addPoints(AbilitySide side, double amount)
    {
        if (!Double.isFinite(amount))
            return;
        if (side == AbilitySide.LIGHT)
            lightPoints = Math.max(0D, lightPoints + amount);
        else if (side == AbilitySide.DARK)
            darkPoints = Math.max(0D, darkPoints + amount);
    }

    /** @return the side whose points count for this one; that is itself, and for the neutral one the side with more points */
    public AbilitySide payingSide(AbilitySide side)
    {
        if (side != AbilitySide.NEUTRAL)
            return side;
        return lightPoints >= darkPoints ? AbilitySide.LIGHT : AbilitySide.DARK;
    }

    /** @return whether the next level exists and the points for it are there; neutral abilities take either kind */
    public boolean canUpgrade(AbilityType type)
    {
        int level = getLevel(type);
        return level > 0 && level < type.getMaxLevel() && spendablePoints(type) >= type.getUpgradeCost(level);
    }

    /** @return the points that can go into the ability */
    public double spendablePoints(AbilityType type)
    {
        return type.getSide() == AbilitySide.NEUTRAL ? lightPoints + darkPoints : getPoints(type.getSide());
    }

    /** Pays for the next level and raises the ability to it. A neutral ability takes from the larger pile first. */
    public void upgrade(AbilityType type)
    {
        if (!canUpgrade(type))
            return;
        int level = getLevel(type);
        double cost = type.getUpgradeCost(level);
        AbilitySide first = payingSide(type.getSide());
        double fromFirst = Math.min(cost, getPoints(first));
        addPoints(first, -fromFirst);
        addPoints(first.opposite(), fromFirst - cost);
        setLevel(type, level + 1);
    }

    /** What a death costs where it does cost something: all levels above the first and the points not spent yet. */
    public void loseLevels()
    {
        learned.replaceAll((name, entry) -> new Learned(1, 1, 0D));
        lightPoints = 0D;
        darkPoints = 0D;
    }

    public void clear()
    {
        learned.clear();
        Arrays.fill(slots, StringUtils.EMPTY);
        lightPoints = 0D;
        darkPoints = 0D;
        energy = new AbilityEnergy();
    }

    public CompoundTag save()
    {
        CompoundTag tag = new CompoundTag();
        CompoundTag abilities = new CompoundTag();
        ListTag order = new ListTag();
        learned.forEach((name, entry) ->
        {
            CompoundTag ability = new CompoundTag();
            ability.putInt(NBT_LEVEL, entry.level);
            ability.putInt(NBT_CHOSEN, entry.chosen);
            if (entry.earned > 0D)
                ability.putDouble(NBT_EARNED, entry.earned);
            abilities.put(name, ability);
            order.add(StringTag.valueOf(name));
        });
        tag.put(NBT_ABILITIES, abilities);
        tag.put("order", order);
        ListTag slotTag = new ListTag();
        for (String slot : slots)
            slotTag.add(StringTag.valueOf(slot));
        tag.put(NBT_SLOTS, slotTag);
        tag.putDouble(NBT_LIGHT, lightPoints);
        tag.putDouble(NBT_DARK, darkPoints);
        tag.put(NBT_ENERGY, energy.save());
        return tag;
    }

    public static AbilityProgress load(CompoundTag tag)
    {
        AbilityProgress result = new AbilityProgress();
        CompoundTag abilities = tag.getCompound(NBT_ABILITIES);
        ListTag order = tag.getList("order", Tag.TAG_STRING);
        for (int i = 0; i < order.size(); i++)
        {
            String name = order.getString(i);
            CompoundTag ability = abilities.getCompound(name);
            if (!name.isEmpty() && !ability.isEmpty())
                result.learned.put(name, new Learned(ability.getInt(NBT_LEVEL), ability.getInt(NBT_CHOSEN), ability.getDouble(NBT_EARNED)));
        }
        ListTag slotTag = tag.getList(NBT_SLOTS, Tag.TAG_STRING);
        for (int i = 0; i < Math.min(MAX_SLOTS, slotTag.size()); i++)
            result.slots[i] = slotTag.getString(i);
        result.addPoints(AbilitySide.LIGHT, tag.getDouble(NBT_LIGHT));
        result.addPoints(AbilitySide.DARK, tag.getDouble(NBT_DARK));
        result.energy = AbilityEnergy.load(tag.getCompound(NBT_ENERGY));
        return result;
    }
}
