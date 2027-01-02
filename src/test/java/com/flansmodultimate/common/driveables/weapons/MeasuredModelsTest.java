package com.flansmodultimate.common.driveables.weapons;

import com.flansmodultimate.common.types.AAGunType;
import com.flansmodultimate.common.types.EnumType;
import com.flansmodultimate.common.types.InfoType;
import com.flansmodultimate.common.types.TypeFile;
import com.flansmodultimate.content.IContentProvider;
import com.flansmodultimate.platform.PlatformPaths;
import com.flansmodultimate.util.ModelClassResolver.ModelClassLocation;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.MockedStatic;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystem;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mockStatic;

class MeasuredModelsTest
{
    private static final String EXPORT_PROPERTY = "flansmod.muzzleExportDirectory";
    private static final String PREVIOUS_PROPERTY = "flansmod.muzzleMeasuredModels";
    private static final String MODELS = "com/flansmod/client/model/testpack/";
    private static final String DRAW = "(Lcom/mojang/blaze3d/vertex/PoseStack;)V";

    @TempDir Path root;
    private TestPack pack;
    private AAGunType type;

    @BeforeEach
    void pack() throws Exception
    {
        pack = new TestPack(root.resolve("testpack"));
        type = new AAGunType();
        type.load(new TypeFile("measuredGun", EnumType.AA_GUN, pack, List.of("ShortName measuredGun", "NumBarrels 2")));
        model("ModelBase", "java/lang/Object", 1, 1);
        model("ModelGun", MODELS + "ModelBase", 1, 1);
        model("ModelOther", "java/lang/Object", 1, 1);
    }

    @AfterEach
    void forget()
    {
        System.clearProperty(EXPORT_PROPERTY);
        System.clearProperty(PREVIOUS_PROPERTY);
        BundledMuzzleMeasurements.forget();
    }

    @Test
    void aModelCountsWithAllItIsBuiltFrom() throws Exception
    {
        String before = modelDigest();
        model("ModelGun", MODELS + "ModelBase", 2, 1);
        assertNotEquals(before, modelDigest());

        model("ModelGun", MODELS + "ModelBase", 1, 1);
        assertEquals(before, modelDigest());
        model("ModelBase", "java/lang/Object", 2, 1);
        assertNotEquals(before, modelDigest());

        model("ModelBase", "java/lang/Object", 1, 1);
        Files.writeString(pack.getModelPath("mesh", null).resolveSibling("gun.obj"), "v 0 0 0", StandardCharsets.UTF_8);
        assertNotEquals(before, modelDigest());
    }

    @Test
    void otherModelsAndDrawingLeaveAModelUnchanged() throws Exception
    {
        String before = modelDigest();
        model("ModelOther", "java/lang/Object", 2, 1);
        model("ModelGun", MODELS + "ModelBase", 1, 2);
        model("ModelBase", "java/lang/Object", 1, 2);
        assertEquals(before, modelDigest());
    }

    @Test
    void anUnchangedTypeKeepsWhatItsModuleShips() throws Exception
    {
        MuzzleMeasurementCache.Results shipped = results(2F);
        ship(shipped);
        MeasuredModels next = afterExport(shipped, false);

        MuzzleMeasurementCache.Results kept = next.unchanged(type, "measured with");
        assertNotNull(kept);
        assertEquals(List.of(MuzzleMeasurementCache.typeKey(type)), List.copyOf(kept.modelDepths.keySet()));
        assertNull(next.unchanged(type, "something else"));
    }

    @Test
    void aTypeIsMeasuredAgainWhereItsModuleShipsOtherResults() throws Exception
    {
        ship(results(3F));
        assertNull(afterExport(results(2F), false).unchanged(type, "measured with"));
    }

    @Test
    void aTypeThatCouldNotBeMeasuredIsMeasuredAgain() throws Exception
    {
        ship(results(2F));
        assertNull(afterExport(results(2F), true).unchanged(type, "measured with"));
    }

    @Test
    void otherMeasuringCodeMeasuresEverythingAgain() throws Exception
    {
        MuzzleMeasurementCache.Results shipped = results(2F);
        ship(shipped);
        MeasuredModels other = MeasuredModels.of(Map.of("options", "others"));
        other.remember(type, "measured with");
        other.store(pack, shipped);
        assertNull(read(other).unchanged(type, "measured with"));
    }

    @Test
    void valuesOfTheDefinitionCount()
    {
        AAGunType edited = new AAGunType();
        edited.load(new TypeFile("measuredGun", EnumType.AA_GUN, pack, List.of("ShortName measuredGun", "NumBarrels 4")));
        assertEquals(typeDigest(type), typeDigest(type));
        assertNotEquals(typeDigest(type), typeDigest(edited));
    }

    private String typeDigest(InfoType measured)
    {
        return MeasuredModels.typeDigest(measured, "ModelGun", "a model digest", fingerprints(measured));
    }

    private MuzzleMeasurementCache.Fingerprints fingerprints(InfoType measured)
    {
        try (MockedStatic<PlatformPaths> paths = mockStatic(PlatformPaths.class))
        {
            paths.when(PlatformPaths::gameDir).thenReturn(root.resolve("game"));
            paths.when(PlatformPaths::configDir).thenReturn(root.resolve("config"));
            return MuzzleMeasurementCache.fingerprints(List.of(pack), Map.of(pack, "definitions"), List.of(measured), true, new MuzzleMeasurementCache.State());
        }
    }

    /** What the export after one that stored {@code results} knows. */
    private MeasuredModels afterExport(MuzzleMeasurementCache.Results results, boolean failed) throws IOException
    {
        MeasuredModels measured = MeasuredModels.of(fingerprints(type).shared());
        measured.remember(type, "measured with");
        if (failed)
            measured.forget(type);
        measured.store(pack, results);
        return read(measured);
    }

    private MeasuredModels read(MeasuredModels measured) throws IOException
    {
        Path file = root.resolve(MeasuredModels.FILE_NAME);
        Files.writeString(file, measured.toJson(true), StandardCharsets.UTF_8);
        System.setProperty(PREVIOUS_PROPERTY, file.toString());
        System.setProperty(EXPORT_PROPERTY, root.resolve("export").toString());
        return MeasuredModels.read(fingerprints(type));
    }

    private void ship(MuzzleMeasurementCache.Results results) throws IOException
    {
        Path directory = root.resolve("export");
        System.setProperty(EXPORT_PROPERTY, directory.toString());
        BundledMuzzleMeasurements.export(Map.of(pack, new MuzzleMeasurementCache.Entry(fingerprints(type).own(pack), results)), MeasuredModels.of(Map.of()));
        Path file = pack.getAssetsPath(null).resolve(BundledMuzzleMeasurements.FILE_NAME);
        Files.createDirectories(file.getParent());
        Files.copy(directory.resolve("testpack.json"), file);
        BundledMuzzleMeasurements.load(List.of(pack));
    }

    private MuzzleMeasurementCache.Results results(float depth)
    {
        MuzzleMeasurementCache.Results results = new MuzzleMeasurementCache.Results();
        results.modelDepths.put(MuzzleMeasurementCache.typeKey(type), depth);
        results.modelDepths.put("testpack/another", depth);
        return results;
    }

    private String modelDigest()
    {
        BundledMuzzleMeasurements.load(List.of(pack));
        return MeasuredModels.of(Map.of()).modelDigest(new ModelClassLocation(pack, (MODELS + "ModelGun").replace('/', '.'), true));
    }

    /** A class file of the pack whose constructor builds from one constant and whose drawing uses another. */
    private void model(String name, String superName, int geometry, int drawing) throws IOException
    {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, MODELS + name, null, superName, null);
        MethodVisitor constructor = writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        constructor.visitCode();
        constructor.visitVarInsn(Opcodes.ALOAD, 0);
        constructor.visitMethodInsn(Opcodes.INVOKESPECIAL, superName, "<init>", "()V", false);
        end(constructor, geometry);
        MethodVisitor render = writer.visitMethod(Opcodes.ACC_PUBLIC, "render", DRAW, null, null);
        render.visitCode();
        end(render, drawing);
        writer.visitEnd();
        Path file = pack.getModelPath((MODELS + name).replace('/', '.'), null);
        Files.createDirectories(file.getParent());
        Files.write(file, writer.toByteArray());
    }

    private static void end(MethodVisitor method, int constant)
    {
        method.visitIntInsn(Opcodes.BIPUSH, constant);
        method.visitInsn(Opcodes.POP);
        method.visitInsn(Opcodes.RETURN);
        method.visitMaxs(0, 0);
        method.visitEnd();
    }

    /** A read-only pack of a module, laid out as a development run reads one. */
    private record TestPack(Path path) implements IContentProvider
    {
        @Override
        public String getName()
        {
            return "testpack";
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
            return UUID.nameUUIDFromBytes(path.toString().getBytes(StandardCharsets.UTF_8)).toString();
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
