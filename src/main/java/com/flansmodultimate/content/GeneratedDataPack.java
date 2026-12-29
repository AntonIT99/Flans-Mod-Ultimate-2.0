package com.flansmodultimate.content;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.jetbrains.annotations.NotNull;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.metadata.MetadataSectionSerializer;
import net.minecraft.server.packs.resources.IoSupplier;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** A data pack whose files exist in memory only. How a pack names itself depends on the Minecraft version and is left to the subclass. */
@RequiredArgsConstructor(access = AccessLevel.PROTECTED)
abstract class GeneratedDataPack implements PackResources
{
    private final Map<ResourceLocation, byte[]> files;

    @Override
    public IoSupplier<InputStream> getRootResource(String @NotNull... path)
    {
        return null;
    }

    @Override
    public IoSupplier<InputStream> getResource(@NotNull PackType type, @NotNull ResourceLocation location)
    {
        byte[] data = type == PackType.SERVER_DATA ? files.get(location) : null;
        return data == null ? null : () -> new ByteArrayInputStream(data);
    }

    @Override
    public void listResources(@NotNull PackType type, @NotNull String namespace, @NotNull String path, @NotNull ResourceOutput output)
    {
        if (type != PackType.SERVER_DATA)
            return;
        files.forEach((location, data) ->
        {
            if (location.getNamespace().equals(namespace) && location.getPath().startsWith(path + "/"))
                output.accept(location, () -> new ByteArrayInputStream(data));
        });
    }

    @Override
    @NotNull
    public Set<String> getNamespaces(@NotNull PackType type)
    {
        return type == PackType.SERVER_DATA ? files.keySet().stream().map(ResourceLocation::getNamespace).collect(Collectors.toUnmodifiableSet()) : Set.of();
    }

    @Override
    public <T> T getMetadataSection(@NotNull MetadataSectionSerializer<T> serializer)
    {
        return null;
    }

    @Override
    public void close()
    {
        // Nothing is open.
    }
}
