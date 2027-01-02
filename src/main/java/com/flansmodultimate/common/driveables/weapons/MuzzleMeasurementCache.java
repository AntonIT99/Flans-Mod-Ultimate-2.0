package com.flansmodultimate.common.driveables.weapons;

import com.flansmod.client.model.*;
import com.flansmod.client.tmt.ModelRendererTurbo;
import com.flansmod.common.vector.Vector3f;
import com.flansmodultimate.FlansMod;
import com.flansmodultimate.client.model.ModelBase;
import com.flansmodultimate.client.model.MuzzleMeasurements;
import com.flansmodultimate.common.driveables.LegacyDriveableCoordinates;
import com.flansmodultimate.common.driveables.SeatInfo;
import com.flansmodultimate.common.entity.geometry.AAGunBarrelGeometry;
import com.flansmodultimate.common.types.*;
import com.flansmodultimate.config.ContentLoadingConfig;
import com.flansmodultimate.content.IContentProvider;
import com.flansmodultimate.platform.PlatformPaths;
import com.flansmodultimate.util.*;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Keeps the results of {@link ModelMuzzleMeasurement} between runs, so a client
 * or server restarted on the same content skips loading and measuring every model.
 *
 * <p>
 * Each pack keeps its own results, keyed on its category-resolved definitions, any
 * seat-gun definition providers, the measurement code and its own model sources.
 * The model sources of every pack only count for a pack that measures a model it
 * does not ship itself, see {@link Fingerprints}.
 * Fingerprints describe content rather than build timestamps.
 * </p>
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class MuzzleMeasurementCache
{
    /** Raised whenever what is recorded, or how it is replayed, changes. */
    static final int FORMAT_VERSION = 9;
    private static final String FILE_NAME = "muzzle-measurements.json";
    /** Written into the finished jar by the build, see {@link #codeInputs()}. */
    private static final String CODE_RESOURCE = "/assets/flansmodultimate/muzzle-measuring-code.json";
    /** Prefix of the inputs naming a model class a pack measures but does not ship: one per class name. */
    static final String MODEL_CLASS = "model class ";
    /** Precedes the content of a class read from the class path, in the value of a {@link #MODEL_CLASS} input. */
    private static final String CLASS_CONTENT = "!class ";
    static final String SEAT_GUN_INPUTS = "seat gun inputs";
    static final String LEGACY_SEAT_GUN_DEFINITIONS = "seat gun definitions ";
    private static final Gson GSON = new GsonBuilder().create();

    /**
     * What measuring reads from the types of a pack, see {@link #typeValues}. An entry that records it depends on neither
     * the definitions nor the classes that read them, only on the values they came to.
     */
    static final String TYPE_VALUES = "type values";
    private static final String DEFINITIONS = "definitions ";
    /** Prefix of the class file digests, which only entries without {@link #MEASURING_CODE_INPUT} still depend on. */
    private static final String CLASS_FILE_INPUT = "code ";
    /** Prefix of what each measuring class does, see {@link MeasuringCodeDigests}. */
    private static final String MEASURING_CODE_INPUT = "measuring code ";

    /** The code whose changes change what a measurement returns. What it reads from a type counts by value, see {@link #TYPE_VALUES}. */
    private static final List<Class<?>> MEASURING_CODE = List.of(ModelMuzzleMeasurement.class, MuzzleMeasurements.class, ModelRendererTurbo.class, ModelBase.class, ModelDriveable.class,
        ModelVehicle.class, ModelPlane.class, ModelMecha.class, ModelAAGun.class, ModelMG.class, LegacyDriveableCoordinates.class, AAGunBarrelGeometry.class, ClassLoaderUtils.class,
        ModelClassResolver.class, ModelResourceResolver.class);

    /** Classes that only hold or read definition values. Released packs still name their digests, which no longer count. */
    private static final Set<String> IGNORED_CODE = Stream
        .of(InfoType.class, DriveableType.class, PlaneType.class, VehicleType.class, MechaType.class, AAGunType.class, GunType.class, TypeFile.class, ShootPoint.class, SeatInfo.class)
        .map(MuzzleMeasurementCache::codeInput).collect(Collectors.toUnmodifiableSet());

    private static final ModelMuzzleMeasurement.ParallelMap SEQUENTIAL = new ModelMuzzleMeasurement.ParallelMap()
    {
        @Override
        public <I, O> List<O> map(List<I> inputs, Function<? super I, ? extends O> function)
        {
            List<O> outputs = new ArrayList<>(inputs.size());
            for (I input : inputs)
                outputs.add(function.apply(input));
            return outputs;
        }
    };

    /** What one measurement pass did, in the order it did it. */
    static final class Results
    {
        final Map<String, Muzzle> deployedGuns = new TreeMap<>();
        final Map<String, Barrels> aaGuns = new TreeMap<>();
        final Map<String, List<Move>> driveables = new TreeMap<>();
        final Map<String, List<Spread>> mounts = new TreeMap<>();
        final Map<String, List<Pivot>> pivots = new TreeMap<>();
        /** How far below its origin each driveable's model draws the parts it rests on, in model pixels. */
        final Map<String, Float> modelDepths = new TreeMap<>();
        int models;
        int failed;

        int mountCount()
        {
            return mounts.values().stream().mapToInt(List::size).sum();
        }

        /** Adds the results of other types; every entry is keyed by its own type. */
        void addAll(Results other)
        {
            deployedGuns.putAll(other.deployedGuns);
            aaGuns.putAll(other.aaGuns);
            driveables.putAll(other.driveables);
            mounts.putAll(other.mounts);
            pivots.putAll(other.pivots);
            modelDepths.putAll(other.modelDepths);
        }

        /** The results of one type, by its key. */
        Results of(String typeKey)
        {
            Results results = new Results();
            copy(deployedGuns, results.deployedGuns, typeKey);
            copy(aaGuns, results.aaGuns, typeKey);
            copy(driveables, results.driveables, typeKey);
            copy(mounts, results.mounts, typeKey);
            copy(pivots, results.pivots, typeKey);
            copy(modelDepths, results.modelDepths, typeKey);
            return results;
        }

        private static <T> void copy(Map<String, T> from, Map<String, T> to, String typeKey)
        {
            T value = from.get(typeKey);
            if (value != null)
                to.put(typeKey, value);
        }
    }

    /** Measured AA gun barrel pivots and muzzles, in model pixels. */
    // Plain data carrier that is never compared or used as a key.
    @SuppressWarnings("java:S6218")
    record Barrels(double[][] pivots, double[][] muzzles)
    {}

    /** Measured deployable-gun pivot and muzzle, in model pixels. */
    // Plain data carrier that is never compared or used as a key.
    @SuppressWarnings("java:S6218")
    record Muzzle(double[] pivot, double[] muzzle)
    {}

    /** One shoot point or {@code GunOrigin} moved onto the model, in type-file pixels. */
    record Move(boolean gunOrigin, boolean secondary, int index, float x, float y, float z)
    {}

    /** The point one seat gun turns round as it aims, in type-file pixels. */
    record Pivot(int seat, float x, float y, float z)
    {}

    /** The barrels of one shoot point or seat gun, as offsets from its muzzle in type-file pixels. */
    // Plain data carrier; Gson reads secondary from JSON even though current measurements only spread primary banks.
    @SuppressWarnings({"java:S6218", "SameParameterValue"})
    record Spread(boolean gunOrigin, boolean secondary, int index, float[][] offsets)
    {
        Spread(boolean gunOrigin, boolean secondary, int index, List<Vector3f> offsets)
        {
            this(gunOrigin, secondary, index, offsets.stream().map(offset -> new float[]{offset.x, offset.y, offset.z}).toArray(float[][]::new));
        }

        List<Vector3f> offsetVectors()
        {
            return Stream.of(offsets).map(offset -> new Vector3f(offset[0], offset[1], offset[2])).toList();
        }
    }

    record Entry(Map<String, String> inputs, Results results)
    {}

    record FileHash(long size, String modified, String hash, @Nullable Long crc)
    {}

    static final class State
    {
        final Map<String, Entry> packs = new TreeMap<>();
        final Map<String, FileHash> files = new TreeMap<>();
    }

    // Gson also invokes the constructor with versions read from older cache files.
    @SuppressWarnings("SameParameterValue")
    private record Stored(int version, State state)
    {}

    static String typeKey(InfoType type)
    {
        // The shortname as the pack writes it: unique within its pack, and known before aliases are resolved.
        return type.getContentPack().getName() + "/" + type.getOriginalShortName();
    }

    static void recordBarrels(Results results, AAGunType type, Vec3[] pivots, Vec3[] muzzles)
    {
        results.aaGuns.put(typeKey(type), new Barrels(toArrays(pivots), toArrays(muzzles)));
    }

    static void recordDeployedGunMuzzle(Results results, GunType type, Vec3 pivot, Vec3 muzzle)
    {
        results.deployedGuns.put(typeKey(type), new Muzzle(toArray(pivot), toArray(muzzle)));
    }

    static void recordMove(Results results, DriveableType type, Move move)
    {
        results.driveables.computeIfAbsent(typeKey(type), ignored -> new ArrayList<>()).add(move);
    }

    static void recordSpread(Results results, DriveableType type, Spread spread)
    {
        results.mounts.computeIfAbsent(typeKey(type), ignored -> new ArrayList<>()).add(spread);
    }

    static void recordPivot(Results results, DriveableType type, Pivot pivot)
    {
        results.pivots.computeIfAbsent(typeKey(type), ignored -> new ArrayList<>()).add(pivot);
    }

    static void recordModelDepth(Results results, DriveableType type, float pixels)
    {
        results.modelDepths.put(typeKey(type), pixels);
    }

    /**
     * Applies stored results to types read from the same content they were measured on.
     *
     * @return how many shoot points and {@code GunOrigin}s were moved
     */
    static int apply(Results results, List<InfoType> types)
    {
        int moved = 0;
        for (InfoType type : types)
        {
            String key = typeKey(type);
            if (type instanceof GunType gun && results.deployedGuns.containsKey(key))
            {
                Muzzle muzzle = results.deployedGuns.get(key);
                gun.setMeasuredDeployableMuzzle(toVector(muzzle.pivot()), toVector(muzzle.muzzle()));
            }
            else if (type instanceof AAGunType aaGun && results.aaGuns.containsKey(key))
            {
                Barrels barrels = results.aaGuns.get(key);
                aaGun.setMeasuredBarrels(toVectors(barrels.pivots()), toVectors(barrels.muzzles()));
            }
            else if (type instanceof DriveableType driveable)
                moved += applyDriveable(results, key, driveable);
        }
        return moved;
    }

    /** @return how many shoot points and {@code GunOrigin}s of the driveable were moved */
    private static int applyDriveable(Results results, String key, DriveableType driveable)
    {
        int moved = 0;
        Float modelDepth = results.modelDepths.get(key);
        if (modelDepth != null)
            driveable.applyMeasuredModelDepth(modelDepth);
        for (Move move : results.driveables.getOrDefault(key, List.of()))
        {
            Vector3f position = new Vector3f(move.x(), move.y(), move.z());
            boolean applied = move.gunOrigin() ? driveable.applyMeasuredGunOrigin(move.index(), position) : driveable.applyMeasuredShootPoint(move.secondary(), move.index(), position);
            moved += applied ? 1 : 0;
        }
        for (Spread spread : results.mounts.getOrDefault(key, List.of()))
        {
            if (spread.gunOrigin())
                driveable.applyMeasuredGunBarrels(spread.index(), spread.offsetVectors());
            else
                driveable.applyMeasuredBarrels(spread.secondary(), spread.index(), spread.offsetVectors());
        }
        for (Pivot pivot : results.pivots.getOrDefault(key, List.of()))
            driveable.applyMeasuredGunPivot(pivot.seat(), new Vector3f(pivot.x(), pivot.y(), pivot.z()));
        return moved;
    }

    /** Read once per startup; an old format is deliberately remeasured once. */
    static State load()
    {
        // An export compares what the modules ship with new measurements, never with ones it replayed.
        if (BundledMuzzleMeasurements.isExporting())
            return new State();
        Path file = file();
        if (!Files.isRegularFile(file))
        {
            FlansLog.log.info("No muzzle measurement cache at {}; measuring models once.", file);
            return new State();
        }
        try
        {
            long start = System.nanoTime();
            State state = fromJson(Files.readString(file, StandardCharsets.UTF_8));
            FlansLog.log.info("Read local muzzle cache in {} ms.", elapsedMillis(start));
            return state;
        }
        catch (IOException | RuntimeException e)
        {
            FlansLog.log.warn("Ignoring unreadable muzzle measurement cache {}: {}", file, e.toString());
            return new State();
        }
    }

    static void save(State state)
    {
        Path file = file();
        try
        {
            Files.createDirectories(file.getParent());
            Path temp = file.resolveSibling(FILE_NAME + ".tmp");
            Files.writeString(temp, toJson(state), StandardCharsets.UTF_8);
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        }
        catch (IOException | RuntimeException e)
        {
            FlansLog.log.warn("Could not write the muzzle measurement cache {}: {}", file, e.toString());
        }
    }

    static String toJson(State state)
    {
        return GSON.toJson(new Stored(FORMAT_VERSION, state));
    }

    // Gson can overwrite initialized final fields with explicit JSON nulls.
    @SuppressWarnings("ConstantValue")
    static State fromJson(String json)
    {
        Stored stored = GSON.fromJson(json, Stored.class);
        if (stored == null || stored.version() != FORMAT_VERSION || stored.state() == null)
        {
            FlansLog.log.info("Muzzle measurement cache format changed; measuring models once.");
            return new State();
        }
        if (stored.state().packs == null || stored.state().files == null || stored.state().packs.values().stream().anyMatch(entry -> entry == null || entry.inputs() == null || entry.results() == null)
            || stored.state().files.values().stream().anyMatch(hash -> hash == null || hash.modified() == null || hash.hash() == null))
            throw new IllegalArgumentException("Incomplete muzzle measurement cache");
        return stored.state();
    }

    @Nullable
    static Results matching(@Nullable Entry stored, Map<String, String> inputs)
    {
        return stored != null && comparableInputs(stored.inputs(), stored.inputs()).equals(comparableInputs(stored.inputs(), inputs)) ? stored.results() : null;
    }

    /** Older entries still require their original pack-wide dependencies to match. */
    static Map<String, String> comparableInputs(Map<String, String> recorded, Map<String, String> current)
    {
        Map<String, String> inputs = new TreeMap<>(current);
        if (recorded.containsKey(SEAT_GUN_INPUTS))
            inputs.keySet().removeIf(key -> key.startsWith(LEGACY_SEAT_GUN_DEFINITIONS));
        else
            inputs.remove(SEAT_GUN_INPUTS);
        if (recorded.containsKey(TYPE_VALUES))
            inputs.keySet().removeIf(key -> key.startsWith(DEFINITIONS));
        else
            inputs.remove(TYPE_VALUES);
        String otherCode = recordsMeasuringCode(recorded) ? CLASS_FILE_INPUT : MEASURING_CODE_INPUT;
        inputs.keySet().removeIf(key -> key.startsWith(otherCode));
        inputs.keySet().removeAll(IGNORED_CODE);
        return inputs;
    }

    /** Whether an input describes a measuring class, in either form. */
    static boolean isCode(String input)
    {
        return input.startsWith(CLASS_FILE_INPUT) || input.startsWith(MEASURING_CODE_INPUT);
    }

    /** Whether an entry depends on what the measuring classes do rather than on their class files. */
    static boolean recordsMeasuringCode(Map<String, String> inputs)
    {
        return inputs.keySet().stream().anyMatch(input -> input.startsWith(MEASURING_CODE_INPUT));
    }

    /** The class an input for which {@link #isCode} holds describes. */
    static String codeClass(String input)
    {
        return input.substring((input.startsWith(CLASS_FILE_INPUT) ? CLASS_FILE_INPUT : MEASURING_CODE_INPUT).length());
    }

    static long elapsedMillis(long start)
    {
        return (System.nanoTime() - start) / 1_000_000L;
    }

    /** Whether a stored entry depends on a model class of another pack, which is resolved again every run. */
    static boolean borrowsModels(Entry entry)
    {
        return entry.inputs().keySet().stream().anyMatch(input -> input.startsWith(MODEL_CLASS));
    }

    /**
     * Where a model class name resolves for a pack and what the pack answering it holds, by content
     * rather than by location, so the answer is the same wherever the packs are installed.
     * <p>
     * Unless the pack ships the class file itself, a class compiled into the mod or a module wins over the file of
     * another pack. No pack lists such a class among its files, so its own content is named as well.
     * </p>
     */
    static String resolvedInput(IContentProvider pack, String className)
    {
        ModelClassResolver.ModelClassLocation location = ModelClassResolver.find(pack, className, true);
        String resolved = location.contentPack().getName() + "!" + location.className() + "!" + location.ownClassFile() + "!" + BundledMuzzleMeasurements.treeDigest(location.contentPack());
        String content = location.ownClassFile() ? null : BundledMuzzleMeasurements.compiledClassContent(location.className());
        return content == null ? resolved : resolved + CLASS_CONTENT + content;
    }

    /** Whether the value of a {@link #MODEL_CLASS} input names the content of a class read from the class path. */
    static boolean namesClassContent(String resolved)
    {
        return resolved.contains(CLASS_CONTENT);
    }

    /** Whether a model class still is the recorded one. Released entries may be older than the content it is named with. */
    static boolean sameModelClass(String recorded, String current)
    {
        int content = current.lastIndexOf(CLASS_CONTENT);
        return recorded.equals(current) || content >= 0 && recorded.equals(current.substring(0, content));
    }

    /** Names of changed dependencies, rather than an opaque digest mismatch. */
    static List<String> changedInputs(@Nullable Entry stored, Map<String, String> inputs)
    {
        if (stored == null)
            return List.of("no stored measurements");
        Map<String, String> before = comparableInputs(stored.inputs(), stored.inputs());
        Map<String, String> after = comparableInputs(stored.inputs(), inputs);
        Set<String> names = new TreeSet<>(before.keySet());
        names.addAll(after.keySet());
        return names.stream().filter(name -> !Objects.equals(before.get(name), after.get(name))).toList();
    }

    static Path file()
    {
        return ModCachePaths.root().resolve(FILE_NAME);
    }

    /**
     * What one launch fingerprinted, from which the inputs of each pack are put together.
     *
     * <p>
     * A pack's class loader reads the pack's own class files and the mod's classes, and nothing else. A pack whose
     * measured models all come from its own class files therefore depends on its own model trees only, see
     * {@link #own}: adding, removing or changing another pack leaves its measurements valid. A pack that takes a
     * model from another pack, or found none, depends on every pack, see {@link #shared}, because any of them can
     * change what its {@code Model} entries resolve to.
     * </p>
     */
    static final class Fingerprints
    {
        private final List<IContentProvider> packs;
        private final Map<String, String> common = new TreeMap<>();
        private final Map<String, String> trees = new TreeMap<>();
        private final Map<IContentProvider, Map<String, String>> packInputs = new HashMap<>();
        private final Map<IContentProvider, Set<String>> packTrees = new HashMap<>();
        /** What measuring reads from each type, by its key and before anything is moved onto a model. */
        private final Map<String, String> typeValues = new HashMap<>();
        /** Set when an input could not be read: stale measurements are never replayed then. */
        @Nullable
        private String unreadable;

        private Fingerprints(List<IContentProvider> packs)
        {
            this.packs = packs;
        }

        /** Every pack, in the order their cache entries are written. */
        List<IContentProvider> packs()
        {
            return packs;
        }

        /** The inputs every measurement of this run depends on: the measuring code, the options and loose meshes of the game folder. */
        Map<String, String> shared()
        {
            if (unreadable != null)
                return Map.of("unreadable inputs", unreadable);
            Map<String, String> inputs = new TreeMap<>(common);
            inputs.keySet().removeIf(input -> input.startsWith(CLASS_FILE_INPUT));
            return inputs;
        }

        /** What measuring reads from {@code type}; blank for a type that is not measured. */
        String typeValue(InfoType type)
        {
            return typeValues.getOrDefault(typeKey(type), "");
        }

        /** The inputs of a pack that measures only models of its own class files. */
        Map<String, String> own(IContentProvider pack)
        {
            if (unreadable != null)
                return Map.of("unreadable inputs", unreadable);
            Map<String, String> inputs = new TreeMap<>(common);
            inputs.putAll(packInputs.getOrDefault(pack, Map.of()));
            for (String tree : packTrees.getOrDefault(pack, Set.of()))
                inputs.put(tree, trees.get(tree));
            return inputs;
        }

        /**
         * The inputs of a pack that measures a model it does not ship itself, or finds none: where each
         * of those class names resolves now, and what the pack answering it holds. Only those packs
         * count, so installing or editing any other pack leaves the measurement valid.
         */
        Map<String, String> borrowing(IContentProvider pack, Set<String> modelClassNames)
        {
            Map<String, String> inputs = own(pack);
            if (unreadable != null)
                return inputs;
            for (String className : modelClassNames)
                inputs.put(MODEL_CLASS + className, resolvedInput(pack, className));
            return inputs;
        }

        /** The inputs in the width the stored measurements were recorded with, which is the width they stay valid for. */
        Map<String, String> like(@Nullable Entry stored, IContentProvider pack)
        {
            Map<String, String> inputs = own(pack);
            if (stored == null || unreadable != null)
                return inputs;
            // The stored entry names the model classes it depended on; each is resolved again now.
            for (String input : stored.inputs().keySet())
            {
                if (input.startsWith(MODEL_CLASS))
                    inputs.put(input, resolvedInput(pack, input.substring(MODEL_CLASS.length())));
            }
            return inputs;
        }
    }

    /** As {@link #fingerprints(List, Map, List, boolean, State, ModelMuzzleMeasurement.ParallelMap)}, fingerprinting on the calling thread. */
    static Fingerprints fingerprints(List<IContentProvider> contentPacks, Map<IContentProvider, String> definitionDigests, List<InfoType> types, boolean correctFlanFolderPacks, State state)
    {
        return fingerprints(contentPacks, definitionDigests, types, correctFlanFolderPacks, state, SEQUENTIAL);
    }

    /**
     * Definition digests already include applied categories and aliases.
     *
     * @param workers
     *            fingerprints the model trees side by side; every launch walks them, also one that reuses every measurement
     */
    static Fingerprints fingerprints(List<IContentProvider> contentPacks, Map<IContentProvider, String> definitionDigests, List<InfoType> types, boolean correctFlanFolderPacks, State state,
        ModelMuzzleMeasurement.ParallelMap workers)
    {
        List<IContentProvider> packs = sortedPacks(contentPacks);
        Fingerprints result = new Fingerprints(packs);
        BundledMuzzleMeasurements.clearModelSnapshots();
        BundledMuzzleMeasurements.prepareVerification(contentPacks, workers);
        try
        {
            commonInputs(result.common, correctFlanFolderPacks, state);
            long treeStart = System.nanoTime();
            treeInputs(result, state, workers);
            FlansLog.log.info("Fingerprinted muzzle model trees in {} ms.", elapsedMillis(treeStart));
            Map<IContentProvider, String> definitions = new HashMap<>();
            for (IContentProvider pack : packs)
                definitions.put(pack, definitionInput(pack, definitionDigests, state));
            Map<IContentProvider, Map<String, String>> seatInputs = seatGunInputs(types, definitions);
            Map<IContentProvider, Map<String, String>> typeValues = typeValues(types);
            typeValues.values().forEach(result.typeValues::putAll);
            Map<IContentProvider, String> values = typeValueDigests(typeValues);
            for (IContentProvider pack : packs)
            {
                Map<String, String> inputs = new TreeMap<>();
                inputs.put("provider", providerInput(pack));
                inputs.put(DEFINITIONS + pack.getName(), definitions.get(pack));
                inputs.put(TYPE_VALUES, values.getOrDefault(pack, hex(newDigest())));
                inputs.putAll(seatInputs.getOrDefault(pack, Map.of()));
                inputs.putIfAbsent(SEAT_GUN_INPUTS, hex(newDigest()));
                result.packInputs.put(pack, inputs);
            }
        }
        catch (IOException | RuntimeException e)
        {
            // Never replay stale measurements when an input cannot be read.
            FlansLog.log.warn("Could not fingerprint content for the muzzle measurement cache: {}", e.toString());
            result.unreadable = UUID.randomUUID().toString();
        }
        return result;
    }

    private static String providerInput(IContentProvider pack)
    {
        return pack.getName() + " " + pack.isPreprocessed() + " " + pack.getModelSourceId();
    }

    private static void commonInputs(Map<String, String> common, boolean correctFlanFolderPacks, State state) throws IOException
    {
        common.put("options", "correct " + correctFlanFolderPacks + " defaultCategories " + ContentLoadingConfig.isUseDefaultCategories());
        common.putAll(codeInputs());
        // Legacy imported models may also read loose OBJ files outside their pack.
        for (String root : List.of("resources/models", "resources/mod/models", "Flan", "flan"))
        {
            MessageDigest resources = newDigest();
            fingerprintMeshes(resources, PlatformPaths.gameDir().resolve(root), state);
            common.put("loose model resources " + root, hex(resources));
        }
    }

    /**
     * The digest of every class whose changes change what a measurement returns, by input name.
     *
     * <p>
     * A finished jar may hold these classes with other bytes than the ones that were compiled, because Minecraft names
     * are remapped for some versions. The build therefore ships the digests of the compiled classes, which are the ones
     * the bundled measurements were recorded with. A development run has no such file and reads its class files.
     * </p>
     */
    static Map<String, String> codeInputs() throws IOException
    {
        try (InputStream shipped = MuzzleMeasurementCache.class.getResourceAsStream(CODE_RESOURCE))
        {
            Map<String, String> inputs = shipped == null ? null : readCodeInputs(new InputStreamReader(shipped, StandardCharsets.UTF_8));
            return inputs == null ? compiledCodeInputs() : inputs;
        }
    }

    /** The digests a build recorded, or null where they do not name exactly the classes this code measures with. */
    @Nullable
    static Map<String, String> readCodeInputs(Reader json)
    {
        try
        {
            Map<String, String> inputs = GSON.fromJson(json, new TypeToken<TreeMap<String, String>>()
            {}.getType());
            Set<String> expected = MEASURING_CODE.stream().flatMap(code -> Stream.of(codeInput(code), MEASURING_CODE_INPUT + code.getName())).collect(Collectors.toSet());
            return inputs != null && inputs.keySet().equals(expected) ? inputs : null;
        }
        catch (RuntimeException e)
        {
            FlansLog.log.warn("Could not read the digests of the measuring code: {}", e.toString());
            return null;
        }
    }

    /** {@link #codeInputs()} from the class files on the classpath. */
    static Map<String, String> compiledCodeInputs() throws IOException
    {
        Map<String, String> inputs = new TreeMap<>();
        List<byte[]> classFiles = new ArrayList<>();
        for (Class<?> code : MEASURING_CODE)
        {
            byte[] classFile = classBytes(code);
            classFiles.add(classFile);
            MessageDigest digest = newDigest();
            update(digest, code.getName(), classFile);
            inputs.put(codeInput(code), hex(digest));
        }
        MeasuringCodeDigests.digest(classFiles).forEach((name, digest) -> inputs.put(MEASURING_CODE_INPUT + name, digest));
        return inputs;
    }

    /** The measuring classes as {@link MeasuringCodeDigests} reads them. */
    static List<MeasuringCodeDigests.ParsedClass> measuringClasses()
    {
        try
        {
            List<MeasuringCodeDigests.ParsedClass> classes = new ArrayList<>();
            for (Class<?> code : MEASURING_CODE)
                classes.add(MeasuringCodeDigests.parse(classBytes(code)));
            return classes;
        }
        catch (IOException e)
        {
            throw new UncheckedIOException(e);
        }
    }

    private static String codeInput(Class<?> code)
    {
        return CLASS_FILE_INPUT + code.getName();
    }

    /** The class file and mesh trees of every pack, each named by the pack location that owns it. */
    private static void treeInputs(Fingerprints result, State state, ModelMuzzleMeasurement.ParallelMap workers)
    {
        // Several logical packs can share one archive or compiled model tree, which is then fingerprinted once.
        Map<String, Path> treePaths = new LinkedHashMap<>();
        for (IContentProvider pack : result.packs)
        {
            Set<String> names = new TreeSet<>();
            Path models = pack.isArchive() ? pack.getPath() : modelRoot(pack);
            if (models != null)
                names.add(tree(treePaths, "models " + (pack.isArchive() ? pack.getPath().toString() : pack.getModelSourceId()), models));
            if (!pack.isArchive())
                for (Path assets : pack.getAssetsPaths(null))
                {
                    Path resources = assets.resolve("models");
                    // Modules name their trees alike, so the name carries the location of the pack as well.
                    names.add(tree(treePaths, "model resources " + pack.getPath() + "!" + resources, resources));
                }
            result.packTrees.put(pack, names);
        }
        List<Path> paths = treePaths.values().stream().distinct().toList();
        List<String> digests = workers.map(paths, tree -> modelInput(tree, state));
        Map<Path, String> byPath = new HashMap<>();
        for (int i = 0; i < paths.size(); i++)
            byPath.put(paths.get(i), digests.get(i));
        treePaths.forEach((name, path) -> result.trees.put(name, byPath.get(path)));
    }

    private static String tree(Map<String, Path> treePaths, String name, Path path)
    {
        treePaths.put(name, path);
        return name;
    }

    private static String modelInput(Path models, State state)
    {
        MessageDigest digest = newDigest();
        try
        {
            // A bundled index can verify this directory using the same walk and file reads.
            List<BundledMuzzleMeasurements.ModelFile> snapshot = new ArrayList<>();
            fingerprint(digest, models, false, false, state, snapshot);
            BundledMuzzleMeasurements.rememberModelSnapshot(models, snapshot);
        }
        catch (IOException e)
        {
            // Rethrown through the workers; the caller then replays nothing.
            throw new UncheckedIOException(e);
        }
        return hex(digest);
    }

    private static String definitionInput(IContentProvider pack, Map<IContentProvider, String> definitionDigests, State state) throws IOException
    {
        String known = definitionDigests.get(pack);
        if (known != null)
            return known;
        MessageDigest digest = newDigest();
        fingerprint(digest, pack.getPath(), true, false, state);
        fingerprint(digest, PlatformPaths.configDir().resolve(FlansMod.MOD_ID), true, true, state);
        return hex(digest);
    }

    private static Map<IContentProvider, Map<String, String>> seatGunInputs(List<InfoType> types, Map<IContentProvider, String> definitions)
    {
        Map<IContentProvider, Map<String, String>> inputs = new HashMap<>();
        Map<IContentProvider, Map<String, String>> bindings = new HashMap<>();
        for (InfoType type : types)
        {
            if (!(type instanceof DriveableType driveable))
                continue;
            for (int seat = 1; seat <= driveable.getNumPassengers(); seat++)
            {
                SeatInfo info = driveable.getSeat(seat);
                GunType gun = info == null ? null : info.getGunType();
                if (gun != null)
                {
                    IContentProvider pack = type.getContentPack();
                    IContentProvider dependency = gun.getContentPack();
                    // Position and scale are covered by the vehicle's own definitions.
                    // Measurement uses the seat name and whether it resolves to a gun.
                    bindings.computeIfAbsent(pack, ignored -> new TreeMap<>()).put(typeKey(type) + ":" + seat, Objects.toString(info.getGunName(), ""));
                    inputs.computeIfAbsent(pack, ignored -> new TreeMap<>()).put(LEGACY_SEAT_GUN_DEFINITIONS + dependency.getName(), definitions.get(dependency));
                }
            }
        }
        bindings.forEach((pack, seats) ->
        {
            MessageDigest digest = newDigest();
            seats.forEach((seat, name) -> update(digest, seat, name.getBytes(StandardCharsets.UTF_8)));
            inputs.get(pack).put(SEAT_GUN_INPUTS, hex(digest));
        });
        return inputs;
    }

    /**
     * Every value a measurement reads from the types of each pack, by type key, before anything is moved onto a model.
     * A model counts by the name its definition gives it, because the model trees cover where that leads.
     * Whatever {@link ModelMuzzleMeasurement} newly reads from a type has to be added here.
     */
    private static Map<IContentProvider, Map<String, String>> typeValues(List<InfoType> types)
    {
        Map<IContentProvider, Map<String, String>> values = new HashMap<>();
        for (InfoType type : types)
        {
            String value = null;
            if (type instanceof DriveableType driveable)
                value = driveableValues(driveable);
            else if (type instanceof AAGunType aaGun)
                value = "aa gun " + aaGun.getModelName() + " " + aaGun.getNumBarrels();
            else if (type instanceof GunType gun && gun.isDeployable())
                value = "deployable gun " + gun.getDeployableModelName();
            if (value != null)
                values.computeIfAbsent(type.getContentPack(), ignored -> new TreeMap<>()).merge(typeKey(type), value, (first, second) -> first + "\n" + second);
        }
        return values;
    }

    private static Map<IContentProvider, String> typeValueDigests(Map<IContentProvider, Map<String, String>> values)
    {
        Map<IContentProvider, String> digests = new HashMap<>();
        values.forEach((pack, byType) ->
        {
            MessageDigest digest = newDigest();
            byType.forEach((key, value) -> update(digest, key, (value + "\n").getBytes(StandardCharsets.UTF_8)));
            digests.put(pack, hex(digest));
        });
        return digests;
    }

    private static String driveableValues(DriveableType type)
    {
        StringBuilder values = new StringBuilder(type instanceof PlaneType ? "plane " : "driveable ");
        values.append(type.getModelName()).append(' ').append(type.getModelScale()).append(' ').append(type.getVehicleGunModelScale());
        for (boolean secondary : new boolean[]{false, true})
        {
            for (ShootPoint point : type.shootPoints(secondary))
                values.append(secondary ? "\nsecondary " : "\nprimary ").append(point.getRootPos() instanceof PilotGun).append(coordinates(point.getRootPos().getPosition()))
                    .append(coordinates(point.getOffPos()));
        }
        for (int seat = 1; seat <= type.getNumPassengers(); seat++)
        {
            SeatInfo info = type.getSeat(seat);
            if (info != null && info.getGunType() != null)
                values.append("\nseat ").append(seat).append(' ').append(info.getGunName()).append(' ').append(info.getAuthoredBarrels()).append(coordinates(info.getGunOrigin()));
        }
        return values.toString();
    }

    private static String coordinates(@Nullable Vector3f vector)
    {
        return vector == null ? " none" : " " + vector.x + " " + vector.y + " " + vector.z;
    }

    private static List<IContentProvider> sortedPacks(List<IContentProvider> packs)
    {
        return packs.stream().sorted(Comparator.comparing(IContentProvider::getName).thenComparing(pack -> pack.getPath().toString())).toList();
    }

    @Nullable
    private static Path modelRoot(IContentProvider pack)
    {
        return pack.getModelPath("Model", null).getParent();
    }

    /** ZIP central-directory checksums avoid decompressing models on warm runs. */
    static void fingerprint(MessageDigest digest, Path path, boolean definitions, boolean categories, State state) throws IOException
    {
        fingerprint(digest, path, definitions, categories, state, null);
    }

    private static void fingerprint(MessageDigest digest, Path path, boolean definitions, boolean categories, State state, @Nullable List<BundledMuzzleMeasurements.ModelFile> snapshot)
        throws IOException
    {
        if (Files.isRegularFile(path))
        {
            BasicFileAttributes attributes = Files.readAttributes(path, BasicFileAttributes.class);
            String key = path.toAbsolutePath().normalize() + "!entries " + definitions + " " + categories;
            FileHash old = known(state, key);
            if (sameStamp(old, attributes))
            {
                update(digest, "archive " + old.hash());
                return;
            }
            MessageDigest entriesDigest = newDigest();
            try (ZipFile archive = new ZipFile(path.toFile()))
            {
                List<? extends ZipEntry> entries = archive.stream().filter(entry -> !entry.isDirectory() && relevant(entry.getName(), definitions, categories))
                    .sorted(Comparator.comparing(ZipEntry::getName)).toList();
                for (ZipEntry entry : entries)
                    update(entriesDigest, entry.getName() + " " + entry.getSize() + " " + entry.getCrc());
            }
            String hash = hex(entriesDigest);
            remember(state, key, new FileHash(attributes.size(), attributes.lastModifiedTime().toString(), hash, null));
            update(digest, "archive " + hash);
            return;
        }
        if (!Files.isDirectory(path))
            return;
        for (Map.Entry<Path, BasicFileAttributes> entry : regularFiles(path))
        {
            Path file = entry.getKey();
            String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
            if (name.endsWith(".zip") || name.endsWith(".jar"))
            {
                update(digest, path.relativize(file).toString());
                fingerprint(digest, file, definitions, categories, state);
            }
            else if (relevant(name, definitions, categories))
            {
                FileHash stamp = hashFile(file, entry.getValue(), state);
                update(digest, path.relativize(file) + " " + stamp.hash());
                if (snapshot != null)
                    snapshot.add(new BundledMuzzleMeasurements.ModelFile(file, stamp.size(), stamp.crc()));
            }
        }
    }

    /**
     * Every regular file under {@code root} in path order, with the attributes the walk read for it.
     * Asking for them again costs a file system call per file, which is what a warm launch spends its time on.
     */
    private static List<Map.Entry<Path, BasicFileAttributes>> regularFiles(Path root) throws IOException
    {
        List<Map.Entry<Path, BasicFileAttributes>> files = new ArrayList<>();
        Files.walkFileTree(root, new SimpleFileVisitor<>()
        {
            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) throws IOException
            {
                // Links are read through to their target, as the file they stand for.
                if (attributes.isSymbolicLink())
                {
                    if (Files.isRegularFile(file))
                        files.add(Map.entry(file, Files.readAttributes(file, BasicFileAttributes.class)));
                }
                else if (attributes.isRegularFile())
                    files.add(Map.entry(file, attributes));
                return FileVisitResult.CONTINUE;
            }
        });
        files.sort(Map.Entry.comparingByKey());
        return files;
    }

    static boolean relevant(String name, boolean definitions, boolean categories)
    {
        String lower = name.toLowerCase(Locale.ROOT);
        return lower.endsWith(".class") || lower.endsWith(".java") || mesh(lower) || definitions && lower.endsWith(".txt") || categories && lower.endsWith(".json");
    }

    static boolean mesh(String name)
    {
        return name.endsWith(".obj") || name.endsWith(".mtl");
    }

    private static void fingerprintMeshes(MessageDigest digest, Path root, State state) throws IOException
    {
        if (!Files.isDirectory(root))
            return;
        for (Map.Entry<Path, BasicFileAttributes> entry : regularFiles(root))
        {
            if (mesh(entry.getKey().toString().toLowerCase(Locale.ROOT)))
                update(digest, root.relativize(entry.getKey()) + " " + fileHash(entry.getKey(), entry.getValue(), state));
        }
    }

    static String fileHash(Path file, State state) throws IOException
    {
        return fileHash(file, Files.readAttributes(file, BasicFileAttributes.class), state);
    }

    private static String fileHash(Path file, BasicFileAttributes attributes, State state) throws IOException
    {
        return hashFile(file, attributes, state).hash();
    }

    private static FileHash hashFile(Path file, BasicFileAttributes attributes, State state) throws IOException
    {
        String key = file.toAbsolutePath().normalize().toString();
        String modified = attributes.lastModifiedTime().toString();
        FileHash old = known(state, key);
        if (sameStamp(old, attributes))
            return old;
        MessageDigest digest = newDigest();
        CRC32 crc = new CRC32();
        try (InputStream in = Files.newInputStream(file))
        {
            byte[] buffer = new byte[8192];
            int length;
            while ((length = in.read(buffer)) != -1)
            {
                digest.update(buffer, 0, length);
                crc.update(buffer, 0, length);
            }
        }
        FileHash current = new FileHash(attributes.size(), modified, hex(digest), crc.getValue());
        remember(state, key, current);
        return current;
    }

    /** The stamps are shared by the workers that fingerprint the model trees. */
    @Nullable
    private static FileHash known(State state, String key)
    {
        synchronized (state.files)
        {
            return state.files.get(key);
        }
    }

    private static void remember(State state, String key, FileHash hash)
    {
        synchronized (state.files)
        {
            state.files.put(key, hash);
        }
    }

    private static boolean sameStamp(@Nullable FileHash old, BasicFileAttributes attributes)
    {
        return old != null && old.size() == attributes.size() && old.modified().equals(attributes.lastModifiedTime().toString());
    }

    static MessageDigest newDigest()
    {
        try
        {
            return MessageDigest.getInstance("SHA-256");
        }
        catch (NoSuchAlgorithmException e)
        {
            throw new IllegalStateException(e);
        }
    }

    static String hex(MessageDigest digest)
    {
        return HexFormat.of().formatHex(digest.digest());
    }

    private static byte[] classBytes(Class<?> type) throws IOException
    {
        try (InputStream in = type.getResourceAsStream(type.getSimpleName() + ".class"))
        {
            if (in == null)
                throw new IOException("Missing bytecode for " + type.getName());
            return in.readAllBytes();
        }
    }

    static void update(MessageDigest digest, String text, byte... bytes)
    {
        digest.update(text.getBytes(StandardCharsets.UTF_8));
        digest.update((byte) 0);
        digest.update(bytes);
    }

    private static double[][] toArrays(Vec3[] vectors)
    {
        double[][] arrays = new double[vectors.length][];
        for (int i = 0; i < vectors.length; i++)
            arrays[i] = new double[]{vectors[i].x, vectors[i].y, vectors[i].z};
        return arrays;
    }

    private static double[] toArray(Vec3 vector)
    {
        return new double[]{vector.x, vector.y, vector.z};
    }

    private static Vec3[] toVectors(double[][] arrays)
    {
        Vec3[] vectors = new Vec3[arrays.length];
        for (int i = 0; i < arrays.length; i++)
            vectors[i] = new Vec3(arrays[i][0], arrays[i][1], arrays[i][2]);
        return vectors;
    }

    private static Vec3 toVector(double[] array)
    {
        return new Vec3(array[0], array[1], array[2]);
    }
}
