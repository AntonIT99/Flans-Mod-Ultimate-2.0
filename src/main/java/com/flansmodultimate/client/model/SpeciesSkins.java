package com.flansmodultimate.client.model;

import com.flansmodultimate.FlansMod;
import com.flansmodultimate.client.render.layer.PlayerSkinOverrides;
import com.flansmodultimate.common.species.BodyState;
import com.flansmodultimate.common.species.SpeciesLook;
import com.flansmodultimate.common.species.SpeciesOptions;
import com.flansmodultimate.common.types.SpeciesType;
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
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.IntBinaryOperator;

/**
 * Paints the sheets someone of a species is drawn with: the skin, and over it the layers of what they chose about their look. A
 * look without any layer is drawn with the sheet of the content pack itself. Render thread only.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class SpeciesSkins
{
    /** The width of a skin sheet in the units of the player model. */
    private static final int SKIN_WIDTH = 64;
    private static final String FOLDER = "species_look/";
    private static final int MAX_SHEETS = 384;
    private static final int MAX_LAYERS = 256;
    private static final float LOAD_FACTOR = 0.75F;
    /** Where the arms and their sleeves begin on a skin sheet, and whether the outer side of the arm comes first on its front. */
    private static final int[][] ARMS = {{40, 16, 1}, {40, 32, 1}, {32, 48, 0}, {48, 48, 0}};

    /** What a sheet is for: the player model, the parts of the species' own model, or what shines on either. */
    private enum Use
    {
        BODY, PARTS, BODY_GLOW, PARTS_GLOW;

        boolean isParts()
        {
            return this == PARTS || this == PARTS_GLOW;
        }

        boolean isGlow()
        {
            return this == BODY_GLOW || this == PARTS_GLOW;
        }
    }

    /** What a sheet depends on. The size and the parts of other mods are not painted. */
    private record Key(SpeciesType species, String skin, SpeciesLook look, boolean slim, Use use)
    {
        private Key(BodyState state, boolean slim, Use use)
        {
            this(Objects.requireNonNull(state.species()), state.skin(), state.look().onlyPaint(), slim, use);
        }
    }

    /** A picture in the byte order of {@link NativeImage}: alpha, blue, green, red. */
    @SuppressWarnings("java:S6218") // Pictures are never compared.
    record Pixels(int width, int height, int[] colours)
    {
        static Pixels empty(int width, int height)
        {
            return new Pixels(width, height, new int[width * height]);
        }

        static Pixels of(NativeImage image)
        {
            Pixels pixels = empty(image.getWidth(), image.getHeight());
            for (int y = 0; y < pixels.height; y++)
                for (int x = 0; x < pixels.width; x++)
                    pixels.colours[y * pixels.width + x] = image.getPixelRGBA(x, y);
            return pixels;
        }
    }

    private record PaintedLayer(ResourceLocation texture, @Nullable Integer colour, boolean glow)
    {}

    private static final Map<Key, Optional<ResourceLocation>> SHEETS = new LinkedHashMap<>(16, LOAD_FACTOR, true);
    private static final Map<ResourceLocation, Optional<Pixels>> LAYERS = new LinkedHashMap<>(16, LOAD_FACTOR, true);
    private static int registered;

    /**
     * The skin of someone, or null when their species has none and they keep their own.
     *
     * @param slim
     *            whether it is drawn on the player model with the narrow arms
     */
    @Nullable
    public static ResourceLocation getSkin(BodyState state, boolean slim)
    {
        // One that is still loading, or cannot be loaded here, leaves the usual one.
        ResourceLocation chosen = chosen(state, slim);
        if (chosen != null)
            return chosen;
        SpeciesType species = state.species();
        ResourceLocation base = species == null || !species.isHumanoidBody() ? null : species.getSkinTexture(state.skin(), state.look().female());
        if (base == null)
            return null;
        if (!slim && isPlain(state))
            return unpainted(base, species);
        return find(new Key(state, slim, Use.BODY));
    }

    /** The player skin someone picked in place of one of the species, or null while there is none to draw. */
    @Nullable
    private static ResourceLocation chosen(BodyState state, boolean slim)
    {
        return state.hasTexture() && state.hasSkin() ? ChosenSkins.get(state.look().texture(), slim) : null;
    }

    /** The sheet the model of someone's species is drawn with, or null when nothing of it shows. */
    @Nullable
    public static ResourceLocation getModelTexture(BodyState state)
    {
        SpeciesType species = state.species();
        ResourceLocation base = species == null ? null : species.getModelTexture(state.skin(), state.look().female());
        return base == null || isPlain(state) ? base : find(new Key(state, false, Use.PARTS));
    }

    /**
     * What shines in the dark on the skin of someone, transparent everywhere else, or null when nothing does.
     *
     * @param slim
     *            whether it is drawn on the player model with the narrow arms
     */
    @Nullable
    public static ResourceLocation getGlow(BodyState state, boolean slim)
    {
        SpeciesType species = state.species();
        return species == null || !species.isHumanoidBody() || !state.hasSkin() || !species.getOptions().isGlowing() || chosen(state, slim) != null ? null : find(new Key(state, slim, Use.BODY_GLOW));
    }

    /** The same for the species' own parts, or for its whole body when it has another shape. */
    @Nullable
    public static ResourceLocation getModelGlow(BodyState state)
    {
        SpeciesType species = state.species();
        return species == null || !species.getOptions().isGlowing() || state.isInOwnSkin() ? null : find(new Key(state, false, Use.PARTS_GLOW));
    }

    /** The sheet of the content pack as an entity is drawn with it. */
    private static ResourceLocation unpainted(ResourceLocation base, SpeciesType species)
    {
        return PlayerSkinOverrides.entityTexture(base, "species " + species.getShortName());
    }

    private static boolean isPlain(BodyState state)
    {
        return !state.look().female() && state.species() != null && state.species().getOptions().groups().isEmpty();
    }

    /** Forgets every painted sheet, so that reloaded resource packs are read again. */
    public static void clear()
    {
        Runnable forget = () ->
        {
            SHEETS.values().forEach(sheet -> sheet.ifPresent(SpeciesSkins::release));
            SHEETS.clear();
            LAYERS.clear();
            ChosenSkins.clearResources();
            SkinCatalogue.clear();
        };
        if (RenderSystem.isOnRenderThread())
            forget.run();
        else
            RenderSystem.recordRenderCall(forget::run);
    }

    private static void release(ResourceLocation sheet)
    {
        // Sheets without any layer belong to the content pack.
        if (sheet.getNamespace().equals(FlansMod.MOD_ID) && sheet.getPath().startsWith(FOLDER))
            Minecraft.getInstance().getTextureManager().release(sheet);
    }

    @Nullable
    @SuppressWarnings("java:S2789") // An empty entry is a sheet that is known not to exist, null one that was never painted.
    private static ResourceLocation find(Key key)
    {
        Optional<ResourceLocation> known = SHEETS.get(key);
        if (known == null)
        {
            known = Optional.ofNullable(paint(key));
            SHEETS.put(key, known);
            if (SHEETS.size() > MAX_SHEETS)
            {
                Key oldest = SHEETS.keySet().iterator().next();
                SHEETS.remove(oldest).ifPresent(SpeciesSkins::release);
            }
        }
        return known.orElse(null);
    }

    @Nullable
    private static ResourceLocation paint(Key key)
    {
        SpeciesType species = key.species;
        boolean parts = key.use.isParts();
        List<PaintedLayer> layers = layers(key.look, species, parts);
        ResourceLocation base = parts ? species.getModelTexture(key.skin, key.look.female()) : species.getSkinTexture(key.skin, key.look.female());
        if (key.use.isGlow())
        {
            Pixels lit = layers.stream().anyMatch(PaintedLayer::glow) ? read(base) : null;
            return lit == null ? null : register(composeGlow(lit, layers, !parts), key.slim);
        }
        if (layers.isEmpty() && !key.slim)
            return parts ? base : unpainted(base, species);
        Pixels sheet = read(base);
        if (sheet == null || !parts && !isSkin(sheet))
            return parts ? base : unpainted(base, species);
        return register(compose(sheet, layers, !parts), key.slim);
    }

    // The counter only names the sheets, all of which are painted on the render thread.
    @SuppressWarnings("java:S2696")
    private static ResourceLocation register(Pixels sheet, boolean slim)
    {
        if (slim)
            narrowArms(sheet);
        ResourceLocation painted = ResourceLocation.fromNamespaceAndPath(FlansMod.MOD_ID, FOLDER + registered++);
        Minecraft.getInstance().getTextureManager().register(painted, new DynamicTexture(toImage(sheet)));
        return painted;
    }

    private static boolean isSkin(Pixels sheet)
    {
        return sheet.width == sheet.height && sheet.width % SKIN_WIDTH == 0;
    }

    private static List<PaintedLayer> layers(SpeciesLook look, SpeciesType species, boolean model)
    {
        List<PaintedLayer> layers = new ArrayList<>();
        boolean female = look.female();
        ResourceLocation body = model ? species.getFemaleModelLayer() : species.getFemaleSkinLayer();
        if (female && body != null)
            layers.add(new PaintedLayer(body, null, false));
        for (SpeciesOptions.Layer layer : species.getOptions().layers(look))
        {
            ResourceLocation texture = model ? layer.entry().modelTexture() : layer.entry().skinTexture();
            if (texture != null)
                layers.add(new PaintedLayer(texture, layer.colour(), layer.group().glow()));
        }
        if (female && !model && species.getFemaleOverlay() != null)
            layers.add(new PaintedLayer(species.getFemaleOverlay(), null, false));
        return layers;
    }

    private static Pixels compose(Pixels base, List<PaintedLayer> layers, boolean scaled)
    {
        List<Pixels> pictures = new ArrayList<>();
        List<Integer> colours = new ArrayList<>();
        int width = base.width;
        for (PaintedLayer layer : layers)
        {
            Pixels picture = picture(layer);
            if (picture == null || scaled && !isSkin(picture))
                continue;
            pictures.add(picture);
            colours.add(layer.colour);
            width = scaled ? Math.max(width, picture.width) : width;
        }
        trimLayers();
        Pixels sheet = Pixels.empty(width, scaled ? width : base.height);
        paintOver(sheet, base, null, scaled);
        for (int i = 0; i < pictures.size(); i++)
            paintOver(sheet, pictures.get(i), colours.get(i), scaled);
        return sheet;
    }

    /** A sheet with only what shines and is not covered by a later layer. */
    private static Pixels composeGlow(Pixels base, List<PaintedLayer> layers, boolean scaled)
    {
        List<PaintedLayer> fitting = new ArrayList<>();
        List<Pixels> pictures = new ArrayList<>();
        for (PaintedLayer layer : layers)
        {
            Pixels picture = picture(layer);
            if (picture == null || scaled && !isSkin(picture))
                continue;
            fitting.add(layer);
            pictures.add(picture);
        }
        trimLayers();
        Pixels sheet = emptyGlow(base, pictures, scaled);
        for (int i = 0; i < pictures.size(); i++)
            paintGlow(sheet, pictures.get(i), fitting.get(i).colour, fitting.get(i).glow, scaled);
        return sheet;
    }

    /**
     * An empty sheet for what shines. One for a model is as large as the texture of the model, since its layers only reach as far as
     * they have something and the model finds its places by the size of the whole sheet.
     */
    static Pixels emptyGlow(Pixels base, List<Pixels> pictures, boolean scaled)
    {
        if (!scaled)
            return Pixels.empty(base.width, base.height);
        int width = pictures.stream().mapToInt(Pixels::width).max().orElse(SKIN_WIDTH);
        return Pixels.empty(width, width);
    }

    @Nullable
    private static Pixels picture(PaintedLayer layer)
    {
        return LAYERS.computeIfAbsent(layer.texture, texture -> Optional.ofNullable(read(texture))).orElse(null);
    }

    private static void trimLayers()
    {
        if (LAYERS.size() > MAX_LAYERS)
            LAYERS.keySet().removeAll(List.copyOf(LAYERS.keySet()).subList(0, LAYERS.size() - MAX_LAYERS));
    }

    /**
     * Paints the solid pixels of a layer that shines on the sheet of what shines. Every other pixel, such as the shade around an eye
     * or the hair in front of it, covers what is there already.
     */
    static void paintGlow(Pixels sheet, Pixels layer, @Nullable Integer tint, boolean glow, boolean scaled)
    {
        paint(sheet, layer, scaled, (below, above) ->
        {
            int alpha = above >>> 24;
            if (glow && alpha == 255)
                return tint == null ? above : tint(above, tint);
            int left = (below >>> 24) * (255 - alpha) / 255;
            return left == 0 ? 0 : left << 24 | below & 0xFFFFFF;
        });
    }

    /**
     * Paints a layer over a sheet.
     *
     * @param tint
     *            the colour its grey pixels take on, or null when they stay grey
     * @param scaled
     *            whether the layer covers the whole sheet, however fine it is; otherwise it lies in the top left corner
     */
    static void paintOver(Pixels sheet, Pixels layer, @Nullable Integer tint, boolean scaled)
    {
        paint(sheet, layer, scaled, (below, above) -> blend(below, tint == null ? above : tint(above, tint)));
    }

    /** Changes each pixel of a sheet that a layer has something for. */
    private static void paint(Pixels sheet, Pixels layer, boolean scaled, IntBinaryOperator change)
    {
        int fullWidth = scaled ? layer.width : sheet.width;
        int fullHeight = scaled ? layer.height : sheet.height;
        int width = scaled ? sheet.width : Math.min(sheet.width, layer.width);
        int height = scaled ? sheet.height : Math.min(sheet.height, layer.height);
        for (int y = 0; y < height; y++)
        {
            int row = y * fullHeight / sheet.height * layer.width;
            for (int x = 0; x < width; x++)
            {
                int colour = layer.colours[row + x * fullWidth / sheet.width];
                if (colour >>> 24 != 0)
                    sheet.colours[y * sheet.width + x] = change.applyAsInt(sheet.colours[y * sheet.width + x], colour);
            }
        }
    }

    /** A grey pixel in a colour given as RGB, as bright as it is; pixels that have a colour keep it. */
    static int tint(int pixel, int rgb)
    {
        int grey = pixel & 0xFF;
        if ((pixel >> 8 & 0xFF) != grey || (pixel >> 16 & 0xFF) != grey)
            return pixel;
        int red = (rgb >> 16 & 0xFF) * grey / 255;
        int green = (rgb >> 8 & 0xFF) * grey / 255;
        int blue = (rgb & 0xFF) * grey / 255;
        return pixel & 0xFF000000 | blue << 16 | green << 8 | red;
    }

    static int blend(int below, int above)
    {
        int alpha = above >>> 24;
        int under = below >>> 24;
        if (alpha == 255 || under == 0)
            return above;
        int whole = alpha * 255 + under * (255 - alpha);
        int result = (whole + 127) / 255 << 24;
        for (int shift = 0; shift < 24; shift += 8)
        {
            int mixed = ((above >> shift & 0xFF) * alpha * 255 + (below >> shift & 0xFF) * under * (255 - alpha)) / whole;
            result |= mixed << shift;
        }
        return result;
    }

    /** Rearranges the arms of a skin for the model with the narrow ones. The column next to the outer side is left out. */
    static void narrowArms(Pixels sheet)
    {
        rearrangeArms(sheet, true);
    }

    /** The other way around: the column that is missing next to the outer side is one of its neighbours again. */
    static void widenArms(Pixels sheet)
    {
        rearrangeArms(sheet, false);
    }

    private static void rearrangeArms(Pixels sheet, boolean narrow)
    {
        int scale = sheet.width / SKIN_WIDTH;
        for (int[] arm : ARMS)
        {
            boolean outerFirst = arm[2] == 1;
            int front = outerFirst ? 1 : 2;
            int back = outerFirst ? 2 : 1;
            // Top and bottom, then the four sides one after the other.
            int[] source = new int[] {4, 8, 0, 4, 8, 12};
            int[] target = new int[] {4, 7, 0, 4, 7, 11};
            int[] skipped = new int[] {front, front, -1, front, -1, back};
            Pixels before = new Pixels(sheet.width, sheet.height, sheet.colours.clone());
            for (int y = 0; y < 16 * scale; y++)
                for (int x = 0; x < 16 * scale; x++)
                    sheet.colours[(arm[1] * scale + y) * sheet.width + arm[0] * scale + x] = 0;
            for (int face = 0; face < source.length; face++)
                copyFace(before, sheet, arm, face < 2, narrow, source[face], target[face], skipped[face]);
        }
    }

    /**
     * Copies one side of an arm.
     *
     * @param narrow
     *            whether the skipped column of the four is left out, or put back in by drawing the next one twice
     * @param wide
     *            where the side begins on the wide arm
     * @param slim
     *            where it begins on the narrow one
     */
    @SuppressWarnings("java:S107") // Two places on the sheet, which only this loop needs.
    private static void copyFace(Pixels from, Pixels to, int[] arm, boolean end, boolean narrow, int wide, int slim, int skipped)
    {
        int column = arm[0] + slim;
        int top = arm[1] + (end ? 0 : 4);
        int height = end ? 4 : 12;
        for (int i = 0; i < 4; i++)
        {
            int wideColumn = arm[0] + wide + i;
            if (!narrow || i != skipped)
                copy(from, to, to.width / SKIN_WIDTH, narrow ? wideColumn : column, narrow ? column : wideColumn, top, height);
            if (i != skipped)
                column++;
        }
    }

    private static void copy(Pixels from, Pixels to, int scale, int sourceX, int targetX, int top, int height)
    {
        for (int y = top * scale; y < (top + height) * scale; y++)
            System.arraycopy(from.colours, y * from.width + sourceX * scale, to.colours, y * to.width + targetX * scale, scale);
    }

    @Nullable
    private static Pixels read(ResourceLocation texture)
    {
        Optional<Resource> resource = Minecraft.getInstance().getResourceManager().getResource(texture);
        if (resource.isEmpty())
        {
            FlansLog.log.warn("The species texture {} was not found", texture);
            return null;
        }
        try (InputStream stream = resource.get().open(); NativeImage image = NativeImage.read(stream))
        {
            return Pixels.of(image);
        }
        catch (IOException exception)
        {
            FlansLog.log.warn("The species texture {} could not be read: {}", texture, exception.getMessage());
            return null;
        }
    }

    static NativeImage toImage(Pixels pixels)
    {
        NativeImage image = new NativeImage(pixels.width, pixels.height, false);
        for (int y = 0; y < pixels.height; y++)
            for (int x = 0; x < pixels.width; x++)
                image.setPixelRGBA(x, y, pixels.colours[y * pixels.width + x]);
        return image;
    }
}
