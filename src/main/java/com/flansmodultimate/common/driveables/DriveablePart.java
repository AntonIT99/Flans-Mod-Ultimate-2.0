package com.flansmodultimate.common.driveables;

import com.flansmodultimate.common.driveables.collision.CollisionBox;
import lombok.AccessLevel;
import lombok.Getter;
import org.jetbrains.annotations.Nullable;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;

/** Mutable, persistable state for one part of a driveable. */
@Getter
public final class DriveablePart
{
    private static final String NBT_HEALTH = "health";
    private static final String NBT_HEALTH_FRACTION = "health_fraction";
    private static final String NBT_FIRE_TICKS = "fire_ticks";
    private static final String NBT_ON_FIRE = "on_fire";
    private static final String NBT_DEAD = "dead";
    private static final String NBT_CREW_FRACTION = "crew_fraction";
    private static final String LEGACY_HEALTH_SUFFIX = "_Health";
    private static final String LEGACY_MAX_HEALTH_SUFFIX = "_MaxHealth";
    private static final String LEGACY_FIRE_SUFFIX = "_Fire";
    private static final int DEFAULT_FIRE_TICKS = 20;
    private static final float MIN_FLOODED_SHARE = 0.01F;

    private final EnumDriveablePart type;
    @Nullable
    private CollisionBox box;
    private float maxHealth;
    private float health;
    private int fireTime;
    private boolean onFire;
    private boolean dead;
    private int repairDelay;
    /** Men this part holds when fully crewed; see {@link ShipCrew}. */
    private int maxCrew;
    /** Men left; fractions of a man are kept, so many weak hits add up. */
    private float crew;
    /** Men lost with the part's whole health, spread over the damage it takes. */
    @Getter(AccessLevel.NONE)
    private float crewLossOverHealth;

    public DriveablePart(EnumDriveablePart type, @Nullable CollisionBox box)
    {
        this.type = type == null ? EnumDriveablePart.CORE : type;
        this.box = box;
        maxHealth = box == null ? 0F : box.getHealth();
        health = maxHealth;
    }

    /**
     * Mans the part.
     *
     * @param maximum
     *            men it holds
     * @param lossOverHealth
     *            men that fall while the part loses all of its health; more than it holds when they die sooner
     */
    public void setCrewComplement(int maximum, float lossOverHealth)
    {
        maxCrew = Math.max(0, maximum);
        crew = maxCrew;
        crewLossOverHealth = Math.max(0F, lossOverHealth);
    }

    /** Debug edits preserve damage fractions and do not destroy removed structural parts. */
    public void updateDebugBox(@Nullable CollisionBox next)
    {
        float fraction = maxHealth > 0F ? health / maxHealth : 1F;
        box = next;
        if (next != null)
        {
            maxHealth = next.getHealth();
            health = maxHealth * fraction;
        }
    }

    /** Takes the box an attachment brings, whole when the part did not exist before, or loses it with the attachment. */
    void mount(@Nullable CollisionBox next)
    {
        if (box != null && next != null)
        {
            updateDebugBox(next);
            return;
        }
        box = next;
        maxHealth = next == null ? 0F : next.getHealth();
        health = maxHealth;
        dead = false;
        repairDelay = 0;
        extinguish();
    }

    public float getPenetrationResistance()
    {
        return box == null ? 0F : box.getPenetrationResistance();
    }

    public boolean isDestroyed()
    {
        return dead || maxHealth > 0F && health <= 0F;
    }

    /** A destroyed part no longer absorbs a blast or shields another part from selection. */
    public boolean canReceiveExplosionDamage()
    {
        return box != null && maxHealth > 0F && !isDestroyed();
    }

    public void tick()
    {
        if (repairDelay > 0)
            --repairDelay;
        if (fireTime > 0)
            --fireTime;
        if (fireTime <= 0)
        {
            fireTime = 0;
            onFire = false;
        }
        else if (onFire)
            wear(1F);
    }

    /** A hit: takes health and crew. */
    public boolean damage(float amount, boolean fireDamage)
    {
        if (amount > 0F && maxHealth > 0F && !dead)
            crew = Math.max(0F, crew - crewLossOverHealth * amount / maxHealth);
        wear(amount);
        if (fireDamage && !dead)
        {
            onFire = true;
            fireTime = Math.max(fireTime, DEFAULT_FIRE_TICKS);
        }
        return isDestroyed();
    }

    /** Takes health without killing the crew, who only fall with the part itself. */
    public void wear(float amount)
    {
        if (amount > 0F && maxHealth > 0F && !dead)
        {
            health = Math.max(0F, health - amount);
            repairDelay = 100;
            dead = health <= 0F;
            if (dead)
                crew = 0F;
        }
    }

    /** Takes buoyancy without holding up the pumps. A trace is left, as the part is not shot away. */
    public boolean flood(float amount)
    {
        float next = Math.min(health, Math.max(maxHealth * MIN_FLOODED_SHARE, health - amount));
        if (amount <= 0F || maxHealth <= 0F || isDestroyed() || next >= health)
            return false;
        health = next;
        return true;
    }

    /** Brings one man back into a part that still stands. */
    public void replaceCrewman()
    {
        if (!isDestroyed())
            crew = Math.min(maxCrew, crew + 1F);
    }

    public void replaceCrew()
    {
        crew = maxCrew;
    }

    public float repair(float amount)
    {
        if (amount <= 0F || maxHealth <= 0F)
            return 0F;
        float previous = health;
        health = Mth.clamp(health + amount, 0F, maxHealth);
        if (health > 0F)
            dead = false;
        return health - previous;
    }

    public void extinguish()
    {
        fireTime = 0;
        onFire = false;
    }

    /** Applies an authoritative server snapshot on the client with defensive bounds. */
    public void applyNetworkState(float health, int fireTicks, boolean onFire, boolean dead)
    {
        this.health = Mth.clamp(health, 0F, maxHealth);
        fireTime = Math.max(0, fireTicks);
        this.onFire = onFire && fireTime > 0 && this.health > 0F;
        this.dead = dead || maxHealth > 0F && this.health <= 0F;
    }

    public void setSyncedState(float health, int fireTicks, boolean onFire, boolean dead)
    {
        applyNetworkState(health, fireTicks, onFire, dead);
    }

    /** Damage is persisted as this fraction, so changing a part's configured HP never looks like damage. */
    public float getHealthFraction()
    {
        return maxHealth > 0F ? Mth.clamp(health / maxHealth, 0F, 1F) : 1F;
    }

    public static void removeLegacyKeys(CompoundTag tag, EnumDriveablePart part)
    {
        tag.remove(part.getShortName() + LEGACY_HEALTH_SUFFIX);
        tag.remove(part.getShortName() + LEGACY_MAX_HEALTH_SUFFIX);
        tag.remove(part.getShortName() + LEGACY_FIRE_SUFFIX);
    }

    public CompoundTag save(CompoundTag tag)
    {
        tag.putString("part", type.getShortName());
        tag.putFloat(NBT_HEALTH, health);
        tag.putFloat(NBT_HEALTH_FRACTION, getHealthFraction());
        tag.putInt(NBT_FIRE_TICKS, fireTime);
        tag.putBoolean(NBT_ON_FIRE, onFire);
        tag.putBoolean(NBT_DEAD, dead);
        if (maxCrew > 0)
            tag.putFloat(NBT_CREW_FRACTION, crew / maxCrew);
        return tag;
    }

    /** The maximum is mirrored too, so legacy payloads can be rescaled instead of read as raw HP. */
    public void saveLegacy(CompoundTag tag)
    {
        tag.putFloat(type.getShortName() + LEGACY_HEALTH_SUFFIX, health);
        tag.putFloat(type.getShortName() + LEGACY_MAX_HEALTH_SUFFIX, maxHealth);
        tag.putBoolean(type.getShortName() + LEGACY_FIRE_SUFFIX, onFire);
    }

    public void load(CompoundTag tag)
    {
        if (!tag.contains(NBT_HEALTH) && !tag.contains(NBT_HEALTH_FRACTION))
            return;
        fireTime = Math.max(0, tag.getInt(NBT_FIRE_TICKS));
        onFire = tag.getBoolean(NBT_ON_FIRE) && fireTime > 0;
        boolean storedDead = tag.getBoolean(NBT_DEAD);
        health = readSavedHealth(tag, storedDead);
        dead = storedDead || maxHealth > 0F && health <= 0F;
        // Data saved before there were crews has them all aboard.
        crew = tag.contains(NBT_CREW_FRACTION) ? Mth.clamp(tag.getFloat(NBT_CREW_FRACTION), 0F, 1F) * maxCrew : maxCrew;
    }

    private float readSavedHealth(CompoundTag tag, boolean storedDead)
    {
        if (tag.contains(NBT_HEALTH_FRACTION))
            return Mth.clamp(tag.getFloat(NBT_HEALTH_FRACTION), 0F, 1F) * maxHealth;
        // Payloads written before fractions stored raw HP, and zero for a part the driveable
        // had no hitbox for. Only the dead flag tells those apart, so an intact zero means the
        // part has gained a hitbox since and starts whole rather than destroyed.
        float stored = tag.getFloat(NBT_HEALTH);
        return stored <= 0F && !storedDead ? maxHealth : Mth.clamp(stored, 0F, maxHealth);
    }

    public void loadLegacy(CompoundTag tag)
    {
        String healthKey = type.getShortName() + LEGACY_HEALTH_SUFFIX;
        if (!tag.contains(healthKey))
            return;
        onFire = tag.getBoolean(type.getShortName() + LEGACY_FIRE_SUFFIX);
        fireTime = onFire ? DEFAULT_FIRE_TICKS : 0;
        health = readLegacyHealth(tag, healthKey);
        dead = maxHealth > 0F && health <= 0F;
    }

    private float readLegacyHealth(CompoundTag tag, String healthKey)
    {
        String maxHealthKey = type.getShortName() + LEGACY_MAX_HEALTH_SUFFIX;
        if (!tag.contains(maxHealthKey))
            // True pre-2.0 payloads record neither the maximum nor a dead flag, so raw HP is the
            // only reading available and a stored zero stays destroyed.
            return Mth.clamp(tag.getFloat(healthKey), 0F, maxHealth);
        float storedMaxHealth = tag.getFloat(maxHealthKey);
        return storedMaxHealth > 0F ? Mth.clamp(tag.getFloat(healthKey) / storedMaxHealth, 0F, 1F) * maxHealth : maxHealth;
    }
}
