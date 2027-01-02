package com.flansmodultimate.common.driveables.weapons;

import com.flansmodultimate.content.IContentProvider;
import com.flansmodultimate.content.PackagedContentProvider;
import com.flansmodultimate.util.FileUtils;
import com.flansmodultimate.util.FlansLog;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.google.gson.reflect.TypeToken;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystem;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Measurements shipped inside the jar of the packs they were measured from, so a first launch
 * replays them instead of loading and measuring every bundled model.
 *
 * <p>
 * A bundled entry is accepted only where the run computes the same inputs it was recorded with:
 * the measuring code, the options that decide what a measurement returns, the pack's own
 * definitions with their categories and aliases, the resolved seat gun inputs, and the model
 * sources the pack ships. Paths never take part, because an entry has to
 * hold wherever the jar is installed, so the model sources are digested by content under
 * {@link #treeDigest}: a jar reads the sizes and checksums of its own directory, a development
 * folder computes the same two for every file. Anything the digest does not cover - loose meshes
 * of the game folder, and a pack that measures a model another pack ships - is measured as before.
 * </p>
 *
 * <p>
 * Written by {@code gradlew exportMuzzleMeasurements}, which runs a dedicated server once. A module
 * whose measurements came out as it already ships them keeps its file, and the mod confirms that file
 * for the new inputs instead, see {@link MuzzleMeasurementConfirmations}: a change of the mod alone
 * never changes a content pack. {@code checkMuzzleMeasurements} fails a build whose measuring code
 * has moved on without either.
 * </p>
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class BundledMuzzleMeasurements
{
    /** Name of the file, in the shared assets of the module whose packs it measures. */
    static final String FILE_NAME = "muzzle-measurements.json";
    /**
     * Beside {@link #FILE_NAME} in a finished jar whose model classes were remapped: the size and checksum each of them
     * was compiled with, by the ones it ships with.
     */
    static final String REMAPPED_FILE_NAME = "remapped-models.json";
    /** Raised whenever what is recorded, or how it is validated, changes. */
    static final int FORMAT_VERSION = 2;
    /** How far a value may be from the shipped one, in model pixels, and still be the same measurement: rounding, never a visible move. */
    private static final double SAME_VALUE = 1.0E-3;
    private static final Gson GSON = new GsonBuilder().create();
    private static final String KEY_OPTIONS = "options";
    private static final String PREFIX_DEFINITIONS = "definitions ";
    private static final String PREFIX_LOOSE_MODELS = "loose model resources ";
    /** Set on a development run that writes what it measured for the modules to ship. */
    private static final String EXPORT_PROPERTY = "flansmod.muzzleExportDirectory";
    /** Names the modules an export is limited to, separated by commas; blank exports all of them. */
    private static final String EXPORT_MODULES_PROPERTY = "flansmod.muzzleExportModules";
    /** The model roots of a pack, named so that a jar and a development folder label them alike. */
    private static final List<String> TREE_LABELS = List.of("models", "assets models", "local assets models");

    /** What one pack of the module was measured with, beside the shared inputs of the file. */
    record Bundle(Map<String, String> inputs, String trees, MuzzleMeasurementCache.Results results)
    {}

    private record Stored(int version, Map<String, String> inputs, Map<String, Bundle> packs)
    {}

    record ModelFile(Path path, long size, @Nullable Long crc)
    {}

    /** Entries by pack name within each module's measurement file. */
    private static final Map<String, Map<String, Bundle>> bundles = new HashMap<>();
    private static long bundleReadNanos;
    private static long bundleVerificationNanos;
    private static long borrowedLookupNanos;
    private static int borrowedEntries;
    @Nullable
    private static ModelMuzzleMeasurement.ParallelMap lookupWorkers;
    /** What the mod confirms about shipped files, read on the first entry its own inputs do not match. */
    @Nullable
    private static MuzzleMeasurementConfirmations confirmations;
    private static final Map<Path, List<ModelFile>> modelSnapshots = new ConcurrentHashMap<>();
    /** Digested model sources of this run, by pack: a borrowed class asks for the same pack as its own entry. */
    private static final Map<String, String> treeDigests = new ConcurrentHashMap<>();
    /** Content of the model classes read from the class path this run, by class name; blank for one it does not hold. */
    private static final Map<String, String> compiledClasses = new ConcurrentHashMap<>();
    /** The remapped classes each module lists, by the location of the module. */
    private static final Map<String, Map<String, String>> remappedModules = new ConcurrentHashMap<>();
    /** The digest of an empty tree, which is what a game folder without loose meshes fingerprints to. */
    private static final String EMPTY_DIGEST = MuzzleMeasurementCache.hex(MuzzleMeasurementCache.newDigest());

    /** Forgets what was read and digested for a run; a run never sees the content of a pack change. */
    static void forget()
    {
        resetBundleLookup();
        clearModelSnapshots();
        lookupWorkers = null;
        confirmations = null;
    }

    /** Replaces what the mod confirms, which is otherwise read from its own resources. */
    static void confirmWith(MuzzleMeasurementConfirmations replacement)
    {
        confirmations = replacement;
    }

    private static MuzzleMeasurementConfirmations confirmations()
    {
        if (confirmations == null)
            confirmations = MuzzleMeasurementConfirmations.shipped();
        return confirmations;
    }

    /** Starts a run. Each module's measurement file is read on its first local cache miss. */
    static void load(List<IContentProvider> packs)
    {
        resetBundleLookup();
    }

    private static void resetBundleLookup()
    {
        bundles.clear();
        treeDigests.clear();
        compiledClasses.clear();
        remappedModules.clear();
        bundleReadNanos = 0;
        bundleVerificationNanos = 0;
        borrowedLookupNanos = 0;
        borrowedEntries = 0;
    }

    static void prepareVerification(List<IContentProvider> packs, ModelMuzzleMeasurement.ParallelMap workers)
    {
        // Archive lookups reuse the filesystem cache on the calling thread.
        lookupWorkers = packs.stream().anyMatch(IContentProvider::isArchive) ? null : workers;
    }

    static void clearModelSnapshots()
    {
        modelSnapshots.clear();
    }

    static void rememberModelSnapshot(Path root, List<ModelFile> files)
    {
        modelSnapshots.put(root, List.copyOf(files));
    }

    @Nullable
    private static Bundle find(IContentProvider pack)
    {
        if (!pack.isPreprocessed())
            return null;
        try
        {
            FileSystem fs = FileUtils.createFileSystem(pack);
            try
            {
                Path file = pack.getAssetsPath(fs).resolve(FILE_NAME);
                return bundles.computeIfAbsent(pack.getPath() + "!" + file, key -> read(file)).get(pack.getName());
            }
            finally
            {
                FileUtils.closeFileSystem(fs, pack);
            }
        }
        catch (RuntimeException e)
        {
            FlansLog.log.warn("Could not locate bundled muzzle measurements of '{}': {}", pack.getName(), e.toString());
            return null;
        }
    }

    private static Map<String, Bundle> read(Path file)
    {
        long start = System.nanoTime();
        try
        {
            return Files.isRegularFile(file) ? readBundles(file) : Map.of();
        }
        catch (IOException | RuntimeException e)
        {
            FlansLog.log.warn("Could not read bundled muzzle measurements '{}': {}", file, e.toString());
            return Map.of();
        }
        finally
        {
            bundleReadNanos += System.nanoTime() - start;
        }
    }

    private static Map<String, Bundle> readBundles(Path file) throws IOException
    {
        Stored stored = GSON.fromJson(Files.readString(file, StandardCharsets.UTF_8), Stored.class);
        if (stored == null || stored.version() != FORMAT_VERSION || stored.inputs() == null || stored.packs() == null)
        {
            FlansLog.log.info("Ignoring the bundled muzzle measurements '{}': they were written in another format", file);
            return Map.of();
        }
        return bundles(stored);
    }

    /** The entries of a file, each with the shared inputs of the file among its own. */
    private static Map<String, Bundle> bundles(Stored stored)
    {
        Map<String, Bundle> entries = new HashMap<>();
        stored.packs().forEach((name, bundle) ->
        {
            if (bundle != null && bundle.trees() != null && bundle.results() != null)
            {
                Map<String, String> inputs = new TreeMap<>(stored.inputs());
                inputs.putAll(bundle.inputs() == null ? Map.of() : bundle.inputs());
                entries.put(name, new Bundle(inputs, bundle.trees(), bundle.results()));
            }
        });
        return entries;
    }

    /** Whether this run measures for the modules, which replays no whole pack, only the types {@link MeasuredModels} knows as unchanged. */
    static boolean isExporting()
    {
        String target = System.getProperty(EXPORT_PROPERTY);
        return target != null && !target.isBlank();
    }

    /** Whether this run measures for the module of {@code pack}; the packs of other modules may replay what those ship. */
    private static boolean isExporting(IContentProvider pack)
    {
        Set<String> modules = exportedModules();
        return isExporting() && (modules.isEmpty() || modules.contains(moduleName(pack)));
    }

    /** The modules the export is limited to; empty when it covers all of them. */
    private static Set<String> exportedModules()
    {
        return Stream.of(System.getProperty(EXPORT_MODULES_PROPERTY, "").split(",")).map(String::trim).filter(module -> !module.isEmpty()).collect(Collectors.toSet());
    }

    /**
     * The measurements bundled for {@code pack}, where the run reads the content they were taken from.
     *
     * @param inputs
     *            what the run fingerprinted for the pack; a replay adds the model classes the bundled entry names, so
     *            that the local cache notices when one of them changes
     */
    @Nullable
    static MuzzleMeasurementCache.Results matching(IContentProvider pack, Map<String, String> inputs)
    {
        Bundle bundle = isExporting(pack) ? null : find(pack);
        if (bundle == null)
            return null;
        long start = System.nanoTime();
        try
        {
            Bundle confirmed = confirmations().confirmed(pack.getName(), bundle);
            // A released entry cannot tell that a class changed whose content only its confirmation names.
            if (confirmed == null || !namesMoreClassContent(confirmed, bundle))
            {
                MuzzleMeasurementCache.Results results = replay(pack, inputs, bundle);
                if (results != null)
                    return results;
            }
            return confirmed == null ? null : replay(pack, inputs, confirmed);
        }
        finally
        {
            bundleVerificationNanos += System.nanoTime() - start;
        }
    }

    @Nullable
    private static MuzzleMeasurementCache.Results replay(IContentProvider pack, Map<String, String> inputs, Bundle bundle)
    {
        MuzzleMeasurementCache.Results results = verify(pack, inputs, bundle);
        if (results != null)
        {
            inputs.keySet().removeIf(input -> input.startsWith(MuzzleMeasurementCache.MODEL_CLASS));
            for (String input : modelClasses(bundle.inputs()).keySet())
                inputs.put(input, MuzzleMeasurementCache.resolvedInput(pack, input.substring(MuzzleMeasurementCache.MODEL_CLASS.length())));
        }
        return results;
    }

    private static Map<String, String> modelClasses(Map<String, String> inputs)
    {
        Map<String, String> classes = new TreeMap<>(inputs);
        classes.keySet().removeIf(input -> !input.startsWith(MuzzleMeasurementCache.MODEL_CLASS));
        return classes;
    }

    private static boolean namesMoreClassContent(Bundle confirmed, Bundle shipped)
    {
        return modelClasses(confirmed.inputs()).entrySet().stream().filter(input -> MuzzleMeasurementCache.namesClassContent(input.getValue()))
            .anyMatch(input -> !MuzzleMeasurementCache.namesClassContent(shipped.inputs().getOrDefault(input.getKey(), "")));
    }

    @Nullable
    private static MuzzleMeasurementCache.Results verify(IContentProvider pack, Map<String, String> inputs, Bundle bundle)
    {
        if (!withoutLooseModels(inputs))
            return null;

        Map<String, String> expected = MuzzleMeasurementCache.comparableInputs(bundle.inputs(), bundle.inputs());
        Map<String, String> candidate = MuzzleMeasurementCache.comparableInputs(bundle.inputs(), guarded(inputs));
        List<String> borrowed = expected.keySet().stream().filter(input -> input.startsWith(MuzzleMeasurementCache.MODEL_CLASS)).toList();
        borrowed.forEach(expected::remove);
        // The inputs are shaped like the local entry that missed, whose borrowed classes may no longer be borrowed.
        candidate.keySet().removeIf(input -> input.startsWith(MuzzleMeasurementCache.MODEL_CLASS));
        if (!expected.equals(candidate) || !bundle.trees().equals(treeDigest(pack)))
            return null;

        return borrowed.isEmpty() || borrowedModelsMatch(pack, bundle, borrowed) ? bundle.results() : null;
    }

    private static boolean borrowedModelsMatch(IContentProvider pack, Bundle bundle, List<String> borrowed)
    {
        borrowedEntries++;
        long start = System.nanoTime();
        try
        {
            // Lookups are independent, and each resolver still searches packs in its usual order.
            if (lookupWorkers == null)
                return borrowed.stream().allMatch(input -> borrowedModelMatches(pack, bundle, input));
            return lookupWorkers.map(borrowed, input -> borrowedModelMatches(pack, bundle, input)).stream().allMatch(Boolean::booleanValue);
        }
        finally
        {
            borrowedLookupNanos += System.nanoTime() - start;
        }
    }

    private static boolean borrowedModelMatches(IContentProvider pack, Bundle bundle, String input)
    {
        String current = MuzzleMeasurementCache.resolvedInput(pack, input.substring(MuzzleMeasurementCache.MODEL_CLASS.length()));
        return MuzzleMeasurementCache.sameModelClass(bundle.inputs().get(input), current);
    }

    /**
     * Writes what this run measured where {@code -Dflansmod.muzzleExportDirectory} names where to put it:
     * one file per module whose measurements changed, and the confirmations of every other module. Packs of the flan folder and packs
     * that measure a model another pack ships are left out: no bundled entry can promise either.
     *
     * @param measuredModels
     *            what each type was measured with, which is written beside them for the next export
     */
    static void export(Map<IContentProvider, MuzzleMeasurementCache.Entry> entries, MeasuredModels measuredModels)
    {
        FlansLog.log.info("Checked {} bundled muzzle cache file(s) in {} ms.", bundles.size(), bundleReadNanos / 1_000_000L);
        FlansLog.log.info("Verified bundled muzzle measurement inputs in {} ms.", bundleVerificationNanos / 1_000_000L);
        FlansLog.log.info("Checked borrowed model classes for {} bundled muzzle cache entries in {} ms.", borrowedEntries, borrowedLookupNanos / 1_000_000L);
        try
        {
            if (isExporting())
                writeExport(entries, measuredModels, Paths.get(System.getProperty(EXPORT_PROPERTY)));
        }
        finally
        {
            clearModelSnapshots();
            lookupWorkers = null;
        }
    }

    private static void writeExport(Map<IContentProvider, MuzzleMeasurementCache.Entry> entries, MeasuredModels measuredModels, Path directory)
    {
        Map<String, Map<IContentProvider, MuzzleMeasurementCache.Entry>> byModule = new TreeMap<>();
        entries.forEach((pack, entry) ->
        {
            if (pack.isPreprocessed() && isExporting(pack))
                byModule.computeIfAbsent(moduleName(pack), ignored -> new HashMap<>()).put(pack, entry);
        });
        // An export of single modules leaves what the mod confirms for the others as it is.
        Set<String> exported = byModule.values().stream().flatMap(packs -> packs.keySet().stream()).map(IContentProvider::getName).collect(Collectors.toSet());
        MuzzleMeasurementConfirmations confirmed = exportedModules().isEmpty() ? new MuzzleMeasurementConfirmations() : confirmations().without(exported);
        List<String> unconfirmed = new ArrayList<>();
        byModule.forEach((module, packs) ->
        {
            Map<IContentProvider, Bundle> shipped = new HashMap<>();
            packs.keySet().forEach(pack -> shipped.put(pack, find(pack)));
            boolean same = packs.entrySet().stream().allMatch(pack -> sameResults(shipped.get(pack.getKey()), pack.getValue().results()));
            packs.forEach((pack, entry) -> measuredModels.store(pack, same ? shipped.get(pack).results() : entry.results()));
            if (same)
            {
                packs.entrySet().stream().filter(pack -> !confirm(confirmed, pack.getKey(), pack.getValue(), shipped.get(pack.getKey()))).forEach(pack -> unconfirmed.add(pack.getKey().getName()));
                FlansLog.log.info("The measurements '{}' ships still hold; its file stays as it is.", module);
            }
            else if (packs.values().stream().allMatch(entry -> isEmpty(entry.results())) && shipped.values().stream().allMatch(Objects::isNull))
                FlansLog.log.info("'{}' has nothing to measure and ships no measurements.", module);
            else
                writeModule(directory, module, packs);
        });
        // Without this file the export task stops before it stores anything.
        if (unconfirmed.isEmpty())
        {
            writeFile(directory.resolve(MeasuredModels.FILE_NAME), measuredModels.toJson(exportedModules().isEmpty()));
            writeFile(directory.resolve(MuzzleMeasurementConfirmations.FILE_NAME), confirmed.toJson());
        }
        else
            FlansLog.log.error("Cannot confirm {} alone: the measuring code or options changed since the other packs were confirmed. Export all packs.", unconfirmed);
    }

    /**
     * Confirms a shipped entry for the inputs of this run, unless it already holds for them by itself.
     *
     * @return false when it needs a confirmation that does not go with the ones of the other packs
     */
    private static boolean confirm(MuzzleMeasurementConfirmations confirmed, IContentProvider pack, MuzzleMeasurementCache.Entry entry, Bundle shipped)
    {
        boolean shippedHolds = verify(pack, entry.inputs(), shipped) != null;
        String typeValues = entry.inputs().get(MuzzleMeasurementCache.TYPE_VALUES);
        boolean namesTypeValues = typeValues == null || shipped.inputs().containsKey(MuzzleMeasurementCache.TYPE_VALUES);
        boolean namesMeasuringCode = !MuzzleMeasurementCache.recordsMeasuringCode(entry.inputs()) || MuzzleMeasurementCache.recordsMeasuringCode(shipped.inputs());
        if (shippedHolds && namesTypeValues && namesMeasuringCode && modelClasses(shipped.inputs()).equals(modelClasses(entry.inputs())))
            return true;
        // An export takes every pack apart into its models, so the entry names all it depends on.
        Map<String, String> current = guarded(entry.inputs());
        return confirmed.add(pack.getName(), shipped, MuzzleMeasurementCache.comparableInputs(current, current), treeDigest(pack));
    }

    /** What the module of a pack ships for it; nothing when it ships no measurements. */
    static MuzzleMeasurementCache.Results shippedResults(IContentProvider pack)
    {
        Bundle bundle = find(pack);
        return bundle == null ? new MuzzleMeasurementCache.Results() : bundle.results();
    }

    /** Digests what is replayed of {@code results}. */
    static String resultsDigest(MuzzleMeasurementCache.Results results)
    {
        MessageDigest digest = MuzzleMeasurementCache.newDigest();
        MuzzleMeasurementCache.update(digest, GSON.toJson(measurements(results)));
        return MuzzleMeasurementCache.hex(digest);
    }

    private static boolean sameResults(@Nullable Bundle shipped, MuzzleMeasurementCache.Results measured)
    {
        return shipped != null && sameValues(measurements(shipped.results()), measurements(measured));
    }

    /** What is replayed, without the counts of measured and failed models that only the log names. */
    private static JsonElement measurements(MuzzleMeasurementCache.Results results)
    {
        MuzzleMeasurementCache.Results replayed = new MuzzleMeasurementCache.Results();
        replayed.addAll(results);
        return GSON.toJsonTree(replayed);
    }

    private static boolean sameValues(JsonElement first, JsonElement second)
    {
        if (first instanceof JsonObject firstObject && second instanceof JsonObject secondObject)
            return firstObject.keySet().equals(secondObject.keySet()) && firstObject.keySet().stream().allMatch(key -> sameValues(firstObject.get(key), secondObject.get(key)));
        if (first instanceof JsonArray firstArray && second instanceof JsonArray secondArray)
            return firstArray.size() == secondArray.size() && IntStream.range(0, firstArray.size()).allMatch(index -> sameValues(firstArray.get(index), secondArray.get(index)));
        if (first instanceof JsonPrimitive firstValue && second instanceof JsonPrimitive secondValue && firstValue.isNumber() && secondValue.isNumber())
            return firstValue.equals(secondValue) || Math.abs(firstValue.getAsDouble() - secondValue.getAsDouble()) <= SAME_VALUE;
        return first.equals(second);
    }

    private static boolean isEmpty(MuzzleMeasurementCache.Results results)
    {
        return GSON.toJsonTree(results).equals(GSON.toJsonTree(new MuzzleMeasurementCache.Results()));
    }

    private static void writeModule(Path directory, String module, Map<IContentProvider, MuzzleMeasurementCache.Entry> packs)
    {
        Map<String, String> sharedInputs = new TreeMap<>();
        Map<String, Bundle> bundled = new TreeMap<>();
        packs.forEach((pack, entry) ->
        {
            Map<String, String> own = new TreeMap<>();
            guarded(MuzzleMeasurementCache.comparableInputs(entry.inputs(), entry.inputs())).forEach((key, value) -> (isShared(key) ? sharedInputs : own).put(key, value));
            bundled.put(pack.getName(), new Bundle(own, treeDigest(pack), entry.results()));
        });
        writeFile(directory.resolve(module + ".json"), GSON.toJson(new Stored(FORMAT_VERSION, sharedInputs, bundled)));
        FlansLog.log.info("Exported the measurements of {} pack(s) of '{}'.", bundled.size(), module);
    }

    /** Whether an input is the same for every pack of a run, so a file names it once. */
    static boolean isShared(String input)
    {
        return KEY_OPTIONS.equals(input) || MuzzleMeasurementCache.isCode(input);
    }

    private static void writeFile(Path file, String json)
    {
        try
        {
            Files.createDirectories(file.getParent());
            Files.writeString(file, json, StandardCharsets.UTF_8);
        }
        catch (IOException | RuntimeException e)
        {
            FlansLog.log.error("Could not export muzzle measurements to {}: {}", file, e.toString());
        }
    }

    /**
     * Why a bundled file is no longer the one this code would write, for the build to report. A module
     * that ships no measurements yet is no fault and reports nothing.
     */
    static List<String> staleReasons(Path file, Map<String, String> codeInputs, MuzzleMeasurementConfirmations confirmations)
    {
        if (!Files.isRegularFile(file))
            return List.of();
        Stored stored;
        try
        {
            stored = GSON.fromJson(Files.readString(file, StandardCharsets.UTF_8), Stored.class);
        }
        catch (IOException | RuntimeException e)
        {
            return List.of("cannot be read: " + e);
        }
        if (stored == null || stored.inputs() == null || stored.packs() == null)
            return List.of("holds no measurements");
        List<String> reasons = new ArrayList<>();
        if (stored.version() != FORMAT_VERSION)
            reasons.add("was written in format " + stored.version() + ", and this build reads " + FORMAT_VERSION);
        Map<String, String> measuredBy = codeOf(stored.inputs(), stored.inputs());
        Map<String, String> current = codeOf(stored.inputs(), codeInputs);
        if (!measuredBy.equals(current) && !confirmedFor(codeInputs, bundles(stored), confirmations))
            reasons.add("was measured by other code: " + changedCode(measuredBy, current));
        if (stored.packs().isEmpty())
            reasons.add("names no pack");
        return reasons;
    }

    /**
     * Whether the mod confirms every pack of a file for the current measuring code. An entry without results saves no
     * measuring; it may even be left over from a pack that was renamed since, which no export confirms any more.
     */
    private static boolean confirmedFor(Map<String, String> code, Map<String, Bundle> packs, MuzzleMeasurementConfirmations confirmations)
    {
        return packs.entrySet().stream().filter(pack -> !isEmpty(pack.getValue().results())).allMatch(pack ->
        {
            Bundle confirmed = confirmations.confirmed(pack.getKey(), pack.getValue());
            return confirmed != null && codeOf(confirmed.inputs(), confirmed.inputs()).equals(codeOf(confirmed.inputs(), code));
        });
    }

    /** The measuring code among {@code inputs}, in the form {@code recorded} depends on. */
    private static Map<String, String> codeOf(Map<String, String> recorded, Map<String, String> inputs)
    {
        Map<String, String> code = MuzzleMeasurementCache.comparableInputs(recorded, inputs);
        code.keySet().removeIf(input -> !MuzzleMeasurementCache.isCode(input));
        return code;
    }

    /** The classes whose measurements would come out differently now, shortest names first. */
    private static String changedCode(Map<String, String> stored, Map<String, String> current)
    {
        Set<String> keys = new java.util.TreeSet<>(stored.keySet());
        keys.addAll(current.keySet());
        List<String> changed = keys.stream().filter(key -> !Objects.equals(stored.get(key), current.get(key))).map(MuzzleMeasurementCache::codeClass).toList();
        return String.join(", ", changed);
    }

    /** The source set or jar a bundled pack comes from, which is how the build knows where to keep its file. */
    private static String moduleName(IContentProvider pack)
    {
        Path path = pack.getPath().getFileName();
        return path == null ? "unknown" : path.toString();
    }

    /** The inputs a bundled entry stands or falls by; the rest is content {@link #treeDigest} covers. */
    private static Map<String, String> guarded(Map<String, String> inputs)
    {
        Map<String, String> guarded = new TreeMap<>();
        inputs.forEach((key, value) ->
        {
            if (KEY_OPTIONS.equals(key) || MuzzleMeasurementCache.isCode(key) || key.startsWith(PREFIX_DEFINITIONS) || key.equals(MuzzleMeasurementCache.TYPE_VALUES)
                || key.equals(MuzzleMeasurementCache.SEAT_GUN_INPUTS)
                || key.startsWith(MuzzleMeasurementCache.LEGACY_SEAT_GUN_DEFINITIONS)
                || key.startsWith(MuzzleMeasurementCache.MODEL_CLASS))
                guarded.put(key, value);
        });
        return guarded;
    }

    /** Whether the game folder holds no loose mesh, which a model of any pack may read instead of its own. */
    private static boolean withoutLooseModels(Map<String, String> inputs)
    {
        return inputs.entrySet().stream().filter(input -> input.getKey().startsWith(PREFIX_LOOSE_MODELS)).allMatch(input -> EMPTY_DIGEST.equals(input.getValue()));
    }

    /**
     * Digests the model sources a pack ships, by content and without its location: the relative name,
     * size and checksum of every class, source and mesh file below each of its model roots.
     */
    static String treeDigest(IContentProvider pack)
    {
        return treeDigests.computeIfAbsent(pack.getName() + "!" + pack.getPath(), ignored -> digestTrees(pack, BundledMuzzleMeasurements::relevant));
    }

    /** Digests the meshes among the model sources of a pack, which any of its models may read, as {@link #treeDigest} does. */
    static String meshDigest(IContentProvider pack)
    {
        return treeDigests.computeIfAbsent("meshes " + pack.getName() + "!" + pack.getPath(), ignored -> digestTrees(pack, name -> MuzzleMeasurementCache.mesh(name.toLowerCase(Locale.ROOT))));
    }

    /**
     * Size and checksum of a model class on the class path, where the classes of the mod and its modules are, or null
     * when it holds none of that name. A remapped class counts as the one it was compiled from.
     */
    @Nullable
    static String compiledClassContent(String className)
    {
        String content = compiledClasses.computeIfAbsent(className, BundledMuzzleMeasurements::readCompiledClass);
        return content.isEmpty() ? null : content;
    }

    private static String readCompiledClass(String className)
    {
        String resource = className.replace('.', '/') + ".class";
        // The loader ClassLoaderUtils finds these classes with.
        URL location = Thread.currentThread().getContextClassLoader().getResource(resource);
        if (location == null)
            return "";
        try (InputStream in = location.openStream())
        {
            byte[] bytes = in.readAllBytes();
            CRC32 checksum = new CRC32();
            checksum.update(bytes);
            String content = bytes.length + " " + checksum.getValue();
            String module = location.toString().substring(0, location.toString().length() - resource.length());
            return remappedModules.computeIfAbsent(module, BundledMuzzleMeasurements::readRemappedModule).getOrDefault(content, content);
        }
        catch (IOException | RuntimeException e)
        {
            // Never replay a measurement whose model class could not be read.
            FlansLog.log.warn("Could not read the model class '{}': {}", className, e.toString());
            return "unreadable " + UUID.randomUUID();
        }
    }

    /** The list a finished jar holds beside its classes; a development run has none. */
    private static Map<String, String> readRemappedModule(String module)
    {
        try (InputStream in = URI.create(module + "assets/flansmod/" + REMAPPED_FILE_NAME).toURL().openStream())
        {
            return readRemapped(new String(in.readAllBytes(), StandardCharsets.UTF_8));
        }
        catch (IOException | RuntimeException e)
        {
            FlansLog.log.debug("No remapped model classes listed in {}: {}", module, e.toString());
            return Map.of();
        }
    }

    private static String digestTrees(IContentProvider pack, Predicate<String> counts)
    {
        MessageDigest digest = MuzzleMeasurementCache.newDigest();
        try
        {
            if (pack instanceof PackagedContentProvider packaged && packaged.isArchive())
                archiveTrees(digest, packaged, counts);
            else
                directoryTrees(digest, pack, counts);
        }
        catch (IOException | RuntimeException e)
        {
            // Never replay a measurement whose model sources could not be read.
            FlansLog.log.warn("Could not digest the model sources of '{}': {}", pack.getName(), e.toString());
            return "unreadable " + pack.getName();
        }
        return MuzzleMeasurementCache.hex(digest);
    }

    private static void archiveTrees(MessageDigest digest, PackagedContentProvider pack, Predicate<String> counts) throws IOException
    {
        List<String> roots = new ArrayList<>();
        roots.add(pack.getArchiveModelsRoot());
        roots.add(pack.getArchiveAssetsRoot() + "/models");
        roots.add(pack.getArchiveLocalAssetsRoot() == null ? null : pack.getArchiveLocalAssetsRoot() + "/models");
        try (ZipFile archive = new ZipFile(pack.getPath().toFile()))
        {
            ZipEntry remapped = archive.getEntry(trimLeadingSlash(pack.getArchiveAssetsRoot()) + "/" + REMAPPED_FILE_NAME);
            Map<String, String> compiled = remapped == null ? Map.of() : readRemapped(new String(archive.getInputStream(remapped).readAllBytes(), StandardCharsets.UTF_8));
            for (int root = 0; root < roots.size(); root++)
            {
                String prefix = roots.get(root) == null ? null : trimLeadingSlash(roots.get(root)) + "/";
                if (prefix == null)
                    continue;
                String label = TREE_LABELS.get(root);
                List<? extends ZipEntry> entries = archive.stream().filter(entry -> !entry.isDirectory() && entry.getName().startsWith(prefix) && counts.test(entry.getName()))
                    .sorted(java.util.Comparator.comparing(ZipEntry::getName)).toList();
                for (ZipEntry entry : entries)
                    updateTreeDigest(digest, label, entry.getName().substring(prefix.length()), entry.getSize(), entry.getCrc(), compiled);
            }
        }
    }

    private static void directoryTrees(MessageDigest digest, IContentProvider pack, Predicate<String> counts) throws IOException
    {
        List<Path> roots = new ArrayList<>();
        roots.add(pack.getModelPath("Model", null).getParent());
        List<Path> assets = pack.getAssetsPaths(null);
        roots.add(assets.get(0).resolve("models"));
        roots.add(assets.size() > 1 ? assets.get(1).resolve("models") : null);
        Path remapped = assets.get(0).resolve(REMAPPED_FILE_NAME);
        Map<String, String> compiled = pack.isPreprocessed() && Files.isRegularFile(remapped) ? readRemapped(Files.readString(remapped, StandardCharsets.UTF_8)) : Map.of();
        for (int root = 0; root < roots.size(); root++)
        {
            Path directory = roots.get(root);
            if (directory == null)
                continue;
            String label = TREE_LABELS.get(root);
            List<ModelFile> snapshot = modelSnapshots.get(directory);
            if (snapshot != null)
            {
                for (ModelFile file : snapshot.stream().filter(file -> counts.test(file.path().getFileName().toString())).toList())
                    updateTreeDigest(digest, label, relativeName(directory, file.path()), file.size(), file.crc() == null ? checksum(file.path()) : file.crc(), compiled);
            }
            else if (Files.isDirectory(directory))
            {
                for (Path file : files(directory, counts))
                    updateTreeDigest(digest, label, relativeName(directory, file), Files.size(file), checksum(file), compiled);
            }
        }
    }

    /** A remapped class counts with the size and checksum it was compiled with, as it did when it was measured. */
    private static void updateTreeDigest(MessageDigest digest, String label, String name, long size, long crc, Map<String, String> compiled)
    {
        String content = size + " " + crc;
        MuzzleMeasurementCache.update(digest, label + "|" + name + " " + compiled.getOrDefault(content, content));
    }

    private static String relativeName(Path directory, Path file)
    {
        return directory.relativize(file).toString().replace('\\', '/');
    }

    private static Map<String, String> readRemapped(String json)
    {
        Map<String, String> compiled = GSON.fromJson(json, new TypeToken<Map<String, String>>()
        {}.getType());
        return compiled == null ? Map.of() : compiled;
    }

    private static List<Path> files(Path directory, Predicate<String> counts) throws IOException
    {
        try (var paths = Files.walk(directory))
        {
            return paths.filter(Files::isRegularFile).filter(file -> counts.test(file.getFileName().toString())).sorted().toList();
        }
    }

    private static long checksum(Path file) throws IOException
    {
        CRC32 checksum = new CRC32();
        try (InputStream in = Files.newInputStream(file))
        {
            byte[] buffer = new byte[8192];
            int length;
            while ((length = in.read(buffer)) != -1)
                checksum.update(buffer, 0, length);
        }
        return checksum.getValue();
    }

    private static boolean relevant(String name)
    {
        return MuzzleMeasurementCache.relevant(name.toLowerCase(Locale.ROOT), false, false);
    }

    private static String trimLeadingSlash(String path)
    {
        return path.startsWith("/") ? path.substring(1) : path;
    }
}
