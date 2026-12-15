package com.flansmodultimate.common.driveables.weapons;

import com.flansmodultimate.content.IContentProvider;
import com.flansmodultimate.content.PackagedContentProvider;
import com.flansmodultimate.util.FileUtils;
import com.flansmodultimate.util.FlansLog;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.io.InputStream;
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
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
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
 * Written by {@code gradlew exportMuzzleMeasurements}, which runs a dedicated server once and
 * stores what it measured in the modules; {@code checkMuzzleMeasurements} fails a build whose
 * measuring code or model sources have moved on since.
 * </p>
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class BundledMuzzleMeasurements
{
    /** Name of the file, in the shared assets of the module whose packs it measures. */
    static final String FILE_NAME = "muzzle-measurements.json";
    /** Raised whenever what is recorded, or how it is validated, changes. */
    static final int FORMAT_VERSION = 2;
    private static final Gson GSON = new GsonBuilder().create();
    private static final String KEY_OPTIONS = "options";
    private static final String PREFIX_CODE = "code ";
    private static final String PREFIX_DEFINITIONS = "definitions ";
    private static final String PREFIX_LOOSE_MODELS = "loose model resources ";
    /** Set on a development run that writes what it measured for the modules to ship. */
    private static final String EXPORT_PROPERTY = "flansmod.muzzleExportDirectory";
    /** The model roots of a pack, named so that a jar and a development folder label them alike. */
    private static final List<String> TREE_LABELS = List.of("models", "assets models", "local assets models");

    /** What one pack of the module was measured with, beside the shared inputs of the file. */
    private record Bundle(Map<String, String> inputs, String trees, MuzzleMeasurementCache.Results results)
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
    private static final Map<Path, List<ModelFile>> modelSnapshots = new ConcurrentHashMap<>();
    /** Digested model sources of this run, by pack: a borrowed class asks for the same pack as its own entry. */
    private static final Map<String, String> treeDigests = new ConcurrentHashMap<>();
    /** The digest of an empty tree, which is what a game folder without loose meshes fingerprints to. */
    private static final String EMPTY_DIGEST = MuzzleMeasurementCache.hex(MuzzleMeasurementCache.newDigest());

    /** Forgets what was read and digested for a run; a run never sees the content of a pack change. */
    static void forget()
    {
        resetBundleLookup();
        clearModelSnapshots();
        lookupWorkers = null;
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

    /** The measurements bundled for {@code pack}, where the run reads the content they were taken from. */
    @Nullable
    static MuzzleMeasurementCache.Results matching(IContentProvider pack, Map<String, String> inputs)
    {
        Bundle bundle = find(pack);
        if (bundle == null)
            return null;
        long start = System.nanoTime();
        try
        {
            return verify(pack, inputs, bundle);
        }
        finally
        {
            bundleVerificationNanos += System.nanoTime() - start;
        }
    }

    @Nullable
    private static MuzzleMeasurementCache.Results verify(IContentProvider pack, Map<String, String> inputs, Bundle bundle)
    {
        if (!withoutLooseModels(inputs))
            return null;

        Map<String, String> expected = new TreeMap<>(bundle.inputs());
        Map<String, String> candidate = MuzzleMeasurementCache.comparableInputs(expected, guarded(inputs));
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
        return bundle.inputs().get(input).equals(MuzzleMeasurementCache.resolvedInput(pack, input.substring(MuzzleMeasurementCache.MODEL_CLASS.length())));
    }

    /**
     * Writes what this run measured, one file per module, where
     * {@code -Dflansmod.muzzleExportDirectory} names where to put them. Packs of the flan folder and packs
     * that measure a model another pack ships are left out: no bundled entry can promise either.
     */
    static void export(Map<IContentProvider, MuzzleMeasurementCache.Entry> entries)
    {
        FlansLog.log.info("Checked {} bundled muzzle cache file(s) in {} ms.", bundles.size(), bundleReadNanos / 1_000_000L);
        FlansLog.log.info("Verified bundled muzzle measurement inputs in {} ms.", bundleVerificationNanos / 1_000_000L);
        FlansLog.log.info("Checked borrowed model classes for {} bundled muzzle cache entries in {} ms.", borrowedEntries, borrowedLookupNanos / 1_000_000L);
        String target = System.getProperty(EXPORT_PROPERTY);
        try
        {
            if (target != null && !target.isBlank())
                writeExport(entries, Paths.get(target));
        }
        finally
        {
            clearModelSnapshots();
            lookupWorkers = null;
        }
    }

    private static void writeExport(Map<IContentProvider, MuzzleMeasurementCache.Entry> entries, Path directory)
    {
        Map<String, Map<String, String>> sharedInputs = new TreeMap<>();
        Map<String, Map<String, Bundle>> byModule = new TreeMap<>();
        entries.forEach((pack, entry) ->
        {
            if (!pack.isPreprocessed())
                return;
            String module = moduleName(pack);
            Map<String, String> guarded = guarded(MuzzleMeasurementCache.comparableInputs(entry.inputs(), entry.inputs()));
            Map<String, String> shared = new TreeMap<>();
            Map<String, String> own = new TreeMap<>();
            guarded.forEach((key, value) -> (KEY_OPTIONS.equals(key) || key.startsWith(PREFIX_CODE) ? shared : own).put(key, value));
            sharedInputs.putIfAbsent(module, shared);
            byModule.computeIfAbsent(module, ignored -> new TreeMap<>()).put(pack.getName(), new Bundle(own, treeDigest(pack), entry.results()));
        });
        byModule.forEach((module, packs) ->
        {
            Path file = directory.resolve(module + ".json");
            try
            {
                Files.createDirectories(directory);
                Files.writeString(file, GSON.toJson(new Stored(FORMAT_VERSION, sharedInputs.get(module), packs)), StandardCharsets.UTF_8);
                FlansLog.log.info("Exported the measurements of {} pack(s) of '{}' to {}", packs.size(), module, file);
            }
            catch (IOException | RuntimeException e)
            {
                FlansLog.log.error("Could not export the measurements of '{}' to {}: {}", module, file, e.toString());
            }
        });
    }

    /**
     * Why a bundled file is no longer the one this code would write, for the build to report. A module
     * that ships no measurements yet is no fault and reports nothing.
     */
    static List<String> staleReasons(Path file, Map<String, String> codeInputs)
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
        Map<String, String> measuredBy = new TreeMap<>();
        stored.inputs().forEach((key, value) ->
        {
            if (key.startsWith(PREFIX_CODE))
                measuredBy.put(key, value);
        });
        Map<String, String> current = new TreeMap<>(codeInputs);
        if (!measuredBy.equals(current))
            reasons.add("was measured by other code: " + changedCode(measuredBy, current));
        if (stored.packs().isEmpty())
            reasons.add("names no pack");
        return reasons;
    }

    /** The classes whose measurements would come out differently now, shortest names first. */
    private static String changedCode(Map<String, String> stored, Map<String, String> current)
    {
        Set<String> keys = new java.util.TreeSet<>(stored.keySet());
        keys.addAll(current.keySet());
        List<String> changed = keys.stream().filter(key -> !java.util.Objects.equals(stored.get(key), current.get(key))).map(key -> key.substring(PREFIX_CODE.length())).toList();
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
            if (KEY_OPTIONS.equals(key) || key.startsWith(PREFIX_CODE) || key.startsWith(PREFIX_DEFINITIONS) || key.equals(MuzzleMeasurementCache.SEAT_GUN_INPUTS)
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
        return treeDigests.computeIfAbsent(pack.getName() + "!" + pack.getPath(), ignored -> digestTrees(pack));
    }

    private static String digestTrees(IContentProvider pack)
    {
        MessageDigest digest = MuzzleMeasurementCache.newDigest();
        try
        {
            if (pack instanceof PackagedContentProvider packaged && packaged.isArchive())
                archiveTrees(digest, packaged);
            else
                directoryTrees(digest, pack);
        }
        catch (IOException | RuntimeException e)
        {
            // Never replay a measurement whose model sources could not be read.
            FlansLog.log.warn("Could not digest the model sources of '{}': {}", pack.getName(), e.toString());
            return "unreadable " + pack.getName();
        }
        return MuzzleMeasurementCache.hex(digest);
    }

    private static void archiveTrees(MessageDigest digest, PackagedContentProvider pack) throws IOException
    {
        List<String> roots = new ArrayList<>();
        roots.add(pack.getArchiveModelsRoot());
        roots.add(pack.getArchiveAssetsRoot() + "/models");
        roots.add(pack.getArchiveLocalAssetsRoot() == null ? null : pack.getArchiveLocalAssetsRoot() + "/models");
        try (ZipFile archive = new ZipFile(pack.getPath().toFile()))
        {
            for (int root = 0; root < roots.size(); root++)
            {
                String prefix = roots.get(root) == null ? null : trimLeadingSlash(roots.get(root)) + "/";
                if (prefix == null)
                    continue;
                String label = TREE_LABELS.get(root);
                List<? extends ZipEntry> entries = archive.stream().filter(entry -> !entry.isDirectory() && entry.getName().startsWith(prefix) && relevant(entry.getName()))
                    .sorted(java.util.Comparator.comparing(ZipEntry::getName)).toList();
                for (ZipEntry entry : entries)
                    MuzzleMeasurementCache.update(digest, label + "|" + entry.getName().substring(prefix.length()) + " " + entry.getSize() + " " + entry.getCrc());
            }
        }
    }

    private static void directoryTrees(MessageDigest digest, IContentProvider pack) throws IOException
    {
        List<Path> roots = new ArrayList<>();
        roots.add(pack.getModelPath("Model", null).getParent());
        List<Path> assets = pack.getAssetsPaths(null);
        roots.add(assets.get(0).resolve("models"));
        roots.add(assets.size() > 1 ? assets.get(1).resolve("models") : null);
        for (int root = 0; root < roots.size(); root++)
        {
            Path directory = roots.get(root);
            if (directory == null)
                continue;
            String label = TREE_LABELS.get(root);
            List<ModelFile> snapshot = modelSnapshots.get(directory);
            if (snapshot != null)
            {
                for (ModelFile file : snapshot)
                    updateTreeDigest(digest, label, directory, file.path(), file.size(), file.crc() == null ? checksum(file.path()) : file.crc());
            }
            else if (Files.isDirectory(directory))
            {
                for (Path file : files(directory))
                    updateTreeDigest(digest, label, directory, file, Files.size(file), checksum(file));
            }
        }
    }

    private static void updateTreeDigest(MessageDigest digest, String label, Path directory, Path file, long size, long crc)
    {
        MuzzleMeasurementCache.update(digest, label + "|" + directory.relativize(file).toString().replace('\\', '/') + " " + size + " " + crc);
    }

    private static List<Path> files(Path directory) throws IOException
    {
        try (var paths = Files.walk(directory))
        {
            return paths.filter(Files::isRegularFile).filter(file -> relevant(file.getFileName().toString())).sorted().toList();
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
