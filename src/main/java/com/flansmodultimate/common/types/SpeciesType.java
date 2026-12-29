package com.flansmodultimate.common.types;

import com.flansmodultimate.common.species.BodyState;
import com.flansmodultimate.common.species.SpeciesBody;
import com.flansmodultimate.common.species.SpeciesBodyKeys;
import com.flansmodultimate.content.IContentProvider;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.flansmodultimate.util.TypeReaderUtils.logError;
import static com.flansmodultimate.util.TypeReaderUtils.readValue;
import static com.flansmodultimate.util.TypeReaderUtils.readValuesInLines;

/**
 * A species players, bots, NPCs and mobs can be, from a content pack's {@code species} folder. Human is built in: it is
 * what every entity without a species is, so it has no definition and packs cannot replace it.
 */
@NoArgsConstructor
public final class SpeciesType extends InfoType
{
    public static final String HUMAN = "human";
    private static final ItemlessTypeRegistry<SpeciesType> SPECIES = new ItemlessTypeRegistry<>("species");
    /** The health a player has, which {@code MaxHealth} is measured against. */
    private static final float PLAYER_HEALTH = 20F;

    /** What the body of a species is made of. */
    private enum BodyKind
    {
        /** The model of a player */
        HUMANOID,
        /** A model of any shape */
        FREE,
        /** A worn armor; the species has no body without it */
        ARMOR
    }

    private BodyKind bodyKind = BodyKind.HUMANOID;
    /** Its size and hit boxes, unless a worn armor brings its own. */
    @Getter
    private SpeciesBody body = SpeciesBody.STANDARD;
    /** Name of each skin, as commands and classes write it, to its texture. */
    private final Map<String, String> skins = new LinkedHashMap<>();
    private float maxHealth = PLAYER_HEALTH;
    @Getter
    private float moveSpeedModifier = 1F;
    @Getter
    private float jumpModifier = 1F;
    @Getter
    private float knockbackModifier;
    @Getter
    private boolean negateFallDamage;
    @Getter
    private boolean bloodless;
    @Getter
    private boolean headHitsAsBody;
    @Getter
    private boolean nightVision;
    @Getter
    private boolean waterBreathing;
    @Getter
    private boolean fireResistance;
    /** The sound of its steps, or empty for that of the ground it walks on. */
    @Getter
    private String stepSound = StringUtils.EMPTY;

    @Override
    public void load(TypeFile file)
    {
        super.load(file);
        if (HUMAN.equalsIgnoreCase(originalShortName))
        {
            logError("The species 'human' is built in and cannot be defined by a pack; ignoring this one", file);
            uniqueShortName = StringUtils.EMPTY;
            return;
        }
        uniqueShortName = SPECIES.register(this);
    }

    @Override
    protected void read(TypeFile file)
    {
        super.read(file);
        bodyKind = readValue("Body", bodyKind, BodyKind.class, file);
        for (String[] values : readValuesInLines("Skin", file, 2).orElse(List.of()))
            skins.putIfAbsent(values[0], values[1]);

        body = SpeciesBodyKeys.read(file, "Height", "EyeHeight").applyTo(SpeciesBody.STANDARD);

        maxHealth = readPositive("MaxHealth", maxHealth, file);
        moveSpeedModifier = readPositive("MoveSpeedModifier", moveSpeedModifier, file);
        jumpModifier = readPositive("JumpModifier", jumpModifier, file);
        knockbackModifier = readValue("KnockbackModifier", knockbackModifier, file);
        negateFallDamage = readValue("NegateFallDamage", negateFallDamage, file);
        bloodless = readValue("Bloodless", bloodless, file);
        headHitsAsBody = readValue("HeadHitsAsBody", headHitsAsBody, file);
        nightVision = readValue("NightVision", nightVision, file);
        waterBreathing = readValue("WaterBreathing", waterBreathing, file);
        fireResistance = readValue("FireResistance", fireResistance, file);
        stepSound = readSound("StepSound", stepSound, file);
    }

    private static float readPositive(String key, float defaultValue, TypeFile file)
    {
        float value = readValue(key, defaultValue, file);
        if (Float.isFinite(value) && value > 0F)
            return value;
        logError(key + " must be a finite value above zero; using " + defaultValue, file);
        return defaultValue;
    }

    /** Whether the body is a worn armor, so that the species cannot be had without one. */
    public boolean isArmorBody()
    {
        return bodyKind == BodyKind.ARMOR;
    }

    /** What the species does to the maximum health of whoever is one, as a factor. */
    public float getHealthModifier()
    {
        return maxHealth / PLAYER_HEALTH;
    }

    public Collection<String> getSkinNames()
    {
        return Collections.unmodifiableSet(skins.keySet());
    }

    /** What someone of this species with this skin is. A skin the species does not have counts as none. */
    public BodyState withSkin(String skin)
    {
        return new BodyState(this, skins.containsKey(skin) ? skin : StringUtils.EMPTY, body, null);
    }

    public static Collection<SpeciesType> values()
    {
        return SPECIES.values();
    }

    @Nullable
    public static SpeciesType find(String id)
    {
        return SPECIES.get(id);
    }

    /** Finds a species as a definition of a pack names it, that pack's own first. */
    @Nullable
    public static SpeciesType find(String id, @Nullable IContentProvider provider)
    {
        return SPECIES.get(id, provider);
    }
}
