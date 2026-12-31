package com.wolffsmod.npcs.model;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.wolffsmod.npcs.NpcsMod;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.metadata.MetadataSectionSerializer;
import net.minecraft.server.packs.resources.IoSupplier;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.Objects;
import java.util.Set;
import java.util.function.Supplier;

/**
 * A resource pack in memory that tells Chunk Pregenerator which entity types its map leaves out. It looks up a map icon
 * for every other entity type and logs each one it does not find, which are thousands of lines for the
 * {@link FlanModelEntities}, although these only lend their looks to NPCs and never stand in a world themselves.
 *
 * <p>
 * How a pack names itself depends on the Minecraft version and is left to the subclass.
 * </p>
 */
@RequiredArgsConstructor(access = AccessLevel.PROTECTED)
public abstract class HiddenMapIcons implements PackResources
{
    public static final String CHUNK_PREGENERATOR = "chunkpregen";
    public static final String PACK_ID = NpcsMod.MOD_ID + ":hidden_map_icons";
    public static final String DESCRIPTION = "Hidden map icons of NPC models";
    /** Chunk Pregenerator reads every JSON file of this folder, in any namespace. */
    static final ResourceLocation FILE = Objects.requireNonNull(ResourceLocation.tryBuild(NpcsMod.MOD_ID, "textures/server_map/entities/npc_models.json"));

    /** Asked on each read, as the pack can be opened before the entity types are registered. */
    private final Supplier<Collection<ResourceLocation>> hiddenTypes;

    private InputStream open()
    {
        JsonArray hidden = new JsonArray();
        hiddenTypes.get().forEach(id -> hidden.add(id.toString()));
        JsonObject root = new JsonObject();
        root.add("hidden", hidden);
        return new ByteArrayInputStream(root.toString().getBytes(StandardCharsets.UTF_8));
    }

    @Override
    @Nullable
    public IoSupplier<InputStream> getRootResource(String @NotNull... path)
    {
        return null;
    }

    @Override
    @Nullable
    public IoSupplier<InputStream> getResource(@NotNull PackType type, @NotNull ResourceLocation location)
    {
        return type == PackType.CLIENT_RESOURCES && FILE.equals(location) ? this::open : null;
    }

    @Override
    public void listResources(@NotNull PackType type, @NotNull String namespace, @NotNull String path, @NotNull ResourceOutput output)
    {
        if (type == PackType.CLIENT_RESOURCES && FILE.getNamespace().equals(namespace) && FILE.getPath().startsWith(path + "/"))
            output.accept(FILE, this::open);
    }

    @Override
    @NotNull
    public Set<String> getNamespaces(@NotNull PackType type)
    {
        return type == PackType.CLIENT_RESOURCES ? Set.of(FILE.getNamespace()) : Set.of();
    }

    @Override
    @Nullable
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
