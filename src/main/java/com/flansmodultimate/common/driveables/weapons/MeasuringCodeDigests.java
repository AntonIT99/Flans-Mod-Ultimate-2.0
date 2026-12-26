package com.flansmodultimate.common.driveables.weapons;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

import java.security.MessageDigest;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Digests what the measuring classes do rather than their class files, so that a change that cannot move a muzzle
 * invalidates no measurement.
 *
 * <p>
 * Line numbers, local names, annotations, generic signatures and the order of members do not count. Neither do methods
 * that draw, which are the ones taking a pose stack or a vertex consumer, unless a method that counts calls them.
 * Everything else counts, because a content pack may call any of it while it builds its model.
 * </p>
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class MeasuringCodeDigests
{
    private static final String DRAWING_TYPES = "Lcom/mojang/blaze3d/vertex/";

    /** The digest of each class by its name, from class files that are looked at together. */
    static Map<String, String> digest(Collection<byte[]> classFiles)
    {
        List<ClassNode> classes = new ArrayList<>();
        for (byte[] classFile : classFiles)
        {
            ClassNode node = new ClassNode();
            new ClassReader(classFile).accept(node, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            classes.add(node);
        }
        Set<String> drawing = drawingMethods(classes);
        Map<String, String> digests = new TreeMap<>();
        for (ClassNode node : classes)
        {
            MessageDigest digest = MuzzleMeasurementCache.newDigest();
            digest.update(essentials(node, drawing));
            digests.put(node.name.replace('/', '.'), MuzzleMeasurementCache.hex(digest));
        }
        return digests;
    }

    /** The methods that draw and that no other method calls, by name and descriptor: a call may name any class of the hierarchy. */
    private static Set<String> drawingMethods(List<ClassNode> classes)
    {
        Set<String> drawing = new HashSet<>();
        Deque<MethodNode> counted = new ArrayDeque<>();
        List<MethodNode> methods = classes.stream().flatMap(node -> node.methods.stream()).toList();
        for (MethodNode method : methods)
        {
            if (method.desc.contains(DRAWING_TYPES))
                drawing.add(key(method.name, method.desc));
            else
                counted.add(method);
        }
        while (!counted.isEmpty())
        {
            for (String called : calls(counted.remove()))
            {
                if (drawing.remove(called))
                    methods.stream().filter(method -> key(method.name, method.desc).equals(called)).forEach(counted::add);
            }
        }
        return drawing;
    }

    private static Set<String> calls(MethodNode method)
    {
        Set<String> calls = new HashSet<>();
        for (AbstractInsnNode instruction : method.instructions)
        {
            if (instruction instanceof MethodInsnNode call)
                calls.add(key(call.name, call.desc));
            else if (instruction instanceof InvokeDynamicInsnNode dynamic)
            {
                for (Object argument : dynamic.bsmArgs)
                {
                    if (argument instanceof Handle handle)
                        calls.add(key(handle.getName(), handle.getDesc()));
                }
            }
        }
        return calls;
    }

    private static String key(String name, String descriptor)
    {
        return name + descriptor;
    }

    /** The class written again from what counts, so its constants are numbered by that alone. */
    private static byte[] essentials(ClassNode node, Set<String> drawing)
    {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, node.access, node.name, null, node.superName, node.interfaces.toArray(String[]::new));
        node.fields.stream().sorted(Comparator.comparing((FieldNode field) -> field.name).thenComparing(field -> field.desc))
            .forEach(field -> writer.visitField(field.access, field.name, field.desc, null, field.value).visitEnd());
        node.methods.stream().filter(method -> !drawing.contains(key(method.name, method.desc)))
            .sorted(Comparator.comparing((MethodNode method) -> method.name).thenComparing(method -> method.desc)).forEach(method ->
            {
                method.signature = null;
                method.parameters = null;
                method.visibleAnnotations = null;
                method.invisibleAnnotations = null;
                method.visibleTypeAnnotations = null;
                method.invisibleTypeAnnotations = null;
                method.visibleParameterAnnotations = null;
                method.invisibleParameterAnnotations = null;
                method.accept(writer);
            });
        writer.visitEnd();
        return writer.toByteArray();
    }
}
