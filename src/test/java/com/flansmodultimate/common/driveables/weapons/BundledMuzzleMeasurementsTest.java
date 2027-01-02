package com.flansmodultimate.common.driveables.weapons;

import com.flansmodultimate.content.IContentProvider;
import com.flansmodultimate.platform.PlatformPaths;
import com.flansmodultimate.util.ModelClassResolver;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.MockedStatic;

import java.io.Reader;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystem;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import java.util.zip.CRC32;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mockStatic;

class BundledMuzzleMeasurementsTest
{
    private static final String EXPORT_PROPERTY = "flansmod.muzzleExportDirectory";
    private static final String EXPORT_MODULES_PROPERTY = "flansmod.muzzleExportModules";
    private static final String PACK = "Bundled Pack";
    private static final String CODE = "code com.flansmod.client.model.ModelDriveable";
    private static final String MEASURING_CODE = "measuring code com.flansmod.client.model.ModelDriveable";
    private static final String TYPE_KEY = PACK + "/tank";
    private static final String COMPILED = "com.flansmod.client.model.ModelCompiled";

    @TempDir Path root;

    @AfterEach
    void forget()
    {
        System.clearProperty(EXPORT_PROPERTY);
        System.clearProperty(EXPORT_MODULES_PROPERTY);
        BundledMuzzleMeasurements.forget();
    }

    @Test
    void unchangedResultsKeepTheShippedFileAndAreConfirmedByTheMod() throws Exception
    {
        TestPack pack = pack();
        model(pack, "one");
        bundle(pack, inputs(pack), results(2.5F));
        Map<String, String> changed = changedInputs(pack);

        assertFalse(Files.exists(export(pack, changed, results(2.5F))));
        BundledMuzzleMeasurements.confirmWith(exportedConfirmations());
        assertNotNull(BundledMuzzleMeasurements.matching(pack, changed));

        // It holds for those inputs only, and only while the models are the measured ones.
        Map<String, String> other = changedInputs(pack);
        other.put(CODE, "yet another");
        assertNull(BundledMuzzleMeasurements.matching(pack, other));
        model(pack, "a longer model class");
        BundledMuzzleMeasurements.load(List.of(pack));
        assertNull(BundledMuzzleMeasurements.matching(pack, changed));
    }

    @Test
    void changedResultsAreExportedToTheModule() throws Exception
    {
        TestPack pack = pack();
        model(pack, "one");
        bundle(pack, inputs(pack), results(2.5F));
        assertTrue(Files.exists(export(pack, changedInputs(pack), results(3F))));
        BundledMuzzleMeasurements.confirmWith(exportedConfirmations());
        assertNull(BundledMuzzleMeasurements.matching(pack, changedInputs(pack)));
    }

    @Test
    void confirmationHoldsForTheExactShippedEntryOnly() throws Exception
    {
        TestPack pack = pack();
        model(pack, "one");
        bundle(pack, inputs(pack), results(2.5F));
        export(pack, changedInputs(pack), results(2.5F));
        MuzzleMeasurementConfirmations confirmations = exportedConfirmations();
        Files.delete(pack.getAssetsPath(null).resolve(BundledMuzzleMeasurements.FILE_NAME));
        BundledMuzzleMeasurements.load(List.of(pack));
        bundle(pack, inputs(pack), results(3F));
        BundledMuzzleMeasurements.confirmWith(confirmations);
        assertNull(BundledMuzzleMeasurements.matching(pack, changedInputs(pack)));
    }

    @Test
    void modulesWithoutModelsShipNoMeasurements() throws Exception
    {
        TestPack pack = pack();
        model(pack, "one");
        assertFalse(Files.exists(export(pack, inputs(pack), new MuzzleMeasurementCache.Results())));
    }

    @Test
    void buildCheckAcceptsOtherMeasuringCodeOnlyWhenConfirmed() throws Exception
    {
        TestPack pack = pack();
        model(pack, "one");
        bundle(pack, inputs(pack), results(2.5F));
        export(pack, changedInputs(pack), results(2.5F));
        Path file = pack.getAssetsPath(null).resolve(BundledMuzzleMeasurements.FILE_NAME);
        Map<String, String> code = Map.of(CODE, "changed code");
        assertEquals(1, BundledMuzzleMeasurements.staleReasons(file, code, new MuzzleMeasurementConfirmations()).size());
        assertEquals(List.of(), BundledMuzzleMeasurements.staleReasons(file, code, exportedConfirmations()));
        assertEquals(1, BundledMuzzleMeasurements.staleReasons(file, Map.of(CODE, "yet another"), exportedConfirmations()).size());
    }

    @Test
    void buildCheckIgnoresUnconfirmedEntriesWithoutResults() throws Exception
    {
        TestPack pack = pack();
        model(pack, "one");
        bundle(pack, inputs(pack), results(2.5F));
        export(pack, changedInputs(pack), results(2.5F));
        Path file = pack.getAssetsPath(null).resolve(BundledMuzzleMeasurements.FILE_NAME);
        Map<String, String> code = Map.of(CODE, "changed code");
        JsonObject shipped = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
        JsonObject renamed = shipped.getAsJsonObject("packs").getAsJsonObject(PACK).deepCopy();
        shipped.getAsJsonObject("packs").add("Renamed Pack", renamed);
        Files.writeString(file, shipped.toString());
        assertEquals(1, BundledMuzzleMeasurements.staleReasons(file, code, exportedConfirmations()).size());

        renamed.add("results", new Gson().toJsonTree(new MuzzleMeasurementCache.Results()));
        Files.writeString(file, shipped.toString());
        assertEquals(List.of(), BundledMuzzleMeasurements.staleReasons(file, code, exportedConfirmations()));
    }

    @Test
    void changesOfTheClassesReadingDefinitionsLeaveAReleasedPackValid() throws Exception
    {
        TestPack pack = pack();
        model(pack, "one");
        bundle(pack, inputs(pack), results(2.5F));
        // A released pack still names the digests of these classes.
        Path file = pack.getAssetsPath(null).resolve(BundledMuzzleMeasurements.FILE_NAME);
        JsonObject released = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
        released.getAsJsonObject("inputs").addProperty("code com.flansmodultimate.common.types.GunType", "released gun type");
        Files.writeString(file, released.toString());
        BundledMuzzleMeasurements.load(List.of(pack));

        assertEquals(List.of(), BundledMuzzleMeasurements.staleReasons(file, Map.of(CODE, "a code digest"), new MuzzleMeasurementConfirmations()));
        assertNotNull(BundledMuzzleMeasurements.matching(pack, inputs(pack)));
    }

    @Test
    void confirmedTypeValuesReplaceTheDefinitionsOfAReleasedPack() throws Exception
    {
        TestPack pack = pack();
        model(pack, "one");
        bundle(pack, inputs(pack), results(2.5F));
        Map<String, String> current = inputs(pack);
        current.put(MuzzleMeasurementCache.TYPE_VALUES, "values");
        assertFalse(Files.exists(export(pack, current, results(2.5F))));
        BundledMuzzleMeasurements.confirmWith(exportedConfirmations());

        current.put("definitions " + PACK, "definitions with another damage value");
        assertNotNull(BundledMuzzleMeasurements.matching(pack, current));
        current.put(MuzzleMeasurementCache.TYPE_VALUES, "another model scale");
        assertNull(BundledMuzzleMeasurements.matching(pack, current));
    }

    @Test
    void confirmedMeasuringCodeReplacesTheClassFilesOfAReleasedPack() throws Exception
    {
        TestPack pack = pack();
        model(pack, "one");
        bundle(pack, inputs(pack), results(2.5F));
        Path file = pack.getAssetsPath(null).resolve(BundledMuzzleMeasurements.FILE_NAME);
        Map<String, String> current = inputs(pack);
        current.put(MEASURING_CODE, "what it does");
        // The released file holds without a confirmation, and only for the class files it names.
        assertNotNull(BundledMuzzleMeasurements.matching(pack, current));
        assertEquals(List.of(), BundledMuzzleMeasurements.staleReasons(file, code(current), new MuzzleMeasurementConfirmations()));
        assertFalse(Files.exists(export(pack, current, results(2.5F))));
        BundledMuzzleMeasurements.confirmWith(exportedConfirmations());

        current.put(CODE, "the same code with other line numbers");
        assertNotNull(BundledMuzzleMeasurements.matching(pack, current));
        assertEquals(List.of(), BundledMuzzleMeasurements.staleReasons(file, code(current), exportedConfirmations()));
        current.put(MEASURING_CODE, "something else");
        assertNull(BundledMuzzleMeasurements.matching(pack, current));
        assertEquals(1, BundledMuzzleMeasurements.staleReasons(file, code(current), exportedConfirmations()).size());
    }

    @Test
    void roundingAndCountsKeepTheShippedFile() throws Exception
    {
        TestPack pack = pack();
        model(pack, "one");
        bundle(pack, inputs(pack), results(2.5F));
        MuzzleMeasurementCache.Results rounded = results(2.50001F);
        rounded.models = 2;
        assertFalse(Files.exists(export(pack, changedInputs(pack), rounded)));
        assertTrue(Files.exists(export(pack, changedInputs(pack), results(2.51F))));
    }

    private static Map<String, String> code(Map<String, String> inputs)
    {
        Map<String, String> code = new TreeMap<>(inputs);
        code.keySet().removeIf(input -> !MuzzleMeasurementCache.isCode(input));
        return code;
    }

    private MuzzleMeasurementConfirmations exportedConfirmations() throws Exception
    {
        try (Reader reader = Files.newBufferedReader(root.resolve("export").resolve(MuzzleMeasurementConfirmations.FILE_NAME)))
        {
            return MuzzleMeasurementConfirmations.read(reader);
        }
    }

    private static Map<String, String> changedInputs(TestPack pack)
    {
        Map<String, String> changed = inputs(pack);
        changed.put(CODE, "changed code");
        changed.put("definitions " + PACK, "definitions with another category");
        return changed;
    }

    @Test
    void replaysWhatTheModuleShipsForTheInputsItWasMeasuredWith() throws Exception
    {
        TestPack pack = pack();
        model(pack, "one");
        Map<String, String> inputs = inputs(pack);
        bundle(pack, inputs, results(2.5F));
        MuzzleMeasurementCache.Results replayed = BundledMuzzleMeasurements.matching(pack, inputs);
        assertNotNull(replayed);
        assertEquals(2.5F, replayed.modelDepths.get(TYPE_KEY));
    }

    @Test
    void firstMissReadsTheModulesMeasurementsAndReusesThemForLaterMisses() throws Exception
    {
        TestPack pack = pack();
        model(pack, "one");
        Map<String, String> inputs = inputs(pack);
        bundle(pack, inputs, results(2.5F));
        Path file = pack.getAssetsPath(null).resolve(BundledMuzzleMeasurements.FILE_NAME);
        Path parked = Files.move(file, file.resolveSibling("parked.json"));
        BundledMuzzleMeasurements.load(List.of(pack));
        Files.move(parked, file);

        assertNotNull(BundledMuzzleMeasurements.matching(pack, inputs));
        Files.delete(file);
        assertNotNull(BundledMuzzleMeasurements.matching(pack, inputs));
    }

    @Test
    void modelFingerprintSnapshotKeepsTheShippedDigestAndDetectsEdits() throws Exception
    {
        TestPack pack = pack();
        model(pack, "one");
        Path mesh = pack.getAssetsPath(null).resolve("models/vehicle/body.obj");
        Files.createDirectories(mesh.getParent());
        Files.writeString(mesh, "mesh");
        String shipped = BundledMuzzleMeasurements.treeDigest(pack);
        MuzzleMeasurementCache.State state = new MuzzleMeasurementCache.State();

        try (MockedStatic<PlatformPaths> paths = mockStatic(PlatformPaths.class))
        {
            paths.when(PlatformPaths::gameDir).thenReturn(root);
            paths.when(PlatformPaths::configDir).thenReturn(root.resolve("config"));
            List<IContentProvider> packs = List.of(pack);
            Map<IContentProvider, String> definitions = Map.of(pack, "definitions");
            MuzzleMeasurementCache.fingerprints(packs, definitions, List.of(), true, state);
            BundledMuzzleMeasurements.load(packs);
            assertEquals(shipped, BundledMuzzleMeasurements.treeDigest(pack));

            MuzzleMeasurementCache.fingerprints(packs, definitions, List.of(), true, state);
            BundledMuzzleMeasurements.load(packs);
            assertEquals(shipped, BundledMuzzleMeasurements.treeDigest(pack));

            Files.writeString(mesh, "edited mesh");
            MuzzleMeasurementCache.fingerprints(packs, definitions, List.of(), true, state);
            BundledMuzzleMeasurements.load(packs);
            String edited = BundledMuzzleMeasurements.treeDigest(pack);
            assertNotEquals(shipped, edited);
            BundledMuzzleMeasurements.forget();
            assertEquals(edited, BundledMuzzleMeasurements.treeDigest(pack));
        }
    }

    @Test
    void aRemappedModelCountsAsTheOneItWasCompiledFrom() throws Exception
    {
        TestPack pack = pack();
        model(pack, "compiled");
        Map<String, String> inputs = inputs(pack);
        bundle(pack, inputs, results(2.5F));

        model(pack, "remapped class");
        Path list = pack.getAssetsPath(null).resolve(BundledMuzzleMeasurements.REMAPPED_FILE_NAME);
        Files.writeString(list, "{\"" + sizeAndChecksum("remapped class") + "\": \"" + sizeAndChecksum("compiled") + "\"}");
        BundledMuzzleMeasurements.load(List.of(pack));
        assertNotNull(BundledMuzzleMeasurements.matching(pack, inputs));

        model(pack, "a class edited afterwards");
        BundledMuzzleMeasurements.load(List.of(pack));
        assertNull(BundledMuzzleMeasurements.matching(pack, inputs));
    }

    private static String sizeAndChecksum(String content)
    {
        byte[] bytes = content.getBytes(StandardCharsets.UTF_8);
        CRC32 checksum = new CRC32();
        checksum.update(bytes);
        return bytes.length + " " + checksum.getValue();
    }

    @Test
    void legacyBundleStillRequiresTheSeatGunPacksDefinitionsToMatch() throws Exception
    {
        TestPack pack = pack();
        model(pack, "one");
        Map<String, String> inputs = inputs(pack);
        String oldKey = MuzzleMeasurementCache.LEGACY_SEAT_GUN_DEFINITIONS + "Guns";
        inputs.put(oldKey, "original");
        bundle(pack, inputs, results(2.5F));

        inputs.put(MuzzleMeasurementCache.SEAT_GUN_INPUTS, "binding");
        assertNotNull(BundledMuzzleMeasurements.matching(pack, inputs));
        inputs.put(oldKey, "edited");
        assertNull(BundledMuzzleMeasurements.matching(pack, inputs));
    }

    @Test
    void measuresAgainWhenTheMeasuringCodeChanged() throws Exception
    {
        TestPack pack = pack();
        model(pack, "one");
        bundle(pack, inputs(pack), results(2.5F));
        Map<String, String> changed = inputs(pack);
        changed.put("code com.flansmod.client.model.ModelDriveable", "other");
        assertNull(BundledMuzzleMeasurements.matching(pack, changed));
    }

    @Test
    void measuresAgainWhenTheDefinitionsChanged() throws Exception
    {
        TestPack pack = pack();
        model(pack, "one");
        bundle(pack, inputs(pack), results(2.5F));
        Map<String, String> changed = inputs(pack);
        changed.put("definitions " + PACK, "edited");
        assertNull(BundledMuzzleMeasurements.matching(pack, changed));
    }

    @Test
    void measuresAgainWhenTheModelsChanged() throws Exception
    {
        TestPack pack = pack();
        model(pack, "one");
        Map<String, String> inputs = inputs(pack);
        bundle(pack, inputs, results(2.5F));
        model(pack, "a longer model class");
        assertNull(BundledMuzzleMeasurements.matching(pack, inputs));
    }

    @Test
    void replaysAfterAStaleLocalEntryThatBorrowedAClassThePackNowShips() throws Exception
    {
        TestPack pack = pack();
        model(pack, "one");
        bundle(pack, inputs(pack), results(2.5F));
        // Shaped like a local entry from before the pack shipped the model class it used to miss.
        Map<String, String> stale = inputs(pack);
        stale.put(MuzzleMeasurementCache.MODEL_CLASS + "com.flansmod.client.model.Tutorial.ModelMG08", "unresolved");
        assertNotNull(BundledMuzzleMeasurements.matching(pack, stale));
    }

    @Test
    void measuresAgainWhenTheGameFolderHoldsLooseMeshes() throws Exception
    {
        TestPack pack = pack();
        model(pack, "one");
        Map<String, String> inputs = inputs(pack);
        bundle(pack, inputs, results(2.5F));
        Map<String, String> loose = inputs(pack);
        loose.put("loose model resources Flan", "a digest of a loose mesh");
        assertNull(BundledMuzzleMeasurements.matching(pack, loose));
    }

    @Test
    void checksBorrowedModelsTogetherAfterTheOtherInputsMatch() throws Exception
    {
        TestPack pack = pack();
        TestPack lender = new TestPack("Lender Pack", root.resolve("lender"));
        model(pack, "one");
        model(lender, "the shared model");
        String className = "com.flansmod.client.model.ModelShared";
        String secondClass = "com.flansmod.client.model.ModelSharedOther";

        try (MockedStatic<ModelClassResolver> resolver = mockStatic(ModelClassResolver.class))
        {
            resolver.when(() -> ModelClassResolver.find(pack, className, true)).thenReturn(new ModelClassResolver.ModelClassLocation(lender, className, false));
            resolver.when(() -> ModelClassResolver.find(pack, secondClass, true)).thenReturn(new ModelClassResolver.ModelClassLocation(lender, secondClass, false));
            Map<String, String> inputs = inputs(pack);
            inputs.put(MuzzleMeasurementCache.MODEL_CLASS + className, MuzzleMeasurementCache.resolvedInput(pack, className));
            inputs.put(MuzzleMeasurementCache.MODEL_CLASS + secondClass, MuzzleMeasurementCache.resolvedInput(pack, secondClass));
            bundle(pack, inputs, results(2.5F));

            AtomicInteger batchSize = new AtomicInteger();
            BundledMuzzleMeasurements.prepareVerification(List.of(pack, lender), new ModelMuzzleMeasurement.ParallelMap()
            {
                @Override
                public <I, O> List<O> map(List<I> tasks, Function<? super I, ? extends O> lookup)
                {
                    batchSize.set(tasks.size());
                    return tasks.stream().<O>map(lookup).toList();
                }
            });

            resolver.clearInvocations();
            Map<String, String> edited = inputs(pack);
            edited.put("definitions " + PACK, "edited");
            assertNull(BundledMuzzleMeasurements.matching(pack, edited));
            resolver.verifyNoInteractions();

            // A run with nothing cached knows nothing of the borrowed class and still replays the measurement.
            assertNotNull(BundledMuzzleMeasurements.matching(pack, inputs(pack)));
            assertEquals(2, batchSize.get());

            // The same name answered by another pack does not.
            TestPack other = new TestPack("Other Pack", root.resolve("other"));
            model(other, "another shared model");
            resolver.when(() -> ModelClassResolver.find(pack, className, true)).thenReturn(new ModelClassResolver.ModelClassLocation(other, className, false));
            assertNull(BundledMuzzleMeasurements.matching(pack, inputs(pack)));
        }
    }

    @Test
    void aClassCompiledIntoTheModuleCountsByItsContentAlsoAfterAReplay() throws Exception
    {
        TestPack pack = pack();
        withCompiledClass(pack, () ->
        {
            bundle(pack, compiledInputs(pack), results(2.5F));
            // A first launch knows none of the classes; what it stores has to name them for the next one.
            Map<String, String> stored = inputs(pack);
            assertNotNull(BundledMuzzleMeasurements.matching(pack, stored));
            assertEquals(MuzzleMeasurementCache.resolvedInput(pack, COMPILED), stored.get(MuzzleMeasurementCache.MODEL_CLASS + COMPILED));

            compiledClass("edited");
            BundledMuzzleMeasurements.load(List.of(pack));
            assertNotEquals(MuzzleMeasurementCache.resolvedInput(pack, COMPILED), stored.get(MuzzleMeasurementCache.MODEL_CLASS + COMPILED));
            assertNull(BundledMuzzleMeasurements.matching(pack, inputs(pack)));
        });
    }

    @Test
    void aRemappedCompiledClassCountsAsTheOneItWasCompiledFrom() throws Exception
    {
        TestPack pack = pack();
        withCompiledClass(pack, () ->
        {
            bundle(pack, compiledInputs(pack), results(2.5F));
            compiledClass("remapped class");
            Path list = root.resolve("module/assets/flansmod").resolve(BundledMuzzleMeasurements.REMAPPED_FILE_NAME);
            Files.createDirectories(list.getParent());
            Files.writeString(list, "{\"" + sizeAndChecksum("remapped class") + "\": \"" + sizeAndChecksum("compiled") + "\"}");
            BundledMuzzleMeasurements.load(List.of(pack));
            assertNotNull(BundledMuzzleMeasurements.matching(pack, inputs(pack)));
        });
    }

    @Test
    void aReleasedEntryWithoutClassContentHoldsUntilAConfirmationNamesIt() throws Exception
    {
        TestPack pack = pack();
        withCompiledClass(pack, () ->
        {
            Map<String, String> released = compiledInputs(pack);
            released.computeIfPresent(MuzzleMeasurementCache.MODEL_CLASS + COMPILED, (key, value) -> value.substring(0, value.lastIndexOf('!')));
            bundle(pack, released, results(2.5F));
            assertNotNull(BundledMuzzleMeasurements.matching(pack, inputs(pack)));
            assertConfirmationGuardsTheClass(pack);
        });
    }

    @Test
    void aReleasedEntryThatNamesNoClassIsConfirmedWithTheClassesItMeasured() throws Exception
    {
        TestPack pack = pack();
        withCompiledClass(pack, () ->
        {
            bundle(pack, inputs(pack), results(2.5F));
            assertConfirmationGuardsTheClass(pack);
        });
    }

    /** Measures the pack again with the same results, then edits its compiled class. */
    private void assertConfirmationGuardsTheClass(TestPack pack) throws Exception
    {
        assertFalse(Files.exists(export(pack, compiledInputs(pack), results(2.5F))));
        BundledMuzzleMeasurements.confirmWith(exportedConfirmations());
        assertNotNull(BundledMuzzleMeasurements.matching(pack, inputs(pack)));

        compiledClass("edited");
        BundledMuzzleMeasurements.load(List.of(pack));
        assertNull(BundledMuzzleMeasurements.matching(pack, inputs(pack)));
    }

    @Test
    void anExportMeasuresInsteadOfReplaying() throws Exception
    {
        TestPack pack = pack();
        model(pack, "one");
        bundle(pack, inputs(pack), results(2.5F));
        assertNotNull(BundledMuzzleMeasurements.matching(pack, inputs(pack)));
        System.setProperty(EXPORT_PROPERTY, root.resolve("export").toString());
        assertNull(BundledMuzzleMeasurements.matching(pack, inputs(pack)));
    }

    @Test
    void anExportOfOneModuleLeavesTheOthersAsTheyAre() throws Exception
    {
        TestPack pack = pack();
        TestPack other = new TestPack("Other Pack", root.resolve("othermodule"));
        confirmBoth(pack, other);

        Path otherFile = root.resolve("export/othermodule.json");
        Files.delete(otherFile);
        Files.delete(root.resolve("export/archivepacks.json"));
        System.setProperty(EXPORT_MODULES_PROPERTY, "archivepacks");
        System.setProperty(EXPORT_PROPERTY, root.resolve("export").toString());
        assertNull(BundledMuzzleMeasurements.matching(pack, changedInputs(pack)));
        assertNotNull(BundledMuzzleMeasurements.matching(other, changedInputs(other)));

        // The other module measures differently as well, which this export does not store.
        BundledMuzzleMeasurements.export(Map.of(pack, new MuzzleMeasurementCache.Entry(changedInputs(pack), results(3F)), other,
            new MuzzleMeasurementCache.Entry(changedInputs(other), results(4F))), noModels());
        System.clearProperty(EXPORT_PROPERTY);
        assertTrue(Files.exists(root.resolve("export/archivepacks.json")));
        assertFalse(Files.exists(otherFile));
        BundledMuzzleMeasurements.confirmWith(exportedConfirmations());
        assertNull(BundledMuzzleMeasurements.matching(pack, changedInputs(pack)));
        assertNotNull(BundledMuzzleMeasurements.matching(other, changedInputs(other)));
    }

    @Test
    void oneModuleIsNotConfirmedForCodeTheOthersWereNotMeasuredWith() throws Exception
    {
        TestPack pack = pack();
        TestPack other = new TestPack("Other Pack", root.resolve("othermodule"));
        confirmBoth(pack, other);
        Path confirmations = root.resolve("export").resolve(MuzzleMeasurementConfirmations.FILE_NAME);
        System.setProperty(EXPORT_MODULES_PROPERTY, "archivepacks");

        Map<String, String> sameCode = changedInputs(pack);
        sameCode.put("definitions " + PACK, "edited again");
        Files.delete(confirmations);
        assertFalse(Files.exists(export(pack, sameCode, results(2.5F))));
        assertTrue(Files.exists(confirmations));

        Map<String, String> newCode = changedInputs(pack);
        newCode.put(CODE, "yet another");
        Files.delete(confirmations);
        assertFalse(Files.exists(export(pack, newCode, results(2.5F))));
        assertFalse(Files.exists(confirmations));
    }

    /** Ships both packs with their modules and lets the mod confirm them for {@link #changedInputs}. */
    private void confirmBoth(TestPack pack, TestPack other) throws Exception
    {
        model(pack, "one");
        model(other, "other");
        bundle(pack, inputs(pack), results(2.5F));
        bundle(other, inputs(other), results(2.5F));
        System.setProperty(EXPORT_PROPERTY, root.resolve("export").toString());
        BundledMuzzleMeasurements.export(Map.of(pack, new MuzzleMeasurementCache.Entry(changedInputs(pack), results(2.5F)), other,
            new MuzzleMeasurementCache.Entry(changedInputs(other), results(2.5F))), noModels());
        System.clearProperty(EXPORT_PROPERTY);
        BundledMuzzleMeasurements.confirmWith(exportedConfirmations());
    }

    /** Runs a test with {@link #COMPILED} on the class path of the module, where no pack lists it among its files. */
    private void withCompiledClass(TestPack pack, Executable test) throws Exception
    {
        compiledClass("compiled");
        ClassLoader original = Thread.currentThread().getContextClassLoader();
        try (URLClassLoader module = new URLClassLoader(new URL[]{root.resolve("module").toUri().toURL()}, original);
            MockedStatic<ModelClassResolver> resolver = mockStatic(ModelClassResolver.class))
        {
            Thread.currentThread().setContextClassLoader(module);
            resolver.when(() -> ModelClassResolver.find(pack, COMPILED, true)).thenReturn(new ModelClassResolver.ModelClassLocation(pack, COMPILED, false));
            assertDoesNotThrow(test);
        }
        finally
        {
            Thread.currentThread().setContextClassLoader(original);
        }
    }

    private void compiledClass(String content) throws Exception
    {
        Path file = root.resolve("module").resolve(COMPILED.replace('.', '/') + ".class");
        Files.createDirectories(file.getParent());
        Files.writeString(file, content, StandardCharsets.UTF_8);
    }

    private static Map<String, String> compiledInputs(TestPack pack)
    {
        Map<String, String> inputs = inputs(pack);
        inputs.put(MuzzleMeasurementCache.MODEL_CLASS + COMPILED, MuzzleMeasurementCache.resolvedInput(pack, COMPILED));
        return inputs;
    }

    /** The inputs a run computes for the pack, of which only the guarded ones decide a replay. */
    private static Map<String, String> inputs(TestPack pack)
    {
        Map<String, String> inputs = new TreeMap<>();
        inputs.put("options", "correct true defaultCategories true");
        inputs.put("code com.flansmod.client.model.ModelDriveable", "a code digest");
        inputs.put("definitions " + PACK, "a definition digest");
        inputs.put("loose model resources Flan", emptyDigest());
        // Location-bound inputs a bundled entry cannot promise and does not need: the trees digest covers them.
        inputs.put("provider", pack.getName() + " true " + pack.getPath());
        inputs.put("models " + pack.getPath(), "a tree digest of this machine");
        return inputs;
    }

    private static MeasuredModels noModels()
    {
        return MeasuredModels.of(Map.of());
    }

    private static String emptyDigest()
    {
        return MuzzleMeasurementCache.hex(MuzzleMeasurementCache.newDigest());
    }

    private static MuzzleMeasurementCache.Results results(float modelDepth)
    {
        MuzzleMeasurementCache.Results results = new MuzzleMeasurementCache.Results();
        results.modelDepths.put(TYPE_KEY, modelDepth);
        results.models = 1;
        return results;
    }

    /** Exports the measurements as a development run does, stores them in the pack and loads them back. */
    private void bundle(TestPack pack, Map<String, String> inputs, MuzzleMeasurementCache.Results results) throws Exception
    {
        Path exported = export(pack, inputs, results);
        Path file = pack.getAssetsPath(null).resolve(BundledMuzzleMeasurements.FILE_NAME);
        Files.createDirectories(file.getParent());
        Files.copy(exported, file, StandardCopyOption.REPLACE_EXISTING);
        BundledMuzzleMeasurements.load(List.of(pack));
    }

    /** @return where the export writes the module's file, which it does not when there is nothing to ship */
    private Path export(TestPack pack, Map<String, String> inputs, MuzzleMeasurementCache.Results results) throws Exception
    {
        Path directory = root.resolve("export");
        System.setProperty(EXPORT_PROPERTY, directory.toString());
        Path file = directory.resolve(pack.getPath().getFileName() + ".json");
        // The export task starts from an empty folder as well.
        Files.deleteIfExists(file);
        BundledMuzzleMeasurements.export(Map.of(pack, new MuzzleMeasurementCache.Entry(inputs, results)), noModels());
        // What follows is a normal launch, which replays; a run with the property set measures.
        System.clearProperty(EXPORT_PROPERTY);
        return file;
    }

    private TestPack pack()
    {
        return new TestPack(PACK, root.resolve("archivepacks"));
    }

    private static void model(TestPack pack, String content) throws Exception
    {
        Path file = pack.getModelPath("Modeltank", null);
        Files.createDirectories(file.getParent());
        Files.writeString(file, content, StandardCharsets.UTF_8);
    }

    /** A read-only pack of a module, laid out as a development run reads one. */
    private record TestPack(String name, Path path) implements IContentProvider
    {
        @Override
        public String getName()
        {
            return name;
        }

        @Override
        public Path getPath()
        {
            return path;
        }

        @Override
        public void update(String name, Path path)
        {
            throw new UnsupportedOperationException();
        }

        @Override
        public String getRunId()
        {
            return UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8)).toString();
        }

        @Override
        public boolean isPreprocessed()
        {
            return true;
        }

        @Override
        public Path getAssetsPath(@Nullable FileSystem fs)
        {
            return path.resolve("assets").resolve("flansmod");
        }

        @Override
        public Path getModelPath(String modelFullClassName, @Nullable FileSystem fs)
        {
            return path.resolve("models").resolve(modelFullClassName.replace('.', '/') + ".class");
        }
    }
}
