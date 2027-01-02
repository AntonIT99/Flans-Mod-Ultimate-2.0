package com.flansmodultimate.common.driveables.weapons;

import com.flansmodultimate.content.IContentProvider;
import com.flansmodultimate.util.ClassLoaderUtils;
import com.flansmodultimate.util.ModelClassResolver.ModelClassLocation;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.jetbrains.annotations.Nullable;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.Remapper;
import org.objectweb.asm.tree.ClassNode;

import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * Digests all a model is built from: its class with every class it extends or uses, as far as they are models, and the
 * meshes of its pack. As in the measuring code, what only draws does not count.
 */
@RequiredArgsConstructor(access = AccessLevel.PRIVATE)
final class ModelSources
{
    private static final String MODEL_PACKAGE = "com/flansmod/client/model/";

    private final ModelClassLocation location;
    /** The measuring code, which counts on its own but may call methods of the model. */
    private final List<MeasuringCodeDigests.ParsedClass> measuringCode;
    private final Map<String, MeasuringCodeDigests.ParsedClass> classes = new HashMap<>();
    private final Deque<String> pending = new ArrayDeque<>();

    /** @throws IOException if a class the model is built from cannot be read */
    static String digest(ModelClassLocation location, List<MeasuringCodeDigests.ParsedClass> measuringCode) throws IOException
    {
        ModelSources sources = new ModelSources(location, measuringCode);
        sources.readClasses();
        MessageDigest digest = MuzzleMeasurementCache.newDigest();
        MeasuringCodeDigests.digest(List.copyOf(sources.classes.values()), measuringCode).forEach((name, content) -> MuzzleMeasurementCache.update(digest, name + " " + content));
        MuzzleMeasurementCache.update(digest, "meshes " + BundledMuzzleMeasurements.meshDigest(location.contentPack()));
        return MuzzleMeasurementCache.hex(digest);
    }

    private void readClasses() throws IOException
    {
        String model = location.className().replace('.', '/');
        add(model, read(model, location.ownClassFile()));
        while (!pending.isEmpty())
        {
            String name = pending.remove();
            if (!classes.containsKey(name) && measuringCode.stream().noneMatch(code -> code.node().name.equals(name)))
                add(name, read(name, isOwnModel(name)));
        }
    }

    private void add(String name, @Nullable byte[] classFile)
    {
        // A missing class fails the model the same way every time; one that appears later is found here.
        if (classFile == null)
            return;
        MeasuringCodeDigests.ParsedClass parsed = MeasuringCodeDigests.parse(classFile);
        classes.put(name, parsed);
        pending.addAll(usedClasses(parsed.node()));
    }

    /** As the class loader of a pack finds a class: its own models first, then the classes of the mod, then the rest of the pack. */
    @Nullable
    private byte[] read(String name, boolean preferPack) throws IOException
    {
        IContentProvider pack = location.contentPack();
        String className = name.replace('/', '.');
        if (!preferPack)
        {
            // The loader ClassLoaderUtils finds the classes of the mod and its modules with.
            try (InputStream in = Thread.currentThread().getContextClassLoader().getResourceAsStream(name + ".class"))
            {
                if (in != null)
                    return in.readAllBytes();
            }
        }
        return ClassLoaderUtils.ownClassName(pack, className) == null ? null : ClassLoaderUtils.getClassLoader(pack).readClassData(className);
    }

    private boolean isOwnModel(String name)
    {
        return name.startsWith(MODEL_PACKAGE) && name.indexOf('/', MODEL_PACKAGE.length()) >= 0 && ClassLoaderUtils.hasClassFile(location.contentPack(), name.replace('/', '.'));
    }

    /** The model classes and other class files of the pack a class names anywhere. What else it uses of the game reads no geometry. */
    private Set<String> usedClasses(ClassNode node)
    {
        Set<String> names = new TreeSet<>();
        node.accept(new ClassRemapper(new ClassNode(), new Remapper()
        {
            @Override
            public String map(String internalName)
            {
                if (internalName.startsWith(MODEL_PACKAGE) || ClassLoaderUtils.hasClassFile(location.contentPack(), internalName.replace('/', '.')))
                    names.add(internalName);
                return internalName;
            }
        }));
        return names;
    }
}
