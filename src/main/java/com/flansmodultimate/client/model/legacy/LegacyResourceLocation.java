package com.flansmodultimate.client.model.legacy;

import lombok.Getter;
import org.jetbrains.annotations.Nullable;

import net.minecraft.resources.ResourceLocation;

import java.util.Locale;
import java.util.Objects;

/**
 * Stands in for 1.7.10's {@code net.minecraft.util.ResourceLocation} in legacy model classes that draw meshes.
 * Paths are lowercased, as current resource locations require, and {@code .jpg} textures are read from the
 * {@code .png} the pack ships in their place.
 */
@Getter
public final class LegacyResourceLocation
{
    private static final String DEFAULT_NAMESPACE = "minecraft";

    private final String namespace;
    private final String path;

    public LegacyResourceLocation(String location)
    {
        int separator = location.indexOf(':');
        namespace = separator < 0 ? DEFAULT_NAMESPACE : location.substring(0, separator).toLowerCase(Locale.ROOT);
        path = normalize(separator < 0 ? location : location.substring(separator + 1));
    }

    public LegacyResourceLocation(String namespace, String path)
    {
        this.namespace = namespace.toLowerCase(Locale.ROOT);
        this.path = normalize(path);
    }

    static String normalize(String path)
    {
        String lower = path.toLowerCase(Locale.ROOT);
        return lower.endsWith(".jpg") ? lower.substring(0, lower.length() - 4) + ".png" : lower;
    }

    /** The current location of this resource, or {@code null} when the legacy name is no legal location. */
    @Nullable
    public ResourceLocation toResourceLocation()
    {
        return ResourceLocation.tryBuild(namespace, path);
    }

    /** The legacy accessor of the path. */
    public String getResourcePath()
    {
        return path;
    }

    /** The legacy accessor of the namespace. */
    public String getResourceDomain()
    {
        return namespace;
    }

    @Override
    public boolean equals(Object other)
    {
        return other instanceof LegacyResourceLocation location && namespace.equals(location.namespace) && path.equals(location.path);
    }

    @Override
    public int hashCode()
    {
        return Objects.hash(namespace, path);
    }

    @Override
    public String toString()
    {
        return namespace + ':' + path;
    }
}
