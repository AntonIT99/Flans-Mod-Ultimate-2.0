package com.flansmodultimate.common.types;

import com.flansmodultimate.common.species.BodyState;
import com.flansmodultimate.common.species.SkinTexture;
import com.flansmodultimate.common.species.SpeciesArmorFit;
import com.flansmodultimate.common.species.SpeciesBody;
import com.flansmodultimate.common.species.SpeciesBodyKeys;
import com.flansmodultimate.common.species.SpeciesLook;
import com.flansmodultimate.common.species.SpeciesOptions;
import com.flansmodultimate.common.species.SpeciesProportions;
import com.flansmodultimate.config.ModCommonConfig;
import com.flansmodultimate.content.IContentProvider;
import com.flansmodultimate.util.ResourceUtils;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.Nullable;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EquipmentSlot;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;

import static com.flansmodultimate.util.TypeReaderUtils.logError;
import static com.flansmodultimate.util.TypeReaderUtils.readValue;
import static com.flansmodultimate.util.TypeReaderUtils.readValuesInLines;

/**
 * A species players, bots, NPCs and mobs can be, from a content pack's {@code species} folder. Human is built in: it is
 * what every entity without a species is. Packs cannot replace it, but a definition of that name adds the skins and options humans
 * can be made of instead of keeping their own skin.
 */
@NoArgsConstructor
public final class SpeciesType extends InfoType
{
    public static final String HUMAN = "human";
    private static final ItemlessTypeRegistry<SpeciesType> SPECIES = new ItemlessTypeRegistry<>("species");
    private static final AtomicReference<SpeciesType> HUMANS = new AtomicReference<>(createHuman());
    /** How much shorter and taller than others someone with the body of a player can be, in percent. */
    private static final int DEFAULT_SIZE_RANGE = 5;
    private static final int MAX_SIZE_RANGE = 20;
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
    private record SkinSheets(@Nullable ResourceLocation texture, @Nullable ResourceLocation modelTexture)
    {}

    /**
     * How a female body differs from a male one. Its layers are painted over any skin.
     *
     * @param slim
     *            whether it has the narrow arms of the slim player model
     * @param overlay
     *            painted over the clothes as well
     */
    private record FemaleBody(boolean slim, String skinLayer, String modelLayer, String overlay)
    {}

    private BodyKind bodyKind = BodyKind.HUMANOID;
    /** Its size and hit boxes, unless a worn armor brings its own. */
    @Getter
    private SpeciesBody body = SpeciesBody.STANDARD;
    /** The skins by name, as commands and classes write it. */
    private final Map<String, Skin> skins = new LinkedHashMap<>();
    private final Map<String, SkinSheets> skinSheets = new LinkedHashMap<>();
    /** The same for a female body, as far as it has a skin of its own. */
    private final Map<String, Skin> femaleSkins = new LinkedHashMap<>();
    private final Map<String, SkinSheets> femaleSkinSheets = new LinkedHashMap<>();
    @Nullable
    private FemaleBody femaleBody;
    @Nullable
    private SkinSheets femaleSheets;
    @Nullable
    private ResourceLocation femaleOverlay;
    private String femaleModelName = StringUtils.EMPTY;
    /** The class of the model of a female body, or empty when it is that of a male one. Client only. */
    private String femaleModelClassName = StringUtils.EMPTY;
    /** The options as the definition has them. */
    private SpeciesOptions ownOptions = SpeciesOptions.NONE;
    /** The same with those of other species they refer to, which can load later. */
    private final AtomicReference<SpeciesOptions> options = new AtomicReference<>();
    /** How much shorter and taller than others one can be, in percent. */
    @Getter
    private int sizeRange;
    private final Map<Integer, SpeciesBody> sizedBodies = new ConcurrentHashMap<>();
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
    /** Whether it runs out of air under water and in space; a droid does not. */
    @Getter
    private boolean needsAir = true;
    @Getter
    private boolean fireResistance;
    /** The slots whose armor covers the parts the species' model has there. */
    @Getter
    private Set<EquipmentSlot> coveredParts = Set.of();
    /** The sound of its steps, or empty for that of the ground it walks on. */
    @Getter
    private String stepSound = StringUtils.EMPTY;

    @Override
    public void load(TypeFile file)
    {
        super.load(file);
        if (HUMAN.equalsIgnoreCase(originalShortName))
        {
            uniqueShortName = SpeciesType.HUMAN;
            HUMANS.get().addLooksOf(this);
            return;
        }
        uniqueShortName = SPECIES.register(this);
    }

    private static SpeciesType createHuman()
    {
        SpeciesType human = new SpeciesType();
        human.originalShortName = HUMAN;
        human.uniqueShortName = HUMAN;
        human.sizeRange = DEFAULT_SIZE_RANGE;
        human.withSize(DEFAULT_SIZE_RANGE).register();
        return human;
    }

    /** The species of a human who is not simply themselves: with a skin made of the options of a pack, or of another size. */
    @SuppressWarnings("java:S1845") // The constant is the name of this species.
    public static SpeciesType human()
    {
        return HUMANS.get();
    }

    /** Takes over the skins and options of a pack's definition of humans, after those of the packs before it. */
    private void addLooksOf(SpeciesType definition)
    {
        definition.skins.forEach(skins::putIfAbsent);
        definition.skinSheets.forEach(skinSheets::putIfAbsent);
        definition.femaleSkins.forEach(femaleSkins::putIfAbsent);
        definition.femaleSkinSheets.forEach(femaleSkinSheets::putIfAbsent);
        ownOptions = ownOptions.merge(definition.ownOptions);
        options.set(null);
        if (femaleBody == null)
        {
            femaleBody = definition.femaleBody;
            femaleSheets = definition.femaleSheets;
            femaleOverlay = definition.femaleOverlay;
        }
        if (StringUtils.isBlank(modelClassName))
        {
            contentPack = definition.contentPack;
            type = definition.type;
            fileName = definition.fileName;
            modelName = definition.modelName;
            modelClassName = definition.modelClassName;
            femaleModelName = definition.femaleModelName;
            femaleModelClassName = definition.femaleModelClassName;
            modelScale = definition.modelScale;
            coveredParts = definition.coveredParts;
            texture = definition.texture;
            renderOptions = definition.renderOptions;
            disableFrustumCulling = definition.disableFrustumCulling;
        }
        sizeRange = definition.sizeRange;
        sizedBodies.clear();
        withSize(sizeRange).register();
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
        readSkins("Skin", skins, file);

        // Only the body of a player has parts to change.
        SpeciesProportions proportions = isHumanoidBody() ? SpeciesProportions.read(file) : SpeciesProportions.STANDARD;
        SpeciesBody base = new SpeciesBody(SpeciesBody.PLAYER_HEIGHT, SpeciesBody.PLAYER_EYE_HEIGHT, false, List.of(), proportions);
        body = SpeciesBodyKeys.read(file, "Height", "EyeHeight").applyTo(base);
        armorFit = SpeciesArmorFit.read(file, isFreeBody());
        coveredParts = SpeciesArmorFit.readSlots("HidePartsUnder", file);
        ownOptions = isArmorBody() ? SpeciesOptions.NONE : SpeciesOptions.read(file, ResourceUtils::sanitize);
        femaleBody = isArmorBody() ? null : readFemaleBody(file);
        readSkins("FemaleSkin", femaleSkins, file);
        if (femaleSkins.keySet().removeIf(skin -> femaleBody == null || !skins.containsKey(skin)))
            logError("FemaleSkin needs a FemaleBody and a Skin of the same name", file);
        femaleModelName = readValue("FemaleModel", femaleModelName, file);
        if (!femaleModelName.isEmpty() && (femaleBody == null || StringUtils.isBlank(modelName)))
        {
            logError("FemaleModel needs a FemaleBody and a Model", file);
            femaleModelName = StringUtils.EMPTY;
        }
        int usualRange = isHumanoidBody() ? DEFAULT_SIZE_RANGE : 0;
        sizeRange = isArmorBody() ? 0 : Math.max(0, Math.min(MAX_SIZE_RANGE, readValue("SizeRange", usualRange, file)));
        if (sizeRange > 0)
            withSize(sizeRange).register();

        maxHealth = readPositive("MaxHealth", maxHealth, file);
        moveSpeedModifier = readPositive("MoveSpeedModifier", moveSpeedModifier, file);
        jumpModifier = readPositive("JumpModifier", jumpModifier, file);
        knockbackModifier = readValue("KnockbackModifier", knockbackModifier, file);
        negateFallDamage = readValue("NegateFallDamage", negateFallDamage, file);
        bloodless = readValue("Bloodless", bloodless, file);
        headHitsAsBody = readValue("HeadHitsAsBody", headHitsAsBody, file);
        nightVision = readValue("NightVision", nightVision, file);
        waterBreathing = readValue("WaterBreathing", waterBreathing, file);
        needsAir = readValue("NeedsAir", needsAir, file);
        fireResistance = readValue("FireResistance", fireResistance, file);
        stepSound = readSound("StepSound", stepSound, file);
    }

    private void readSkins(String key, Map<String, Skin> read, TypeFile file)
    {
        for (String[] values : readValuesInLines(key, file, 2).orElse(List.of()))
            read.putIfAbsent(values[0], new Skin(ResourceUtils.sanitize(values[1]), ResourceUtils.sanitize(values[values.length > 2 && isHumanoidBody() ? 2 : 1])));
    }

    @Nullable
    private static FemaleBody readFemaleBody(TypeFile file)
    {
        List<String[]> lines = readValuesInLines("FemaleBody", file, 1).orElse(List.of());
        if (lines.isEmpty())
            return null;
        String[] values = lines.get(0);
        return new FemaleBody(values[0].equalsIgnoreCase("Slim"), layer(values, 1), layer(values, 2), layer(values, 3));
    }

    private static String layer(String[] values, int index)
    {
        return values.length <= index || SpeciesLook.NONE.equalsIgnoreCase(values[index]) ? StringUtils.EMPTY : ResourceUtils.sanitize(values[index]);
    }

    @Override
    protected void readClient(TypeFile file)
    {
        super.readClient(file);
        femaleModelClassName = findModelClass(femaleModelName, contentPack);
        skins.forEach((skin, sheets) -> skinSheets.put(skin, findSheets(sheets)));
        femaleSkins.forEach((skin, sheets) -> femaleSkinSheets.put(skin, findSheets(sheets)));
        ownOptions = ownOptions.withTextures(name -> loadTexture(name, this));
        if (femaleBody != null)
        {
            femaleSheets = new SkinSheets(findLayer(femaleBody.skinLayer()), findLayer(femaleBody.modelLayer()));
            femaleOverlay = findLayer(femaleBody.overlay());
        }
        // The model is fitted to the size of this texture, which has to be one it is drawn with.
        if (StringUtils.isBlank(textureName) && !skinSheets.isEmpty())
            texture = skinSheets.values().iterator().next().modelTexture();
    }

    private SkinSheets findSheets(Skin skin)
    {
        return new SkinSheets(loadTexture(skin.texture(), this), loadTexture(skin.modelTexture(), this));
    }

    @Nullable
    private ResourceLocation findLayer(String name)
    {
        return name.isEmpty() ? null : loadTexture(name, this);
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
        return withLook(skin, SpeciesLook.DEFAULT);
    }

    /** What someone of this species with this skin and look is. What the species does not have counts as not chosen. */
    public BodyState withLook(String skin, SpeciesLook look)
    {
        SpeciesLook possible = isUsable(look.texture()) ? look : look.withTexture(StringUtils.EMPTY);
        // A human with a picked skin has that in place of their own one.
        boolean brought = this == human() && !possible.texture().isEmpty();
        String own = skins.containsKey(skin) && !brought ? skin : StringUtils.EMPTY;
        // Nothing of the species is painted on a skin the player brings along.
        SpeciesLook cleaned = clean(this == human() && own.isEmpty() ? possible.withoutPaint(getOptions()::isWorn) : possible);
        return new BodyState(this, own, withSize(cleaned.size()), null, cleaned);
    }

    /** Whether a picked skin fits the body, from a site the server allows. */
    private boolean isUsable(String texture)
    {
        return texture.isEmpty() || isHumanoidBody() && SkinTexture.isAllowed(texture, ModCommonConfig.skinHosts());
    }

    /** The look as far as the species has it. */
    public SpeciesLook clean(SpeciesLook look)
    {
        if (look.isDefault())
            return look;
        SpeciesLook cleaned = getOptions().clean(look, look.female() && hasFemaleBody()).withSize(Math.max(-sizeRange, Math.min(sizeRange, look.size())));
        return isUsable(look.texture()) ? cleaned : cleaned.withTexture(StringUtils.EMPTY);
    }

    /** A look drawn at random, of the usual size. */
    public SpeciesLook randomLook(RandomSource random)
    {
        return randomLook(random, Map.of());
    }

    /**
     * The same with other chances for something of a set, such as implants.
     *
     * @param chances
     *            the chances in percent, by the name of the set
     */
    public SpeciesLook randomLook(RandomSource random, Map<String, Integer> chances)
    {
        return getOptions().random(random.nextBoolean() && hasFemaleBody(), random, chances);
    }

    /** The same for a male or a female body, where the species has both. */
    public SpeciesLook randomLook(boolean female, RandomSource random)
    {
        return getOptions().random(hasFemaleBody() && female, random, Map.of());
    }

    /** The body of someone who is some percent taller than the species usually is. */
    public SpeciesBody withSize(int percent)
    {
        return percent == 0 ? body : sizedBodies.computeIfAbsent(percent, size -> body.resize(1F + size / 100F));
    }

    /** What people of the species can choose about their look. */
    public SpeciesOptions getOptions()
    {
        SpeciesOptions found = options.get();
        if (found == null)
        {
            found = ownOptions.resolve(this::findOptions);
            options.set(found);
        }
        return found;
    }

    @Nullable
    private SpeciesOptions findOptions(String name)
    {
        SpeciesType source = HUMAN.equals(name) ? human() : find(name, contentPack);
        return source == null || source == this ? null : source.ownOptions;
    }

    /** Whether one can be male or female. */
    public boolean hasFemaleBody()
    {
        return femaleBody != null;
    }

    /** Whether a female body has the narrow arms of the slim player model. */
    public boolean isFemaleSlim()
    {
        return femaleBody != null && femaleBody.slim();
    }

    /** The class of the model a male or a female body has, or empty when the species has none. Both use the same places of the sheet. Client only. */
    public String getModelClassName(boolean female)
    {
        return female && !femaleModelClassName.isEmpty() ? femaleModelClassName : getModelClassName();
    }

    /** What is painted over the skin of a female body, or null for nothing. Client only. */
    @Nullable
    public ResourceLocation getFemaleSkinLayer()
    {
        return femaleSheets == null ? null : femaleSheets.texture();
    }

    /** What is painted over the sheet of the species' parts on a female body, or null for nothing. Client only. */
    @Nullable
    public ResourceLocation getFemaleModelLayer()
    {
        return femaleSheets == null ? null : femaleSheets.modelTexture();
    }

    /** What is painted over the clothes of a female body, or null for nothing. Client only. */
    @Nullable
    public ResourceLocation getFemaleOverlay()
    {
        return femaleOverlay;
    }

    /** The sheet of a male or female humanoid body, or null when the species has none and keeps the entity's own. Client only. */
    @Nullable
    public ResourceLocation getSkinTexture(String skin, boolean female)
    {
        SkinSheets sheets = sheets(skin, female);
        return sheets == null ? null : sheets.texture();
    }

    /** The sheet the species' model is drawn with, or null for a human with their own skin. Client only. */
    @Nullable
    public ResourceLocation getModelTexture(String skin, boolean female)
    {
        SkinSheets sheets = sheets(skin, female);
        if (sheets == null)
            return this == human() ? null : texture;
        return sheets.modelTexture();
    }

    /** Someone who has not picked a skin gets the first one. */
    @Nullable
    private SkinSheets sheets(String skin, boolean female)
    {
        // Humans who made nothing of themselves keep their own skin.
        if (skin.isEmpty() && this == human())
            return null;
        String name = skinSheets.containsKey(skin) || skinSheets.isEmpty() ? skin : skinSheets.keySet().iterator().next();
        SkinSheets own = female ? femaleSkinSheets.get(name) : null;
        return own != null ? own : skinSheets.get(name);
    }

    @Override
    public MutableComponent getNameComponent()
    {
        return this == human() ? Component.translatable("gui.flansmodultimate.species.human") : super.getNameComponent();
    }

    /** Whether there is anything to choose from besides being oneself. */
    public static boolean hasChoice()
    {
        return !values().isEmpty() || !human().skins.isEmpty();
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
