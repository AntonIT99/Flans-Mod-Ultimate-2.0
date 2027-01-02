package com.flansmodultimate.common.driveables.weapons;

import com.flansmodultimate.client.model.DrawingOnly;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodNode;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MeasuringCodeDigestsTest
{
    private static final String NAME = "example/Model";
    private static final String DRAW = "(Lcom/mojang/blaze3d/vertex/PoseStack;)V";

    @Test
    void linesAndMemberOrderDoNotCount()
    {
        assertEquals(digest(model(1, 10, 5, false, false)), digest(model(1, 99, 5, false, false)));
        assertEquals(digest(model(1, 10, 5, false, false)), digest(model(1, 10, 5, true, false)));
    }

    @Test
    void geometryCounts()
    {
        assertNotEquals(digest(model(1, 10, 5, false, false)), digest(model(2, 10, 5, false, false)));
    }

    @Test
    void drawingCountsOnlyWhereOtherCodeCallsIt()
    {
        assertEquals(digest(model(1, 10, 5, false, false)), digest(model(1, 10, 6, false, false)));
        assertNotEquals(digest(model(1, 10, 5, false, true)), digest(model(1, 10, 6, false, true)));
    }

    @Test
    void drawingInTheMeasuringClassesDoesNotCount() throws IOException
    {
        List<byte[]> classFiles = new ArrayList<>();
        List<byte[]> redrawn = new ArrayList<>();
        int changed = 0;
        for (String input : MuzzleMeasurementCache.compiledCodeInputs().keySet())
        {
            if (!input.startsWith("measuring code "))
                continue;
            byte[] classFile = classFile(MuzzleMeasurementCache.codeClass(input));
            ClassNode node = new ClassNode();
            new ClassReader(classFile).accept(node, 0);
            for (MethodNode method : node.methods)
            {
                if (method.desc.contains("Lcom/mojang/blaze3d/vertex/"))
                {
                    method.instructions.insert(new InsnNode(Opcodes.NOP));
                    changed++;
                }
            }
            ClassWriter writer = new ClassWriter(0);
            node.accept(writer);
            classFiles.add(classFile);
            redrawn.add(writer.toByteArray());
        }
        assertTrue(changed > 50, "drawing methods: " + changed);
        assertEquals(MeasuringCodeDigests.digest(classFiles), MeasuringCodeDigests.digest(redrawn));
    }

    @Test
    void helpersOfDrawingCountOnlyWhereOtherCodeCallsThem()
    {
        for (int access : new int[]{Opcodes.ACC_PRIVATE, 0})
        {
            assertEquals(digest(withHelper(access, 1, "render", false)), digest(withHelper(access, 2, "render", false)));
            assertNotEquals(digest(withHelper(access, 1, "addBox", false)), digest(withHelper(access, 2, "addBox", false)));
        }
        // Any other method may be called by a model of a pack.
        assertNotEquals(digest(withHelper(0, 1, "render", true)), digest(withHelper(0, 2, "render", true)));
    }

    @Test
    void aHelperCountsWhereAnotherClassCallsIt()
    {
        List<MeasuringCodeDigests.ParsedClass> caller = List.of(MeasuringCodeDigests.parse(withHelper(0, 1, "addBox", false)));
        List<MeasuringCodeDigests.ParsedClass> one = List.of(MeasuringCodeDigests.parse(withHelper(0, 1, "render", false)));
        List<MeasuringCodeDigests.ParsedClass> two = List.of(MeasuringCodeDigests.parse(withHelper(0, 2, "render", false)));
        assertEquals(MeasuringCodeDigests.digest(one, List.of()), MeasuringCodeDigests.digest(two, List.of()));
        assertNotEquals(MeasuringCodeDigests.digest(one, caller), MeasuringCodeDigests.digest(two, caller));
    }

    /** A class whose method {@code caller} calls a helper: a private one, else one marked as drawing unless {@code unmarked}. */
    private static byte[] withHelper(int access, int constant, String caller, boolean unmarked)
    {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, NAME, null, "java/lang/Object", null);
        for (String name : List.of("addBox", "render"))
        {
            MethodVisitor method = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, name, "render".equals(name) ? DRAW : "()V", null, null);
            method.visitCode();
            if (name.equals(caller))
                method.visitMethodInsn(Opcodes.INVOKESTATIC, NAME, "helper", "()V", false);
            method.visitInsn(Opcodes.RETURN);
            method.visitMaxs(0, 0);
            method.visitEnd();
        }
        MethodVisitor helper = writer.visitMethod(access | Opcodes.ACC_STATIC, "helper", "()V", null, null);
        if (access == 0 && !unmarked)
            helper.visitAnnotation(Type.getDescriptor(DrawingOnly.class), false).visitEnd();
        helper.visitCode();
        helper.visitIntInsn(Opcodes.BIPUSH, constant);
        helper.visitInsn(Opcodes.POP);
        helper.visitInsn(Opcodes.RETURN);
        helper.visitMaxs(0, 0);
        helper.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static byte[] classFile(String name) throws IOException
    {
        try (InputStream in = MeasuringCodeDigestsTest.class.getResourceAsStream("/" + name.replace('.', '/') + ".class"))
        {
            assertNotNull(in, name);
            return in.readAllBytes();
        }
    }

    private static String digest(byte[] classFile)
    {
        return MeasuringCodeDigests.digest(List.of(classFile)).get(NAME.replace('/', '.'));
    }

    /** A class with a method that builds geometry and one that draws, each returning after loading its constant. */
    private static byte[] model(int geometry, int line, int drawing, boolean drawingFirst, boolean geometryDraws)
    {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, NAME, null, "java/lang/Object", null);
        if (drawingFirst)
            method(writer, "render", DRAW, drawing, line, false);
        method(writer, "addBox", "()V", geometry, line, geometryDraws);
        if (!drawingFirst)
            method(writer, "render", DRAW, drawing, line, false);
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static void method(ClassWriter writer, String name, String descriptor, int constant, int line, boolean draws)
    {
        MethodVisitor method = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, name, descriptor, null, null);
        method.visitCode();
        Label start = new Label();
        method.visitLabel(start);
        method.visitLineNumber(line, start);
        method.visitIntInsn(Opcodes.BIPUSH, constant);
        method.visitInsn(Opcodes.POP);
        if (draws)
        {
            method.visitInsn(Opcodes.ACONST_NULL);
            method.visitMethodInsn(Opcodes.INVOKESTATIC, NAME, "render", DRAW, false);
        }
        method.visitInsn(Opcodes.RETURN);
        method.visitMaxs(0, 0);
        method.visitEnd();
    }
}
