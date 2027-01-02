package com.flansmodultimate.common.driveables.weapons;

import com.flansmodultimate.common.types.*;
import com.flansmodultimate.content.IContentProvider;
import com.flansmodultimate.util.*;
import com.flansmodultimate.util.ModelClassResolver.ModelClassLocation;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.apache.commons.lang3.StringUtils;

import java.util.*;

/**
 * Decides which models a launch or an export measures, and has {@link ModelMuzzleMeasurement} measure them.
 *
 * <p>
 * The results are kept by {@link MuzzleMeasurementCache}: a restart on unchanged content replays them instead of loading
 * and measuring every model again. An export measures only the types {@link MeasuredModels} knows as new or changed. The
 * debug report on trusted packs only comes from a pass that actually measures.
 * </p>
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class MuzzleMeasurementRun
{
    /**
     * Measures the models of {@code types}, or replays the last measurement when
     * none of the content it depends on has changed since.
     *
     * @param contentPacks
     *            every loaded content pack, which the cached results are keyed on
     * @param definitionDigests
     *            the digest of each pack's definitions as they were read, which spares the key reading them again
     * @param correctFlanFolderPacks
     *            move the muzzles of the flan folder packs onto the measured ones
     */
    public static void measure(List<InfoType> types, List<IContentProvider> contentPacks, Map<IContentProvider, String> definitionDigests, boolean correctFlanFolderPacks,
        ModelMuzzleMeasurement.ParallelMap workers)
    {
        long startTime = System.currentTimeMillis();
        // Which lines are trusted follows from the pack and the option alone, so it is decided afresh every run.
        for (InfoType type : types)
        {
            if (type instanceof AAGunType aaGunType)
                aaGunType.setTrustBarrelLines(ModelMuzzleMeasurement.trustsDefinition(type, correctFlanFolderPacks));
        }

        MuzzleMeasurementCache.State state = MuzzleMeasurementCache.load();
        Map<String, MuzzleMeasurementCache.FileHash> previousFiles = new TreeMap<>(state.files);
        MuzzleMeasurementCache.Fingerprints fingerprints = MuzzleMeasurementCache.fingerprints(contentPacks, definitionDigests, types, correctFlanFolderPacks, state, workers);
        long fingerprintMillis = System.currentTimeMillis() - startTime;
        Map<IContentProvider, List<InfoType>> byPack = new HashMap<>();
        for (InfoType type : types)
            byPack.computeIfAbsent(type.getContentPack(), ignored -> new ArrayList<>()).add(type);
        Map<String, MuzzleMeasurementCache.Entry> next = new TreeMap<>();
        Map<IContentProvider, MuzzleMeasurementCache.Entry> recorded = new HashMap<>();
        int reusedModels = 0;
        int reusedPacks = 0;
        int measuredModels = 0;
        int measuredPacks = 0;
        int failed = 0;
        int borrowingPacks = 0;
        int bundledPacks = 0;

        // Resolving and loading a model class opens its pack archive several times over.
        try (FileUtils.ArchiveFileSystemCache ignored = FileUtils.cacheArchiveFileSystems())
        {
            BundledMuzzleMeasurements.load(contentPacks);
            MeasuredModels knownModels = MeasuredModels.read(fingerprints);
            Map<IContentProvider, MuzzleMeasurementCache.Entry> replayed = new HashMap<>();
            List<InfoType> toMeasure = new ArrayList<>();
            for (IContentProvider pack : fingerprints.packs())
            {
                MuzzleMeasurementCache.Entry stored = state.packs.get(pack.getName());
                // Stored measurements are checked against the inputs they were recorded with.
                Map<String, String> inputs = fingerprints.like(stored, pack);
                MuzzleMeasurementCache.Results results = MuzzleMeasurementCache.matching(stored, inputs);
                if (results == null)
                {
                    // A pack read for the first time still has the measurements its own module ships.
                    results = BundledMuzzleMeasurements.matching(pack, inputs);
                    bundledPacks += results != null ? 1 : 0;
                }
                if (results != null)
                    replayed.put(pack, new MuzzleMeasurementCache.Entry(inputs, results));
                else
                {
                    if (!BundledMuzzleMeasurements.isExporting())
                        FlansLog.log.info("Measuring models for {}: {}.", pack.getName(), MuzzleMeasurementCache.changedInputs(stored, inputs));
                    toMeasure.addAll(byPack.getOrDefault(pack, List.of()));
                }
            }
            Map<InfoType, Outcome> outcomes = BundledMuzzleMeasurements.isExporting() ? measureChanged(jobs(toMeasure), correctFlanFolderPacks, fingerprints, knownModels, workers)
                : measureInParallel(jobs(toMeasure), correctFlanFolderPacks, workers);

            for (IContentProvider pack : fingerprints.packs())
            {
                List<InfoType> packTypes = byPack.getOrDefault(pack, List.of());
                MuzzleMeasurementCache.Entry entry = replayed.get(pack);
                if (entry != null)
                {
                    MuzzleMeasurementCache.apply(entry.results(), packTypes);
                    reusedModels += entry.results().models;
                    reusedPacks++;
                }
                else
                {
                    entry = measuredEntry(pack, packTypes, outcomes, fingerprints);
                    measuredModels += entry.results().models;
                    measuredPacks++;
                    failed += entry.results().failed;
                    borrowingPacks += MuzzleMeasurementCache.borrowsModels(entry) ? 1 : 0;
                }
                next.put(pack.getName(), entry);
                recorded.put(pack, entry);
            }
            BundledMuzzleMeasurements.export(recorded, knownModels);
        }
        // An unchanged warm launch only reads the cache; refreshed file stamps are saved after a rebuild.
        if (measuredPacks > 0 || !next.keySet().equals(state.packs.keySet()) || !previousFiles.equals(state.files))
        {
            state.packs.clear();
            state.packs.putAll(next);
            MuzzleMeasurementCache.save(state);
        }
        if (BundledMuzzleMeasurements.isExporting())
            FlansLog.log.info("Exported the measurements of {} model(s) from {} pack(s) in {} ms, {} type(s) could not be measured.", measuredModels, measuredPacks,
                System.currentTimeMillis() - startTime, failed);
        else
        {
            FlansLog.log.info(
                "Reused cached measurements of {} model(s) from {} pack(s); measured {} model(s) from {} pack(s) in {} ms (cache checks: {} ms), {} type(s) could not be measured. Delete {} to measure everything again.",
                reusedModels, reusedPacks, measuredModels, measuredPacks, System.currentTimeMillis() - startTime, fingerprintMillis, failed, MuzzleMeasurementCache.file());
        }
        if (bundledPacks > 0)
            FlansLog.log.info("{} of the reused pack(s) were read from the measurements their own module ships.", bundledPacks);
        if (borrowingPacks > 0)
            FlansLog.log.info("{} of the measured pack(s) use a model class they do not ship themselves; they are measured again when that class moves or changes.", borrowingPacks);
    }

    /** Gathers what the jobs measured for one pack, under the inputs those measurements stay valid for. */
    private static MuzzleMeasurementCache.Entry measuredEntry(IContentProvider pack, List<InfoType> packTypes, Map<InfoType, Outcome> outcomes, MuzzleMeasurementCache.Fingerprints fingerprints)
    {
        MuzzleMeasurementCache.Results results = new MuzzleMeasurementCache.Results();
        Set<ModelClassLocation> packModels = new HashSet<>();
        Set<String> borrowedModelClasses = new TreeSet<>();
        for (InfoType type : packTypes)
        {
            Outcome outcome = outcomes.get(type);
            if (outcome != null)
            {
                results.addAll(outcome.results());
                if (!outcome.ownModel())
                    borrowedModelClasses.add(outcome.className());
                if (outcome.loaded())
                    packModels.add(outcome.location());
                if (outcome.failed())
                    results.failed++;
            }
        }
        results.models = packModels.size();
        // A pack that measured only its own class files stays valid whatever happens to the other packs.
        // One that read another pack's model stays valid while that class resolves to the same content.
        return new MuzzleMeasurementCache.Entry(fingerprints.borrowing(pack, borrowedModelClasses), results);
    }

    /** Every type that one model class is measured for; the model is built once for all of them. */
    private record Job(ModelClassLocation location, String className, List<InfoType> types)
    {
        /**
         * A class file of the type's own pack, or a compatibility class of the mod that is chosen before other packs
         * are searched. Anything else was looked for in the other packs, found there or not.
         */
        boolean isOwnModelOf(InfoType type)
        {
            return location.contentPack().equals(type.getContentPack()) && (location.ownClassFile() || !location.className().equals(className));
        }
    }

    /**
     * What measuring one type produced.
     *
     * @param ownModel
     *            the model class is one the type's own pack ships, or one of the mod's that no pack can stand in for:
     *            no other pack has a part in the result
     */
    private record Outcome(ModelClassLocation location, String className, MuzzleMeasurementCache.Results results, boolean loaded, boolean failed, boolean ownModel)
    {}

    /** One job per model class that {@code types} are measured on. */
    private static Collection<Job> jobs(List<InfoType> types)
    {
        Map<ModelClassLocation, Job> jobs = new LinkedHashMap<>();
        for (InfoType type : types)
        {
            String className = ModelMuzzleMeasurement.modelClassName(type);
            if (StringUtils.isBlank(className))
                continue;
            ModelClassLocation location = ModelClassResolver.find(type.getContentPack(), className, true);
            jobs.computeIfAbsent(location, key -> new Job(key, className, new ArrayList<>())).types().add(type);
        }
        return jobs.values();
    }

    /** What an export measures: only what is new or changed, with what the modules ship for everything else. */
    private static Map<InfoType, Outcome> measureChanged(Collection<Job> jobs, boolean correctFlanFolderPacks, MuzzleMeasurementCache.Fingerprints fingerprints, MeasuredModels knownModels,
        ModelMuzzleMeasurement.ParallelMap workers)
    {
        Map<InfoType, Outcome> outcomes = new HashMap<>();
        outcomes.putAll(measureInParallel(withoutUnchanged(jobs, fingerprints, knownModels, outcomes, workers), correctFlanFolderPacks, workers));
        outcomes.forEach((type, outcome) ->
        {
            if (outcome.failed())
                knownModels.forget(type);
        });
        return outcomes;
    }

    /**
     * Takes the types an export has nothing new to measure for out of the jobs, and gives them the results their module
     * ships. What every type is measured with is recorded for the next export either way.
     */
    private static Collection<Job> withoutUnchanged(Collection<Job> jobs, MuzzleMeasurementCache.Fingerprints fingerprints, MeasuredModels knownModels, Map<InfoType, Outcome> outcomes,
        ModelMuzzleMeasurement.ParallelMap workers)
    {
        List<Job> candidates = List.copyOf(jobs);
        List<String> models = workers.map(candidates, job -> knownModels.modelDigest(job.location()));
        List<Job> changed = new ArrayList<>();
        int unchangedTypes = 0;
        for (int i = 0; i < candidates.size(); i++)
        {
            Job job = candidates.get(i);
            Job remaining = new Job(job.location(), job.className(), new ArrayList<>());
            for (InfoType type : job.types())
            {
                String measuredWith = MeasuredModels.typeDigest(type, job.className(), models.get(i), fingerprints);
                MuzzleMeasurementCache.Results results = knownModels.unchanged(type, measuredWith);
                knownModels.remember(type, measuredWith);
                if (results == null)
                    remaining.types().add(type);
                else
                {
                    outcomes.put(type, new Outcome(job.location(), job.className(), results, true, false, job.isOwnModelOf(type)));
                    unchangedTypes++;
                }
            }
            if (!remaining.types().isEmpty())
            {
                changed.add(remaining);
                FlansLog.log.info("Measuring {} for {}: new or changed.", job.className(), remaining.types().stream().map(MuzzleMeasurementCache::typeKey).toList());
            }
        }
        FlansLog.log.info("Kept the measurements of {} unchanged type(s); measuring {} model(s) for {} new or changed type(s).", unchangedTypes, changed.size(),
            changed.stream().mapToInt(job -> job.types().size()).sum());
        return changed;
    }

    /**
     * Measures the types of {@code jobs}. Each job builds its own model instance and only writes to its own
     * types, so the jobs run side by side; constructing the legacy model geometry is what the time goes on.
     */
    private static Map<InfoType, Outcome> measureInParallel(Collection<Job> jobs, boolean correctFlanFolderPacks, ModelMuzzleMeasurement.ParallelMap workers)
    {
        Map<InfoType, Outcome> outcomes = new HashMap<>();
        for (List<Map.Entry<InfoType, Outcome>> jobOutcomes : workers.map(List.copyOf(jobs), job -> runJob(job, correctFlanFolderPacks)))
        {
            for (Map.Entry<InfoType, Outcome> outcome : jobOutcomes)
                outcomes.put(outcome.getKey(), outcome.getValue());
        }
        return outcomes;
    }

    private static List<Map.Entry<InfoType, Outcome>> runJob(Job job, boolean correctFlanFolderPacks)
    {
        // Archive file systems are cached per thread; on the calling thread this joins the outer scope.
        try (FileUtils.ArchiveFileSystemCache ignored = FileUtils.cacheArchiveFileSystems())
        {
            Object model = ModelMuzzleMeasurement.loadModel(job.location(), job.className(), job.types());
            List<Map.Entry<InfoType, Outcome>> outcomes = new ArrayList<>(job.types().size());
            for (InfoType type : job.types())
            {
                MuzzleMeasurementCache.Results results = new MuzzleMeasurementCache.Results();
                boolean failed = model == null || !ModelMuzzleMeasurement.measure(type, model, correctFlanFolderPacks, results);
                outcomes.add(Map.entry(type, new Outcome(job.location(), job.className(), results, model != null, failed, job.isOwnModelOf(type))));
            }
            return outcomes;
        }
    }
}
