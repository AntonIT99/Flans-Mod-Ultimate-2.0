package com.flansmodultimate.common.types;

import com.flansmodultimate.common.abilities.AbilityBehaviour;
import com.flansmodultimate.common.abilities.AbilityProgress;
import com.flansmodultimate.common.abilities.AbilitySide;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.Nullable;

import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

import static com.flansmodultimate.util.TypeReaderUtils.*;

/**
 * An ability a player learns from its item and then uses with a key. {@code Behaviour} selects what it does; the other keys give
 * the numbers, one per level, where the last one also counts for every level above.
 */
@NoArgsConstructor
public class AbilityType extends InfoType
{
    private static final float TICKS_PER_SECOND = 20F;
    private static final float RANGE_LIMIT = 256F;
    private static final float TARGET_LIMIT = 128F;
    private static final float AMOUNT_LIMIT = 10_000F;
    private static final float TIME_LIMIT = 3600F;
    private static final float STRENGTH_LIMIT = 10F;

    @Getter
    protected AbilityBehaviour behaviour = AbilityBehaviour.PUSH;
    @Getter
    protected AbilitySide side = AbilitySide.NEUTRAL;
    /** What the pack calls the side, empty for the name of {@link #side} */
    @Getter
    protected String sideName = StringUtils.EMPTY;
    @Getter
    protected int maxLevel = AbilityProgress.MAX_LEVEL;
    /** Energy of one use, or per second while the ability is held */
    protected float[] energy = {10F};
    /** Seconds */
    protected float[] cooldown = {2F};
    /** Blocks */
    protected float[] range = {8F};
    /** Degrees from the line of sight to the edge of the cone; 180 reaches all around */
    protected float[] angle = {12F};
    protected float[] targets = {1F};
    /** Blocks per tick a target is thrown with */
    protected float[] strength = {0F};
    protected float[] damage = {0F};
    /** Damage per block per tick of speed at which a thrown target hits a wall */
    protected float[] impactDamage = {0F};
    /** Level from which grenades are turned back, 0 for never */
    @Getter
    protected int turnsGrenadesFromLevel;
    /** Level from which every projectile is turned back, 0 for never */
    @Getter
    protected int turnsProjectilesFromLevel;
    /** Points for level 2, 3 and so on */
    protected float[] upgradeCosts = {50F, 150F, 400F, 1000F};
    protected List<String> useSounds = new ArrayList<>();
    @Getter
    protected float soundRange = 48F;

    @Override
    protected void read(TypeFile file)
    {
        // Abilities are not found in chests unless their pack asks for it.
        dungeonChance = 0;
        colour = 0xA8D0FF;
        super.read(file);
        behaviour = readValue("Behaviour", behaviour, AbilityBehaviour.class, file);
        side = readValue("Side", side, AbilitySide.class, file);
        sideName = readValues("SideName", sideName, file);
        maxLevel = Mth.clamp(readValue("MaxLevel", maxLevel, file), 1, AbilityProgress.MAX_LEVEL);
        energy = readLevels(behaviour.isHeld() ? "EnergyPerSecond" : "Energy", energy, 0F, AMOUNT_LIMIT, file);
        cooldown = readLevels("Cooldown", cooldown, 0F, TIME_LIMIT, file);
        range = readLevels("Range", range, 1F, RANGE_LIMIT, file);
        angle = readLevels("Angle", angle, 1F, 180F, file);
        targets = readLevels("Targets", targets, 1F, TARGET_LIMIT, file);
        strength = readLevels("Strength", strength, 0F, STRENGTH_LIMIT, file);
        damage = readLevels("Damage", damage, 0F, AMOUNT_LIMIT, file);
        impactDamage = readLevels("ImpactDamage", impactDamage, 0F, AMOUNT_LIMIT, file);
        turnsGrenadesFromLevel = Math.max(0, readValue("TurnsGrenadesFromLevel", turnsGrenadesFromLevel, file));
        turnsProjectilesFromLevel = Math.max(0, readValue("TurnsProjectilesFromLevel", turnsProjectilesFromLevel, file));
        upgradeCosts = readLevels("UpgradeCosts", upgradeCosts, 0F, 1_000_000F, file);
        useSounds = readSounds("UseSound", file);
        soundRange = Mth.clamp(readValue("SoundRange", soundRange, file), 1F, 1024F);
    }

    /** One number per level, each kept within the limits; a line with something unreadable in it leaves the default. */
    protected static float[] readLevels(String key, float[] defaultValue, float min, float max, TypeFile file)
    {
        float[] values = readFloatValues(key, file, 1).orElse(null);
        if (values == null)
            return defaultValue;
        for (int i = 0; i < values.length; i++)
        {
            if (!Float.isFinite(values[i]) || values[i] < min || values[i] > max)
                logError(key + " needs numbers from " + min + " to " + max + ", not " + values[i], file);
            values[i] = Float.isFinite(values[i]) ? Mth.clamp(values[i], min, max) : min;
        }
        return values;
    }

    /** One sound per level; {@code None} is a level without one. */
    protected static List<String> readSounds(String key, TypeFile file)
    {
        List<String> sounds = new ArrayList<>();
        for (String sound : readValuesToList(key, file))
            sounds.add(registerConfiguredSound(sound, file));
        return sounds;
    }

    protected static float atLevel(float[] values, int level)
    {
        return values[Mth.clamp(level, 1, values.length) - 1];
    }

    @Nullable
    protected static String soundAtLevel(List<String> sounds, int level)
    {
        return sounds.isEmpty() ? null : sounds.get(Mth.clamp(level, 1, sounds.size()) - 1);
    }

    /** Energy of one use, or per second while held, before the alignment and the server's settings change it. */
    public float getEnergy(int level)
    {
        return atLevel(energy, level);
    }

    public int getCooldownTicks(int level)
    {
        return Math.round(atLevel(cooldown, level) * TICKS_PER_SECOND);
    }

    public float getRange(int level)
    {
        return atLevel(range, level);
    }

    public float getAngle(int level)
    {
        return atLevel(angle, level);
    }

    public int getTargets(int level)
    {
        return Math.round(atLevel(targets, level));
    }

    public float getStrength(int level)
    {
        return atLevel(strength, level);
    }

    public float getDamage(int level)
    {
        return atLevel(damage, level);
    }

    public float getImpactDamage(int level)
    {
        return atLevel(impactDamage, level);
    }

    /** @return the points an upgrade from this level to the next one costs */
    public int getUpgradeCost(int level)
    {
        return Math.round(atLevel(upgradeCosts, level));
    }

    public boolean turnsGrenades(int level)
    {
        return turnsGrenadesFromLevel > 0 && level >= turnsGrenadesFromLevel || turnsProjectiles(level);
    }

    public boolean turnsProjectiles(int level)
    {
        return turnsProjectilesFromLevel > 0 && level >= turnsProjectilesFromLevel;
    }

    /** @return the sound of a use at this level, null or empty for none */
    @Nullable
    public String getUseSound(int level)
    {
        return soundAtLevel(useSounds, level);
    }

    public Component getSideComponent()
    {
        return StringUtils.isBlank(sideName) ? Component.translatable(side.getTranslationKey()) : Component.literal(sideName);
    }

    /** @return the ability of this unique short name, or null when no loaded pack has it */
    @Nullable
    public static AbilityType get(@Nullable String shortName)
    {
        return shortName != null && InfoType.getInfoType(shortName) instanceof AbilityType type ? type : null;
    }

    public static Optional<AbilityType> find(@Nullable String shortName)
    {
        return Optional.ofNullable(get(shortName));
    }

    /** All abilities of the loaded packs, by short name. */
    public static List<AbilityType> all()
    {
        return InfoType.getInfoTypes().values().stream().filter(AbilityType.class::isInstance).map(AbilityType.class::cast).distinct()
            .sorted(Comparator.comparing(InfoType::getShortName)).toList();
    }
}
