package com.flansmodultimate.client.model;

import com.flansmodultimate.FlansMod;
import com.flansmodultimate.client.render.texture.ImageShrinker;
import com.flansmodultimate.content.ContentManager;
import com.flansmodultimate.util.FlansLog;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.SpriteLoader;
import net.minecraft.client.renderer.texture.atlas.SpriteSource;
import net.minecraft.client.renderer.texture.atlas.SpriteSourceType;
import net.minecraft.client.resources.metadata.animation.AnimationMetadataSection;
import net.minecraft.client.resources.metadata.animation.FrameSize;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceMetadata;

import java.io.IOException;
import java.io.InputStream;
import java.util.HashSet;
import java.util.Set;

/**
 * Lists the content-pack item icons ({@code flansmod:item/...}). The item icon atlas uses it with the configured size
 * limit. The block atlas uses it as a {@code fallback} after filtering the icons out, keeping 16 pixel copies for the
 * particles and block models that still sample icons there. Item holder icons keep their size there, since item holder
 * blocks draw them on their faces in the world. Both atlases share the resource listing and usually decode each
 * icon once through {@link ItemIconDecodes}.
 */
public final class ItemIconSpriteSource implements SpriteSource
{
    public static final Codec<ItemIconSpriteSource> CODEC = RecordCodecBuilder
        .create(instance -> instance.group(Codec.BOOL.optionalFieldOf("fallback", false).forGetter(source -> source.fallback)).apply(instance, ItemIconSpriteSource::new));
    private static final FileToIdConverter ICON_FILES = new FileToIdConverter("textures/item", ".png");
    private static final String ID_PREFIX = "item/";

    private final boolean fallback;

    private ItemIconSpriteSource(boolean fallback)
    {
        this.fallback = fallback;
    }

    @Override
    public void run(@NotNull ResourceManager resourceManager, @NotNull Output output)
    {
        int limit = fallback ? ItemIconAtlas.FALLBACK_ICON_SIZE : ItemIconAtlas.configuredIconSizeLimit();
        Set<String> fullSize = ContentManager.itemHolderIcons();
        ItemIconDecodes<NativeImage> decodes = ItemIconDecodes.forReload(resourceManager);
        Set<ResourceLocation> listed = new HashSet<>();
        decodes.iconResources(() -> ICON_FILES.listMatchingResources(resourceManager)).forEach((file, resource) ->
        {
            if (!FlansMod.FLANSMOD_ID.equals(file.getNamespace()))
                return;
            ResourceLocation name = ICON_FILES.fileToId(file);
            ResourceLocation id = name.withPrefix(ID_PREFIX);
            listed.add(id);
            boolean blockFaces = fullSize.contains(name.getPath());
            if (fallback && blockFaces)
                output.add(id, () -> loadVanillaSprite(id, resource));
            else if (fallback)
                output.add(id, () -> loadFallback(id, resource, decodes));
            else
                output.add(id, () -> loadIcon(id, resource, limit, !blockFaces, decodes));
        });
        if (!fallback)
            ItemIconAtlas.setListedIcons(listed);
    }

    @Override
    @NotNull
    public SpriteSourceType type()
    {
        return ItemIconAtlas.spriteSourceType();
    }

    /** Icons with metadata (animations, custom loaders) keep the vanilla path, their size and their own decode. */
    private static boolean hasMetadata(Resource resource)
    {
        try
        {
            // Both atlases can read the same Resource, whose lazy metadata cache is unsynchronized.
            synchronized (resource)
            {
                return resource.metadata() != ResourceMetadata.EMPTY;
            }
        }
        catch (IOException e)
        {
            return true;
        }
    }

    @Nullable
    private static SpriteContents loadVanillaSprite(ResourceLocation id, Resource resource)
    {
        synchronized (resource)
        {
            return SpriteLoader.loadSprite(id, resource);
        }
    }

    @Nullable
    private static SpriteContents loadIcon(ResourceLocation id, Resource resource, int limit, boolean blockCopy, ItemIconDecodes<NativeImage> decodes)
    {
        if (hasMetadata(resource))
            return loadVanillaSprite(id, resource);
        NativeImage image = decodes.forIconAtlas(id, () -> decode(id, resource), blockCopy ? ItemIconAtlas.FALLBACK_ICON_SIZE : 0);
        if (image == null)
            return null;
        if (limit > 0 && Math.max(image.getWidth(), image.getHeight()) > limit)
        {
            float scale = (float) limit / Math.max(image.getWidth(), image.getHeight());
            NativeImage scaled = ImageShrinker.shrink(image, Math.max(1, Math.round(image.getWidth() * scale)), Math.max(1, Math.round(image.getHeight() * scale)));
            image.close();
            image = scaled;
            decodes.countDownscaled();
        }
        return contents(id, image);
    }

    @Nullable
    private static SpriteContents loadFallback(ResourceLocation id, Resource resource, ItemIconDecodes<NativeImage> decodes)
    {
        if (hasMetadata(resource))
            return loadVanillaSprite(id, resource);
        NativeImage image = decodes.forBlockAtlas(id, () -> decode(id, resource), ItemIconAtlas.FALLBACK_ICON_SIZE);
        return image == null ? null : contents(id, image);
    }

    // The Forge overload only adds custom-loader metadata, and icons with metadata never get here.
    @SuppressWarnings("deprecation")
    private static SpriteContents contents(ResourceLocation id, NativeImage image)
    {
        return new SpriteContents(id, new FrameSize(image.getWidth(), image.getHeight()), image, AnimationMetadataSection.EMPTY);
    }

    @Nullable
    private static NativeImage decode(ResourceLocation id, Resource resource)
    {
        try (InputStream input = resource.open())
        {
            return NativeImage.read(input);
        }
        catch (IOException e)
        {
            FlansLog.log.error("Using missing texture, unable to load {}: {}", id, e.toString());
            return null;
        }
    }

    /**
     * The square block atlas copy of an icon larger than {@code size}, which keeps an odd icon size from lowering that
     * atlas's mipmap level, or null when the icon is small enough to use as it is.
     */
    @Nullable
    static NativeImage blockCopy(NativeImage image, int size)
    {
        return Math.max(image.getWidth(), image.getHeight()) > size ? ImageShrinker.shrink(image, size, size) : null;
    }
}
