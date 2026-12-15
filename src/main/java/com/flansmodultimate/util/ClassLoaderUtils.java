package com.flansmodultimate.util;

import com.flansmodultimate.content.IContentProvider;
import lombok.*;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.objectweb.asm.*;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.SimpleRemapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ClassLoaderUtils
{
    private static final String ADD_BOX = "addBox";

    /** A transformed legacy class file together with the OpenGL transforms found inside it. */
    public record ModifiedClass(byte[] classData, List<TransformOp> transforms)
    {
        @Override
        public boolean equals(Object other)
        {
            if (this == other)
                return true;
            if (!(other instanceof ModifiedClass that))
                return false;
            return Arrays.equals(classData, that.classData) && Objects.equals(transforms, that.transforms);
        }

        @Override
        public int hashCode()
        {
            return 31 * Arrays.hashCode(classData) + Objects.hashCode(transforms);
        }

        @Override
        @NotNull
        public String toString()
        {
            return "ModifiedClass[classData=" + Arrays.toString(classData) + ", transforms=" + transforms + "]";
        }
    }

    /**
     * One loader per class file tree, keyed by {@link IContentProvider#getModelSourceId()}, so equally named
     * model classes of different content packs stay separate from each other and from the mod's own classes.
     */
    private static final Map<String, ContentPackClassLoader> classLoaders = new ConcurrentHashMap<>();

    /** OpenGL transforms of the legacy model classes, keyed by the loaded class itself. */
    private static final Map<Class<?>, List<TransformOp>> transforms = new ConcurrentHashMap<>();

    @Getter
    private static final Map<String, String> minecraftMethodMappings = Map.ofEntries(Map.entry("func_78084_a", "getTextureOffset"), Map.entry("func_78085_a", "setTextureOffset"),
        Map.entry("func_78086_a", "setLivingAnimations"), Map.entry("func_78087_a", "setRotationAngles"), Map.entry("func_78088_a", "render"), Map.entry("func_78784_a", "setTextureOffset"),
        Map.entry("func_78785_a", "render"), Map.entry("func_78786_a", ADD_BOX), Map.entry("func_78787_b", "setTextureSize"), Map.entry("func_78788_d", "compileDisplayList"),
        Map.entry("func_78789_a", ADD_BOX), Map.entry("func_78790_a", ADD_BOX), Map.entry("func_78791_b", "renderWithRotation"), Map.entry("func_78792_a", "addChild"),
        Map.entry("func_78793_a", "setRotationPoint"), Map.entry("func_78794_c", "postRender"), Map.entry("func_85181_a", "getRandomModelBox"), Map.entry("func_178685_a", "copyModelAngles"),
        Map.entry("func_178686_a", "setModelAttributes"));

    @Getter
    private static final Map<String, String> minecraftFieldMappings = Map.ofEntries(Map.entry("field_78782_b", "textureOffsetY"), Map.entry("field_78783_a", "textureOffsetX"),
        Map.entry("field_78795_f", "rotateAngleX"), Map.entry("field_78796_g", "rotateAngleY"), Map.entry("field_78797_d", "rotationPointY"), Map.entry("field_78798_e", "rotationPointZ"),
        Map.entry("field_78799_b", "textureHeight"), Map.entry("field_78800_c", "rotationPointX"), Map.entry("field_78801_a", "textureWidth"), Map.entry("field_78802_n", "boxName"),
        Map.entry("field_78803_o", "textureOffsetX"), Map.entry("field_78804_l", "cubeList"), Map.entry("field_78805_m", "childModels"), Map.entry("field_78806_j", "showModel"),
        Map.entry("field_78807_k", "isHidden"), Map.entry("field_78808_h", "rotateAngleZ"), Map.entry("field_78809_i", "mirror"), Map.entry("field_78810_s", "baseModel"),
        Map.entry("field_78811_r", "displayList"), Map.entry("field_78812_q", "compiled"), Map.entry("field_78813_p", "textureOffsetY"), Map.entry("field_82906_o", "offsetX,0"),
        Map.entry("field_82907_q", "offsetZ,0"), Map.entry("field_82908_p", "offsetY,0"));

    private static final Map<String, ClassNameIndex> CLASS_NAME_INDEXES = new java.util.concurrent.ConcurrentHashMap<>();
    private static final Map<String, String> classMappings = Map.ofEntries(Map.entry("net/minecraft/client/model/ModelRenderer", "com/flansmodultimate/client/model/ModelRenderer"),
        Map.entry("net/minecraft/entity/Entity", "net/minecraft/world/entity/Entity"), Map.entry("net/minecraft/entity/EntityLivingBase", "net/minecraft/world/entity/LivingEntity"));

    private static final String LEGACY_SHIMS = "com/flansmodultimate/client/model/legacy/";
    /**
     * Legacy models that draw Wavefront meshes in immediate mode, such as the Soviet Flan's Mod cars, run their own
     * render code. Only those classes get the 1.7.10 API they call redirected to shims that draw into the frame's buffers.
     */
    private static final Map<String, String> legacyMeshMappings = Map.of("net/minecraft/util/ResourceLocation", LEGACY_SHIMS + "LegacyResourceLocation",
        "net/minecraftforge/client/model/IModelCustom", LEGACY_SHIMS + "LegacyModelCustom", "net/minecraftforge/client/model/obj/WavefrontObject", LEGACY_SHIMS + "LegacyObjModel",
        "net/minecraftforge/client/model/AdvancedModelLoader", LEGACY_SHIMS + "LegacyAdvancedModelLoader", "net/minecraft/client/Minecraft", LEGACY_SHIMS + "LegacyMinecraft",
        "net/minecraft/client/renderer/texture/TextureManager", LEGACY_SHIMS + "LegacyMinecraft$LegacyTextureManager", "org/lwjgl/opengl/GL11", LEGACY_SHIMS + "LegacyGL11");
    private static final List<String> LEGACY_MESH_MARKERS = List.of("net/minecraftforge/client/model/IModelCustom", "com/flansmod/client/model/SovietModelVehicle",
        "com/flansmod/client/model/ModelWrapperDisplayList");

    private static final String LEGACY_MODELBASE = "net/minecraft/client/model/ModelBase";
    private static final String NEW_MODELBASE = "com/flansmodultimate/client/model/ModelBase";
    private static final String INTERFACE_MODELBASE = "com/wolffsmod/api/client/model/IModelBase";

    public static Map<String, String> getSourceClassMappings()
    {
        Map<String, String> map = new HashMap<>();
        map.put(LEGACY_MODELBASE.replace('/', '.'), NEW_MODELBASE.replace('/', '.'));
        classMappings.forEach((from, to) -> map.put(from.replace('/', '.'), to.replace('/', '.')));
        return Map.copyOf(map);
    }

    /** Loader of the class files shipped inside one content pack. */
    public static ContentPackClassLoader getClassLoader(IContentProvider contentProvider)
    {
        return classLoaders.computeIfAbsent(contentProvider.getModelSourceId(), modelSourceId -> new ContentPackClassLoader(contentProvider));
    }

    /**
     * Loads the model class {@code className} for one content pack.
     *
     * @param preferContentPackClass
     *            load the class file the content pack ships instead of the class of that
     *            name compiled into the mod. Pass {@code false} to let the mod's own class
     *            win, which falls back to the content pack for classes the mod lacks.
     * @throws IOException
     *             if the class has to be read from the content pack but its class file cannot be read
     */
    public static Class<?> loadModelClass(IContentProvider contentProvider, String className, boolean preferContentPackClass) throws IOException
    {
        if (preferContentPackClass)
            return getClassLoader(contentProvider).loadContentPackClass(className);

        Class<?> modClass = findModClass(className);
        return modClass != null ? modClass : getClassLoader(contentProvider).loadContentPackClass(className);
    }

    /** @return the class name as the content pack spells it, whatever case its definition used, or null when the pack does not ship it */
    @Nullable
    public static String ownClassName(IContentProvider contentProvider, String className)
    {
        if (!contentProvider.isPreprocessed() && (contentProvider.isDirectory() || contentProvider.isArchive()))
            return classNameIndex(contentProvider).resolve(className);
        return hasClassFile(contentProvider, className) ? className : null;
    }

    /** The class files of a pack's model tree, listed once: a missing model class is looked up in every other pack. */
    private static ClassNameIndex classNameIndex(IContentProvider contentProvider)
    {
        return CLASS_NAME_INDEXES.computeIfAbsent(contentProvider.getModelSourceId(), id -> indexClassNames(contentProvider));
    }

    private static ClassNameIndex indexClassNames(IContentProvider contentProvider)
    {
        FileSystem fs = FileUtils.createFileSystem(contentProvider);
        Path root = contentProvider.getModelPath("Model", fs).getParent();
        if (root == null || !Files.isDirectory(root))
        {
            FileUtils.closeFileSystem(fs, contentProvider);
            return new ClassNameIndex(List.of());
        }
        try (java.util.stream.Stream<Path> files = Files.walk(root))
        {
            return new ClassNameIndex(files.filter(file -> file.toString().endsWith(FileUtils.CLASS_EXTENSION)).map(file -> {
                String relative = root.relativize(file).toString().replace(file.getFileSystem().getSeparator(), ".");
                return relative.substring(0, relative.length() - FileUtils.CLASS_EXTENSION.length());
            }).toList());
        }
        catch (IOException e)
        {
            FlansLog.log.warn("Could not list the model classes of {}", contentProvider.getName(), e);
            return new ClassNameIndex(java.util.List.of());
        }
        finally
        {
            FileUtils.closeFileSystem(fs, contentProvider);
        }
    }

    public static String declaredClassName(byte[] classData)
    {
        return new ClassReader(classData).getClassName().replace('/', '.');
    }

    public static boolean isModClass(String className)
    {
        return findModClass(className) != null;
    }

    /**
     * Whether the pack ships a class file of exactly this name. Answered from the pack's listed class files rather
     * than one file system call per question, so it matches by exact case on every platform, as an archive does.
     */
    public static boolean hasClassFile(IContentProvider contentProvider, String className)
    {
        return (contentProvider.isDirectory() || contentProvider.isArchive()) && classNameIndex(contentProvider).contains(className);
    }

    /** The OpenGL transforms a legacy model class applies to itself, or {@code null} if it has none. */
    @Nullable
    public static List<TransformOp> getTransforms(Class<?> modelClass)
    {
        return transforms.get(modelClass);
    }

    static void registerTransforms(Class<?> modelClass, List<TransformOp> modelTransforms)
    {
        if (!modelTransforms.isEmpty())
            transforms.put(modelClass, modelTransforms);
    }

    /** Rewrites a legacy model class that is only stored as a class file instead of being loaded. */
    public static ModifiedClass transformClass(byte[] classData)
    {
        return transformClass(classData, null);
    }

    /**
     * Rewrites a legacy 1.7.10 / 1.12.2 model class so it can run against the current model framework.
     *
     * @param classLoader
     *            the loader the class is defined with, used to resolve the types the rewritten
     *            class refers to. Pass {@code null} to resolve them with the context loader.
     */
    public static ModifiedClass transformClass(byte[] classData, @Nullable ClassLoader classLoader)
    {
        ClassReader cr = new ClassReader(classData);

        Map<String, String> map = new HashMap<>(classMappings);
        map.put(LEGACY_MODELBASE, INTERFACE_MODELBASE);
        if (drawsLegacyMeshes(classData))
            map.putAll(legacyMeshMappings);

        List<TransformOp> modelTransforms = new ArrayList<>();
        ClassWriter cw = new SafeClassWriter(cr, ClassWriter.COMPUTE_FRAMES | ClassWriter.COMPUTE_MAXS, classLoader);
        ClassVisitor superAndOwnerFixVisitor = getSuperAndOwnerFixVisitor(cw, map);
        ClassVisitor transformVisitor = new TransformClassVisitor(Opcodes.ASM9, superAndOwnerFixVisitor, modelTransforms);

        cr.accept(transformVisitor, 0);
        return new ModifiedClass(cw.toByteArray(), List.copyOf(modelTransforms));
    }

    /** Whether a legacy class uses the 1.7.10 mesh API, judged by the names in its constant pool. */
    static boolean drawsLegacyMeshes(byte[] classData)
    {
        String constants = new String(classData, StandardCharsets.ISO_8859_1);
        return LEGACY_MESH_MARKERS.stream().anyMatch(constants::contains);
    }

    @NotNull
    private static ClassVisitor getSuperAndOwnerFixVisitor(ClassWriter cw, Map<String, String> map)
    {
        ClassVisitor deobfClassVisitor = new DeobfClassVisitor(cw, minecraftMethodMappings, minecraftFieldMappings);
        // ASM 9.9 added SimpleRemapper(api, map) and deprecated this constructor (not for removal); the
        // 1.20.1 toolchain ships ASM 9.8, so both branches keep the constructor available in each.
        @SuppressWarnings("deprecation")
        SimpleRemapper classNameRemapper = new SimpleRemapper(map);
        ClassVisitor remapper = new ClassRemapper(deobfClassVisitor, classNameRemapper);
        return new SuperAndOwnerFixVisitor(Opcodes.ASM9, remapper, LEGACY_MODELBASE, NEW_MODELBASE);
    }

    @Nullable
    private static Class<?> findModClass(String className)
    {
        try
        {
            return Class.forName(className, true, Thread.currentThread().getContextClassLoader());
        }
        catch (Exception | LinkageError ignored)
        {
            return null;
        }
    }

    /** ClassWriter that resolves common super classes using the given loader (helps COMPUTE_FRAMES). */
    private static final class SafeClassWriter extends ClassWriter
    {
        private final ClassLoader classLoader;

        SafeClassWriter(ClassReader cr, int flags, @Nullable ClassLoader classLoader)
        {
            super(cr, flags);
            this.classLoader = classLoader != null ? classLoader : Thread.currentThread().getContextClassLoader();
        }

        @Override
        protected String getCommonSuperClass(String t1, String t2)
        {
            final String objectClassName = "java/lang/Object";
            try
            {
                Class<?> c1 = Class.forName(t1.replace('/', '.'), false, classLoader);
                Class<?> c2 = Class.forName(t2.replace('/', '.'), false, classLoader);

                if (c1.isAssignableFrom(c2))
                    return t1;
                if (c2.isAssignableFrom(c1))
                    return t2;

                while (!c1.isInterface())
                {
                    c1 = c1.getSuperclass();
                    if (c1 == null)
                        return objectClassName;
                    if (c1.isAssignableFrom(c2))
                        return c1.getName().replace('.', '/');
                }
                return objectClassName;
            }
            catch (Exception | LinkageError ex)
            {
                return objectClassName;
            }
        }
    }
}
