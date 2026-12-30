package com.flansmodultimate.common.types;

import com.flansmodultimate.api.teams.ArmourVariant;
import com.flansmodultimate.common.species.SpeciesChoice;
import com.flansmodultimate.util.FlansLog;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.Nullable;

import net.minecraft.world.entity.EquipmentSlot;

import java.util.*;

import static com.flansmodultimate.util.TypeReaderUtils.readValuesInLines;

/**
 * The {@code ArmourVariant} lines of one class or team, and the references that name a uniform.
 *
 * <p>
 * A reference is a short name with an optional uniform behind a {@code #}, such as {@code heer_rifleman#forest} or
 * {@code heer#camouflage}. Saves, packets and commands store the uniform this way, so whatever holds a class or team
 * name can hold its uniform too. Short names never contain a {@code #}.
 * </p>
 *
 * <p>
 * The uniform of a class can name pieces worn instead of the variant's own, see {@link ArmourOption}:
 * {@code heer_rifleman#forest;hat=fieldcap}. Without a variant it starts with the {@code ;}.
 * </p>
 *
 * <p>
 * It can also name what its wearer puts on the attachment points of the pieces, or {@code none} for a point left bare:
 * {@code heer_rifleman#forest;chest.collar=signals;chest.breast=ribbon,badge}. Points it does not name keep what the class
 * wears there.
 * </p>
 *
 * <p>
 * Its last entry can be the species its wearer is, as far as the class has it: {@code clone_trooper#phase2;species=twilek/blue}.
 * </p>
 */
@NoArgsConstructor(access = AccessLevel.PACKAGE)
public final class ArmourVariants
{
    private static final char SEPARATOR = '#';
    static final char PIECE_SEPARATOR = ';';
    private static final char POINT_SEPARATOR = '.';
    private static final char ATTACHMENT_SEPARATOR = ',';
    static final String NONE = "none";
    private static final String KEY_SET = "Set";
    private static final String KEY_SPECIES = "species";
    private static final Map<EquipmentSlot, String> SLOT_NAMES = new LinkedHashMap<>();
    private static final Map<String, EquipmentSlot> SLOTS = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);

    static
    {
        for (String name : List.of("Hat", "Helmet"))
            SLOTS.put(name, EquipmentSlot.HEAD);
        for (String name : List.of("Chest", "Top", "Body"))
            SLOTS.put(name, EquipmentSlot.CHEST);
        for (String name : List.of("Legs", "Bottom"))
            SLOTS.put(name, EquipmentSlot.LEGS);
        for (String name : List.of("Shoes", "Boots"))
            SLOTS.put(name, EquipmentSlot.FEET);
        SLOT_NAMES.put(EquipmentSlot.HEAD, "hat");
        SLOT_NAMES.put(EquipmentSlot.CHEST, "chest");
        SLOT_NAMES.put(EquipmentSlot.LEGS, "legs");
        SLOT_NAMES.put(EquipmentSlot.FEET, "shoes");
    }

    /** The slots a variant names itself; {@code none} as the piece leaves the slot empty. */
    private final Map<String, Map<EquipmentSlot, String>> pieces = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
    private List<ArmourVariant> variants = List.of();

    static ArmourVariants read(TypeFile file)
    {
        ArmourVariants result = new ArmourVariants();
        List<ArmourVariant> variants = new ArrayList<>();
        for (String[] values : readValuesInLines("ArmourVariant", file, 1).orElse(List.of()))
        {
            String name = values[0];
            if (StringUtils.containsAny(name, SEPARATOR, PIECE_SEPARATOR, '=') || result.pieces.containsKey(name))
            {
                FlansLog.log.warn("Ignoring the ArmourVariant '{}' in {}: its name is missing, invalid or used twice", name, file.getName());
                continue;
            }
            String set = name;
            Map<EquipmentSlot, String> armour = new EnumMap<>(EquipmentSlot.class);
            for (int i = 1; i < values.length; i++)
            {
                String key = StringUtils.substringBefore(values[i], "=");
                String value = StringUtils.substringAfter(values[i], "=");
                EquipmentSlot slot = SLOTS.get(key);
                if (value.isBlank() || slot == null && !KEY_SET.equalsIgnoreCase(key))
                    FlansLog.log.warn("Unknown entry '{}' of the ArmourVariant '{}' in {}", values[i], name, file.getName());
                else if (slot == null)
                    set = value;
                else
                    armour.put(slot, value);
            }
            result.pieces.put(name, armour);
            variants.add(new ArmourVariant(name, set));
        }
        result.variants = List.copyOf(variants);
        return result;
    }

    @Nullable
    static EquipmentSlot slot(String name)
    {
        return SLOTS.get(name);
    }

    /** The pieces a uniform names in place of those of its variant. */
    public static Map<EquipmentSlot, String> piecesOf(String uniform)
    {
        Map<EquipmentSlot, String> chosen = new EnumMap<>(EquipmentSlot.class);
        for (String entry : StringUtils.split(StringUtils.substringAfter(uniform, PIECE_SEPARATOR), PIECE_SEPARATOR))
        {
            EquipmentSlot slot = SLOTS.get(StringUtils.substringBefore(entry, "="));
            String piece = StringUtils.substringAfter(entry, "=");
            if (slot != null && !piece.isBlank())
                chosen.put(slot, piece);
        }
        return chosen;
    }

    /** The attachments a uniform names for the points of the pieces, by their short names; an empty list leaves the point bare. */
    public static Map<EquipmentSlot, Map<String, List<String>>> attachmentsOf(String uniform)
    {
        Map<EquipmentSlot, Map<String, List<String>>> chosen = new EnumMap<>(EquipmentSlot.class);
        for (String entry : StringUtils.split(StringUtils.substringAfter(uniform, PIECE_SEPARATOR), PIECE_SEPARATOR))
        {
            String key = StringUtils.substringBefore(entry, "=");
            EquipmentSlot slot = SLOTS.get(StringUtils.substringBefore(key, POINT_SEPARATOR));
            String point = StringUtils.substringAfter(key, POINT_SEPARATOR).toLowerCase(Locale.ROOT);
            String names = StringUtils.substringAfter(entry, "=");
            if (slot != null && !point.isBlank() && !names.isBlank())
                chosen.computeIfAbsent(slot, unused -> new TreeMap<>()).put(point, NONE.equalsIgnoreCase(names) ? List.of() : List.of(StringUtils.split(names, ATTACHMENT_SEPARATOR)));
        }
        return chosen;
    }

    /** Whether a uniform can name something, such as an attachment point; the characters it is written with are left out. */
    static boolean canName(String name)
    {
        return StringUtils.isNotBlank(name) && !StringUtils.containsAny(name, SEPARATOR, PIECE_SEPARATOR, ATTACHMENT_SEPARATOR, '=');
    }

    /** A variant with other pieces in some slots, the reverse of {@link #piecesOf} and {@link ArmourVariant#nameOf}. */
    public static String uniform(String variant, Map<EquipmentSlot, String> pieces)
    {
        return uniform(variant, pieces, Map.of());
    }

    /** As {@link #uniform(String, Map)}, with attachments on the points of the pieces, the reverse of {@link #attachmentsOf}. */
    public static String uniform(String variant, Map<EquipmentSlot, String> pieces, Map<EquipmentSlot, Map<String, List<String>>> attachments)
    {
        StringBuilder uniform = new StringBuilder(variant);
        SLOT_NAMES.forEach((slot, name) ->
        {
            if (pieces.containsKey(slot))
                uniform.append(PIECE_SEPARATOR).append(name).append('=').append(pieces.get(slot));
        });
        SLOT_NAMES.forEach((slot, name) -> attachments.getOrDefault(slot, Map.of()).forEach((point, names) -> uniform.append(PIECE_SEPARATOR).append(name).append(POINT_SEPARATOR).append(point)
            .append('=').append(names.isEmpty() ? NONE : String.join(String.valueOf(ATTACHMENT_SEPARATOR), names))));
        return uniform.toString();
    }

    /**
     * The uniform with other attachments on one point.
     *
     * @param names
     *            the short names of the attachments, empty to leave the point bare, or null for what the class wears there
     */
    public static String withAttachments(String uniform, EquipmentSlot slot, String point, @Nullable List<String> names)
    {
        Map<EquipmentSlot, Map<String, List<String>>> attachments = attachmentsOf(uniform);
        Map<String, List<String>> points = attachments.computeIfAbsent(slot, unused -> new TreeMap<>());
        if (names == null)
            points.remove(point);
        else
            points.put(point, names);
        return withSpecies(uniform(ArmourVariant.nameOf(uniform), piecesOf(uniform), attachments), speciesOf(uniform));
    }

    /** The uniform with the attachments its class wears by default. */
    public static String withoutAttachments(String uniform)
    {
        return withSpecies(uniform(ArmourVariant.nameOf(uniform), piecesOf(uniform)), speciesOf(uniform));
    }

    /** The species a uniform names, or null when it leaves that open. */
    @Nullable
    public static SpeciesChoice speciesOf(String uniform)
    {
        for (String entry : StringUtils.split(StringUtils.substringAfter(uniform, PIECE_SEPARATOR), PIECE_SEPARATOR))
        {
            String species = StringUtils.substringAfter(entry, "=");
            if (KEY_SPECIES.equalsIgnoreCase(StringUtils.substringBefore(entry, "=")) && !species.isBlank())
                return SpeciesChoice.parse(species);
        }
        return null;
    }

    /** The uniform with another species, or with none named. */
    public static String withSpecies(String uniform, @Nullable SpeciesChoice species)
    {
        String clothes = uniform(ArmourVariant.nameOf(uniform), piecesOf(uniform), attachmentsOf(uniform));
        return species == null ? clothes : clothes + PIECE_SEPARATOR + KEY_SPECIES + '=' + species.text();
    }

    List<ArmourVariant> list()
    {
        return variants;
    }

    /** The armour a variant names for a slot, or the definition's common piece when the variant leaves it out. */
    @Nullable
    String armour(EquipmentSlot slot, String variant, @Nullable String common)
    {
        String own = pieces.getOrDefault(variant, Map.of()).get(slot);
        if (own == null)
            return common;
        return NONE.equalsIgnoreCase(own) ? null : own;
    }

    /** Whether a variant says with {@code none} that nothing is worn in a slot, not even the team's piece. */
    boolean leavesEmpty(EquipmentSlot slot, String variant)
    {
        return NONE.equalsIgnoreCase(pieces.getOrDefault(variant, Map.of()).get(slot));
    }

    /** The variant of that name, or else every variant of the set of that name; empty for a blank or unknown name. */
    public static List<ArmourVariant> matching(List<ArmourVariant> variants, String uniform)
    {
        if (uniform.isBlank())
            return List.of();
        List<ArmourVariant> named = variants.stream().filter(variant -> variant.name().equalsIgnoreCase(uniform)).toList();
        return named.isEmpty() ? variants.stream().filter(variant -> variant.set().equalsIgnoreCase(uniform)).toList() : named;
    }

    /** The class or team a reference names, without its uniform. */
    public static String baseOf(@Nullable String reference)
    {
        return StringUtils.substringBefore(StringUtils.defaultString(reference), SEPARATOR).trim();
    }

    /** The uniform a reference names, or an empty string. */
    public static String uniformOf(@Nullable String reference)
    {
        return StringUtils.substringAfter(StringUtils.defaultString(reference), SEPARATOR).trim();
    }

    /** The reference of a class or team in a uniform, lower case as short names are. */
    public static String reference(String shortName, String uniform)
    {
        return uniform.isBlank() ? shortName : shortName + SEPARATOR + uniform.toLowerCase(Locale.ROOT);
    }
}
