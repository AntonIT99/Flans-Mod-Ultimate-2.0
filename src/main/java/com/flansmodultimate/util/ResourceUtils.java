package com.flansmodultimate.util;

import com.flansmodultimate.FlansMod;
import com.flansmodultimate.common.guns.parts.WeaponParts;
import com.flansmodultimate.common.paintjob.Paintjob;
import com.flansmodultimate.common.types.*;
import com.google.gson.JsonObject;
import com.google.gson.annotations.SerializedName;
import lombok.*;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.Nullable;

import java.util.*;
import java.util.regex.Pattern;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ResourceUtils
{
    private static final String KEY_PARENT = "parent";
    private static final String MODEL_CUBE_BOTTOM_TOP = "minecraft:block/cube_bottom_top";
    /** Block models of stairs by the ending of the file name: straight, inner corner and outer corner. */
    private static final Map<String, String> STAIR_MODELS = Map.of(StringUtils.EMPTY, "minecraft:block/stairs", "_inner", "minecraft:block/inner_stairs", "_outer", "minecraft:block/outer_stairs");
    /** Block models of slabs by the ending of the file name: lower half, upper half and both. */
    private static final Map<String, String> SLAB_MODELS = Map.of(StringUtils.EMPTY, "minecraft:block/slab", "_top", "minecraft:block/slab_top", "_double", MODEL_CUBE_BOTTOM_TOP);
    private static final String KEY_TEXTURES = "textures";
    private static final String KEY_BOTTOM = "bottom";
    private static final String FALSE = "false";
    private static final String BLOCK_INFIX = ":block/";
    private static final String ITEM_INFIX = ":item/";
    private static final String MODEL_ITEM_GENERATED = "minecraft:item/generated";
    private static final String KEY_LAYER0 = "layer0";
    /**
     * Characters that cannot occur in a file name on the platforms Minecraft runs on, so no asset this
     * mod reads is named with them. Dropping them instead of replacing them lets a definition that
     * pasted them in, such as {@code Navalgun_3rdYear:Type}, still name the file it means.
     */
    private static final Pattern IMPOSSIBLE_IN_FILE_NAMES = Pattern.compile("[:*?\"<>|/\\\\]");

    private static final String MODEL_ORIENTABLE = "minecraft:block/orientable_with_bottom";
    private static final String KEY_FRONT = "front";
    private static final String KEY_RENDER_TYPE = "render_type";
    /** Shipped with this mod: full blocks with a second layer that ignores the light around it. Faces without a glow texture leave that layer empty. */
    private static final String MODEL_GLOWING_CUBE = "flansmod:block/glowing_cube";
    private static final String MODEL_GLOWING_ORIENTABLE = "flansmod:block/glowing_orientable";
    /** Shipped with this mod: the upper edge of the four sides of a block, a sixteenth of a block high. */
    private static final String MODEL_CONNECTED_FRAME = "flansmod:block/connected_frame";
    /** Endings of the models of a block that connects: its faces without the frame, and the frame towards one neighbour. */
    private static final String CONNECTED_ENDING = "_connected";
    private static final String FRAME_ENDING = "_frame";
    private static final String GLOW_ENDING = "_glow";
    private static final Set<String> GENERATED_TEXTURES = Set.of("top", KEY_BOTTOM, "side", KEY_FRONT, "particle", "top" + GLOW_ENDING, KEY_BOTTOM + GLOW_ENDING, "side" + GLOW_ENDING,
        KEY_FRONT + GLOW_ENDING);

    /** Recognize only the basic cube, stair and slab shapes emitted by this mod, so authored geometry survives regeneration. */
    public static boolean isGeneratedBlockModel(JsonObject model)
    {
        if (model.size() != (model.has(KEY_RENDER_TYPE) ? 3 : 2) || !model.has(KEY_PARENT) || !model.get(KEY_PARENT).isJsonPrimitive()
            || !isGeneratedParent(model.get(KEY_PARENT).getAsString()) || !model.has(KEY_TEXTURES) || !model.get(KEY_TEXTURES).isJsonObject())
            return false;
        Set<String> slots = model.getAsJsonObject(KEY_TEXTURES).keySet();
        return slots.containsAll(Set.of("top", KEY_BOTTOM, "side")) && GENERATED_TEXTURES.containsAll(slots);
    }

    private static boolean isGeneratedParent(String parent)
    {
        return Set.of(MODEL_CUBE_BOTTOM_TOP, MODEL_ORIENTABLE, MODEL_GLOWING_CUBE, MODEL_GLOWING_ORIENTABLE, MODEL_CONNECTED_FRAME).contains(parent) || STAIR_MODELS.containsValue(parent) || SLAB_MODELS.containsValue(parent);
    }

    private static boolean hasShape(InfoType config, PackBlockType.Shape shape)
    {
        return config instanceof PackBlockType block && block.getShape() == shape;
    }

    /** Only full blocks turn; stairs and slabs have their own states. */
    private static boolean hasOrientation(InfoType config, PackBlockType.Orientation orientation)
    {
        return config instanceof PackBlockType block && block.getShape() == PackBlockType.Shape.CUBE && block.getOrientation() == orientation;
    }

    private static boolean isConnected(InfoType config)
    {
        return config instanceof PackBlockType block && block.isConnected();
    }

    /** Parents of the block models of a building block or an item holder, by the ending of their file names. */
    private static Map<String, String> blockModelParents(InfoType config)
    {
        if (hasShape(config, PackBlockType.Shape.STAIRS))
            return STAIR_MODELS;
        if (hasShape(config, PackBlockType.Shape.SLAB))
            return SLAB_MODELS;
        boolean glowing = config instanceof PackBlockType block && block.hasGlowingFaces();
        if (hasOrientation(config, PackBlockType.Orientation.HORIZONTAL))
            return Map.of(StringUtils.EMPTY, glowing ? MODEL_GLOWING_ORIENTABLE : MODEL_ORIENTABLE);
        String cube = glowing ? MODEL_GLOWING_CUBE : MODEL_CUBE_BOTTOM_TOP;
        if (isConnected(config))
            return Map.of(StringUtils.EMPTY, cube, CONNECTED_ENDING, cube, FRAME_ENDING, MODEL_CONNECTED_FRAME);
        return Map.of(StringUtils.EMPTY, cube);
    }

    public static String sanitize(@Nullable String name)
    {
        if (name == null)
            return StringUtils.EMPTY;
        // Lowercase + swap spaces; keep only chars valid in resource paths
        return IMPOSSIBLE_IN_FILE_NAMES.matcher(name.toLowerCase(Locale.ROOT)).replaceAll(StringUtils.EMPTY).replace(' ', '_').replaceAll("[^a-z0-9._\\-]", "_");
    }

    public static String sanitizeFileNameStem(@Nullable String name)
    {
        if (name == null)
            return StringUtils.EMPTY;

        String normalizedName = name.trim().replace('\\', '/');
        int lastSeparator = normalizedName.lastIndexOf('/');
        if (lastSeparator >= 0)
            normalizedName = normalizedName.substring(lastSeparator + 1);

        if (normalizedName.toLowerCase(Locale.ROOT).endsWith(FileUtils.PNG_EXTENSION))
            normalizedName = normalizedName.substring(0, normalizedName.length() - 4);

        return sanitize(normalizedName);
    }

    public static class ModelJson
    {
        String parent;
        @SerializedName("gui_light")
        String guiLight;
        @SerializedName(KEY_RENDER_TYPE)
        String renderType;
        Map<String, String> textures;
        List<Override> overrides;

        public ModelJson(String parent, String guiLight, Map<String, String> textures, List<Override> overrides)
        {
            this.parent = parent;
            this.guiLight = guiLight;
            this.textures = textures;
            this.overrides = overrides;
        }

        static class Override
        {
            Map<String, Integer> predicate;
            String model;

            Override(String namespacedKey, int value, String modelPath)
            {
                predicate = new LinkedHashMap<>();
                predicate.put(namespacedKey, value);
                model = modelPath;
            }
        }

        public static ModelJson createBlockModel(BlockType config)
        {
            String parent = MODEL_CUBE_BOTTOM_TOP;

            Map<String, String> textures = new LinkedHashMap<>();
            textures.put("top", FlansMod.FLANSMOD_ID + BLOCK_INFIX + config.getTopTextureName());
            textures.put(KEY_BOTTOM, FlansMod.FLANSMOD_ID + BLOCK_INFIX + config.getBottomTextureName());
            textures.put("side", FlansMod.FLANSMOD_ID + BLOCK_INFIX + config.getSideTextureName());

            return new ModelJson(parent, null, textures, null);
        }

        /** The block models of a building block or an item holder, by the ending of their file names. */
        public static Map<String, ModelJson> createBlockModels(InfoType config)
        {
            Map<String, ModelJson> models = new TreeMap<>();
            blockModelParents(config).forEach((ending, parent) -> models.put(ending, createBlockModel(config, parent)));
            if (config instanceof PackBlockType block && block.isConnected())
                models.get(CONNECTED_ENDING).textures.replaceAll((face, texture) -> face.endsWith(GLOW_ENDING) ? texture : blockTexture(block.getConnectedTextureName(), texture));
            return models;
        }

        private static ModelJson createBlockModel(InfoType config, String parent)
        {
            Map<String, String> textures = new LinkedHashMap<>();
            String icon = FlansMod.FLANSMOD_ID + ITEM_INFIX + config.getIcon();
            if (!(config instanceof PackBlockType block))
            {
                textures.put("particle", icon);
                textures.put("top", icon);
                textures.put(KEY_BOTTOM, icon);
                textures.put("side", icon);
                return new ModelJson(parent, null, textures, null);
            }

            // Without an icon either, any texture is better than the missing one.
            String fallback = StringUtils.isNotBlank(config.getIcon()) ? icon : blockTexture(StringUtils.firstNonBlank(block.getTopTextureName(), block.getBottomTextureName(), block.getFrontTextureName()), icon);
            String side = blockTexture(block.getSideTextureName(), fallback);
            textures.put("particle", side);
            textures.put("top", blockTexture(block.getTopTextureName(), side));
            textures.put(KEY_BOTTOM, blockTexture(block.getBottomTextureName(), side));
            textures.put("side", side);
            boolean hasFront = parent.equals(MODEL_ORIENTABLE) || parent.equals(MODEL_GLOWING_ORIENTABLE);
            if (hasFront)
                textures.put(KEY_FRONT, blockTexture(block.getFrontTextureName(), side));
            if (block.hasGlowingFaces() && !parent.equals(MODEL_CONNECTED_FRAME))
            {
                putGlow(textures, "top", block.getTopGlowTextureName(), block.getTopTextureName(), block);
                putGlow(textures, KEY_BOTTOM, block.getBottomGlowTextureName(), block.getBottomTextureName(), block);
                putGlow(textures, "side", block.getSideGlowTextureName(), null, block);
                if (hasFront)
                    putGlow(textures, KEY_FRONT, block.getFrontGlowTextureName(), block.getFrontTextureName(), block);
            }

            ModelJson model = new ModelJson(parent, null, textures, null);
            if (block.getRenderLayer() != PackBlockType.RenderLayer.SOLID)
                model.renderType = "minecraft:" + block.getRenderLayer().name().toLowerCase(Locale.ROOT);
            else if (block.hasGlowingFaces())
                model.renderType = "minecraft:cutout_mipped"; // The glowing layer has holes.
            return model;
        }

        /** A face that takes the texture of the sides also takes their glow. */
        private static void putGlow(Map<String, String> textures, String face, @Nullable String glow, @Nullable String ownTexture, PackBlockType block)
        {
            String name = StringUtils.isBlank(glow) && StringUtils.isBlank(ownTexture) ? block.getSideGlowTextureName() : glow;
            if (StringUtils.isNotBlank(name))
                textures.put(face + GLOW_ENDING, FlansMod.FLANSMOD_ID + BLOCK_INFIX + name);
        }

        private static String blockTexture(@Nullable String name, String fallback)
        {
            return StringUtils.isBlank(name) ? fallback : FlansMod.FLANSMOD_ID + BLOCK_INFIX + name;
        }

        public static ModelJson createItemModel(InfoType config)
        {
            if (config instanceof ItemHolderType || hasShape(config, PackBlockType.Shape.MODEL))
            {
                return new ModelJson(MODEL_ITEM_GENERATED, null, Map.of(KEY_LAYER0, FlansMod.FLANSMOD_ID + ITEM_INFIX + config.getIcon()), null);
            }

            String parent = MODEL_ITEM_GENERATED;
            if (config.getType().isHasBlock())
                parent = FlansMod.FLANSMOD_ID + BLOCK_INFIX + config.getShortName();
            else if (config.getType().isHandHeldItem())
                parent = "minecraft:item/handheld";

            Map<String, String> textures = null;
            if (!config.getType().isHasBlock())
                textures = Map.of(KEY_LAYER0, FlansMod.FLANSMOD_ID + ITEM_INFIX + config.getIcon());

            List<Override> overrides = null;
            if (config instanceof PaintableType paintableType && paintableType.isPaintable())
            {
                overrides = paintableType.getPaintjobs().values().stream().filter(p -> !p.equals(paintableType.getDefaultPaintjob()))
                    .map(p -> new Override(FlansMod.PAINTJOB.toString(), p.getId(), FlansMod.FLANSMOD_ID + ITEM_INFIX + p.getIcon())).toList();
            }

            return new ModelJson(parent, null, textures, overrides);
        }

        /** Shows the item model of this name for the preset of this number, see {@link WeaponParts#PRESET_PROPERTY}. */
        public void addPreset(int number, String modelName)
        {
            overrides = overrides == null ? new ArrayList<>() : new ArrayList<>(overrides);
            overrides.add(new Override(WeaponParts.PRESET_PROPERTY.toString(), number, FlansMod.FLANSMOD_ID + ITEM_INFIX + modelName));
        }

        public static ModelJson createItemModel(InfoType config, Paintjob paintjob)
        {
            return createItemModel(config, paintjob.getIcon());
        }

        public static ModelJson createItemModel(InfoType config, String icon)
        {
            String parent = MODEL_ITEM_GENERATED;
            if (config.getType().isHasBlock())
                parent = FlansMod.FLANSMOD_ID + BLOCK_INFIX + config.getShortName();
            else if (config.getType().isHandHeldItem())
                parent = "minecraft:item/handheld";

            Map<String, String> textures = null;
            if (!config.getType().isHasBlock())
                textures = Map.of(KEY_LAYER0, FlansMod.FLANSMOD_ID + ITEM_INFIX + icon);

            return new ModelJson(parent, null, textures, null);
        }
    }

    public static class BlockStateJson
    {
        Map<String, Object> variants;
        /** Models that are drawn together, each under its own condition; instead of the variants. */
        List<Part> multipart;

        /** One of the models drawn together, always or for some states only. */
        @AllArgsConstructor
        static class Part
        {
            @Nullable
            Map<String, String> when;
            Variant apply;
        }

        BlockStateJson()
        {
            variants = new LinkedHashMap<>();
        }

        public static BlockStateJson create(InfoType type)
        {
            if (hasShape(type, PackBlockType.Shape.STAIRS))
                return BlockStateJson.stairs(FlansMod.FLANSMOD_ID + BLOCK_INFIX + type.getShortName());
            if (hasShape(type, PackBlockType.Shape.SLAB))
                return BlockStateJson.slab(FlansMod.FLANSMOD_ID + BLOCK_INFIX + type.getShortName());
            if (isConnected(type))
                return BlockStateJson.connected(FlansMod.FLANSMOD_ID + BLOCK_INFIX + type.getShortName());
            if (hasOrientation(type, PackBlockType.Orientation.AXIS))
                return BlockStateJson.axis(FlansMod.FLANSMOD_ID + BLOCK_INFIX + type.getShortName());
            if (hasOrientation(type, PackBlockType.Orientation.HORIZONTAL))
                return BlockStateJson.frontFacing(FlansMod.FLANSMOD_ID + BLOCK_INFIX + type.getShortName());
            if (type instanceof ItemHolderType || hasShape(type, PackBlockType.Shape.MODEL))
                return BlockStateJson.horizontalFacing(FlansMod.FLANSMOD_ID + BLOCK_INFIX + type.getShortName(), true);
            return BlockStateJson.single(FlansMod.FLANSMOD_ID + BLOCK_INFIX + type.getShortName());
        }

        /** Represents one model entry inside a variant */
        @AllArgsConstructor
        public static class Variant
        {
            String model;
            Integer x;
            Integer y;
            @SerializedName("uvlock")
            Boolean uvLock;
            Integer weight;

            public Variant(String model)
            {
                this.model = model;
            }

            public Variant rotX(int x)
            {
                this.x = x;
                return this;
            }

            public Variant rotY(int y)
            {
                this.y = y;
                return this;

            }

            public Variant uvlock(boolean uv)
            {
                this.uvLock = uv;
                return this;
            }

            public Variant weight(int w)
            {
                this.weight = w;
                return this;
            }
        }

        /** { "variants": { "": { "model": "<model>" } } } */
        public static BlockStateJson single(String model)
        {
            BlockStateJson bs = new BlockStateJson();
            bs.variants.put("", new Variant(model));
            return bs;
        }

        /** { "variants": { "<key>": { "model": "<model>" } } } */
        public static BlockStateJson singleVariant(String key, String model)
        {
            BlockStateJson bs = new BlockStateJson();
            bs.variants.put(key, new Variant(model));
            return bs;
        }

        /**
         * { "variants": { "<key>": [ { ... }, { ... } ] } }
         * Use for random rotation/weights etc.
         */
        public static BlockStateJson multiVariant(String key, List<Variant> choices)
        {
            BlockStateJson bs = new BlockStateJson();
            bs.variants.put(key, new ArrayList<>(choices));
            return bs;
        }

        /**
         * Common case: horizontal facing variants that rotate the same model.
         * Produces keys like "facing=north" ...
         */
        public static BlockStateJson horizontalFacing(String model, boolean uvLock)
        {
            BlockStateJson bs = new BlockStateJson();
            bs.variants.put("facing=north", new Variant(model).rotY(180).uvlock(uvLock));
            bs.variants.put("facing=south", new Variant(model).rotY(0).uvlock(uvLock));
            bs.variants.put("facing=west", new Variant(model).rotY(90).uvlock(uvLock));
            bs.variants.put("facing=east", new Variant(model).rotY(270).uvlock(uvLock));
            return bs;
        }

        /** The rotations of Minecraft's furnace, whose model has its front in the north. */
        public static BlockStateJson frontFacing(String model)
        {
            BlockStateJson bs = new BlockStateJson();
            bs.variants.put("facing=east", new Variant(model).rotY(90));
            bs.variants.put("facing=north", new Variant(model));
            bs.variants.put("facing=south", new Variant(model).rotY(180));
            bs.variants.put("facing=west", new Variant(model).rotY(270));
            return bs;
        }

        /** The rotations of Minecraft's logs, whose model stands upright. */
        public static BlockStateJson axis(String model)
        {
            BlockStateJson bs = new BlockStateJson();
            bs.variants.put("axis=x", new Variant(model).rotX(90).rotY(90));
            bs.variants.put("axis=y", new Variant(model));
            bs.variants.put("axis=z", new Variant(model).rotX(90));
            return bs;
        }

        /** The rotations of Minecraft's own stairs, for the models {@code <model>}, {@code <model>_inner} and {@code <model>_outer}. */
        public static BlockStateJson stairs(String model)
        {
            BlockStateJson bs = new BlockStateJson();
            List<String> facings = List.of("east", "south", "west", "north");
            for (int i = 0; i < facings.size(); i++)
            {
                for (boolean top : new boolean[]{false, true})
                {
                    String key = "facing=" + facings.get(i) + ",half=" + (top ? "top" : KEY_BOTTOM) + ",shape=";
                    int angle = 90 * i;
                    // A corner model covers the right side; upside down, that is the left one.
                    int left = top ? angle : (angle + 270) % 360;
                    int right = top ? (angle + 90) % 360 : angle;
                    bs.variants.put(key + "straight", stair(model, top, angle));
                    for (String corner : List.of("inner", "outer"))
                    {
                        bs.variants.put(key + corner + "_left", stair(model + "_" + corner, top, left));
                        bs.variants.put(key + corner + "_right", stair(model + "_" + corner, top, right));
                    }
                }
            }
            return bs;
        }

        /** The states of Minecraft's own slabs, for the models {@code <model>}, {@code <model>_top} and {@code <model>_double}. */
        public static BlockStateJson slab(String model)
        {
            BlockStateJson bs = new BlockStateJson();
            bs.variants.put("type=bottom", new Variant(model));
            bs.variants.put("type=double", new Variant(model + "_double"));
            bs.variants.put("type=top", new Variant(model + "_top"));
            return bs;
        }

        /** The faces of {@code <model>_connected}, with {@code <model>_frame} towards each side without a block of the same kind. */
        public static BlockStateJson connected(String model)
        {
            BlockStateJson bs = new BlockStateJson();
            bs.variants = null;
            bs.multipart = new ArrayList<>();
            bs.multipart.add(new Part(null, new Variant(model + CONNECTED_ENDING)));
            String frame = model + FRAME_ENDING;
            bs.multipart.add(new Part(Map.of("up", FALSE), new Variant(frame)));
            bs.multipart.add(new Part(Map.of("down", FALSE), new Variant(frame).rotX(180).uvlock(true)));
            List<String> sides = List.of("north", "east", "south", "west");
            for (int i = 0; i < sides.size(); i++)
                bs.multipart.add(new Part(Map.of(sides.get(i), FALSE), new Variant(frame).rotX(90).rotY(90 * i).uvlock(true)));
            return bs;
        }

        private static Variant stair(String model, boolean top, int angle)
        {
            return new Variant(model).rotX(top ? 180 : 0).rotY(angle).uvlock(true);
        }
    }
}
