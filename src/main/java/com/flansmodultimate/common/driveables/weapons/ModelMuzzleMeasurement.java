package com.flansmodultimate.common.driveables.weapons;

import com.flansmod.client.model.*;
import com.flansmod.common.vector.Vector3f;
import com.flansmodultimate.client.model.MuzzleMeasurements;
import com.flansmodultimate.common.driveables.LegacyDriveableCoordinates;
import com.flansmodultimate.common.driveables.SeatInfo;
import com.flansmodultimate.common.types.*;
import com.flansmodultimate.content.IContentProvider;
import com.flansmodultimate.util.*;
import com.flansmodultimate.util.ModelClassResolver.ModelClassLocation;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.Nullable;

import net.minecraft.world.phys.Vec3;

import java.util.*;
import java.util.function.Function;

/**
 * Measures the muzzles of driveable, AA-gun and deployable-gun models while the content is
 * loading, on a dedicated server as on a client, so the server fires from the
 * model's barrels on its own authority.
 *
 * <p>
 * Legacy model classes only build geometry when they are constructed, and the
 * model framework resolves its rendering classes lazily, so the models load on a
 * dedicated server as they do on the client. A model that cannot be loaded, for
 * instance one whose constructor reaches client code, keeps its type as authored.
 * </p>
 *
 * <p>
 * A pack a mod ships from the mods folder is trusted as written: its driveables
 * keep their muzzles and its AA guns fire from their {@code Barrel} lines, elevated
 * round the measured pivot. A pack in the flan folder is not: its driveables have
 * their muzzles moved onto the measured ones by the rules of
 * {@code /flansdebug shootpoint apply}, the primary bank only when it holds one
 * plain point and each seat gun the model registers, and its AA guns fire from
 * the measured muzzles. Either way the measured barrels take the place of the
 * ones a client used to report, and a twin or quad mount fired from one point
 * takes its model's barrels in turn, spread round that point. Deployable guns
 * always use a measurable model muzzle, with {@code PivotHeight} retained as
 * their compatibility fallback.
 * </p>
 *
 * <p>
 * Model classes are resolved with the client's default settings, whatever the
 * client configuration says, so a server and its clients measure the same class.
 * </p>
 *
 * <p>
 * The results are kept by {@link MuzzleMeasurementCache}: a restart on unchanged
 * content replays them instead of loading and measuring every model again. The
 * debug report on trusted packs only comes from a pass that actually measures.
 * </p>
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ModelMuzzleMeasurement
{
    /** Moves shorter than this, in model pixels, are rounding rather than a misplaced muzzle. */
    private static final float MIN_CORRECTION_PIXELS = 0.1F;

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
        ParallelMap workers)
    {
        long startTime = System.currentTimeMillis();
        // Which lines are trusted follows from the pack and the option alone, so it is decided afresh every run.
        for (InfoType type : types)
        {
            if (type instanceof AAGunType aaGunType)
                aaGunType.setTrustBarrelLines(trustsDefinition(type, correctFlanFolderPacks));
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
                    FlansLog.log.info("Measuring models for {}: {}.", pack.getName(), MuzzleMeasurementCache.changedInputs(stored, inputs));
                    toMeasure.addAll(byPack.getOrDefault(pack, List.of()));
                }
            }
            Map<InfoType, Outcome> outcomes = measureInParallel(toMeasure, correctFlanFolderPacks, workers);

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
            BundledMuzzleMeasurements.export(recorded);
        }
        // An unchanged warm launch only reads the cache; refreshed file stamps are saved after a rebuild.
        if (measuredPacks > 0 || !next.keySet().equals(state.packs.keySet()) || !previousFiles.equals(state.files))
        {
            state.packs.clear();
            state.packs.putAll(next);
            MuzzleMeasurementCache.save(state);
        }
        FlansLog.log.info(
            "Reused cached measurements of {} model(s) from {} pack(s); measured {} model(s) from {} pack(s) in {} ms (cache checks: {} ms), {} type(s) could not be measured. Delete {} to measure everything again.",
            reusedModels, reusedPacks, measuredModels, measuredPacks, System.currentTimeMillis() - startTime, fingerprintMillis, failed, MuzzleMeasurementCache.file());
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
        // A pack that measured only its own class files stays valid whatever happens to the other packs;
        // one that read another pack's model stays valid while that class resolves to the same content.
        return new MuzzleMeasurementCache.Entry(fingerprints.borrowing(pack, borrowedModelClasses), results);
    }

    /**
     * Runs one task per input, possibly on several threads, and returns the results in input order.
     * The content loader passes its worker pool, so the measurement uses the threads it was configured with.
     */
    @FunctionalInterface
    public interface ParallelMap
    {
        <I, O> List<O> map(List<I> inputs, Function<? super I, ? extends O> function);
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

    /**
     * Measures {@code types}, one job per model class. Each job builds its own model instance and only writes to its own
     * types, so the jobs run side by side; constructing the legacy model geometry is what the time goes on.
     */
    private static Map<InfoType, Outcome> measureInParallel(List<InfoType> types, boolean correctFlanFolderPacks, ParallelMap workers)
    {
        Map<ModelClassLocation, Job> jobs = new LinkedHashMap<>();
        for (InfoType type : types)
        {
            // AA guns are measured whether or not their lines are trusted: the pivot
            // elevates a trusted line, and the muzzle fills a barrel that has none.
            // Driveables are too: a trusted point keeps its place, but a twin or quad
            // mount still spreads its shots over the barrels the model draws.
            if (!(type instanceof AAGunType) && !(type instanceof DriveableType) && !(type instanceof GunType gunType && gunType.isDeployable()))
                continue;

            String className = type instanceof GunType gunType ? gunType.resolveDeployableModelClassName() : type.resolveModelClassName();
            if (StringUtils.isBlank(className))
                continue;
            ModelClassLocation location = ModelClassResolver.find(type.getContentPack(), className, true);
            jobs.computeIfAbsent(location, key -> new Job(key, className, new ArrayList<>())).types().add(type);
        }

        Map<InfoType, Outcome> outcomes = new HashMap<>();
        for (List<Map.Entry<InfoType, Outcome>> jobOutcomes : workers.map(List.copyOf(jobs.values()), job -> runJob(job, correctFlanFolderPacks)))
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
            Object model = loadModel(job);
            List<Map.Entry<InfoType, Outcome>> outcomes = new ArrayList<>(job.types().size());
            for (InfoType type : job.types())
            {
                MuzzleMeasurementCache.Results results = new MuzzleMeasurementCache.Results();
                boolean failed = model == null || !measure(type, model, correctFlanFolderPacks, results);
                outcomes.add(Map.entry(type, new Outcome(job.location(), job.className(), results, model != null, failed, job.isOwnModelOf(type))));
            }
            return outcomes;
        }
    }

    /** @return false when the model could not be measured */
    private static boolean measure(InfoType type, Object model, boolean correctFlanFolderPacks, MuzzleMeasurementCache.Results results)
    {
        boolean trusted = trustsDefinition(type, correctFlanFolderPacks);
        try
        {
            if (type instanceof AAGunType aaGunType && model instanceof ModelAAGun aaGunModel)
                measureAAGun(aaGunType, aaGunModel, results);
            else if (type instanceof GunType gunType && model instanceof ModelMG mgModel)
                measureDeployedGun(gunType, mgModel, results);
            else if (type instanceof DriveableType driveableType && model instanceof ModelDriveable driveableModel)
            {
                // Trusted points are only reported when they look mirrored, never moved.
                if (trusted && FlansLog.log.isDebugEnabled())
                    reportMirroredPoints(driveableType, driveableModel);
                else if (!trusted)
                    correctDriveable(driveableType, driveableModel, results);
                // After the correction, so a moved point spreads round where it now is.
                spreadBarrels(driveableType, driveableModel, results);
                measureGunPivots(driveableType, driveableModel, results);
                // Geometry rather than an authored point: measured whether or not the definition is trusted.
                measureGroundContact(driveableType, driveableModel, results);
            }
            return true;
        }
        catch (Exception | LinkageError e)
        {
            FlansLog.log.warn("Could not measure the muzzles of {}: {}", type, rootCause(e));
            return false;
        }
    }

    /**
     * Whether a type's definition is taken as written. Packs a mod ships from the
     * mods folder, registered through {@code PackagedContentPackApi}, are built
     * against their models; packs dropped into the flan folder are not trusted
     * unless overriding their configured shoot points is switched off.
     */
    private static boolean trustsDefinition(InfoType type, boolean correctFlanFolderPacks)
    {
        return type.getContentPack().isPreprocessed() || !correctFlanFolderPacks;
    }

    /** Loads a model class once for every type of its job; the instance is dropped with the job. */
    @Nullable
    private static Object loadModel(Job job)
    {
        try
        {
            return ModelClassResolver.instantiate(job.location(), false);
        }
        catch (Exception | LinkageError e)
        {
            FlansLog.log.warn("Could not load model class {} to measure the muzzles of {}: {}", job.className(), job.types().get(0), rootCause(e));
            return null;
        }
    }

    /** The innermost cause, which is what a constructor that threw through reflection actually failed on. */
    private static String rootCause(Throwable throwable)
    {
        Throwable cause = throwable;
        while (cause.getCause() != null && cause.getCause() != cause)
            cause = cause.getCause();
        StackTraceElement[] trace = cause.getStackTrace();
        return cause + (trace.length > 0 ? " at " + trace[0] : StringUtils.EMPTY);
    }

    private static void measureAAGun(AAGunType type, ModelAAGun model, MuzzleMeasurementCache.Results results)
    {
        ModelAAGun.BarrelOriginData data = model.getModelBarrelOriginData(type);
        if (data == null)
            return;
        type.setMeasuredBarrels(data.pivots(), data.muzzles());
        if (!type.hasMeasuredBarrels())
            return;
        MuzzleMeasurementCache.recordBarrels(results, type, data.pivots(), data.muzzles());
    }

    private static void measureDeployedGun(GunType type, ModelMG model, MuzzleMeasurementCache.Results results)
    {
        ModelMG.MuzzleOriginData data = model.getModelMuzzleOriginData();
        if (data == null)
            return;
        type.setMeasuredDeployableMuzzle(data.pivot(), data.muzzle());
        if (!type.hasMeasuredDeployableMuzzle())
            return;
        MuzzleMeasurementCache.recordDeployedGunMuzzle(results, type, data.pivot(), data.muzzle());
    }

    /** Moves a shoot point and records the move, so a later run on the same content can replay it. */
    private static boolean applyShootPoint(DriveableType type, boolean secondary, int index, Vector3f position, MuzzleMeasurementCache.Results results)
    {
        if (!type.applyMeasuredShootPoint(secondary, index, position))
            return false;
        MuzzleMeasurementCache.recordMove(results, type, new MuzzleMeasurementCache.Move(false, secondary, index, position.x, position.y, position.z));
        return true;
    }

    /** Moves a seat's {@code GunOrigin} and records the move. */
    private static boolean applyGunOrigin(DriveableType type, int seat, Vector3f position, MuzzleMeasurementCache.Results results)
    {
        if (!type.applyMeasuredGunOrigin(seat, position))
            return false;
        MuzzleMeasurementCache.recordMove(results, type, new MuzzleMeasurementCache.Move(true, false, seat, position.x, position.y, position.z));
        return true;
    }

    private static MuzzleMeasurements.DriveableInputs inputs(DriveableType type)
    {
        List<MuzzleMeasurements.SeatGun> seatGuns = new ArrayList<>();
        for (int seat = 1; seat <= type.getNumPassengers(); seat++)
        {
            SeatInfo info = type.getSeat(seat);
            if (info != null && info.getGunType() != null && StringUtils.isNotBlank(info.getGunName()))
                seatGuns.add(new MuzzleMeasurements.SeatGun(seat, info.getGunName()));
        }
        return new MuzzleMeasurements.DriveableInputs(type instanceof PlaneType, type.getModelScale(), type.getVehicleGunModelScale(), seatGuns);
    }

    /** Corrects authored muzzles and records their new positions. */
    private static void correctDriveable(DriveableType type, ModelDriveable model, MuzzleMeasurementCache.Results results)
    {
        MuzzleMeasurements.DriveableInputs inputs = inputs(type);
        List<String> moves = new ArrayList<>();

        // Mirrored points first, so the barrels below are matched on the side the author meant.
        for (boolean secondary : new boolean[]{false, true})
        {
            List<ShootPoint> points = type.shootPoints(secondary);
            for (int index = 0; index < points.size(); index++)
            {
                Vector3f muzzle = muzzlePixels(points.get(index));
                if (!MuzzleMeasurements.isMirroredMuzzle(model, inputs, muzzle))
                    continue;
                Vector3f mirrored = new Vector3f(muzzle.x, muzzle.y, -muzzle.z);
                if (applyShootPoint(type, secondary, index, mirrored, results))
                    moves.add(bankLabel(secondary, index) + " mirrored " + format(muzzle) + " -> " + format(mirrored));
            }
        }

        correctPrimaryBarrels(type, model, inputs, moves, results);

        for (DerivedMuzzle muzzle : MuzzleMeasurements.deriveMuzzles(model, inputs))
        {
            SeatInfo seat = muzzle.isBarrel() ? null : type.getSeat(muzzle.seatIndex());
            if (seat == null || seat.getGunType() == null || seat.getGunOrigin() == null)
                continue;
            Vector3f origin = seat.getGunOrigin();
            Vector3f authored = new Vector3f(origin.x * 16F, origin.y * 16F, origin.z * 16F);
            if (distance(authored, muzzle.position()) >= MIN_CORRECTION_PIXELS && applyGunOrigin(type, muzzle.seatIndex(), muzzle.position(), results))
                moves.add(muzzle.label() + " " + format(authored) + " -> " + format(muzzle.position()));
        }

        if (!moves.isEmpty() && FlansLog.log.isDebugEnabled())
            FlansLog.log.debug("Moved muzzles of {} onto its model: {}", type, String.join(", ", moves));
    }

    /**
     * Moves the primary bank onto the model's barrels. A bank of one plain point
     * takes the barrel nearest it; a bank with as many plain points as the model
     * has barrels, such as a quad mount's, pairs each point with a barrel, the
     * closest pairs first. A bank holding an {@code AddGun} is left alone: its
     * gun is not one of the barrels.
     */
    private static void correctPrimaryBarrels(DriveableType type, ModelDriveable model, MuzzleMeasurements.DriveableInputs inputs, List<String> moves, MuzzleMeasurementCache.Results results)
    {
        List<ShootPoint> primary = type.shootPoints(false);
        if (primary.isEmpty() || primary.stream().anyMatch(point -> point.getRootPos() instanceof PilotGun))
            return;

        if (primary.size() == 1)
        {
            Vector3f authored = muzzlePixels(primary.get(0));
            DerivedMuzzle barrel = MuzzleMeasurements.derivePrimaryBarrelNear(model, inputs, authored);
            if (barrel != null)
                moveShootPoint(type, 0, authored, barrel, moves, results);
            return;
        }

        List<DerivedMuzzle> barrels = MuzzleMeasurements.derivePrimaryBarrels(model, inputs);
        if (barrels.size() != primary.size())
            return;
        List<Vector3f> authored = primary.stream().map(ModelMuzzleMeasurement::muzzlePixels).toList();
        List<int[]> pairs = new ArrayList<>();
        for (int point = 0; point < authored.size(); point++)
        {
            for (int barrel = 0; barrel < barrels.size(); barrel++)
                pairs.add(new int[]{point, barrel});
        }
        pairs.sort(Comparator.comparingDouble(pair -> distance(authored.get(pair[0]), barrels.get(pair[1]).position())));
        boolean[] pointTaken = new boolean[authored.size()];
        boolean[] barrelTaken = new boolean[barrels.size()];
        for (int[] pair : pairs)
        {
            if (pointTaken[pair[0]] || barrelTaken[pair[1]])
                continue;
            pointTaken[pair[0]] = true;
            barrelTaken[pair[1]] = true;
            moveShootPoint(type, pair[0], authored.get(pair[0]), barrels.get(pair[1]), moves, results);
        }
    }

    /**
     * Spreads the shots of a twin or quad mount over the barrels the model draws:
     * the primary bank fired from one point on a multi-barrel main armament, as a
     * Flakpanzer's, and each seat gun with several barrels, as a bomber turret's.
     * The rate of fire is left alone; each shot just leaves from the next barrel.
     * A bank whose points stand apart was placed by its author and is left alone.
     */
    private static void spreadBarrels(DriveableType type, ModelDriveable model, MuzzleMeasurementCache.Results results)
    {
        MuzzleMeasurements.DriveableInputs inputs = inputs(type);
        List<String> spreads = new ArrayList<>();

        List<ShootPoint> primary = type.shootPoints(false);
        if (isOnePoint(primary))
        {
            List<Vector3f> barrels = MuzzleMeasurements.derivePrimaryBarrels(model, inputs).stream().map(DerivedMuzzle::position).toList();
            List<Vector3f> offsets = MuzzleMeasurements.barrelSpread(barrels, muzzlePixels(primary.get(0)));
            for (int index = 0; index < primary.size() && !offsets.isEmpty(); index++)
            {
                // A point written twice fires twice a shot, as it always has; starting
                // each copy on a different barrel puts those shots on different tubes.
                List<Vector3f> staggered = new ArrayList<>(offsets);
                Collections.rotate(staggered, -(index * offsets.size() / primary.size()));
                if (type.applyMeasuredBarrels(false, index, staggered))
                    MuzzleMeasurementCache.recordSpread(results, type, new MuzzleMeasurementCache.Spread(false, false, index, staggered));
            }
            if (!offsets.isEmpty())
                spreads.add("primary x" + offsets.size() + (primary.size() > 1 ? " over " + primary.size() + " points" : ""));
        }

        for (MuzzleMeasurements.SeatGun seatGun : inputs.seatGuns())
        {
            Vector3f origin = type.getSeat(seatGun.seatIndex()).getGunOrigin();
            List<Vector3f> offsets = MuzzleMeasurements.barrelSpread(MuzzleMeasurements.deriveSeatGunBarrels(model, inputs, seatGun), new Vector3f(origin.x * 16F, origin.y * 16F, origin.z * 16F));
            if (!offsets.isEmpty() && type.applyMeasuredGunBarrels(seatGun.seatIndex(), offsets))
            {
                MuzzleMeasurementCache.recordSpread(results, type, new MuzzleMeasurementCache.Spread(true, false, seatGun.seatIndex(), offsets));
                spreads.add("seat " + seatGun.seatIndex() + " x" + offsets.size());
            }
        }

        if (!spreads.isEmpty() && FlansLog.log.isDebugEnabled())
            FlansLog.log.debug("Spread the shots of {} over its model's barrels: {}", type, String.join(", ", spreads));
    }

    /**
     * Records the point each seat gun's model turns it round as it aims, as a driven driveable learns it from its client's
     * model, so that anything placing a seat gun's muzzle without the model, such as an NPC drawn as the driveable, carries
     * it round the same point.
     */
    private static void measureGunPivots(DriveableType type, ModelDriveable model, MuzzleMeasurementCache.Results results)
    {
        boolean plane = type instanceof PlaneType;
        for (MuzzleMeasurements.SeatGun seatGun : inputs(type).seatGuns())
        {
            Vec3 pivot = model.getRegisteredGunAimPivot(seatGun.gunName(), type.getVehicleGunModelScale());
            if (pivot == null)
                continue;
            Vector3f pixels = LegacyDriveableCoordinates.modelPixelsToTypeFile(pivot.scale(type.getModelScale() * 16D), plane);
            if (type.applyMeasuredGunPivot(seatGun.seatIndex(), pixels))
                MuzzleMeasurementCache.recordPivot(results, type, new MuzzleMeasurementCache.Pivot(seatGun.seatIndex(), pixels.x, pixels.y, pixels.z));
        }
    }

    /**
     * Records how far below its origin a driveable's model draws the parts it rests on, so that
     * the physics can stand a model of any size and {@code ModelScale} on the ground instead of
     * at the fixed height its definition implies.
     *
     * <p>
     * A model class that transforms itself as it is constructed draws its parts somewhere other
     * than where it builds them, so it is left unmeasured and keeps the height of its definition.
     * </p>
     */
    private static void measureGroundContact(DriveableType type, ModelDriveable model, MuzzleMeasurementCache.Results results)
    {
        List<TransformOp> transforms = ClassLoaderUtils.getTransforms(model.getClass());
        if (transforms != null && !transforms.isEmpty())
            return;
        float depth = model.groundContactDepth();
        if (type.applyMeasuredModelDepth(depth))
            MuzzleMeasurementCache.recordModelDepth(results, type, depth);
    }

    /** Whether a bank fires plain points that all stand on one muzzle, as one point or one written twice. */
    private static boolean isOnePoint(List<ShootPoint> points)
    {
        if (points.isEmpty() || points.stream().anyMatch(point -> point.getRootPos() instanceof PilotGun))
            return false;
        Vector3f first = muzzlePixels(points.get(0));
        return points.stream().allMatch(point -> distance(muzzlePixels(point), first) < MIN_CORRECTION_PIXELS);
    }

    private static void moveShootPoint(DriveableType type, int index, Vector3f authored, DerivedMuzzle barrel, List<String> moves, MuzzleMeasurementCache.Results results)
    {
        if (distance(authored, barrel.position()) >= MIN_CORRECTION_PIXELS && applyShootPoint(type, false, index, barrel.position(), results))
            moves.add(barrel.label() + " " + format(authored) + " -> " + format(barrel.position()));
    }

    /**
     * Logs the points of a trusted pack that look mirrored, without moving them,
     * so a pack whose definitions are fixed by hand can be checked against its models.
     */
    private static void reportMirroredPoints(DriveableType type, ModelDriveable model)
    {
        MuzzleMeasurements.DriveableInputs inputs = inputs(type);
        for (boolean secondary : new boolean[]{false, true})
        {
            List<ShootPoint> points = type.shootPoints(secondary);
            for (int index = 0; index < points.size(); index++)
            {
                Vector3f muzzle = muzzlePixels(points.get(index));
                if (MuzzleMeasurements.isMirroredMuzzle(model, inputs, muzzle))
                    FlansLog.log.debug("{} {} {} looks mirrored: the model has a barrel at {}", type, bankLabel(secondary, index), format(muzzle), format(new Vector3f(muzzle.x, muzzle.y, -muzzle.z)));
            }
        }
    }

    /** The muzzle a shoot point fires from, root plus offset, in type-file pixels. */
    private static Vector3f muzzlePixels(ShootPoint point)
    {
        Vector3f root = point.getRootPos().getPosition();
        Vector3f offset = point.getOffPos();
        return new Vector3f((root.x + offset.x) * 16F, (root.y + offset.y) * 16F, (root.z + offset.z) * 16F);
    }

    private static String bankLabel(boolean secondary, int index)
    {
        return (secondary ? "secondary" : "primary") + " [" + index + "]";
    }

    private static float distance(Vector3f a, Vector3f b)
    {
        float dx = a.x - b.x;
        float dy = a.y - b.y;
        float dz = a.z - b.z;
        return (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    private static String format(Vector3f pixels)
    {
        return String.format(Locale.ROOT, "(%.1f %.1f %.1f)", pixels.x, pixels.y, pixels.z);
    }
}
