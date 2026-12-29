package com.flansmodultimate.client.render.texture;

import com.flansmodultimate.FlansMod;
import com.flansmodultimate.client.render.gpu.GpuModelCache;
import com.flansmodultimate.config.EnumTextureSizeLimit;
import com.flansmodultimate.config.ModClientConfig;
import com.flansmodultimate.content.ContentPackPaths;
import com.flansmodultimate.platform.render.ShaderPlatform;
import com.flansmodultimate.util.FlansLog;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.TextureUtil;
import com.mojang.blaze3d.systems.RenderSystem;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL14C;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.SimpleTexture;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.client.resources.metadata.texture.TextureMetadataSection;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.BooleanSupplier;

/**
 * Loads the armor and skin textures of content packs: scaled down to the configured size limit, and the large ones on
 * other threads so that the first sight of a uniform or vehicle does not stall the game. Until a large texture arrives,
 * its first users draw nothing. Armor also gets smaller copies of its texture, which it draws from when seen small, so that
 * fine insignia do not break up into single pixels, and so do the images laid over it. GUI and scope pictures keep the vanilla path. Render thread, except where noted.
 */
public final class PackTextures
{
    private static final String ARMOR_FOLDER = ContentPackPaths.FOLDER_TEXTURES + "/" + ContentPackPaths.FOLDER_TEXTURES_ARMOR + "/";
    private static final String SKINS_FOLDER = ContentPackPaths.FOLDER_TEXTURES + "/" + ContentPackPaths.FOLDER_TEXTURES_SKINS + "/";
    /** Smaller textures decode in a few milliseconds, which is not worth drawing nothing for a moment. */
    private static final long BACKGROUND_PIXELS = 1024L * 1024L;
    /** Stop handing textures to the graphics card for this frame once this many bytes went over. */
    private static final long UPLOAD_BYTES_PER_FRAME = 16L * 1024L * 1024L;
    private static final int BYTES_PER_PIXEL = 4;
    /** The smaller copies of an armor texture end at this length of the longer side, where the parts of the model start to mix. */
    static final int SMALLEST_COPY = 256;
    /** How often an image laid over armor is halved at most, which is as often as the largest armor textures are. */
    static final int COPIES_OF_PATCH = 4;
    /** How shader packs name the surface relief that goes with a skin. */
    private static final String NORMAL_MAP_ENDING = "_n.png";
    /** An even surface at full height, packed ABGR. */
    private static final int FLAT_NORMAL = 0xFFFF7F7F;
    /** A decoded texture takes tens of megabytes, so only a few are decoded at once. */
    private static final int LOADER_THREADS = Runtime.getRuntime().availableProcessors() > 2 ? 2 : 1;
    private static final long PNG_SIGNATURE = 0x89504E470D0A1A0AL;
    private static final int PNG_WIDTH_OFFSET = 16;
    private static final int PNG_SIZE_END = 24;

    /**
     * Uses a smaller copy later than usual, once about three and a half pixels of a texture share one on the screen. Close views
     * keep their finest lines this way, while badges still stay whole from a few blocks away.
     */
    private static final float SMALLER_COPY_BIAS = -1.25F;

    private static final ExecutorService loaders = Executors.newFixedThreadPool(LOADER_THREADS, PackTextures::loaderThread);
    /** The newest load of each texture still on its way. */
    private static final Map<ResourceLocation, Load> pending = new HashMap<>();
    /** Loads done on the loader threads, waiting for the render thread. */
    private static final Queue<Load> finished = new ConcurrentLinkedQueue<>();
    /** Every texture loaded here so far, to load again when the size limit changes. */
    private static final Set<ResourceLocation> loaded = new HashSet<>();
    /** The images laid over armor, which need smaller copies to cover what the ones of the armor show. The loader threads read it. */
    private static final Set<ResourceLocation> armorPatches = ConcurrentHashMap.newKeySet();
    private static boolean automaticLimitLogged;

    /** Width and height of a texture file. */
    record Size(int width, int height)
    {
        long pixels()
        {
            return (long) width * height;
        }
    }

    /** A texture's pixels, scaled to the limit, each smaller copy half the size of the one before, and how its metadata wants it sampled. */
    private record Decoded(List<NativeImage> levels, boolean blur, boolean clamp)
    {
        private long bytes()
        {
            long pixels = 0;
            for (NativeImage level : levels)
                pixels += (long) level.getWidth() * level.getHeight();
            return pixels * BYTES_PER_PIXEL;
        }

        private void close()
        {
            levels.forEach(NativeImage::close);
        }
    }

    /** One texture on its way; {@code decoded} is handed over through {@link #finished}, and stays null when it could not be read. */
    private static final class Load
    {
        private final ResourceLocation location;
        private final SimpleTexture texture;
        private final Resource resource;
        private final int limit;
        private final BooleanSupplier unassigned;
        private volatile boolean superseded;
        @Nullable
        private Decoded decoded;

        private Load(ResourceLocation location, SimpleTexture texture, Resource resource, int limit, BooleanSupplier unassigned)
        {
            this.location = location;
            this.texture = texture;
            this.resource = resource;
            this.limit = limit;
            this.unassigned = unassigned;
        }

        /** Loader threads. */
        private void run()
        {
            if (superseded)
                return;
            try
            {
                decoded = decode(location, resource, limit);
            }
            finally
            {
                // Even after an error such as running out of memory, or the texture would stay blank
                finished.add(this);
            }
        }

        private void discard()
        {
            if (decoded != null)
                decoded.close();
        }
    }

    private PackTextures()
    {}

    /**
     * Takes over the loading of a texture when it belongs to a content pack and there is something to gain.
     *
     * @param unassigned
     *            whether the texture holds no place on the graphics card: it has no picture yet, or was released
     * @return false to let vanilla load it, which also reports missing and broken files
     */
    public static boolean load(SimpleTexture texture, ResourceLocation location, ResourceManager resources, BooleanSupplier unassigned)
    {
        // Subclasses fetch their picture their own way
        if (texture.getClass() != SimpleTexture.class || !isPackTexture(location) || !RenderSystem.isOnRenderThread())
            return false;
        Load outdated = pending.remove(location);
        if (outdated != null)
            outdated.superseded = true;
        loaded.add(location);
        ModClientConfig config = ModClientConfig.get();
        boolean inBackground = config == null || config.loadTexturesInBackground;
        int limit = limit(config == null ? EnumTextureSizeLimit.AUTOMATIC : config.textureSizeLimit);
        if (limit == 0 && !inBackground && !hasSmallerCopies(location))
            return false;
        Resource resource = resources.getResource(location).orElse(null);
        Size size = resource == null ? null : readSize(resource);
        if (size == null)
            return false;

        if (inBackground && size.pixels() >= BACKGROUND_PIXELS)
        {
            if (unassigned.getAsBoolean())
                uploadBlank(texture, location);
            Load load = new Load(location, texture, resource, limit, unassigned);
            pending.put(location, load);
            loaders.execute(load::run);
            return true;
        }
        int divisor = ImageShrinker.divisor(size.width, size.height, limit);
        if (divisor == 1 && smallerCopies(location, size.width, size.height) == 0)
            return false;
        Decoded decoded = decode(location, resource, limit);
        if (decoded == null)
            return false;
        upload(texture, decoded);
        return true;
    }

    /** Once per frame: hands the textures that finished loading to the graphics card. */
    public static void uploadFinished()
    {
        long bytes = 0;
        while (bytes < UPLOAD_BYTES_PER_FRAME)
        {
            Load load = finished.poll();
            if (load == null)
                return;
            // Not by asking the texture manager: shader mods keep the normal and specular maps of a skin to themselves
            if (!pending.remove(load.location, load) || load.unassigned.getAsBoolean())
            {
                load.discard();
            }
            else if (load.decoded == null)
            {
                if (registered(load.location) == load.texture)
                    Minecraft.getInstance().getTextureManager().register(load.location, MissingTextureAtlasSprite.getTexture());
            }
            else
            {
                bytes += load.decoded.bytes();
                upload(load.texture, load.decoded);
            }
        }
    }

    /** Whether a texture can be drawn as it will stay, for users that keep what they drew. Starts loading it otherwise. */
    public static boolean isReady(ResourceLocation location)
    {
        Minecraft.getInstance().getTextureManager().getTexture(location);
        return !pending.containsKey(location);
    }

    /** Loads the textures in use again if the changed setting gives them another size. Any thread. */
    public static void limitChanged(EnumTextureSizeLimit before, EnumTextureSizeLimit now)
    {
        Minecraft.getInstance().execute(() -> {
            if (limit(before) == limit(now))
                return;
            TextureManager textures = Minecraft.getInstance().getTextureManager();
            for (ResourceLocation location : List.copyOf(loaded))
            {
                if (registered(location) instanceof SimpleTexture texture)
                    textures.register(location, texture);
                else
                    loaded.remove(location);
            }
        });
    }

    static boolean isPackTexture(ResourceLocation location)
    {
        return FlansMod.FLANSMOD_ID.equals(location.getNamespace()) && (location.getPath().startsWith(ARMOR_FOLDER) || location.getPath().startsWith(SKINS_FOLDER));
    }

    /**
     * Makes the bound texture, whose filter was just set to use its smaller copies, draw from one of them at a time. Mixed copies
     * would give the edge of a badge half transparent pixels, which hide what is behind them and show the sky instead.
     */
    public static void drawFromOneCopy()
    {
        GlStateManager._texParameter(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_MIN_FILTER, GL11C.GL_NEAREST_MIPMAP_NEAREST);
    }

    /** Has an image that is laid over armor drawn from smaller copies like the armor. Call it before the image is first used. */
    public static void addArmorPatch(ResourceLocation location)
    {
        armorPatches.add(location);
    }

    /** Whether a texture is drawn from smaller copies when it is seen small. Other skins are drawn in too many ways that would not use them. */
    private static boolean hasSmallerCopies(ResourceLocation location)
    {
        return location.getPath().startsWith(ARMOR_FOLDER) || armorPatches.contains(location);
    }

    private static int smallerCopies(ResourceLocation location, int width, int height)
    {
        if (armorPatches.contains(location))
            return smallerCopiesOfPatch(width, height);
        return hasSmallerCopies(location) ? smallerCopies(width, height) : 0;
    }

    /** How many times an image laid over armor is halved. It shows a single thing, so it may get as small as a pixel. */
    static int smallerCopiesOfPatch(int width, int height)
    {
        return Math.min(COPIES_OF_PATCH, 31 - Integer.numberOfLeadingZeros(Math.min(width, height)));
    }

    /** How many times a texture can be halved before it gets shorter than {@link #SMALLEST_COPY}. */
    static int smallerCopies(int width, int height)
    {
        int copies = 0;
        while (Math.max(width, height) >> copies + 1 >= SMALLEST_COPY && Math.min(width, height) >> copies + 1 >= 1)
            copies++;
        return copies;
    }

    /** The image and its smaller copies. Closes them all if one cannot be made. */
    static List<NativeImage> withSmallerCopies(NativeImage image, int copies)
    {
        List<NativeImage> levels = new ArrayList<>(copies + 1);
        levels.add(image);
        try
        {
            for (int copy = 1; copy <= copies; copy++)
                levels.add(ImageShrinker.shrinkSkin(levels.get(copy - 1), image.getWidth() >> copy, image.getHeight() >> copy));
            return levels;
        }
        catch (RuntimeException e)
        {
            levels.forEach(NativeImage::close);
            throw e;
        }
    }

    /** The largest side in pixels a setting allows on this computer, or 0 for no limit. */
    private static int limit(EnumTextureSizeLimit setting)
    {
        if (setting != EnumTextureSizeLimit.AUTOMATIC)
            return setting.getPixels();
        long videoMemory = GpuModelCache.reportedVideoMemoryMegabytes();
        int limit = EnumTextureSizeLimit.automaticPixels(videoMemory);
        if (!automaticLimitLogged)
        {
            automaticLimitLogged = true;
            FlansLog.log.info("Automatic content pack texture size limit: {} ({} MiB video memory reported)", limit == 0 ? "none" : limit + " px", videoMemory);
        }
        return limit;
    }

    private static AbstractTexture registered(ResourceLocation location)
    {
        return Minecraft.getInstance().getTextureManager().getTexture(location, MissingTextureAtlasSprite.getTexture());
    }

    @Nullable
    private static Size readSize(Resource resource)
    {
        try (InputStream input = resource.open())
        {
            return pngSize(input.readNBytes(PNG_SIZE_END));
        }
        catch (IOException e)
        {
            // Vanilla tries again and reports it
            return null;
        }
    }

    /** The size a PNG file's first bytes state, or null when they are not those of a PNG. */
    @Nullable
    static Size pngSize(byte[] start)
    {
        if (start.length < PNG_SIZE_END)
            return null;
        ByteBuffer header = ByteBuffer.wrap(start);
        if (header.getLong(0) != PNG_SIGNATURE)
            return null;
        int width = header.getInt(PNG_WIDTH_OFFSET);
        int height = header.getInt(PNG_WIDTH_OFFSET + Integer.BYTES);
        return width > 0 && height > 0 ? new Size(width, height) : null;
    }

    /** Any thread. */
    @Nullable
    private static Decoded decode(ResourceLocation location, Resource resource, int limit)
    {
        try (InputStream input = resource.open())
        {
            TextureMetadataSection metadata = readMetadata(location, resource);
            NativeImage image = shrinkToLimit(NativeImage.read(input), limit);
            return new Decoded(withSmallerCopies(image, smallerCopies(location, image.getWidth(), image.getHeight())), metadata != null && metadata.isBlur(), metadata != null && metadata.isClamp());
        }
        catch (IOException | RuntimeException e)
        {
            FlansLog.log.warn("Failed to load texture {}: {}", location, e.toString());
            return null;
        }
    }

    /** Like vanilla, does without metadata that is broken. */
    @Nullable
    private static TextureMetadataSection readMetadata(ResourceLocation location, Resource resource) throws IOException
    {
        try
        {
            return resource.metadata().getSection(TextureMetadataSection.SERIALIZER).orElse(null);
        }
        catch (RuntimeException e)
        {
            FlansLog.log.warn("Failed to read the metadata of texture {}: {}", location, e.toString());
            return null;
        }
    }

    /** The image itself, or a smaller copy in its place when it is larger than the limit. */
    static NativeImage shrinkToLimit(NativeImage image, int limit)
    {
        int divisor = ImageShrinker.divisor(image.getWidth(), image.getHeight(), limit);
        if (divisor == 1)
            return image;
        try (image)
        {
            return ImageShrinker.shrinkSkin(image, Math.max(1, image.getWidth() / divisor), Math.max(1, image.getHeight() / divisor));
        }
    }

    /** What a texture shows until it arrives: nothing, or an even surface where an empty one would spoil the light on the skin. */
    private static void uploadBlank(SimpleTexture texture, ResourceLocation location)
    {
        NativeImage image = new NativeImage(1, 1, true);
        if (isNormalMap(location, loaded) && ShaderPlatform.isShaderPackInUse())
            image.setPixelRGBA(0, 0, FLAT_NORMAL);
        upload(texture, new Decoded(List.of(image), false, false));
    }

    /** Shader mods load the normal map of a skin after the skin. The name alone could also be that of another skin. */
    static boolean isNormalMap(ResourceLocation location, Set<ResourceLocation> loadedBefore)
    {
        String path = location.getPath();
        return path.endsWith(NORMAL_MAP_ENDING) && loadedBefore.contains(location.withPath(path.substring(0, path.length() - NORMAL_MAP_ENDING.length()) + ".png"));
    }

    /** Closes the images. */
    private static void upload(SimpleTexture texture, Decoded decoded)
    {
        List<NativeImage> levels = decoded.levels;
        boolean copies = levels.size() > 1;
        TextureUtil.prepareImage(texture.getId(), levels.size() - 1, levels.get(0).getWidth(), levels.get(0).getHeight());
        if (copies)
            GlStateManager._texParameter(GL11C.GL_TEXTURE_2D, GL14C.GL_TEXTURE_LOD_BIAS, SMALLER_COPY_BIAS);
        for (int level = 0; level < levels.size(); level++)
        {
            NativeImage image = levels.get(level);
            image.upload(level, 0, 0, 0, 0, image.getWidth(), image.getHeight(), decoded.blur, decoded.clamp, copies, true);
        }
    }

    private static Thread loaderThread(Runnable task)
    {
        Thread thread = new Thread(task, "Flan's pack texture loader");
        thread.setDaemon(true);
        thread.setPriority(Thread.NORM_PRIORITY - 1);
        return thread;
    }
}
