package com.flansmodultimate.util;

import com.flansmodultimate.content.IContentProvider;
import com.wolffsmod.api.client.model.IModelBase;

import java.io.IOException;
import java.nio.file.*;

/**
 * Loads legacy model classes from the class files of one content pack.
 * <p>
 * Each class file tree gets its own loader, so content packs may ship different classes under the
 * same canonical name without conflicting with each other or with the classes compiled into the mod.
 * Content packs packaged below a shared models root share one loader, because they share the files.
 * <p>
 * Classes a content pack does not ship are delegated to the mod's own class loader, which keeps the
 * model framework classes shared between all content packs: a content pack cannot replace
 * {@code ModelGun} or {@code ModelDriveable} for its models, because the renderers identify models
 * by those types. A model below a pack's own package, such as {@code mw.ModelM9}, comes from the
 * content pack also when another of its models extends it.
 */
public final class ContentPackClassLoader extends ClassLoader
{
    private static final String MODEL_PACKAGE = "com.flansmod.client.model.";

    private final IContentProvider contentProvider;

    ContentPackClassLoader(IContentProvider contentProvider)
    {
        super("flansmod-content-pack/" + contentProvider.getName(), IModelBase.class.getClassLoader());
        this.contentProvider = contentProvider;
    }

    /**
     * Loads the content pack's own version of a class, even when the mod provides a class with that
     * name as well.
     *
     * @throws IOException
     *             if the content pack does not contain that class file or it cannot be read
     */
    public Class<?> loadContentPackClass(String className) throws IOException
    {
        synchronized (getClassLoadingLock(className))
        {
            Class<?> loadedClass = findLoadedClass(className);
            return loadedClass != null ? loadedClass : defineContentPackClass(className);
        }
    }

    /** Called for the classes a loaded model depends on, such as the model it extends. */
    @Override
    protected Class<?> loadClass(String className, boolean resolve) throws ClassNotFoundException
    {
        if (!isOwnModel(className))
            return super.loadClass(className, resolve);
        try
        {
            return loadContentPackClass(className);
        }
        catch (IOException e)
        {
            throw new ClassNotFoundException(className, e);
        }
    }

    /** The shared framework classes lie directly in the model package, the models of a pack in packages below it. */
    private boolean isOwnModel(String className)
    {
        return className.startsWith(MODEL_PACKAGE) && className.indexOf('.', MODEL_PACKAGE.length()) >= 0 && ClassLoaderUtils.hasClassFile(contentProvider, className);
    }

    /** Called for the classes a loaded model depends on which the mod itself does not provide. */
    @Override
    protected Class<?> findClass(String className) throws ClassNotFoundException
    {
        try
        {
            return defineContentPackClass(className);
        }
        catch (IOException | RuntimeException e)
        {
            throw new ClassNotFoundException(className, e);
        }
    }

    @Override
    public String toString()
    {
        return getName() + " [" + contentProvider.getPath() + "]";
    }

    private Class<?> defineContentPackClass(String className) throws IOException
    {
        byte[] originalData = readClassData(className);
        // Some packs renamed class files without recompiling them, so only the class itself knows its name.
        String declaredName = ClassLoaderUtils.declaredClassName(originalData);
        Class<?> alreadyDefined = findLoadedClass(declaredName);
        if (alreadyDefined != null)
            return alreadyDefined;
        ClassLoaderUtils.ModifiedClass modifiedClass = ClassLoaderUtils.transformClass(originalData, this);
        byte[] classData = modifiedClass.classData();
        Class<?> definedClass = defineClass(declaredName, classData, 0, classData.length);
        ClassLoaderUtils.registerTransforms(definedClass, modifiedClass.transforms());
        return definedClass;
    }

    /**
     * @return the class file as the content pack ships it, before it is adapted to this version
     * @throws IOException
     *             if the content pack does not contain that class file or it cannot be read
     */
    public byte[] readClassData(String className) throws IOException
    {
        if (!contentProvider.isDirectory() && !contentProvider.isArchive())
            throw new IOException(contentProvider.getPath() + " is not an existing directory or JAR/ZIP file.");

        FileSystem fs = FileUtils.createFileSystem(contentProvider);
        try
        {
            String fileName = ClassLoaderUtils.ownClassName(contentProvider, className);
            return Files.readAllBytes(contentProvider.getModelPath(fileName != null ? fileName : className, fs));
        }
        catch (InvalidPathException e)
        {
            throw new IOException(className + " is no legal class file path in " + contentProvider.getPath(), e);
        }
        finally
        {
            FileUtils.closeFileSystem(fs, contentProvider);
        }
    }
}
