package com.flansmodultimate.common.types;

import com.flansmodultimate.common.paintjob.Paintjob;
import com.flansmodultimate.common.species.BodyState;
import com.flansmodultimate.common.species.SpeciesBodyKeys;
import com.flansmodultimate.config.ModCommonConfig;
import com.flansmodultimate.util.FileUtils;
import com.flansmodultimate.util.FlansLog;
import com.flansmodultimate.util.ResourceUtils;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.Nullable;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.ArmorItem;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;

import static com.flansmodultimate.util.TypeReaderUtils.logError;
import static com.flansmodultimate.util.TypeReaderUtils.logRecoverable;
import static com.flansmodultimate.util.TypeReaderUtils.readValue;
import static com.flansmodultimate.util.TypeReaderUtils.readValuesInLines;
import static com.flansmodultimate.util.TypeReaderUtils.recoverInteger;

@NoArgsConstructor
public class ArmorType extends PaintableType
{
    @Getter
    protected float reloadMultiplier = 1F;
    /** The species the armor makes its wearer, as the definition names it, or empty for none. */
    private String speciesName = StringUtils.EMPTY;
    private SpeciesBodyKeys bodyKeys = new SpeciesBodyKeys(0F, 0F, null, List.of());
    /** Whether other worn pieces are drawn along with an armor that brings a species. */
    @Getter
    private boolean drawOtherArmor = true;
    /** What the armor makes of its wearer, worked out on first use because species load after armor. Human when its species does not exist. */
    private final AtomicReference<BodyState> bodyState = new AtomicReference<>();
    @Getter
    protected boolean hasPouch;
    @Getter
    protected boolean hasOldGunPouch;
    @Getter
    protected boolean hasBowPouch;
    @Getter
    protected boolean hasGunPouch;
    @Getter
    protected boolean hasHeavyPouch;

    public static final float ARMOR_POINT_FACTOR = 25.0F;
    private static final int EVERY_PAINTJOB = -1;
    /** Penetration resistance of a bare head. Also the default for a helmet that declares no value. */
    public static final float UNARMORED_HELMET_PENETRATION_RESISTANCE = 1.0F;
    /** Penetration resistance of a bare chest. Also the default for a chestplate that declares no value. */
    public static final float UNARMORED_CHESTPLATE_PENETRATION_RESISTANCE = 1.0F;
    /** Penetration resistance of bare legs. Also the default for leggings that declare no value. */
    public static final float UNARMORED_LEGGINGS_PENETRATION_RESISTANCE = 0.65F;
    /** Penetration resistance of bare feet. Also the default for boots that declare no value. */
    public static final float UNARMORED_BOOTS_PENETRATION_RESISTANCE = 0.35F;

    protected String rawArmorItemType = StringUtils.EMPTY;
    @Getter
    protected ArmorItem.Type armorItemType;
    /** The amount of damage to absorb. From 0 to 1. Stacks additively between armour pieces */
    protected double damageReductionDefence;
    protected boolean readDamageReductionDefence;
    /** Value read from Defence / Defense. Default: legacy ratio. Can be forced to vanilla armour points by config. */
    protected double defence;
    protected boolean readDefence;
    /** Value read from OtherDefence / OtherDefense. Always a legacy ratio. */
    protected double otherDefence;
    protected boolean readOtherDefence;
    /** The amount of damage to absorb. From 0 to 1. Stacks additively between armour pieces. For bullet damage specifically. */
    protected double bulletDefence;
    protected boolean readBulletDefence;
    /** Vanilla Minecraft armour points. */
    protected double armorPoints;
    protected boolean readArmorPoints;
    /**
     * How good the armour is at stopping bullets. Same units as bullet penetration.
     * Defaults to the unarmoured resistance of the slot this piece occupies, so that wearing an
     * armour piece that does not declare the property is never worse than wearing nothing.
     */
    @Getter
    protected float penetrationResistance = UNARMORED_HELMET_PENETRATION_RESISTANCE;
    /** Per-zone ratings against a round's body-armour penetration, indexed by {@link ArmorZone#ordinal()}; zero leaves the zone uncovered. */
    protected final float[] zoneArmor = new float[ArmorZone.values().length];
    @Getter
    protected boolean hasZoneArmor;
    @Getter
    protected int durability;
    @Getter
    protected int toughness;
    @Getter
    protected int enchantability;
    @Getter
    protected boolean readEnchantability;
    /** Modifier for move speed */
    @Getter
    protected float moveSpeedModifier = 1F;
    /** Modifier for knockback */
    @Getter
    protected float knockbackModifier = 0.2F;
    /** Modifier for jump (jump boost effect every couple of seconds) */
    @Getter
    protected float jumpModifier = 1F;
    /** If true, then the player gets a night vision buff every couple of seconds */
    @Getter
    protected boolean nightVision;
    /** If true, then the player gets a invisiblity buff every couple of seconds */
    @Getter
    protected boolean invisible;
    /** If true, then smoke effects from grenades will have no effect on players wearing this */
    @Getter
    protected boolean smokeProtection;
    /** If true, the piece is off while its wearer sprints: it is not drawn and gives no protection or bonuses, as the shield of a rolling droideka */
    @Getter
    protected boolean disabledWhileSprinting;
    /** If true, other worn armor gives no protection beside this piece, which stands for a whole body such as that of a droid */
    @Getter
    protected boolean protectsAlone;
    /** If true, shots at the wearer's head count as body hits, as with a droid that fights on without its head */
    @Getter
    protected boolean headHitsAsBody;
    /** If true, the wearer does not bleed, as with a droid: no blood effects, no wounds opened by bullets */
    @Getter
    protected boolean bloodless;
    /** If ture, the player will not receive fall damage */
    @Getter
    protected boolean negateFallDamage;
    /** If true, the player will not receive fire damage */
    @Getter
    protected boolean fireResistance;
    /** If true, the player can breathe underwater */
    @Getter
    protected boolean waterBreathing;
    /** Extra seconds of underwater air; worn pieces add up and slow air loss like Respiration does */
    @Getter
    protected float airSupply;
    /** The wearer breathes normally while the water surface is at most this many blocks above their eyes (0 = off) */
    @Getter
    protected float snorkelDepth;
    /** If true, the player can walk on water */
    @Getter
    protected boolean onWaterWalking;
    /** If true, then the player gets a hunger de-buff every couple of seconds */
    @Getter
    protected boolean hunger;
    /** If true, then the player gets a regeneration buff every couple of seconds */
    @Getter
    protected boolean regeneration;
    /** Map of effects and effect Amplifiers */
    @Getter
    protected List<MobEffectInstance> effects = new ArrayList<>();
    /** The jetpack this piece carries, or null */
    @Getter
    @Nullable
    protected JetpackType jetpack;
    /** The deflector shield the piece raises around its wearer, or null */
    @Getter @Nullable
    protected DeflectorType deflector;
    @Getter
    protected String equipSound = StringUtils.EMPTY;
    /** Name of a textures/skins texture drawn as a cape on the wearer, replacing any cape of their own */
    @Getter
    protected String capeTextureName = StringUtils.EMPTY;
    /** Client-side location of the CapeTexture, before it is checked to exist. */
    @Getter
    @Nullable
    protected ResourceLocation capeTexture;
    /** Sanitized short names of the definitions merged into this one, with the paintjob each stands for; empty for the default one. */
    @Getter
    protected Map<String, String> replacedNames = Map.of();
    /** Names of the attachments a merged definition wore besides the default ones, by its sanitized short name; only where there are any. */
    protected Map<String, List<String>> replacedAttachmentNames = Map.of();
    /** Names of the default attachments a merged definition did not wear, by its sanitized short name; only where there are any. */
    protected Map<String, List<String>> replacedWithoutNames = Map.of();
    /** How many attachments each named point takes. */
    protected Map<String, Integer> attachmentPoints = Map.of();
    /** Where each of those points comes in the definition, which decides what is drawn over what. */
    private Map<String, Integer> drawPlaces = Map.of();
    /** Grey images by attachment point, which mark what an attachment with a colour paints, by the ID of the paintjob they show on or {@link #EVERY_PAINTJOB}. */
    protected Map<String, Map<Integer, List<ArmorPatch>>> tintMasks = Map.of();
    /** Names of the texture layouts, which tell which images and models of an attachment fit, the first ones before the others; empty when it takes none. */
    @Getter
    protected List<String> attachmentLayouts = List.of();
    /** The layouts of paintjobs that show another cut, by paintjob ID; they stand in for the general ones. */
    protected Map<Integer, List<String>> paintjobLayouts = Map.of();
    /** Names of the default attachments, by the ID of the paintjob they belong to or {@link #EVERY_PAINTJOB}. */
    protected Map<Integer, List<String>> defaultAttachmentNames = Map.of();
    /** Resolved on first use, when every definition is loaded; by paintjob as the names. */
    private final Map<Integer, List<ArmorAttachmentType>> defaultAttachments = new ConcurrentHashMap<>();
    /** Names of the attachments whose colour the texture already shows, so that it need not be drawn over it. */
    protected List<String> paintedAttachmentNames = List.of();
    /** Resolved on first use, when every definition is loaded. */
    @Nullable
    private List<ArmorAttachmentType> paintedAttachments;

    /** The models for species its own one does not fit, by the lower case name of the species. */
    private Map<String, ArmorSpeciesModel> speciesModels = Map.of();
    /** The classes of those models. Client only. */
    private Map<ArmorSpeciesModel, String> speciesModelClassNames = Map.of();
    /** The textures those models take, by the name of the usual one. Client only. */
    private final Map<ArmorSpeciesModel, Map<String, ResourceLocation>> speciesTextures = new ConcurrentHashMap<>();

    /** The colours of the points that take a colour but have none, by the ID of the paintjob or {@link #EVERY_PAINTJOB}. */
    protected Map<String, Map<Integer, Integer>> bareTints = Map.of();

    /** The slot decides which layer of the texture is worn, so paintjobs need both. */
    @Override
    protected void readTexture(TypeFile file)
    {
        rawArmorItemType = readValue("Type", rawArmorItemType, file);
        armorItemType = readArmorItemType(file);
        textureName = readResource("ArmourTexture", textureName, file);
        textureName = readResource("ArmorTexture", textureName, file);
    }

    @Override
    protected void read(TypeFile file)
    {
        super.read(file);
        reloadMultiplier = readValue("pouchMultiplier", reloadMultiplier, file);
        reloadMultiplier = readValue("reloadMultiplier", reloadMultiplier, file);
        if (!Float.isFinite(reloadMultiplier) || reloadMultiplier <= 0F)
            reloadMultiplier = 1F;
        hasPouch = readValue("hasPouch", hasPouch, file);
        hasPouch = readValue("hasMagPouch", hasPouch, file);
        hasOldGunPouch = readValue("hasOldGunPouch", hasOldGunPouch, file);
        hasBowPouch = readValue("hasBowPouch", hasBowPouch, file);
        hasGunPouch = readValue("hasGunPouch", hasGunPouch, file);
        hasHeavyPouch = readValue("hasHeavyPouch", hasHeavyPouch, file);
        readDamageReductionDefence = file.hasConfigLine("DamageReduction");
        damageReductionDefence = readValue("DamageReduction", damageReductionDefence, file);
        readDefence = file.hasAnyConfigLine("Defence", "Defense");
        defence = readValue("Defence", defence, file);
        defence = readValue("Defense", defence, file);
        readOtherDefence = file.hasAnyConfigLine("OtherDefence", "OtherDefense");
        otherDefence = readValue("OtherDefence", otherDefence, file);
        otherDefence = readValue("OtherDefense", otherDefence, file);
        readArmorPoints = file.hasAnyConfigLine("ArmorPoints", "DamageReductionAmount");
        armorPoints = readValue("DamageReductionAmount", armorPoints, file);
        armorPoints = readValue("ArmorPoints", armorPoints, file);
        bulletDefence = readValue("BulletDefence", bulletDefence, file);
        readBulletDefence = file.hasConfigLine("BulletDefence");
        enchantability = readValue("Enchantability", enchantability, file);
        readEnchantability = file.hasConfigLine("Enchantability");
        toughness = readValue("Toughness", toughness, file);
        durability = readValue("Durability", durability, file);
        moveSpeedModifier = readValue("MoveSpeedModifier", moveSpeedModifier, file);
        moveSpeedModifier = readValue("Slowness", moveSpeedModifier, file);
        jumpModifier = readValue("JumpModifier", jumpModifier, file);
        knockbackModifier = readValue("KnockbackReduction", knockbackModifier, file);
        knockbackModifier = readValue("KnockbackModifier", knockbackModifier, file);
        nightVision = readValue("NightVision", nightVision, file);
        invisible = readValue("Invisible", invisible, file);
        invisible = readValue("Playermodel", invisible, file);
        negateFallDamage = readValue("NegateFallDamage", negateFallDamage, file);
        fireResistance = readValue("FireResistance", fireResistance, file);
        waterBreathing = readValue("WaterBreathing", waterBreathing, file);
        waterBreathing = readValue("Submarine", waterBreathing, file);
        airSupply = Math.max(0F, readValue("AirSupply", airSupply, file));
        snorkelDepth = Math.max(0F, readValue("SnorkelDepth", snorkelDepth, file));
        smokeProtection = readValue("SmokeProtection", smokeProtection, file);
        disabledWhileSprinting = readValue("DisabledWhileSprinting", disabledWhileSprinting, file);
        protectsAlone = readValue("ProtectsAlone", protectsAlone, file);
        headHitsAsBody = readValue("HeadHitsAsBody", headHitsAsBody, file);
        bloodless = readValue("Bloodless", bloodless, file);
        speciesName = readValue("Species", speciesName, file);
        bodyKeys = SpeciesBodyKeys.read(file, "BodyHeight", "BodyEyeHeight");
        speciesModels = ArmorSpeciesModel.read(file);
        drawOtherArmor = readValue("DrawOtherArmor", drawOtherArmor, file);
        onWaterWalking = readValue("OnWaterWalking", onWaterWalking, file);
        hunger = readValue("Hunger", hunger, file);
        regeneration = readValue("Regenerate", regeneration, file);
        jetpack = readValue("Jetpack", false, file) ? JetpackType.read(file) : null;
        deflector = DeflectorType.read(file);
        equipSound = readSound("EquipSound", equipSound, file);
        capeTextureName = readResource("CapeTexture", capeTextureName, file);

        readZoneArmor(file);
        readAttachmentPoints(file);

        addEffects("AddEffect", effects, file, true, false);
        addEffects("AddPotionEffect", effects, file, true, false);
        addEffects("PotionEffect", effects, file, true, false);

        Map<String, String> replaced = new LinkedHashMap<>();
        PlayerClass.readReplacements(file).forEach((oldName, paintjob) -> replaced.put(ResourceUtils.sanitize(oldName), paintjob));
        replacedNames = Collections.unmodifiableMap(replaced);
        readReplacedAttachments(file);

        // Read after the slot is known so that an undeclared value falls back to the unarmoured slot resistance
        penetrationResistance = readValue("PenetrationResistance", getUnarmoredPenetrationResistance(armorItemType), file);
        if (!Float.isFinite(penetrationResistance) || penetrationResistance < 0F)
        {
            logError("PenetrationResistance must be a finite non-negative value; using the unarmoured value of the slot", file);
            penetrationResistance = getUnarmoredPenetrationResistance(armorItemType);
        }
    }

    /**
     * The armour slot the definition declares. Toolbox-generated armour leaves the {@code Type} key out
     * altogether, which the helmet default covers, so only a value none of the spellings below matches is
     * worth an error.
     */
    private ArmorItem.Type readArmorItemType(TypeFile file)
    {
        if (StringUtils.isBlank(rawArmorItemType))
        {
            logRecoverable("No armour Type declared; using Helmet", file);
            return ArmorItem.Type.HELMET;
        }

        return switch (rawArmorItemType.trim().toLowerCase(Locale.ROOT))
        {
            case "helmet", "helmets", "hat", "hats", "head", "cap", "caps", "mask", "hood" -> ArmorItem.Type.HELMET;
            case "chestplate", "chestplates", "chest", "body", "tunic", "tunics", "coat", "coats", "jacket", "vest", "shirt" -> ArmorItem.Type.CHESTPLATE;
            case "leggings", "legging", "legs", "leg", "pants", "trousers" -> ArmorItem.Type.LEGGINGS;
            case "boots", "boot", "shoes", "shoe", "feet", "foot" -> ArmorItem.Type.BOOTS;
            default ->
            {
                logError("Armour Type '" + rawArmorItemType + "' is not one of Helmet, Chestplate, Leggings, Boots; using Helmet", file);
                yield ArmorItem.Type.HELMET;
            }
        };
    }

    /** The words after the paintjob of a {@code Replaces} line are attachments the old piece wore, or with a minus in front defaults it did not. */
    private void readReplacedAttachments(TypeFile file)
    {
        Map<String, List<String>> worn = new HashMap<>();
        Map<String, List<String>> without = new HashMap<>();
        for (String[] values : readValuesInLines("Replaces", file, 1).orElse(List.of()))
        {
            for (int i = 2; i < values.length; i++)
            {
                boolean left = values[i].startsWith("-");
                (left ? without : worn).computeIfAbsent(ResourceUtils.sanitize(values[0]), unused -> new ArrayList<>()).add(left ? values[i].substring(1) : values[i]);
            }
        }
        replacedAttachmentNames = Collections.unmodifiableMap(worn);
        replacedWithoutNames = Collections.unmodifiableMap(without);
    }

    private void readAttachmentPoints(TypeFile file)
    {
        Map<String, Integer> points = new LinkedHashMap<>();
        for (String[] values : readValuesInLines("AttachmentPoint", file, 1).orElse(List.of()))
        {
            Integer room = values.length > 1 ? recoverInteger(values[1]) : Integer.valueOf(1);
            if (room == null || room < 1)
                logError("AttachmentPoint '" + values[0] + "' must take at least one attachment", file);
            points.put(ArmorPatch.name(values[0]), room == null ? 1 : Math.max(1, room));
        }
        attachmentPoints = Collections.unmodifiableMap(points);
        Map<String, Integer> places = new HashMap<>();
        for (String point : points.keySet())
            places.put(point, places.size());
        drawPlaces = Collections.unmodifiableMap(places);
        tintMasks = readTintMasks(file);
        for (String point : tintMasks.keySet())
            if (!attachmentPoints.containsKey(point))
                logError("TintMask names '" + point + "', which is no AttachmentPoint of the armour", file);
        attachmentLayouts = readValuesInLines("AttachmentLayout", file, 1).orElse(List.of()).stream().flatMap(Arrays::stream).map(ArmorPatch::name).distinct().toList();
        paintjobLayouts = readPaintjobLayouts(file);
        defaultAttachmentNames = readDefaultAttachments(file);
        paintedAttachmentNames = readValuesInLines("PaintedAttachment", file, 1).orElse(List.of()).stream().map(values -> values[0]).toList();
        bareTints = readBareTints(file);
    }

    /** A paintjob with masks of its own shows the general ones as well. */
    private Map<String, Map<Integer, List<ArmorPatch>>> readTintMasks(TypeFile file)
    {
        Map<String, Map<Integer, List<ArmorPatch>>> masks = new LinkedHashMap<>();
        ArmorPatch.read("TintMask", file, this).forEach((point, all) ->
        {
            List<ArmorPatch> general = all.stream().filter(mask -> mask.paintjob() == null).toList();
            Map<Integer, List<ArmorPatch>> shown = new HashMap<>(Map.of(EVERY_PAINTJOB, general));
            for (ArmorPatch mask : all)
            {
                Paintjob paintjob = mask.paintjob() == null ? null : findPaintjob(mask.paintjob());
                if (paintjob != null)
                    shown.computeIfAbsent(paintjob.getId(), unused -> new ArrayList<>(general)).add(mask);
                else if (mask.paintjob() != null)
                    logError("TintMask names '" + mask.paintjob() + "', which is no paintjob of the armour; ignoring it", file);
            }
            masks.put(point, shown);
        });
        return Collections.unmodifiableMap(masks);
    }

    private Map<Integer, List<String>> readPaintjobLayouts(TypeFile file)
    {
        Map<Integer, List<String>> layouts = new HashMap<>();
        for (String[] values : readValuesInLines("PaintjobLayout", file, 2).orElse(List.of()))
        {
            Paintjob paintjob = findPaintjob(values[0]);
            if (paintjob == null)
                logError("PaintjobLayout names '" + values[0] + "', which is no paintjob of the armour; ignoring it", file);
            else
                Arrays.stream(values).skip(1).map(ArmorPatch::name).forEach(layouts.computeIfAbsent(paintjob.getId(), unused -> new ArrayList<>())::add);
        }
        return Collections.unmodifiableMap(layouts);
    }

    private Map<Integer, List<String>> readDefaultAttachments(TypeFile file)
    {
        Map<Integer, List<String>> names = new HashMap<>();
        for (String[] values : readValuesInLines("DefaultAttachment", file, 1).orElse(List.of()))
        {
            Paintjob paintjob = values.length > 1 ? findPaintjob(values[1]) : null;
            if (values.length > 1 && paintjob == null)
                logError("DefaultAttachment names '" + values[1] + "', which is no paintjob of the armour; ignoring it", file);
            else
                names.computeIfAbsent(paintjob == null ? EVERY_PAINTJOB : paintjob.getId(), unused -> new ArrayList<>()).add(values[0]);
        }
        return Collections.unmodifiableMap(names);
    }

    private Map<String, Map<Integer, Integer>> readBareTints(TypeFile file)
    {
        Map<String, Map<Integer, Integer>> tints = new LinkedHashMap<>();
        for (String[] values : readValuesInLines("BareTint", file, 4).orElse(List.of()))
        {
            String point = ArmorPatch.name(values[0]);
            Integer red = recoverInteger(values[1]);
            Integer green = recoverInteger(values[2]);
            Integer blue = recoverInteger(values[3]);
            Paintjob paintjob = values.length > 4 ? findPaintjob(values[4]) : null;
            if (red == null || green == null || blue == null || !tintMasks.containsKey(point) || values.length > 4 && paintjob == null)
                logError("BareTint needs a point with a TintMask, a red, green and blue value, and maybe a paintjob of the armour; ignoring '" + String.join(" ", values) + "'", file);
            else
                tints.computeIfAbsent(point, unused -> new HashMap<>()).put(paintjob == null ? EVERY_PAINTJOB : paintjob.getId(), ArmorAttachmentType.colour(red, green, blue));
        }
        return Collections.unmodifiableMap(tints);
    }

    private void readZoneArmor(TypeFile file)
    {
        readZone(ArmorZone.HEAD, file, "helmetArmor", "headArmor");
        readZone(ArmorZone.FACE, file, "maskArmor", "faceArmor");
        readZone(ArmorZone.NAPE, file, "napeArmor", "neckArmor");
        readZone(ArmorZone.BODY, file, "chestArmor", "bodyArmor");
        readZone(ArmorZone.BACK, file, "rearArmor", "backArmor");
        readZone(ArmorZone.ARM, file, "gauntletArmor", "armArmor");
        readZone(ArmorZone.LEG, file, "leggingArmor", "legArmor");
    }

    /** Reads a zone rating; later keys win over earlier aliases. */
    private void readZone(ArmorZone zone, TypeFile file, String... keys)
    {
        float rating = 0F;
        for (String key : keys)
            rating = readValue(key, rating, file);
        if (!Float.isFinite(rating) || rating < 0F)
        {
            logError(zone.name().toLowerCase(Locale.ROOT) + " armour rating must be a finite non-negative value; ignoring it", file);
            rating = 0F;
        }
        zoneArmor[zone.ordinal()] = rating;
        hasZoneArmor |= rating > 0F;
    }

    /** @return this piece's rating for the zone against body-armour penetration, or zero when it does not cover it */
    public float getZoneArmor(ArmorZone zone)
    {
        return zoneArmor[zone.ordinal()];
    }

    /**
     * @return the penetration resistance an entity has on the given slot while wearing nothing there
     */
    public static float getUnarmoredPenetrationResistance(ArmorItem.Type slot)
    {
        switch (slot)
        {
            case LEGGINGS:
                return UNARMORED_LEGGINGS_PENETRATION_RESISTANCE;
            case BOOTS:
                return UNARMORED_BOOTS_PENETRATION_RESISTANCE;
            case CHESTPLATE:
                return UNARMORED_CHESTPLATE_PENETRATION_RESISTANCE;
            default:
                return UNARMORED_HELMET_PENETRATION_RESISTANCE;
        }
    }

    @Override
    protected void readClient(TypeFile file)
    {
        super.readClient(file);
        Map<ArmorSpeciesModel, String> classNames = new HashMap<>();
        for (ArmorSpeciesModel model : speciesModels.values())
            classNames.computeIfAbsent(model, unused -> findModelClass(model.model(), contentPack));
        speciesModelClassNames = Map.copyOf(classNames);
        capeTexture = StringUtils.isBlank(capeTextureName) ? null : loadSkinTexture(capeTextureName, this);
    }

    @Override
    protected String getTexturePath(String textureName)
    {
        return "textures/" + type.getTextureFolderName() + "/" + textureName + (armorItemType != ArmorItem.Type.LEGGINGS ? "_1" : "_2") + FileUtils.PNG_EXTENSION;
    }

    /** The model for wearers of a species, or null when they get the usual one. */
    @Nullable
    public ArmorSpeciesModel getSpeciesModel(@Nullable SpeciesType species)
    {
        return species == null || speciesModels.isEmpty() ? null : speciesModels.get(species.getOriginalShortName().toLowerCase(Locale.ROOT));
    }

    /** The class of the model for a species, or of the usual one for null. Client only. */
    public String getModelClassName(@Nullable ArmorSpeciesModel model)
    {
        return model == null ? getModelClassName() : speciesModelClassNames.getOrDefault(model, StringUtils.EMPTY);
    }

    /** All models for single species. */
    public Collection<ArmorSpeciesModel> getSpeciesModels()
    {
        return speciesModels.values();
    }

    /** The texture of a paintjob, or of the armor itself without one, on the model for a species or on the usual one for null. Client only. */
    public ResourceLocation getTexture(@Nullable Paintjob paintjob, @Nullable ArmorSpeciesModel model)
    {
        boolean plain = paintjob == null || paintjob.isDefault();
        if (model == null || model.textureSuffix().isEmpty())
            return plain ? getTexture() : paintjob.getTexture();
        return speciesTextures.computeIfAbsent(model, unused -> new ConcurrentHashMap<>()).computeIfAbsent(plain ? textureName : paintjob.getTextureName(),
            name -> loadTexture(name + model.textureSuffix(), this));
    }

    /** What wearing the armor makes of anyone, or null when it brings no species. */
    @Nullable
    public BodyState getBodyState()
    {
        if (StringUtils.isBlank(speciesName))
            return null;
        BodyState state = bodyState.get();
        // Two threads that get here at once find the same answer.
        if (state == null)
        {
            state = findBodyState();
            bodyState.set(state);
        }
        return state == BodyState.HUMAN ? null : state;
    }

    private BodyState findBodyState()
    {
        SpeciesType species = SpeciesType.find(speciesName, contentPack);
        if (species == null)
        {
            FlansLog.log.warn("Ignoring Species '{}' of armor {}: no content pack has a species of that name", speciesName, getOriginalShortName());
            return BodyState.HUMAN;
        }
        return new BodyState(species, StringUtils.EMPTY, bodyKeys.applyTo(species.getBody()), this);
    }

    /** Whether this piece is a jetpack that can be attached to other armour pieces. */
    public boolean isAttachableJetpack()
    {
        return jetpack != null && !jetpack.getFits().isEmpty();
    }

    /** Whether this piece is a jetpack that can be attached to the given one, which must not carry its own. */
    public boolean fitsJetpackOn(ArmorType armor)
    {
        return jetpack != null && armor.jetpack == null && jetpack.getFits().stream().anyMatch(name -> getInfoType(name, contentPack) == armor);
    }

    public boolean hasAttachmentPoints()
    {
        return !attachmentPoints.isEmpty();
    }

    /**
     * The order to draw attachments in, which is that of their points in the definition. What lies over something else on the cloth
     * then always does, no matter which went on first.
     */
    public List<ArmorAttachmentType> inDrawOrder(List<ArmorAttachmentType> attached)
    {
        for (int i = 1; i < attached.size(); i++)
            if (drawPlace(attached.get(i)) < drawPlace(attached.get(i - 1)))
                return attached.stream().sorted(Comparator.comparingInt(this::drawPlace)).toList();
        return attached;
    }

    private int drawPlace(ArmorAttachmentType attachment)
    {
        return drawPlaces.getOrDefault(attachment.getPoint(), Integer.MAX_VALUE);
    }

    /** @return the names of its attachment points, in the order of the definition */
    public Set<String> getAttachmentPointNames()
    {
        return attachmentPoints.keySet();
    }

    /** @return how many attachments the point takes, 0 for one the piece does not have */
    public int getAttachmentRoom(String point)
    {
        return attachmentPoints.getOrDefault(point, 0);
    }

    /** @return the layouts of the texture of a paintjob */
    public List<String> getAttachmentLayouts(@Nullable Paintjob paintjob)
    {
        return paintjob == null ? attachmentLayouts : paintjobLayouts.getOrDefault(paintjob.getId(), attachmentLayouts);
    }

    /** Whether the piece has the attachment's point, and something there it can show on a paintjob. */
    public boolean takesAttachment(ArmorAttachmentType attachment, @Nullable Paintjob paintjob)
    {
        return takesAttachment(attachment, getAttachmentLayouts(paintjob));
    }

    /** Whether the piece takes the attachment in one of its paintjobs. */
    private boolean takesAttachment(ArmorAttachmentType attachment)
    {
        return takesAttachment(attachment, attachmentLayouts) || paintjobLayouts.values().stream().anyMatch(layouts -> takesAttachment(attachment, layouts));
    }

    private boolean takesAttachment(ArmorAttachmentType attachment, List<String> layouts)
    {
        return attachmentPoints.containsKey(attachment.getPoint()) && (attachment.getTint() != null && tintMasks.containsKey(attachment.getPoint()) || attachment.fitsLayout(layouts));
    }

    /** @return the masks of a point that show on a paintjob, empty for one without */
    public List<ArmorPatch> getTintMasks(String point, @Nullable Paintjob paintjob)
    {
        Map<Integer, List<ArmorPatch>> masks = tintMasks.getOrDefault(point, Map.of());
        List<ArmorPatch> own = masks.get(paintjob == null ? 0 : paintjob.getId());
        return own == null ? masks.getOrDefault(EVERY_PAINTJOB, List.of()) : own;
    }

    /**
     * The masks of a point that stay on a piece with an attachment that brings masks of its own for it. Those take the place of the
     * ones that cover the same area.
     *
     * @param own
     *            the masks the attachment brings
     */
    public List<ArmorPatch> getTintMasks(String point, @Nullable Paintjob paintjob, List<ArmorPatch> own)
    {
        List<ArmorPatch> masks = getTintMasks(point, paintjob);
        return own.isEmpty() ? masks : masks.stream().filter(mask -> own.stream().noneMatch(other -> other.area().equals(mask.area()))).toList();
    }

    /**
     * What a new piece in a paintjob wears on its attachment points. One that belongs to the paintjob takes the place of a general
     * one at the same point. Only to be asked once every definition is loaded.
     */
    public List<ArmorAttachmentType> getDefaultAttachments(@Nullable Paintjob paintjob)
    {
        int id = paintjob == null ? 0 : paintjob.getId();
        return defaultAttachments.computeIfAbsent(defaultAttachmentNames.containsKey(id) ? id : EVERY_PAINTJOB, this::resolveDefaultAttachments);
    }

    private List<ArmorAttachmentType> resolveDefaultAttachments(int paintjobId)
    {
        List<ArmorAttachmentType> general = resolveAttachments("DefaultAttachment", defaultAttachmentNames.getOrDefault(EVERY_PAINTJOB, List.of()));
        if (paintjobId == EVERY_PAINTJOB)
            return general;
        List<ArmorAttachmentType> worn = new ArrayList<>(general);
        for (ArmorAttachmentType own : resolveAttachments("DefaultAttachment", defaultAttachmentNames.get(paintjobId)))
        {
            int place = 0;
            while (place < worn.size() && !(general.contains(worn.get(place)) && worn.get(place).getPoint().equals(own.getPoint())))
                place++;
            if (place < worn.size())
                worn.set(place, own);
            else
                worn.add(own);
        }
        return List.copyOf(worn);
    }

    /** @return whether the texture shows the colour of the attachment without it. Only to be asked once every definition is loaded. */
    public boolean isPainted(ArmorAttachmentType attachment)
    {
        if (paintedAttachments == null)
            paintedAttachments = resolveAttachments("PaintedAttachment", paintedAttachmentNames);
        return paintedAttachments.contains(attachment);
    }

    /** The points the piece has a colour for while no attachment colours them, to cover a painted one. */
    public Set<String> getBareTintPoints()
    {
        return bareTints.keySet();
    }

    /** @return the colour of a point no attachment colours, or null when the texture with that paintjob shows it as it is */
    @Nullable
    public Integer getBareTint(String point, @Nullable Paintjob paintjob)
    {
        Map<Integer, Integer> tints = bareTints.getOrDefault(point, Map.of());
        return tints.getOrDefault(paintjob == null ? 0 : paintjob.getId(), tints.get(EVERY_PAINTJOB));
    }

    /** @return whether a definition merged into this one wore other things than the default attachments */
    public boolean hasReplacedAttachments(String oldName)
    {
        return replacedAttachmentNames.containsKey(oldName) || replacedWithoutNames.containsKey(oldName);
    }

    /** What a definition merged into this one wore besides the default attachments. Only to be asked once every definition is loaded. */
    public List<ArmorAttachmentType> getReplacedAttachments(String oldName)
    {
        return resolveAttachments("Replaces", replacedAttachmentNames.getOrDefault(oldName, List.of()));
    }

    /** The default attachments a definition merged into this one did not wear. Only to be asked once every definition is loaded. */
    public List<ArmorAttachmentType> getReplacedWithout(String oldName)
    {
        return resolveAttachments("Replaces", replacedWithoutNames.getOrDefault(oldName, List.of()));
    }

    /**
     * The merged definitions that wore other things than the default attachments, for the creative tab. Those that look the same are named once. Only to
     * be asked once every definition is loaded.
     */
    public List<PaintedType> getReadyMade()
    {
        Map<List<Object>, PaintedType> readyMade = new LinkedHashMap<>();
        replacedNames.forEach((oldName, paintjobName) ->
        {
            List<ArmorAttachmentType> worn = getReplacedAttachments(oldName);
            List<ArmorAttachmentType> without = getReplacedWithout(oldName);
            if (worn.isEmpty() && without.isEmpty())
                return;
            Paintjob paintjob = StringUtils.isBlank(paintjobName) ? null : findPaintjob(paintjobName);
            if (paintjob == null)
                paintjob = getDefaultPaintjob();
            readyMade.putIfAbsent(List.of(paintjob.getId(), Set.copyOf(worn), Set.copyOf(without)), new PaintedType(this, paintjob, oldName));
        });
        return List.copyOf(readyMade.values());
    }

    private List<ArmorAttachmentType> resolveAttachments(String key, List<String> attachmentNames)
    {
        List<ArmorAttachmentType> resolved = new ArrayList<>();
        for (String attachmentName : attachmentNames)
        {
            if (getInfoType(attachmentName, contentPack) instanceof ArmorAttachmentType attachment && takesAttachment(attachment))
                resolved.add(attachment);
            else
                FlansLog.log.warn("{} '{}' of {} does not exist or does not fit", key, attachmentName, this);
        }
        return List.copyOf(resolved);
    }

    public boolean hasDurability()
    {
        return durability > 0;
    }

    public double getDefence()
    {
        double result = 0.0;

        if (readDamageReductionDefence)
            result = Math.max(result, damageReductionDefence);
        if (!ModCommonConfig.forceDefenseAsModernArmor() && readDefence)
            result = Math.max(result, defence);
        if (readOtherDefence)
            result = Math.max(result, otherDefence);

        return result;
    }

    public double getBulletDefence()
    {
        return readBulletDefence ? bulletDefence : getDefence();
    }

    public int getMinecraftArmorPoints()
    {
        return getMinecraftArmorPoints(ModCommonConfig.forceDefenseAsModernArmor());
    }

    public int getDefaultMinecraftArmorPoints()
    {
        return getMinecraftArmorPoints(false);
    }

    private int getMinecraftArmorPoints(boolean forceDefenseAsModernArmor)
    {
        if (forceDefenseAsModernArmor)
            return Math.max(0, Math.max((int) Math.round(armorPoints), (int) Math.round(defence * ARMOR_POINT_FACTOR)));

        return Math.max(0, (int) Math.round(armorPoints));
    }
}
