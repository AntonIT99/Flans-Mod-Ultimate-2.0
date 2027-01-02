package com.flansmodultimate.common.driveables.weapons;

import com.flansmodultimate.client.model.DrawingOnly;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Handle;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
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
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Digests what the measuring classes do rather than their class files, so that a change that cannot move a muzzle
 * invalidates no measurement.
 *
 * <p>
 * Line numbers, local names, annotations, generic signatures, the numbers of lambdas and the order of members do not
 * count. Neither does code that only draws: methods taking a pose stack or a vertex consumer, the ones marked
 * {@link DrawingOnly}, and private helpers and lambdas, unless a method that counts calls them. Everything else counts,
 * because a content pack may call any of it while it builds its model.
 * </p>
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class MeasuringCodeDigests
{
    private static final String DRAWING_TYPES = "Lcom/mojang/blaze3d/vertex/";
    private static final String DRAWING_ONLY = Type.getDescriptor(DrawingOnly.class);
    private static final Pattern LAMBDA = Pattern.compile("(lambda\\$.+\\$)(\\d+)");

    /** A method with what it calls, each by name and descriptor: a call may name any class of the hierarchy. */
    private record Method(MethodNode node, String key, boolean countsOnlyWhenCalled, Set<String> calls)
    {}

    /** A class file read once, for digests together with different others. */
    record ParsedClass(ClassNode node, List<Method> methods)
    {
        String name()
        {
            return node.name.replace('/', '.');
        }
    }

    static ParsedClass parse(byte[] classFile)
    {
        ClassNode node = new ClassNode();
        new ClassReader(classFile).accept(node, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        return new ParsedClass(node, node.methods.stream().map(method -> new Method(method, key(method.name, method.desc), countsOnlyWhenCalled(method), calls(method))).toList());
    }

    /** The digest of each class by its name, from class files that are looked at together. */
    static Map<String, String> digest(Collection<byte[]> classFiles)
    {
        return digest(classFiles.stream().map(MeasuringCodeDigests::parse).toList(), List.of());
    }

    /**
     * The digest of each of {@code classes} by its name.
     *
     * @param callers
     *            further classes whose calls make a method of {@code classes} count
     */
    static Map<String, String> digest(List<ParsedClass> classes, List<ParsedClass> callers)
    {
        Set<String> ignored = ignoredMethods(Stream.concat(classes.stream(), callers.stream()).flatMap(parsed -> parsed.methods().stream()).toList());
        Map<String, String> digests = new TreeMap<>();
        for (ParsedClass parsed : classes)
        {
            MessageDigest digest = MuzzleMeasurementCache.newDigest();
            digest.update(essentials(parsed, ignored));
            digests.put(parsed.name(), MuzzleMeasurementCache.hex(digest));
        }
        return digests;
    }

    /** The methods that only matter to drawing, as no method that counts calls them, directly or through others. */
    private static Set<String> ignoredMethods(List<Method> methods)
    {
        Map<String, List<Method>> uncalled = new HashMap<>();
        Deque<Method> counted = new ArrayDeque<>();
        for (Method method : methods)
        {
            if (method.countsOnlyWhenCalled())
                uncalled.computeIfAbsent(method.key(), ignored -> new ArrayList<>()).add(method);
            else
                counted.add(method);
        }
        while (!counted.isEmpty())
        {
            for (String called : counted.remove().calls())
            {
                List<Method> reached = uncalled.remove(called);
                if (reached != null)
                    counted.addAll(reached);
            }
        }
        return uncalled.keySet();
    }

    private static boolean countsOnlyWhenCalled(MethodNode method)
    {
        // Constructors and static initializers run without a call that names them.
        if (method.name.startsWith("<"))
            return false;
        return method.desc.contains(DRAWING_TYPES) || (method.access & Opcodes.ACC_PRIVATE) != 0
            || method.invisibleAnnotations != null && method.invisibleAnnotations.stream().anyMatch(annotation -> DRAWING_ONLY.equals(annotation.desc));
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
    private static byte[] essentials(ParsedClass parsed, Set<String> ignored)
    {
        ClassNode node = parsed.node();
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, node.access, node.name, null, node.superName, node.interfaces.toArray(String[]::new));
        node.fields.stream().sorted(Comparator.comparing((FieldNode field) -> field.name).thenComparing(field -> field.desc))
            .forEach(field -> writer.visitField(field.access, field.name, field.desc, null, field.value).visitEnd());
        Map<String, String> lambdas = lambdaNames(node);
        parsed.methods().stream().filter(method -> !ignored.contains(method.key()))
            .sorted(Comparator.comparing((Method method) -> lambdas.getOrDefault(method.node().name, method.node().name)).thenComparing(method -> method.node().desc))
            .forEach(method -> writeCode(method.node(), writer, lambdas));
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** The compiler numbers the lambdas of a class throughout, so each is numbered again within its own method. */
    private static Map<String, String> lambdaNames(ClassNode node)
    {
        Map<String, TreeMap<Integer, String>> byMethod = new HashMap<>();
        for (MethodNode method : node.methods)
        {
            Matcher lambda = LAMBDA.matcher(method.name);
            if ((method.access & Opcodes.ACC_SYNTHETIC) != 0 && lambda.matches())
                byMethod.computeIfAbsent(lambda.group(1), ignored -> new TreeMap<>()).put(Integer.parseInt(lambda.group(2)), method.name);
        }
        Map<String, String> names = new HashMap<>();
        byMethod.forEach((prefix, lambdas) ->
        {
            int number = 0;
            for (String name : lambdas.values())
                names.put(name, prefix + number++);
        });
        return names;
    }

    private static void writeCode(MethodNode method, ClassWriter writer, Map<String, String> lambdas)
    {
        MethodVisitor code = writer.visitMethod(method.access, lambdas.getOrDefault(method.name, method.name), method.desc, null, method.exceptions.toArray(String[]::new));
        if ((method.access & (Opcodes.ACC_ABSTRACT | Opcodes.ACC_NATIVE)) == 0)
        {
            code.visitCode();
            method.instructions.resetLabels();
            method.tryCatchBlocks.forEach(block -> block.accept(code));
            method.instructions.accept(new MethodVisitor(Opcodes.ASM9, code)
            {
                @Override
                public void visitInvokeDynamicInsn(String name, String descriptor, Handle bootstrap, Object... arguments)
                {
                    Object[] renamed = Stream.of(arguments).map(argument -> argument instanceof Handle handle ? rename(handle, lambdas) : argument).toArray();
                    super.visitInvokeDynamicInsn(name, descriptor, bootstrap, renamed);
                }
            });
            code.visitMaxs(method.maxStack, method.maxLocals);
        }
        code.visitEnd();
    }

    private static Handle rename(Handle handle, Map<String, String> lambdas)
    {
        String name = lambdas.get(handle.getName());
        return name == null ? handle : new Handle(handle.getTag(), handle.getOwner(), name, handle.getDesc(), handle.isInterface());
    }
}
