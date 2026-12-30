package com.flansmodultimate.config;

import com.flansmodultimate.FlansMod;
import com.flansmodultimate.common.driveables.armor.ArmorPlate;
import com.flansmodultimate.common.driveables.armor.EnumArmorFacing;
import com.flansmodultimate.common.driveables.armor.VehicleArmorSpecReader;
import com.flansmodultimate.common.types.EnumType;
import com.flansmodultimate.platform.PlatformPaths;
import com.flansmodultimate.util.FileUtils;
import com.flansmodultimate.util.FlansLog;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

/**
 * Gives the vehicles and weapons of other mods the armour, mass and ballistics of a category, so that hits between
 * them and Flan's content are resolved by Flan's own damage model instead of by converting damage numbers.
 *
 * <p>
 * {@code mod_compat.json} has two tables keyed by registry id. A {@code vehicles} entry names a vehicle or plane
 * {@code category} and may restate {@code massKg}, the hull's {@code armorFrontMm}, {@code armorSideMm},
 * {@code armorRearMm}, {@code armorTopMm} and {@code armorBottomMm}, and the turret's {@code turretArmorFrontMm},
 * {@code turretArmorSideMm}, {@code turretArmorRearMm} and {@code turretArmorTopMm}. A {@code weapons} entry names a
 * {@code bullet} category and may restate {@code mass} in grams, {@code velocity} in m/s, {@code penetration} in
 * millimetres, {@code explosiveKg} and {@code heat}. Weapons are keyed by ammunition, projectile, gun or item id;
 * {@code projectile@vehicle} names a projectile fired by someone riding that vehicle.
 * The file in the config folder is read after the built-in one; an empty entry there removes a built-in mapping.
 * </p>
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ForeignMappings
{
    public static final String FILE_NAME = "mod_compat.json";
    private static final String EMPTY_FILE = "{}\n";
    private static final Tables EMPTY = new Tables(Map.of(), Map.of());
    private static final AtomicReference<Tables> TABLES = new AtomicReference<>(EMPTY);

    /** The plates of one armour set by face. */
    public record Armor(ArmorPlate front, ArmorPlate side, ArmorPlate rear, ArmorPlate top, ArmorPlate bottom)
    {
        /** An armour set of upright plates, in millimetres. */
        public Armor(float frontMm, float sideMm, float rearMm, float topMm, float bottomMm)
        {
            this(new ArmorPlate(frontMm, 0F), new ArmorPlate(sideMm, 0F), new ArmorPlate(rearMm, 0F), new ArmorPlate(topMm, 0F), new ArmorPlate(bottomMm, 0F));
        }

        public ArmorPlate plate(EnumArmorFacing facing)
        {
            return switch (facing)
            {
                case FRONT -> front;
                case REAR -> rear;
                case LEFT, RIGHT -> side;
                case TOP -> top;
                case BOTTOM -> bottom;
            };
        }

        boolean any()
        {
            return front.isArmoured() || side.isArmoured() || rear.isArmoured() || top.isArmoured() || bottom.isArmoured();
        }
    }

    /**
     * Mass and armour a foreign vehicle is credited with.
     *
     * @param turret armour of the turret, or null when the vehicle has none of its own
     */
    public record VehicleProfile(float massKg, Armor hull, @Nullable Armor turret)
    {
        /** @param onTurret whether the hit landed on the turret; without turret armour the hull's applies */
        public ArmorPlate plate(EnumArmorFacing facing, boolean onTurret)
        {
            return onTurret && turret != null && facing != EnumArmorFacing.BOTTOM ? turret.plate(facing) : hull.plate(facing);
        }

        /** The authored thickness of the plate, without its slope. */
        public float armorMm(EnumArmorFacing facing, boolean onTurret)
        {
            return plate(facing, onTurret).thicknessMm();
        }
    }

    /** Ballistics a foreign weapon is credited with; a value of 0 is unknown. */
    public record WeaponProfile(float massGrams, float velocityMs, float penetrationMm, float explosiveKg, boolean heat)
    {}

    /** Source of resolved category properties, so the tables can be built without the loaded categories. */
    @FunctionalInterface
    public interface CategoryLookup
    {
        @Nullable
        Map<String, List<String>> properties(EnumType type, String name);
    }

    record Tables(Map<String, VehicleProfile> vehicles, Map<String, WeaponProfile> weapons)
    {}

    public static Optional<VehicleProfile> vehicle(String id)
    {
        return Optional.ofNullable(TABLES.get().vehicles().get(id.toLowerCase(Locale.ROOT)));
    }

    /** @return the mapping of the first id that has one */
    public static Optional<WeaponProfile> weapon(Collection<String> ids)
    {
        Map<String, WeaponProfile> weapons = TABLES.get().weapons();
        for (String id : ids)
        {
            WeaponProfile profile = id == null ? null : weapons.get(id.toLowerCase(Locale.ROOT));
            if (profile != null)
                return Optional.of(profile);
        }
        return Optional.empty();
    }

    /** Reads the built-in table and the one in the config folder. Categories must be loaded first. */
    public static void load()
    {
        Path configDir = PlatformPaths.configDir().resolve(FlansMod.MOD_ID);
        Path defaultDir = configDir.resolve("default");
        List<JsonObject> documents = new ArrayList<>();
        try (InputStream in = ForeignMappings.class.getResourceAsStream("/config/" + FILE_NAME))
        {
            if (in != null)
            {
                byte[] data = in.readAllBytes();
                documents.add(parseDocument(new String(data, StandardCharsets.UTF_8)));
                if (FileUtils.tryCreateDirectories(defaultDir) && FileUtils.isDifferentFileContent(defaultDir.resolve(FILE_NAME), data, true))
                    Files.write(defaultDir.resolve(FILE_NAME), data);
            }
        }
        catch (IOException | JsonParseException e)
        {
            FlansLog.log.error("Failed to read the built-in {}", FILE_NAME, e);
        }
        Path userFile = configDir.resolve(FILE_NAME);
        try
        {
            if (!Files.exists(userFile) && FileUtils.tryCreateDirectories(configDir))
                Files.writeString(userFile, EMPTY_FILE, StandardCharsets.UTF_8);
            try (Reader reader = Files.newBufferedReader(userFile))
            {
                JsonElement parsed = JsonParser.parseReader(reader);
                if (parsed.isJsonObject())
                    documents.add(parsed.getAsJsonObject());
            }
        }
        catch (IOException | JsonParseException e)
        {
            FlansLog.log.error("Failed to read {}", userFile.toAbsolutePath(), e);
        }
        Tables tables = build(documents, CategoryManager::propertiesOf, message -> FlansLog.log.warn("{}: {}", FILE_NAME, message));
        TABLES.set(tables);
        FlansLog.log.info("Mapped {} vehicles and {} weapons of other mods to categories", tables.vehicles().size(), tables.weapons().size());
    }

    static JsonObject parseDocument(String json)
    {
        JsonElement parsed = JsonParser.parseString(json);
        return parsed.isJsonObject() ? parsed.getAsJsonObject() : new JsonObject();
    }

    /** Later documents override earlier ones entry by entry; an entry that resolves to nothing removes the mapping. */
    static Tables build(List<JsonObject> documents, CategoryLookup lookup, Consumer<String> warnings)
    {
        Map<String, VehicleProfile> vehicles = new HashMap<>();
        Map<String, WeaponProfile> weapons = new HashMap<>();
        for (JsonObject document : documents)
        {
            entries(document, "vehicles").forEach((id, entry) -> put(vehicles, id, vehicle(id, entry, lookup, warnings)));
            entries(document, "weapons").forEach((id, entry) -> put(weapons, id, weapon(id, entry, lookup, warnings)));
        }
        return new Tables(Map.copyOf(vehicles), Map.copyOf(weapons));
    }

    private static <T> void put(Map<String, T> table, String id, @Nullable T profile)
    {
        if (profile == null)
            table.remove(id);
        else
            table.put(id, profile);
    }

    private static Map<String, JsonObject> entries(JsonObject document, String table)
    {
        Map<String, JsonObject> entries = new LinkedHashMap<>();
        if (document.has(table) && document.get(table).isJsonObject())
        {
            for (Map.Entry<String, JsonElement> entry : document.getAsJsonObject(table).entrySet())
            {
                if (entry.getValue().isJsonObject())
                    entries.put(entry.getKey().toLowerCase(Locale.ROOT), entry.getValue().getAsJsonObject());
            }
        }
        return entries;
    }

    @Nullable
    private static VehicleProfile vehicle(String id, JsonObject entry, CategoryLookup lookup, Consumer<String> warnings)
    {
        if (entry.size() == 0)
            return null;
        Map<String, List<String>> category = Map.of();
        if (entry.has("category"))
        {
            String name = entry.get("category").getAsString();
            Map<String, List<String>> found = lookup.properties(EnumType.VEHICLE, name);
            if (found == null)
                found = lookup.properties(EnumType.PLANE, name);
            if (found == null)
                warnings.accept("vehicle " + id + " names the unknown category '" + name + "'");
            else
                category = found;
        }
        float mass = value(entry, "massKg", category, "RealMassKg");
        if (mass <= 0F)
        {
            warnings.accept("vehicle " + id + " has no mass and is not mapped");
            return null;
        }
        Armor hull = new Armor(plate(entry, "armorFrontMm", category, "ArmorFrontMm"), plate(entry, "armorSideMm", category, "ArmorSideMm"), plate(entry, "armorRearMm", category, "ArmorRearMm"),
            plate(entry, "armorTopMm", category, "ArmorTopMm"), plate(entry, "armorBottomMm", category, "ArmorBottomMm"));
        Armor turret = new Armor(plate(entry, "turretArmorFrontMm", category, "TurretArmorFrontMm"), plate(entry, "turretArmorSideMm", category, "TurretArmorSideMm"),
            plate(entry, "turretArmorRearMm", category, "TurretArmorRearMm"), plate(entry, "turretArmorTopMm", category, "TurretArmorTopMm"), ArmorPlate.UNARMOURED);
        // A gun mount is all turret: its armour is the only armour it has.
        if (!hull.any())
            return new VehicleProfile(mass, turret, null);
        return new VehicleProfile(mass, hull, turret.any() ? turret : null);
    }

    @Nullable
    private static WeaponProfile weapon(String id, JsonObject entry, CategoryLookup lookup, Consumer<String> warnings)
    {
        if (entry.size() == 0)
            return null;
        Map<String, List<String>> category = Map.of();
        if (entry.has("bullet"))
        {
            String name = entry.get("bullet").getAsString();
            Map<String, List<String>> found = lookup.properties(EnumType.BULLET, name);
            if (found == null)
                warnings.accept("weapon " + id + " names the unknown bullet category '" + name + "'");
            else
                category = found;
        }
        float mass = value(entry, "mass", category, "Mass");
        float penetration = value(entry, "penetration", category, "PenetrationAt100m");
        if (mass <= 0F && penetration <= 0F)
        {
            warnings.accept("weapon " + id + " has neither mass nor penetration and is not mapped");
            return null;
        }
        float explosiveKg = value(entry, "explosiveKg", category, "ExplosiveMassTNTKg");
        if (explosiveKg <= 0F)
            explosiveKg = property(category, "ExplosiveMassTNTg") / 1000F;
        boolean heat = entry.has("heat") ? entry.get("heat").getAsBoolean() : flag(category, "HEAT");
        return new WeaponProfile(mass, value(entry, "velocity", category, "MuzzleVelocity"), penetration, explosiveKg, heat);
    }

    /** The entry's own value, else the category's property, else 0. */
    private static float value(JsonObject entry, String key, Map<String, List<String>> category, String property)
    {
        if (entry.has(key) && entry.get(key).isJsonPrimitive())
            return number(entry.get(key).getAsString());
        return property(category, property);
    }

    /** A plate of the entry, else of the category, written as in a definition: its thickness, then optionally its slope in degrees. */
    private static ArmorPlate plate(JsonObject entry, String key, Map<String, List<String>> category, String property)
    {
        String raw = entry.has(key) && entry.get(key).isJsonPrimitive() ? entry.get(key).getAsString() : first(category, property);
        if (raw == null)
            return ArmorPlate.UNARMOURED;
        String[] values = raw.trim().split("\\s+");
        float thickness = number(values[0]);
        float slope = values.length > 1 ? number(values[1]) : 0F;
        return thickness > 0F ? new ArmorPlate(thickness, Math.min(slope, VehicleArmorSpecReader.MAX_SLOPE_DEG)) : ArmorPlate.UNARMOURED;
    }

    private static float property(Map<String, List<String>> category, String property)
    {
        String raw = first(category, property);
        return raw == null ? 0F : number(raw.trim());
    }

    private static float number(String raw)
    {
        try
        {
            float number = Float.parseFloat(raw);
            return Float.isFinite(number) ? Math.max(0F, number) : 0F;
        }
        catch (NumberFormatException e)
        {
            return 0F;
        }
    }

    private static boolean flag(Map<String, List<String>> category, String property)
    {
        String raw = first(category, property);
        return raw != null && Boolean.parseBoolean(raw.trim());
    }

    @Nullable
    private static String first(Map<String, List<String>> category, String property)
    {
        for (Map.Entry<String, List<String>> entry : category.entrySet())
        {
            if (entry.getKey().equalsIgnoreCase(property) && entry.getValue() != null && !entry.getValue().isEmpty())
                return entry.getValue().get(0);
        }
        return null;
    }
}
