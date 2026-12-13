package com.flansmodultimate.common.driveables.weapons;

import com.flansmodultimate.content.IContentProvider;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystem;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

class BundledMuzzleMeasurementsTest
{
    private static final String EXPORT_PROPERTY = "flansmod.muzzleExportDirectory";
    private static final String PACK = "Bundled Pack";
    private static final String TYPE_KEY = PACK + "/tank";

    @TempDir Path root;

    @AfterEach
    void forget()
    {
        System.clearProperty(EXPORT_PROPERTY);
        BundledMuzzleMeasurements.load(List.of());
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
    void measuresAgainWhenTheMeasuringCodeChanged() throws Exception
    {
        TestPack pack = pack();
        model(pack, "one");
        bundle(pack, inputs(pack), results(2.5F));
        Map<String, String> changed = inputs(pack);
        changed.put("code com.flansmodultimate.common.types.DriveableType", "other");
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
    void shipsNoMeasurementOfAPackThatReadsTheModelsOfAnother() throws Exception
    {
        TestPack pack = pack();
        model(pack, "one");
        Map<String, String> borrowed = inputs(pack);
        borrowed.put(MuzzleMeasurementCache.PACK_PROVIDERS, "[every pack]");
        Path exported = export(pack, borrowed, results(2.5F));
        assertFalse(Files.exists(exported), "a pack depending on every pack must ship no measurement");
    }

    /** The inputs a run computes for the pack, of which only the guarded ones decide a replay. */
    private static Map<String, String> inputs(TestPack pack)
    {
        Map<String, String> inputs = new TreeMap<>();
        inputs.put("options", "correct true defaultCategories true");
        inputs.put("code com.flansmodultimate.common.types.DriveableType", "a code digest");
        inputs.put("definitions " + PACK, "a definition digest");
        inputs.put("loose model resources Flan", emptyDigest());
        // Location-bound inputs a bundled entry cannot promise and does not need: the trees digest covers them.
        inputs.put("provider", pack.getName() + " true " + pack.getPath());
        inputs.put("models " + pack.getPath(), "a tree digest of this machine");
        return inputs;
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
    private Path export(TestPack pack, Map<String, String> inputs, MuzzleMeasurementCache.Results results)
    {
        Path directory = root.resolve("export");
        System.setProperty(EXPORT_PROPERTY, directory.toString());
        BundledMuzzleMeasurements.export(Map.of(pack, new MuzzleMeasurementCache.Entry(inputs, results)));
        return directory.resolve(pack.getPath().getFileName() + ".json");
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
