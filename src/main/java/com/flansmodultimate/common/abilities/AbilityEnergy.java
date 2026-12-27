package com.flansmodultimate.common.abilities;

import lombok.Getter;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;

import java.util.Collections;
import java.util.Map;
import java.util.TreeMap;

/**
 * The energy, the cooldowns and the short lock between abilities of one player. The server owns it; the player's client runs a
 * copy ahead between the server's updates.
 */
public final class AbilityEnergy
{
    public static final float MAX_ENERGY = 100F;
    /** Energy a held ability needs to start again after the energy ran out. */
    public static final float RESTART_ENERGY = 20F;
    public static final int LOCK_TICKS = 10;
    public static final int REFILL_DELAY_TICKS = 40;
    private static final float REFILL_PER_TICK = 5F / 20F;
    private static final String NBT_ENERGY = "energy";
    private static final String NBT_REFILL_DELAY = "refillDelay";
    private static final String NBT_EXHAUSTED = "exhausted";
    private static final String NBT_COOLDOWNS = "cooldowns";

    @Getter
    private float energy = MAX_ENERGY;
    @Getter
    private int refillDelay;
    @Getter
    private int lock;
    /** Whether the energy ran out and has not come back far enough for a held ability. */
    @Getter
    private boolean exhausted;
    private final Map<String, Integer> cooldowns = new TreeMap<>();

    /** @return whether anything changed */
    public boolean tick(float refillScale)
    {
        boolean changed = lock > 0 || !cooldowns.isEmpty();
        if (lock > 0)
            lock--;
        if (!cooldowns.isEmpty())
        {
            cooldowns.replaceAll((ability, ticks) -> ticks - 1);
            cooldowns.values().removeIf(ticks -> ticks <= 0);
        }
        if (refillDelay > 0)
        {
            refillDelay--;
            return true;
        }
        if (energy < MAX_ENERGY)
        {
            setEnergy(energy + REFILL_PER_TICK * refillScale);
            return true;
        }
        return changed;
    }

    /** Takes the energy, down to none, and holds back the refill. */
    public void spend(float amount)
    {
        if (amount <= 0F)
            return;
        energy = Math.max(0F, energy - amount);
        refillDelay = REFILL_DELAY_TICKS;
        if (energy <= 0F)
            exhausted = true;
    }

    public void setEnergy(float amount)
    {
        energy = Mth.clamp(amount, 0F, MAX_ENERGY);
        if (energy >= RESTART_ENERGY)
            exhausted = false;
    }

    /** Fills the energy up, as a respawn does. Cooldowns go on. */
    public void refill()
    {
        setEnergy(MAX_ENERGY);
        refillDelay = 0;
        lock = 0;
    }

    public void clearCooldowns()
    {
        cooldowns.clear();
        lock = 0;
    }

    public void lock()
    {
        lock = LOCK_TICKS;
    }

    public void startCooldown(String ability, int ticks)
    {
        if (ticks > 0)
            cooldowns.merge(ability, ticks, Math::max);
    }

    public int cooldown(String ability)
    {
        return cooldowns.getOrDefault(ability, 0);
    }

    public Map<String, Integer> getCooldowns()
    {
        return Collections.unmodifiableMap(cooldowns);
    }

    /** Takes over what another one holds, as the client does with the server's word. */
    public void copyFrom(AbilityEnergy other)
    {
        energy = other.energy;
        refillDelay = other.refillDelay;
        lock = other.lock;
        exhausted = other.exhausted;
        cooldowns.clear();
        cooldowns.putAll(other.cooldowns);
    }

    public CompoundTag save()
    {
        CompoundTag tag = new CompoundTag();
        tag.putFloat(NBT_ENERGY, energy);
        tag.putInt(NBT_REFILL_DELAY, refillDelay);
        tag.putBoolean(NBT_EXHAUSTED, exhausted);
        tag.putInt("lock", lock);
        CompoundTag cooldownTag = new CompoundTag();
        cooldowns.forEach(cooldownTag::putInt);
        tag.put(NBT_COOLDOWNS, cooldownTag);
        return tag;
    }

    public static AbilityEnergy load(CompoundTag tag)
    {
        AbilityEnergy result = new AbilityEnergy();
        if (!tag.contains(NBT_ENERGY))
            return result;
        float energy = tag.getFloat(NBT_ENERGY);
        result.energy = Float.isFinite(energy) ? Mth.clamp(energy, 0F, MAX_ENERGY) : MAX_ENERGY;
        result.refillDelay = Mth.clamp(tag.getInt(NBT_REFILL_DELAY), 0, REFILL_DELAY_TICKS);
        result.lock = Mth.clamp(tag.getInt("lock"), 0, LOCK_TICKS);
        result.exhausted = tag.getBoolean(NBT_EXHAUSTED) && result.energy < RESTART_ENERGY;
        CompoundTag cooldownTag = tag.getCompound(NBT_COOLDOWNS);
        for (String ability : cooldownTag.getAllKeys())
            result.startCooldown(ability, cooldownTag.getInt(ability));
        return result;
    }
}
