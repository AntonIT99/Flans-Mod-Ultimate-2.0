package com.flansmodultimate.util;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Collection;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

/**
 * Pack models are compiled against several forks of the original mod. One that uses a field or method the mod lacks fails
 * to load, and its item silently shows only the flat icon, so everything a bundled model needs while it is constructed must exist.
 */
class BundledModelLinkageTest
{
    private static final Pattern MODEL = Pattern.compile("(?im)^[ \\t]*\\w*Model[ \\t]+(\\S+)");
    private static final String MODEL_PACKAGE = "com/flansmod/client/model/";
    private static final Set<String> CONSTRUCTORS = Set.of("<init>", "<clinit>");
    /** Name and descriptor of all members of a mod class, with inherited ones. Models use the same few classes over and over. */
    private static final Map<String, Set<String>> MOD_MEMBERS = new ConcurrentHashMap<>();

    @Test
    @Tag("release")
    void everythingTheModelsUseWhileConstructedExists() throws IOException
    {
        List<Path> packs = packs();
        assumeFalse(packs.isEmpty(), "No bundled packs in this checkout");
        List<String> missing = packs.parallelStream().flatMap(pack -> new PackModels(pack).missing().stream()).sorted().toList();
        assertEquals(List.of(), missing);
    }

    private static List<Path> packs() throws IOException
    {
        try (Stream<Path> folders = Files.find(Path.of("src"), 5, (path, attributes) -> attributes.isDirectory() && path.endsWith("resources/flans_content")))
        {
            return folders.flatMap(BundledModelLinkageTest::children).filter(pack -> Files.isDirectory(pack.resolve("models"))).toList();
        }
    }

    private static Stream<Path> children(Path folder)
    {
        try (Stream<Path> children = Files.list(folder))
        {
            return children.toList().stream();
        }
        catch (IOException e)
        {
            throw new UncheckedIOException(e);
        }
    }

    private static final class PackModels
    {
        private final Path pack;
        /** Class files by their lower-case internal name, as definitions do not always match the case of the file. */
        private final Map<String, Path> files = new HashMap<>();
        private final Map<String, ModelClass> classes = new HashMap<>();
        private final Set<String> missing = new TreeSet<>();

        private PackModels(Path pack)
        {
            this.pack = pack;
        }

        private Collection<String> missing()
        {
            Path models = pack.resolve("models");
            try (Stream<Path> classFiles = Files.walk(models); Stream<Path> definitions = Files.walk(pack.resolve("definitions")))
            {
                classFiles.filter(file -> file.toString().endsWith(".class"))
                    .forEach(file -> files.put(models.relativize(file).toString().replace('\\', '/').replace(".class", "").toLowerCase(Locale.ROOT), file));
                Set<String> used = new HashSet<>();
                for (Path definition : definitions.filter(file -> file.toString().endsWith(".txt")).toList())
                {
                    Matcher matcher = MODEL.matcher(Files.readString(definition, StandardCharsets.ISO_8859_1));
                    while (matcher.find())
                        used.add(internalName(matcher.group(1)));
                }
                for (String name : used)
                {
                    ModelClass model = packClass(name);
                    if (model != null)
                        checkConstruction(model);
                }
            }
            catch (IOException e)
            {
                throw new UncheckedIOException(e);
            }
            return missing;
        }

        private static String internalName(String model)
        {
            int simpleName = model.lastIndexOf('.') + 1;
            return MODEL_PACKAGE + model.substring(0, simpleName).replace('.', '/') + "Model" + model.substring(simpleName);
        }

        private ModelClass packClass(String name) throws IOException
        {
            String key = name.toLowerCase(Locale.ROOT);
            ModelClass modelClass = classes.get(key);
            Path file = files.get(key);
            if (modelClass == null && file != null)
            {
                modelClass = new ModelClass();
                new ClassReader(ClassLoaderUtils.transformClass(Files.readAllBytes(file)).classData()).accept(modelClass, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
                classes.put(key, modelClass);
                // A few files declare another class than their name says
                classes.putIfAbsent(modelClass.name.toLowerCase(Locale.ROOT), modelClass);
            }
            return modelClass;
        }

        /** Follows the constructor into the methods of the same class, where large models build their parts. */
        private void checkConstruction(ModelClass model) throws IOException
        {
            Deque<String> open = new ArrayDeque<>(model.uses.keySet().stream().filter(method -> CONSTRUCTORS.contains(method.substring(0, method.indexOf('(')))).toList());
            Set<String> seen = new HashSet<>(open);
            while (!open.isEmpty())
            {
                for (Member member : model.uses.get(open.pop()))
                {
                    if (!exists(member.owner(), member.signature()))
                        missing.add(pack.getFileName() + ": " + model.name + " needs " + member.owner() + "." + member.signature());
                    if (member.owner().equals(model.name) && model.uses.containsKey(member.signature()) && seen.add(member.signature()))
                        open.push(member.signature());
                }
            }
        }

        private boolean exists(String owner, String signature) throws IOException
        {
            if (!owner.startsWith("com/flansmod"))
                return true;
            Set<String> modMembers = MOD_MEMBERS.computeIfAbsent(owner, BundledModelLinkageTest::modMembers);
            if (!modMembers.isEmpty())
                return modMembers.contains(signature);
            ModelClass packClass = packClass(owner);
            return packClass != null && (packClass.fields.contains(signature) || packClass.uses.containsKey(signature) || exists(packClass.superName, signature));
        }
    }

    /** A field or method; the signature is its name followed by its descriptor. */
    private record Member(String owner, String signature)
    {}

    /** Keeps only the distinct members each method uses, as the models themselves are far too large to hold in memory. */
    private static final class ModelClass extends ClassVisitor
    {
        private final Set<String> fields = new HashSet<>();
        private final Map<String, Set<Member>> uses = new HashMap<>();
        private String name;
        private String superName;

        private ModelClass()
        {
            super(Opcodes.ASM9);
        }

        @Override
        public void visit(int version, int access, String name, String signature, String superName, String[] interfaces)
        {
            this.name = name;
            this.superName = superName;
        }

        @Override
        public FieldVisitor visitField(int access, String name, String descriptor, String signature, Object value)
        {
            fields.add(name + descriptor);
            return null;
        }

        @Override
        public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions)
        {
            Set<Member> members = new LinkedHashSet<>();
            uses.put(name + descriptor, members);
            return new MethodVisitor(Opcodes.ASM9)
            {
                @Override
                public void visitFieldInsn(int opcode, String owner, String name, String descriptor)
                {
                    members.add(new Member(owner, name + descriptor));
                }

                @Override
                public void visitMethodInsn(int opcode, String owner, String name, String descriptor, boolean isInterface)
                {
                    members.add(new Member(owner, name + descriptor));
                }
            };
        }
    }

    /** Empty when the mod does not have the class. */
    private static Set<String> modMembers(String internalName)
    {
        Set<String> members = new HashSet<>();
        try
        {
            Class<?> type = Class.forName(internalName.replace('/', '.'), false, BundledModelLinkageTest.class.getClassLoader());
            Arrays.stream(type.getDeclaredConstructors()).forEach(constructor -> members.add("<init>" + Type.getConstructorDescriptor(constructor)));
            for (Class<?> current = type; current != null; current = current.getSuperclass())
            {
                Arrays.stream(current.getDeclaredFields()).forEach(field -> members.add(field.getName() + Type.getDescriptor(field.getType())));
                Arrays.stream(current.getDeclaredMethods()).forEach(method -> members.add(method.getName() + Type.getMethodDescriptor(method)));
            }
            for (Method method : type.getMethods())
            {
                // Default methods of interfaces
                members.add(method.getName() + Type.getMethodDescriptor(method));
            }
        }
        catch (ClassNotFoundException e)
        {
            // Only the pack can have it
        }
        return members;
    }
}
