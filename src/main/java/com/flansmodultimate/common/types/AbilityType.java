package com.flansmodultimate.common.types;

import com.flansmodultimate.common.abilities.AbilityBehaviour;
import com.flansmodultimate.common.abilities.AbilityLeap;
import com.flansmodultimate.common.abilities.AbilityProgress;
import com.flansmodultimate.common.abilities.AbilityKind;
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
    private static final float SHARE_LIMIT = 0.9F;

    @Getter
    protected AbilityBehaviour behaviour = AbilityBehaviour.PUSH;
    @Getter
    protected AbilityKind kind = AbilityKind.POWER;
    /** Always neutral for a kind without sides */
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
    /** Blocks lightning jumps on from a target to the next one, 0 for not at all */
    protected float[] jumpRange = {0F};
    /** Health given back per second */
    protected float[] heal = {0F};
    /** Blocks around the caster in which allies are healed too, 0 for the caster alone */
    protected float[] allyRange = {0F};
    /** Seconds the ability can be held for at most, 0 for as long as the energy lasts */
    protected float[] holdTime = {0F};
    /** Seconds something it does to others lasts */
    protected float[] duration = {0F};
    /** Blocks a choked target is lifted */
    protected float[] liftHeight = {1F};
    /** Blocks from the caster to the shell of a barrier; {@code Range} is how far it bursts */
    protected float[] radius = {3F};
    /** Hits a barrier takes, where a rifle round counts as one, or those that end one of the images of a projection */
    protected float[] hits = {4F};
    /** Energy taken from somebody who only knows abilities of the other side */
    protected float[] energyLoss = {0F};
    /** Share of the health taken from others that the caster gets, where 1 is all of it */
    protected float[] lifeShare = {0.5F};
    /** How much faster an ability makes somebody, where 0.5 is half as fast again */
    protected float[] speedBonus = {0F};
    /** How much more damage somebody does with it, where 0.5 is half as much again */
    protected float[] damageBonus = {0F};
    /** Share of the damage somebody does not take with it */
    protected float[] resistance = {0F};
    /** Share of the speed and the damage lost by whoever is weak after a rage, or weighed down by a meditation */
    protected float[] weakness = {0.3F};
    /** Seconds the weakness after a rage lasts */
    protected float[] weakTime = {0F};
    /** Level from which a meditation weakens the enemies around, 0 for never */
    @Getter
    protected int weakensFromLevel;
    /** Level from which nothing throws or holds somebody in a rage, 0 for never */
    @Getter
    protected int unstoppableFromLevel;
    /** Level from which a scream breaks off what others hold, 0 for never */
    @Getter
    protected int breaksHeldFromLevel;
    /** Level from which the images of a projection walk along with the caster, and a cloak hides somebody who runs, 0 for never */
    @Getter
    protected int movesFromLevel;
    /** Level from which the images of a projection fight, 0 for never */
    @Getter
    protected int fightsFromLevel;
    /** How much of somebody cloaked others can still make out, where 1 is a clear outline */
    protected float[] shimmer = {0.3F};
    /** Level from which those who were tricked fight for the caster, 0 for never */
    @Getter
    protected int turnsMindsFromLevel;
    /** Seconds the mark of a phase walk stays */
    protected float[] markTime = {30F};
    /** Level from which roots hold the feet of their targets rather than slowing them, 0 for never */
    @Getter
    protected int rootsFromLevel;
    /** Level from which a rescue puts out the fire on its targets, 0 for never */
    @Getter
    protected int quenchesFromLevel;
    /** Level from which a rescue frees its targets from what holds them, 0 for never */
    @Getter
    protected int freesFromLevel;
    /** Level from which a sense lights up the dark for the caster, 0 for never */
    @Getter
    protected int nightSightFromLevel;
    /** Level from which a sense shows who is hidden and which figures are only images, 0 for never */
    @Getter
    protected int seesHiddenFromLevel;
    /** Level from which a sense warns of what flies at the caster and who aims at them, 0 for never */
    @Getter
    protected int warnsFromLevel;
    /** Seconds between two moments at which a sense shows where the enemy players of a round are */
    protected float[] pulseTime = {2F};
    /** Level from which a stasis stops its targets rather than slowing them, 0 for never */
    protected int freezeFromLevel;
    /** Tonnes of the heaviest vehicle a telekinesis lifts, 0 for none */
    protected float[] vehicleMass = {0F};
    /** Energy the caster gets for every hit caught by hand */
    protected float[] energyPerHit = {0F};
    /** Level from which lightning and blasts are caught by hand too, 0 for never */
    @Getter
    protected int lightningFromLevel;
    /**
     * Level from which a choke, a stasis and a telekinesis hurl their targets away in the end, a barrier bursts, a quake throws outwards,
     * and what was caught by hand is thrown back, 0 for never
     */
    @Getter
    protected int throwFromLevel;
    /** Level from which holding the ability ends in a storm, 0 for never */
    @Getter
    protected int stormFromLevel;
    /** Energy of the storm when it breaks loose, besides that of the charge */
    @Getter
    protected float stormEnergy;
    /** Seconds */
    protected float stormCooldown = 60F;
    /** Seconds for which vehicles struck by the storm have no power */
    protected float disableTime;
    /** Level from which grenades are turned back, 0 for never */
    @Getter
    protected int turnsGrenadesFromLevel;
    /** Level from which every projectile is turned back, 0 for never */
    @Getter
    protected int turnsProjectilesFromLevel;
    /** Level from which a leap ends in a blow all around, 0 for never */
    @Getter
    protected int landingFromLevel;
    /** Points for level 2, 3 and so on */
    protected float[] upgradeCosts = {50F, 150F, 400F, 1000F};
    /** Points after which an ability granted for a round reaches level 2, 3 and so on by itself */
    protected float[] roundUpgradeCosts = {15F, 30F, 50F, 80F};
    protected List<String> useSounds = new ArrayList<>();
    protected List<String> endSounds = new ArrayList<>();
    protected List<String> loopSounds = new ArrayList<>();
    @Getter @Nullable
    protected String stormChargeSound;
    @Getter @Nullable
    protected String stormSound;
    /** Bolts of a storm that strike, hits a barrier takes, and those of a thrown blade */
    protected List<String> strikeSounds = new ArrayList<>();
    /** A choke that hurls its targets away, a barrier that bursts, and the end of a stasis */
    protected List<String> throwSounds = new ArrayList<>();
    /** A barrier that breaks */
    protected List<String> breakSounds = new ArrayList<>();
    /** The sound when the mark of a phase walk is set, one per level */
    protected List<String> markSounds = new ArrayList<>();
    /** Colour of the glow around what shines in {@code Colour} */
    @Getter
    protected int glowColour;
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
        kind = readValue("Kind", kind, AbilityKind.class, file);
        side = readValue("Side", side, AbilitySide.class, file);
        sideName = readValues("SideName", sideName, file);
        maxLevel = Mth.clamp(readValue("MaxLevel", maxLevel, file), 1, AbilityProgress.MAX_LEVEL);
        if (!kind.isTrained())
        {
            side = AbilitySide.NEUTRAL;
            sideName = StringUtils.EMPTY;
            maxLevel = 1;
        }
        energy = readLevels(behaviour.isHeld() ? "EnergyPerSecond" : "Energy", energy, 0F, AMOUNT_LIMIT, file);
        cooldown = readLevels("Cooldown", cooldown, 0F, TIME_LIMIT, file);
        range = readLevels("Range", range, 1F, RANGE_LIMIT, file);
        angle = readLevels("Angle", angle, 1F, 180F, file);
        targets = readLevels("Targets", targets, 1F, TARGET_LIMIT, file);
        strength = readLevels("Strength", strength, 0F, STRENGTH_LIMIT, file);
        damage = readLevels("Damage", damage, 0F, AMOUNT_LIMIT, file);
        impactDamage = readLevels("ImpactDamage", impactDamage, 0F, AMOUNT_LIMIT, file);
        jumpRange = readLevels("JumpRange", jumpRange, 0F, RANGE_LIMIT, file);
        heal = readLevels("Heal", heal, 0F, AMOUNT_LIMIT, file);
        allyRange = readLevels("AllyRange", allyRange, 0F, RANGE_LIMIT, file);
        holdTime = readLevels("HoldTime", holdTime, 0F, TIME_LIMIT, file);
        duration = readLevels("Duration", duration, 0F, TIME_LIMIT, file);
        liftHeight = readLevels("LiftHeight", liftHeight, 0F, 16F, file);
        radius = readLevels("Radius", radius, 1F, 32F, file);
        hits = readLevels("Hits", hits, 1F, AMOUNT_LIMIT, file);
        energyLoss = readLevels("EnergyLoss", energyLoss, 0F, AMOUNT_LIMIT, file);
        lifeShare = readLevels("LifeShare", lifeShare, 0F, 10F, file);
        speedBonus = readLevels("SpeedBonus", speedBonus, 0F, STRENGTH_LIMIT, file);
        damageBonus = readLevels("DamageBonus", damageBonus, 0F, STRENGTH_LIMIT, file);
        resistance = readLevels("Resistance", resistance, 0F, SHARE_LIMIT, file);
        weakness = readLevels("Weakness", weakness, 0F, SHARE_LIMIT, file);
        weakTime = readLevels("WeakTime", weakTime, 0F, TIME_LIMIT, file);
        weakensFromLevel = Math.max(0, readValue("WeakensFromLevel", weakensFromLevel, file));
        unstoppableFromLevel = Math.max(0, readValue("UnstoppableFromLevel", unstoppableFromLevel, file));
        breaksHeldFromLevel = Math.max(0, readValue("BreaksHeldFromLevel", breaksHeldFromLevel, file));
        movesFromLevel = Math.max(0, readValue("MovesFromLevel", movesFromLevel, file));
        fightsFromLevel = Math.max(0, readValue("FightsFromLevel", fightsFromLevel, file));
        shimmer = readLevels("Shimmer", shimmer, 0F, 1F, file);
        turnsMindsFromLevel = Math.max(0, readValue("TurnsMindsFromLevel", turnsMindsFromLevel, file));
        markTime = readLevels("MarkTime", markTime, 1F, TIME_LIMIT, file);
        rootsFromLevel = Math.max(0, readValue("RootsFromLevel", rootsFromLevel, file));
        quenchesFromLevel = Math.max(0, readValue("QuenchesFromLevel", quenchesFromLevel, file));
        freesFromLevel = Math.max(0, readValue("FreesFromLevel", freesFromLevel, file));
        nightSightFromLevel = Math.max(0, readValue("NightSightFromLevel", nightSightFromLevel, file));
        seesHiddenFromLevel = Math.max(0, readValue("SeesHiddenFromLevel", seesHiddenFromLevel, file));
        warnsFromLevel = Math.max(0, readValue("WarnsFromLevel", warnsFromLevel, file));
        pulseTime = readLevels("PulseTime", pulseTime, 0.5F, TIME_LIMIT, file);
        freezeFromLevel = Math.max(0, readValue("FreezeFromLevel", freezeFromLevel, file));
        vehicleMass = readLevels("VehicleMass", vehicleMass, 0F, 1_000_000F, file);
        energyPerHit = readLevels("EnergyPerHit", energyPerHit, 0F, AMOUNT_LIMIT, file);
        lightningFromLevel = Math.max(0, readValue("LightningFromLevel", lightningFromLevel, file));
        throwFromLevel = Math.max(0, readValue("ThrowFromLevel", throwFromLevel, file));
        stormFromLevel = Math.max(0, readValue("StormFromLevel", stormFromLevel, file));
        stormEnergy = Mth.clamp(readValue("StormEnergy", stormEnergy, file), 0F, AMOUNT_LIMIT);
        stormCooldown = Mth.clamp(readValue("StormCooldown", stormCooldown, file), 0F, TIME_LIMIT);
        disableTime = Mth.clamp(readValue("DisableTime", disableTime, file), 0F, TIME_LIMIT);
        glowColour = readIntValues("GlowColour", file, 3).map(c -> (c[0] & 0xFF) << 16 | (c[1] & 0xFF) << 8 | c[2] & 0xFF).orElse(colour);
        turnsGrenadesFromLevel = Math.max(0, readValue("TurnsGrenadesFromLevel", turnsGrenadesFromLevel, file));
        turnsProjectilesFromLevel = Math.max(0, readValue("TurnsProjectilesFromLevel", turnsProjectilesFromLevel, file));
        landingFromLevel = Math.max(0, readValue("LandingFromLevel", landingFromLevel, file));
        roundUpgradeCosts = readLevels("RoundUpgradeCosts", roundUpgradeCosts, 1F, 1_000_000F, file);
        upgradeCosts = readLevels("UpgradeCosts", upgradeCosts, 0F, 1_000_000F, file);
        useSounds = readSounds("UseSound", file);
        endSounds = readSounds("EndSound", file);
        loopSounds = readSounds("LoopSound", file);
        stormChargeSound = soundAtLevel(readSounds("StormChargeSound", file), 1);
        stormSound = soundAtLevel(readSounds("StormSound", file), 1);
        strikeSounds = readSounds("StrikeSound", file);
        throwSounds = readSounds("ThrowSound", file);
        breakSounds = readSounds("BreakSound", file);
        markSounds = readSounds("MarkSound", file);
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

    /** @return blocks a leap of this level carries over level ground */
    public double getLeapReach(int level)
    {
        return AbilityLeap.reach(getStrength(level));
    }

    public float getDamage(int level)
    {
        return atLevel(damage, level);
    }

    public float getImpactDamage(int level)
    {
        return atLevel(impactDamage, level);
    }

    public float getJumpRange(int level)
    {
        return atLevel(jumpRange, level);
    }

    /** Health given back per second. */
    public float getHeal(int level)
    {
        return atLevel(heal, level);
    }

    public float getAllyRange(int level)
    {
        return atLevel(allyRange, level);
    }

    /** @return the ticks the ability can be held for at most, 0 for as long as the energy lasts */
    public int getHoldTicks(int level)
    {
        return Math.round(atLevel(holdTime, level) * TICKS_PER_SECOND);
    }

    public int getDurationTicks(int level)
    {
        return Math.round(atLevel(duration, level) * TICKS_PER_SECOND);
    }

    public float getLiftHeight(int level)
    {
        return atLevel(liftHeight, level);
    }

    public float getRadius(int level)
    {
        return atLevel(radius, level);
    }

    /** Hits a barrier takes before it breaks. */
    public float getHits(int level)
    {
        return atLevel(hits, level);
    }

    public float getEnergyLoss(int level)
    {
        return atLevel(energyLoss, level);
    }

    /** The share of the health taken from others that the caster gets. */
    public float getLifeShare(int level)
    {
        return atLevel(lifeShare, level);
    }

    /** How much faster it makes somebody, where 0.5 is half as fast again. */
    public float getSpeedBonus(int level)
    {
        return atLevel(speedBonus, level);
    }

    /** How much more damage somebody does with it, where 0.5 is half as much again. */
    public float getDamageBonus(int level)
    {
        return atLevel(damageBonus, level);
    }

    /** The share of the damage somebody does not take with it. */
    public float getResistance(int level)
    {
        return atLevel(resistance, level);
    }

    /** The share of the speed and the damage that somebody weakened loses. */
    public float getWeakness(int level)
    {
        return atLevel(weakness, level);
    }

    /** Ticks somebody is weak for after their rage. */
    public int getWeakTicks(int level)
    {
        return Math.round(atLevel(weakTime, level) * TICKS_PER_SECOND);
    }

    /** Ticks the mark of a phase walk stays. */
    public int getMarkTicks(int level)
    {
        return Math.round(atLevel(markTime, level) * TICKS_PER_SECOND);
    }

    /** Ticks between two moments at which a sense shows where the enemy players of a round are. */
    public int getPulseTicks(int level)
    {
        return Math.round(atLevel(pulseTime, level) * TICKS_PER_SECOND);
    }

    /** Whether roots of this level hold the feet of their targets. */
    public boolean roots(int level)
    {
        return rootsFromLevel > 0 && level >= rootsFromLevel;
    }

    /** Whether a rescue at this level puts out the fire on its targets. */
    public boolean quenches(int level)
    {
        return quenchesFromLevel > 0 && level >= quenchesFromLevel;
    }

    /** Whether a rescue at this level frees its targets from what holds them. */
    public boolean frees(int level)
    {
        return freesFromLevel > 0 && level >= freesFromLevel;
    }

    /** Whether a sense at this level lights up the dark. */
    public boolean givesNightSight(int level)
    {
        return nightSightFromLevel > 0 && level >= nightSightFromLevel;
    }

    /** Whether a sense at this level shows who is hidden and which figures are only images. */
    public boolean seesHidden(int level)
    {
        return seesHiddenFromLevel > 0 && level >= seesHiddenFromLevel;
    }

    /** Whether a sense at this level warns of what flies at the caster and who aims at them. */
    public boolean warns(int level)
    {
        return warnsFromLevel > 0 && level >= warnsFromLevel;
    }

    /** Whether a meditation at this level weakens the enemies around. */
    public boolean weakens(int level)
    {
        return weakensFromLevel > 0 && level >= weakensFromLevel;
    }

    /** Whether nothing throws or holds somebody in a rage of this level. */
    public boolean isUnstoppable(int level)
    {
        return unstoppableFromLevel > 0 && level >= unstoppableFromLevel;
    }

    /** Whether a scream at this level breaks off what others hold. */
    public boolean breaksHeld(int level)
    {
        return breaksHeldFromLevel > 0 && level >= breaksHeldFromLevel;
    }

    /** Whether images of this level walk along with the caster, and a cloak of it hides somebody who runs. */
    public boolean worksInMotion(int level)
    {
        return movesFromLevel > 0 && level >= movesFromLevel;
    }

    /** Whether the images of this level fight. */
    public boolean imagesFight(int level)
    {
        return fightsFromLevel > 0 && level >= fightsFromLevel;
    }

    /** How much of somebody cloaked others can still make out, from 0 for nothing to 1 for a clear outline. */
    public float getShimmer(int level)
    {
        return atLevel(shimmer, level);
    }

    /** Whether those who were tricked at this level fight for the caster. */
    public boolean turnsMinds(int level)
    {
        return turnsMindsFromLevel > 0 && level >= turnsMindsFromLevel;
    }

    /** Whether a stasis at this level stops its targets altogether. */
    public boolean freezes(int level)
    {
        return freezeFromLevel > 0 && level >= freezeFromLevel;
    }

    /** Kilograms of the heaviest vehicle a telekinesis lifts, 0 for none. */
    public double getVehicleMassKg(int level)
    {
        return atLevel(vehicleMass, level) * 1000D;
    }

    public float getEnergyPerHit(int level)
    {
        return atLevel(energyPerHit, level);
    }

    /** Whether lightning and blasts are caught by hand at this level. */
    public boolean catchesLightning(int level)
    {
        return lightningFromLevel > 0 && level >= lightningFromLevel;
    }

    /** Whether the end of the ability throws others: those it held, or whoever stands around the barrier or in the way of the blast; the shocks of a quake throw outwards. */
    public boolean throwsAtEnd(int level)
    {
        return throwFromLevel > 0 && level >= throwFromLevel;
    }

    public boolean hasStorm(int level)
    {
        return stormFromLevel > 0 && level >= stormFromLevel;
    }

    /** The level whose numbers the held ability has at a level: one that ends in a storm is until then like the level before it. */
    public int getStreamLevel(int level)
    {
        return hasStorm(level) ? Math.max(1, stormFromLevel - 1) : level;
    }

    public int getStormCooldownTicks()
    {
        return Math.round(stormCooldown * TICKS_PER_SECOND);
    }

    /** The name the storm's own cooldown is kept under, beside that of the ability itself. */
    public String getStormCooldownKey()
    {
        return getShortName() + ":storm";
    }

    public int getDisableTicks()
    {
        return Math.round(disableTime * TICKS_PER_SECOND);
    }

    /** @return the points an upgrade from this level to the next one costs */
    public int getUpgradeCost(int level)
    {
        return Math.round(atLevel(upgradeCosts, level));
    }

    /** @return the points an ability granted for a round needs to get from this level to the next one */
    public int getRoundUpgradeCost(int level)
    {
        return Math.round(atLevel(roundUpgradeCosts, level));
    }

    /** Whether a leap or a return to a mark at this level throws back those around the place it ends at. */
    public boolean hasLanding(int level)
    {
        return (behaviour == AbilityBehaviour.LEAP || behaviour == AbilityBehaviour.PHASE_WALK) && landingFromLevel > 0 && level >= landingFromLevel;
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

    /** @return the sound when a held ability or one that strengthens the caster ends, or a thrown blade is caught, null or empty for none */
    @Nullable
    public String getEndSound(int level)
    {
        return soundAtLevel(endSounds, level);
    }

    /** @return the sound that repeats while the ability is held or the blade flies, null or empty for none */
    @Nullable
    public String getLoopSound(int level)
    {
        return soundAtLevel(loopSounds, level);
    }

    /** @return the sound when a choke hurls its targets away, a barrier bursts or a stasis ends, null or empty for none */
    @Nullable
    public String getThrowSound(int level)
    {
        return soundAtLevel(throwSounds, level);
    }

    /** @return the sound of a mark that is set, null or empty for none */
    @Nullable
    public String getMarkSound(int level)
    {
        return soundAtLevel(markSounds, level);
    }

    /** @return the sound of a barrier that breaks, null or empty for none */
    @Nullable
    public String getBreakSound(int level)
    {
        return soundAtLevel(breakSounds, level);
    }

    /** @return one of the sounds of a bolt of the storm, a hit on a barrier, one of a thrown blade or a warning, null or empty for none */
    @Nullable
    public String getStrikeSound(int choice)
    {
        return strikeSounds.isEmpty() ? null : strikeSounds.get(Math.floorMod(choice, strikeSounds.size()));
    }

    /** @return what to show as its origin: the side of a power, else the kind */
    public Component getSideComponent()
    {
        if (!kind.isTrained())
            return Component.translatable(kind.getTranslationKey());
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
