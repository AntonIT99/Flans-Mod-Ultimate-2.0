package com.flansmodultimate.client.model;

import com.flansmodultimate.FlansMod;
import com.flansmodultimate.client.WebImages;
import com.flansmodultimate.client.model.SpeciesSkins.Pixels;
import com.flansmodultimate.client.render.layer.PlayerSkinOverrides;
import com.flansmodultimate.common.species.SkinTexture;
import com.flansmodultimate.common.teams.TeamFlagUrl;
import com.flansmodultimate.config.ModClientConfig;
import com.flansmodultimate.config.ModCommonConfig;
import com.flansmodultimate.util.FlansLog;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * The player skins people picked in place of what their species has, from content packs, other mods and the web. Each is there for the
 * wide and for the narrow arms, whichever it was made for. Render thread only.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ChosenSkins
{
    /** Whether a skin can be drawn. */
    public enum State
    {
        LOADING, READY, FAILED
    }

    private static final int SKIN_WIDTH = 64;
    private static final int MAX_DOWNLOAD_SIZE = 512;
    /** Downloads per session; other players cannot make a client fetch more skins than this. */
    private static final int MAX_DOWNLOADS = 256;
    private static final int MAX_SKINS = 256;
    private static final float LOAD_FACTOR = 0.75F;
    private static final String FOLDER = "chosen_skin/";
    private static final int ALPHA_MASK = 0xFF000000;
    /** The regions of the first layer, which would let one look through the body where they are not solid. */
    private static final int[][] SOLID = {{0, 0, 32, 16}, {0, 16, 64, 32}, {16, 48, 48, 64}};

    /**
     * @param slim
     *            whether it was made for the narrow arms
     */
    private record Sheets(ResourceLocation wide, ResourceLocation narrow, boolean slim)
    {}

    /** What is known of a skin, with no sheets while it is loading and after it failed. */
    private record Skin(State state, @Nullable Sheets sheets)
    {
        private static final Skin LOADING = new Skin(State.LOADING, null);
        private static final Skin FAILED = new Skin(State.FAILED, null);
    }

    private static final Map<String, Skin> SKINS = new LinkedHashMap<>(16, LOAD_FACTOR, true);
    /** The web addresses asked for in this session, whatever came of them. */
    private static final Set<String> REQUESTED = new HashSet<>();
    /** Counts the sessions, so that a download that ends after a disconnect is dropped. */
    private static int session;
    private static int registered;

    /** The sheet of a skin for the player model with these arms, or null while there is none. */
    @Nullable
    public static ResourceLocation get(String texture, boolean slim)
    {
        Sheets sheets = find(texture).sheets;
        if (sheets == null)
            return null;
        return slim ? sheets.narrow : sheets.wide;
    }

    /** Whether a skin was made for the narrow arms. */
    public static boolean isSlim(String texture)
    {
        Sheets sheets = find(texture).sheets;
        return sheets != null && sheets.slim;
    }

    public static State state(String texture)
    {
        return find(texture).state;
    }

    private static Skin find(String texture)
    {
        boolean web = SkinTexture.isUrl(texture);
        // Turned off, the ones that are there already are not shown either.
        if (web && !ModClientConfig.get().loadSkinsFromUrls)
            return Skin.FAILED;
        Skin known = SKINS.get(texture);
        if (known != null)
            return known;
        Skin found = web ? request(texture) : readResource(texture);
        put(texture, found);
        return found;
    }

    private static void put(String texture, Skin skin)
    {
        release(SKINS.put(texture, skin));
        Iterator<Skin> oldest = SKINS.values().iterator();
        while (SKINS.size() > MAX_SKINS && oldest.hasNext())
        {
            release(oldest.next());
            oldest.remove();
        }
    }

    private static Skin request(String address)
    {
        URI uri = TeamFlagUrl.parse(address);
        if (uri == null || !isAllowed(uri) || REQUESTED.size() >= MAX_DOWNLOADS && !REQUESTED.contains(address))
            return Skin.FAILED;
        REQUESTED.add(address);
        int asked = session;
        WebImages.download(uri, MAX_DOWNLOAD_SIZE, ChosenSkins::isAllowed).whenCompleteAsync((image, failure) ->
        {
            if (image == null)
                FlansLog.log.warn("Could not load the skin {}: {}", address, WebImages.reason(failure));
            try (image)
            {
                if (asked == session)
                    put(address, image == null ? Skin.FAILED : read(image, address));
            }
        }, Minecraft.getInstance());
        return Skin.LOADING;
    }

    private static boolean isAllowed(URI address)
    {
        return SkinTexture.isAllowed(address.toString(), ModCommonConfig.skinHosts());
    }

    private static Skin readResource(String texture)
    {
        ResourceLocation location = ResourceLocation.tryParse(texture);
        Resource resource = location == null ? null : Minecraft.getInstance().getResourceManager().getResource(location).orElse(null);
        // Someone else may have a content pack or mod that is missing here.
        if (resource == null)
            return Skin.FAILED;
        try (InputStream stream = resource.open(); NativeImage image = NativeImage.read(stream))
        {
            return read(image, texture);
        }
        catch (IOException | IllegalArgumentException exception)
        {
            FlansLog.log.warn("Could not read the skin {}: {}", texture, exception.getMessage());
            return Skin.FAILED;
        }
    }

    /** Whether a picture of this size can be a player skin, in the layout of today or in the old one with a single arm and leg. */
    public static boolean isSkin(int width, int height)
    {
        return width >= SKIN_WIDTH && width % SKIN_WIDTH == 0 && (height == width || height * 2 == width);
    }

    private static Skin read(NativeImage image, String texture)
    {
        if (!isSkin(image.getWidth(), image.getHeight()))
        {
            FlansLog.log.warn("{} is not a player skin: it is {}x{} pixels", texture, image.getWidth(), image.getHeight());
            return Skin.FAILED;
        }
        if (image.getHeight() == image.getWidth())
            return register(Pixels.of(image));
        try (NativeImage modern = PlayerSkinOverrides.toModernLayout(image, image.getWidth() / SKIN_WIDTH))
        {
            return register(Pixels.of(modern));
        }
    }

    private static Skin register(Pixels sheet)
    {
        boolean slim = hasNarrowArms(sheet);
        for (int[] region : SOLID)
            fill(sheet, region);
        Pixels other = new Pixels(sheet.width(), sheet.height(), sheet.colours().clone());
        if (slim)
            SpeciesSkins.widenArms(other);
        else
            SpeciesSkins.narrowArms(other);
        return new Skin(State.READY, new Sheets(register(slim ? other : sheet, "wide"), register(slim ? sheet : other, "narrow"), slim));
    }

    // The counter only names the sheets, all of which are made on the render thread.
    @SuppressWarnings("java:S2696")
    private static ResourceLocation register(Pixels sheet, String arms)
    {
        ResourceLocation location = ResourceLocation.fromNamespaceAndPath(FlansMod.MOD_ID, FOLDER + arms + registered++);
        Minecraft.getInstance().getTextureManager().register(location, new DynamicTexture(SpeciesSkins.toImage(sheet)));
        return location;
    }

    /** A skin for the narrow arms leaves the last two columns of the right arm empty. */
    static boolean hasNarrowArms(Pixels sheet)
    {
        int scale = sheet.width() / SKIN_WIDTH;
        for (int y = 20 * scale; y < 32 * scale; y++)
            for (int x = 54 * scale; x < 56 * scale; x++)
                if (sheet.colours()[y * sheet.width() + x] >>> 24 != 0)
                    return false;
        return true;
    }

    private static void fill(Pixels sheet, int[] region)
    {
        int scale = sheet.width() / SKIN_WIDTH;
        for (int y = region[1] * scale; y < region[3] * scale; y++)
            for (int x = region[0] * scale; x < region[2] * scale; x++)
                sheet.colours()[y * sheet.width() + x] |= ALPHA_MASK;
    }

    private static void release(@Nullable Skin skin)
    {
        if (skin == null || skin.sheets == null)
            return;
        Minecraft.getInstance().getTextureManager().release(skin.sheets.wide);
        Minecraft.getInstance().getTextureManager().release(skin.sheets.narrow);
    }

    /** Forgets the skins of content packs and other mods, so that reloaded resource packs are read again. */
    static void clearResources()
    {
        SKINS.entrySet().removeIf(skin ->
        {
            if (SkinTexture.isUrl(skin.getKey()))
                return false;
            release(skin.getValue());
            return true;
        });
    }

    /** Forgets every skin, on leaving a world or server. */
    @SuppressWarnings("java:S2696") // All of this happens on the render thread.
    public static void clear()
    {
        Runnable forget = () ->
        {
            session++;
            SKINS.values().forEach(ChosenSkins::release);
            SKINS.clear();
            REQUESTED.clear();
        };
        if (RenderSystem.isOnRenderThread())
            forget.run();
        else
            RenderSystem.recordRenderCall(forget::run);
    }
}
