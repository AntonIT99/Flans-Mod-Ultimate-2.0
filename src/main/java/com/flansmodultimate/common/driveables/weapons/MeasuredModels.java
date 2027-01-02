package com.flansmodultimate.common.driveables.weapons;

import com.flansmodultimate.common.types.InfoType;
import com.flansmodultimate.content.IContentProvider;
import com.flansmodultimate.util.FlansLog;
import com.flansmodultimate.util.ModelClassResolver.ModelClassLocation;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;

/**
 * What each type was measured with when the modules got the measurements they ship, so that an export measures only the
 * types whose model or measured values are new or changed.
 *
 * <p>
 * The file is kept in the repository for exports alone and ships with nothing. It holds for the exact results it was
 * written with: types whose module ships others are measured again.
 * </p>
 */
@RequiredArgsConstructor(access = AccessLevel.PRIVATE)
final class MeasuredModels
{
    /** Name of the file an export writes. */
    static final String FILE_NAME = "muzzle-measured-models.json";
    /** Names the file of the previous export, on the run that exports. */
    private static final String PREVIOUS_PROPERTY = "flansmod.muzzleMeasuredModels";
    /** Raised whenever what is recorded, or how it is digested, changes. */
    private static final int FORMAT_VERSION = 1;
    /** Enough of a digest to tell two models apart, at half the size of the file. */
    private static final int DIGEST_LENGTH = 32;
    private static final Gson GSON = new GsonBuilder().create();
    private static final Gson PRETTY_GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    /** The results a pack shipped after the export, by digest, and what each type was measured with. */
    private record Pack(String results, Map<String, String> types)
    {}

    private record Stored(int version, Map<String, String> inputs, Map<String, Pack> packs)
    {}

    /** The measuring code and options, which every measurement depends on. */
    private final Map<String, String> inputs;
    private final List<MeasuringCodeDigests.ParsedClass> measuringCode;
    /** What the previous export recorded, and the packs this one stored. */
    private final Map<String, Pack> previous = new TreeMap<>();
    private final Map<String, Pack> stored = new TreeMap<>();
    /** The shipped results {@link #previous} holds for, by pack name; empty for a pack that ships others. */
    private final Map<String, Optional<MuzzleMeasurementCache.Results>> shipped = new HashMap<>();
    /** What this run measures each type with, by pack name and type. */
    private final Map<String, Map<String, String>> recorded = new HashMap<>();

    /** What the previous export recorded, as far as it holds for the measuring code and options of this run. */
    static MeasuredModels read(MuzzleMeasurementCache.Fingerprints fingerprints)
    {
        return BundledMuzzleMeasurements.isExporting() ? of(fingerprints.shared()) : new MeasuredModels(Map.of(), List.of());
    }

    /** As {@link #read}, for the measuring code and options among {@code inputs}. */
    static MeasuredModels of(Map<String, String> inputs)
    {
        MeasuredModels result = new MeasuredModels(inputs, MuzzleMeasurementCache.measuringClasses());
        String file = System.getProperty(PREVIOUS_PROPERTY, "");
        if (file.isBlank() || !Files.isRegularFile(Paths.get(file)))
        {
            FlansLog.log.info("No record of what the models were measured with; measuring all of them.");
            return result;
        }
        try
        {
            Stored stored = GSON.fromJson(Files.readString(Paths.get(file), StandardCharsets.UTF_8), Stored.class);
            if (stored == null || stored.version() != FORMAT_VERSION || stored.inputs() == null || stored.packs() == null)
                FlansLog.log.info("The record of what the models were measured with has another format; measuring all of them.");
            else if (!stored.inputs().equals(result.inputs))
                FlansLog.log.info("The measuring code or options changed; measuring every model again.");
            else
                result.previous.putAll(stored.packs());
        }
        catch (IOException | RuntimeException e)
        {
            FlansLog.log.warn("Could not read what the models were measured with, so all of them are measured: {}", e.toString());
        }
        return result;
    }

    /** All the model at {@code location} is built from, by digest. */
    String modelDigest(ModelClassLocation location)
    {
        MessageDigest digest = MuzzleMeasurementCache.newDigest();
        MuzzleMeasurementCache.update(digest, location.contentPack().getName() + "!" + location.className() + "!" + location.ownClassFile());
        try
        {
            MuzzleMeasurementCache.update(digest, ModelSources.digest(location, measuringCode));
        }
        catch (IOException | RuntimeException e)
        {
            // Never keep a measurement whose model could not be read.
            FlansLog.log.warn("Could not read what the model class '{}' is built from: {}", location.className(), e.toString());
            MuzzleMeasurementCache.update(digest, UUID.randomUUID().toString());
        }
        return MuzzleMeasurementCache.hex(digest);
    }

    /** All a type is measured with beside the measuring code and options: its model and the values read from it. */
    static String typeDigest(InfoType type, String className, String modelDigest, MuzzleMeasurementCache.Fingerprints fingerprints)
    {
        MessageDigest digest = MuzzleMeasurementCache.newDigest();
        MuzzleMeasurementCache.update(digest, className + " " + type.getContentPack().isPreprocessed());
        MuzzleMeasurementCache.update(digest, modelDigest);
        MuzzleMeasurementCache.update(digest, fingerprints.typeValue(type));
        return MuzzleMeasurementCache.hex(digest).substring(0, DIGEST_LENGTH);
    }

    /** The results the module of a type ships for it, or null when it is new or was measured with something else. */
    @Nullable
    MuzzleMeasurementCache.Results unchanged(InfoType type, String measuredWith)
    {
        IContentProvider contentPack = type.getContentPack();
        Pack pack = previous.get(contentPack.getName());
        if (pack == null || pack.types() == null || !measuredWith.equals(pack.types().get(type.getOriginalShortName())))
            return null;
        return shipped
            .computeIfAbsent(contentPack.getName(),
                ignored -> Optional.of(BundledMuzzleMeasurements.shippedResults(contentPack)).filter(results -> BundledMuzzleMeasurements.resultsDigest(results).equals(pack.results())))
            .map(results -> results.of(MuzzleMeasurementCache.typeKey(type))).orElse(null);
    }

    void remember(InfoType type, String measuredWith)
    {
        recorded.computeIfAbsent(type.getContentPack().getName(), ignored -> new TreeMap<>()).put(type.getOriginalShortName(), measuredWith);
    }

    /** Lets the next export measure a type again, because this one failed to. */
    void forget(InfoType type)
    {
        Map<String, String> types = recorded.get(type.getContentPack().getName());
        if (types != null)
            types.remove(type.getOriginalShortName());
    }

    /** Takes over what this run measured a pack with, now that {@code results} are what its module ships. */
    void store(IContentProvider pack, MuzzleMeasurementCache.Results results)
    {
        stored.put(pack.getName(), new Pack(BundledMuzzleMeasurements.resultsDigest(results), recorded.getOrDefault(pack.getName(), Map.of())));
    }

    /**
     * @param allPacks
     *            the export covered every pack, so a pack it did not store is gone; otherwise the others stay as they are
     */
    String toJson(boolean allPacks)
    {
        Map<String, Pack> packs = new TreeMap<>(allPacks ? Map.of() : previous);
        packs.putAll(stored);
        return PRETTY_GSON.toJson(new Stored(FORMAT_VERSION, inputs, packs)) + "\n";
    }
}
