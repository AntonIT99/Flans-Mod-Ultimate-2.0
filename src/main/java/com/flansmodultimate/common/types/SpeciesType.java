package com.flansmodultimate.common.types;

import com.flansmodultimate.common.species.BodyState;
import com.flansmodultimate.common.species.SpeciesArmorFit;
import com.flansmodultimate.common.species.SpeciesBody;
import com.flansmodultimate.common.species.SpeciesBodyKeys;
import com.flansmodultimate.common.species.SpeciesProportions;
import com.flansmodultimate.content.IContentProvider;
import com.flansmodultimate.util.ResourceUtils;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.Nullable;

import net.minecraft.resources.ResourceLocation;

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

    /**
     * A skin as the definition names it.
     *
     * @param texture
     *            the sheet of the body
     * @param modelTexture
     *            the sheet of the parts a humanoid body has besides those of a player
     */
    private record Skin(String texture, String modelTexture)
    {}

    /** The sheets of a skin, known on the client only. */
    private record SkinSheets(ResourceLocation texture, ResourceLocation modelTexture)
    {}

    private BodyKind bodyKind = BodyKind.HUMANOID;
    /** Its size and hit boxes, unless a worn armor brings its own. */
    @Getter
    private SpeciesBody body = SpeciesBody.STANDARD;
    /** The skins by name, as commands and classes write it. */
    private final Map<String, Skin> skins = new LinkedHashMap<>();
    private final Map<String, SkinSheets> skinSheets = new LinkedHashMap<>();
    @Getter
    private SpeciesArmorFit armorFit = SpeciesArmorFit.EVERYTHING;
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
        if (bodyKind == BodyKind.FREE && StringUtils.isBlank(modelName))
        {
            logError("A species with 'Body Free' needs a Model; using the body of a player", file);
            bodyKind = BodyKind.HUMANOID;
        }
        for (String[] values : readValuesInLines("Skin", file, 2).orElse(List.of()))
            skins.putIfAbsent(values[0], new Skin(ResourceUtils.sanitize(values[1]), ResourceUtils.sanitize(values[values.length > 2 && isHumanoidBody() ? 2 : 1])));

        // Only the body of a player has parts to change.
        SpeciesProportions proportions = isHumanoidBody() ? SpeciesProportions.read(file) : SpeciesProportions.STANDARD;
        SpeciesBody base = new SpeciesBody(SpeciesBody.PLAYER_HEIGHT, SpeciesBody.PLAYER_EYE_HEIGHT, false, List.of(), proportions);
        body = SpeciesBodyKeys.read(file, "Height", "EyeHeight").applyTo(base);
        armorFit = SpeciesArmorFit.read(file, isFreeBody());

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

    @Override
    protected void readClient(TypeFile file)
    {
        super.readClient(file);
        skins.forEach((skin, sheets) -> skinSheets.put(skin, new SkinSheets(loadTexture(sheets.texture(), this), loadTexture(sheets.modelTexture(), this))));
        // The model is fitted to the size of this texture, which has to be one it is drawn with.
        if (StringUtils.isBlank(textureName) && !skinSheets.isEmpty())
            texture = skinSheets.values().iterator().next().modelTexture();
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

    /** Whether the body is that of a player, with proportions, a skin and parts of its own. */
    public boolean isHumanoidBody()
    {
        return bodyKind == BodyKind.HUMANOID;
    }

    /** Whether the body is a model of any shape, drawn in place of the entity's own. */
    public boolean isFreeBody()
    {
        return bodyKind == BodyKind.FREE;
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

    /** The sheet of a humanoid body, or null when the species has none and keeps the entity's own. Client only. */
    @Nullable
    public ResourceLocation getSkinTexture(String skin)
    {
        SkinSheets sheets = sheets(skin);
        return sheets == null ? null : sheets.texture();
    }

    /** The sheet the species' model is drawn with. Client only. */
    public ResourceLocation getModelTexture(String skin)
    {
        SkinSheets sheets = sheets(skin);
        return sheets == null ? texture : sheets.modelTexture();
    }

    /** Someone who has not picked a skin gets the first one. */
    @Nullable
    private SkinSheets sheets(String skin)
    {
        SkinSheets picked = skinSheets.get(skin);
        return picked != null || skinSheets.isEmpty() ? picked : skinSheets.values().iterator().next();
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
