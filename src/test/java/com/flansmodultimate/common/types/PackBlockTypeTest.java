package com.flansmodultimate.common.types;

import com.flansmodultimate.common.driveables.ParticleEmitter;
import com.flansmodultimate.content.ContentPack;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import com.flansmodultimate.util.ResourceUtils;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.apache.commons.lang3.StringUtils;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import net.minecraft.client.renderer.block.model.BlockElement;
import net.minecraft.client.renderer.block.model.BlockModel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class PackBlockTypeTest
{
    private static final float[] FULL_BLOCK = {0F, 0F, 0F, 16F, 16F, 16F};
    private static final Path WARFARE_44 = Path.of("src", "warfare44pack", "resources");
    private static final Path STAR_WARS = Path.of("src", "wolffstarwarspack");

    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @Test
    void aPlainBlockIsASolidCube()
    {
        PackBlockType prop = load("ShortName plainblock");

        assertArrayEquals(FULL_BLOCK, prop.getHitbox());
        assertTrue(prop.isSolid());
        assertFalse(prop.isCrushable());
        assertEquals(PackBlockType.Mount.FREE, prop.getMount());
        assertEquals(0F, prop.getContactDamage());
        assertEquals(prop.getHardness(), prop.getBlastResistance());
        assertEquals(PackBlockType.Shape.CUBE, prop.getShape());
        assertEquals(PackBlockType.Tool.PICKAXE, prop.getTool());
        assertFalse(prop.isToolRequired());
        assertEquals(1F, prop.getFallDamage());
        assertEquals(1, prop.rollDrops(RandomSource.create()));
        assertNull(prop.getDroppedItem());
    }

    @Test
    void aVolatileBlockSaysHowOftenAndHowHardItGoesOff()
    {
        PackBlockType ore = load("ShortName ore", "Volatile 0.15 2");
        assertEquals(0.15F, ore.getVolatileChance());
        assertEquals(2F, ore.getVolatilePower());
        assertEquals(1F, load("ShortName ore", "Volatile 7 2").getVolatileChance());
        assertEquals(0F, load("ShortName stone").getVolatilePower());
    }

    @Test
    void onlyPropsShowTheirModelInTheHand()
    {
        PackBlockType book = load("ShortName book", "Model test.Book", "HeldModel True", "HeldScale 3", "HeldRotation 55 0 0");

        assertTrue(book.isHeldModel());
        assertEquals(3F, book.getHeldScale());
        assertEquals(55F, book.getHeldRotation().x);
        assertFalse(load("ShortName crate", "Model test.Crate").isHeldModel(), "only where authored");
        assertFalse(load("ShortName wall", "HeldModel True").isHeldModel(), "a cube has no 3D model");
    }

    @Tag("starwars")
    @Test
    void aPropCanOpenTheWorkbenchForParts() throws IOException
    {
        assertEquals(PackBlockType.Screen.NONE, load("ShortName crate", "Model test.Crate").getOpens());
        assertEquals(PackBlockType.Screen.PART_WORKBENCH, load("ShortName forge", "Model test.Forge", "Opens PartWorkbench").getOpens());
        assertEquals(PackBlockType.Screen.NONE, load("ShortName wall", "Opens PartWorkbench").getOpens(), "only props react to a click");

        Path forge = STAR_WARS.resolve("resources/flans_content/wolffstarwars/definitions/blocks/Lightsaber Forge.txt");
        assumeTrue(Files.exists(forge));
        assertEquals(PackBlockType.Screen.PART_WORKBENCH, load(Files.readAllLines(forge).toArray(String[]::new)).getOpens());
    }

    @Tag("starwars")
    @Test
    void aPropCanOpenTheSelectionOfSpecies() throws IOException
    {
        assertEquals(PackBlockType.Screen.SPECIES_SELECTION, load("ShortName vat", "Model test.Vat", "Opens SpeciesSelection").getOpens());

        Path machine = STAR_WARS.resolve("resources/flans_content/wolffstarwars/definitions/blocks/Cloning Machine.txt");
        assumeTrue(Files.exists(machine));
        assertEquals(PackBlockType.Screen.SPECIES_SELECTION, load(Files.readAllLines(machine).toArray(String[]::new)).getOpens());
    }

    @Test
    void aPropCanHaveASeatAndBeADoor()
    {
        PackBlockType plain = load("ShortName crate", "Model test.Crate");
        assertNull(plain.getSeat());
        assertEquals(PackBlockType.Door.NONE, plain.getDoor());

        PackBlockType chair = load("ShortName chair", "Model test.Chair", "Seat 8 9 40", "SeatRotation 180");
        assertArrayEquals(new float[]{8F, 9F, 32F}, chair.getSeat());
        assertEquals(180F, chair.getSeatRotation());

        PackBlockType door = load("ShortName door", "Model test.Door", "Door Automatic", "DoorRange 4", "DoorTime 0");
        assertEquals(PackBlockType.Door.AUTOMATIC, door.getDoor());
        assertEquals(4F, door.getDoorRange());
        assertEquals(1, door.getDoorTime());
    }

    @Test
    void onlyA3DModelCanBeSatOnOrOpened()
    {
        PackBlockType cube = load("ShortName cube", "Seat 8 9 8", "Door Click");

        assertNull(cube.getSeat());
        assertEquals(PackBlockType.Door.NONE, cube.getDoor());
    }

    @Test
    void theShapeFollowsTheModelUnlessItIsSet()
    {
        assertEquals(PackBlockType.Shape.MODEL, load("ShortName chair", "Model test.Chair").getShape());
        assertEquals(PackBlockType.Shape.CUBE, load("ShortName wall", "Shape Cube").getShape());
        assertEquals(PackBlockType.Shape.STAIRS, load("ShortName steps", "Shape stairs").getShape());
        assertEquals(PackBlockType.Shape.SLAB, load("ShortName ledge", "Shape Slab").getShape());
    }

    @Test
    void readsEveryKey()
    {
        PackBlockType prop = load("ShortName testprop", "Material Metal", "Mount wall", "Hardness 4", "BlastResistance 9", "LightLevel 20", "Solid False", "Hitbox 0 -16 0 40 16 2", "ContactDamage 3",
            "ContactSlowdown 0.75", "Crushable True", "ModelOffset 0.5 1 -0.5", "ModelRotation -90");

        assertEquals(PackBlockType.Material.METAL, prop.getMaterial());
        assertEquals(PackBlockType.Mount.WALL, prop.getMount());
        assertEquals(4F, prop.getHardness());
        assertEquals(9F, prop.getBlastResistance());
        assertEquals(15, prop.getLightLevel());
        assertFalse(prop.isSolid());
        assertArrayEquals(new float[]{0F, -16F, 0F, 32F, 16F, 2F}, prop.getHitbox());
        assertEquals(3F, prop.getContactDamage());
        assertEquals(0.75F, prop.getContactSlowdown());
        assertTrue(prop.isCrushable());
        assertEquals(-0.5F, prop.getModelOffset().z);
        assertEquals(-90F, prop.getModelRotation());
    }

    @Test
    void readsTheBuildingBlockKeys()
    {
        PackBlockType block = load("ShortName crate", "Material Wood", "ToolTier Iron", "Drops iron_nugget 2 5", "Experience 1 3", "Slipperiness 0.98", "SpeedFactor 0.5", "JumpFactor 0.25",
            "Bounciness 0.8", "Falling True", "Climbable True", "Flammability 20", "FireSpread 5", "Piston Break", "RedstonePower 99", "Emissive True", "RenderLayer Cutout", "Orientation Axis",
            "Instrument Bell", "Sounds minecraft:bamboo", "MapColor red_wool");

        assertEquals(PackBlockType.Tool.AXE, block.getTool());
        assertEquals(PackBlockType.ToolTier.IRON, block.getToolTier());
        assertTrue(block.isToolRequired());
        assertEquals("iron_nugget", block.getDroppedItem());
        RandomSource random = RandomSource.create(7L);
        for (int i = 0; i < 100; i++)
        {
            int drops = block.rollDrops(random);
            assertTrue(drops >= 2 && drops <= 5);
            int experience = block.rollExperience(random);
            assertTrue(experience >= 1 && experience <= 3);
        }
        assertEquals(0.98F, block.getSlipperiness());
        assertEquals(0.5F, block.getSpeedFactor());
        assertEquals(0.25F, block.getJumpFactor());
        assertEquals(0.8F, block.getBounciness());
        assertEquals(0.2F, block.getFallDamage(), 1.0E-6F);
        assertTrue(block.isFalling());
        assertTrue(block.isClimbable());
        assertEquals(20, block.getFlammability());
        assertEquals(5, block.getFireSpread());
        assertEquals(PackBlockType.Piston.BREAK, block.getPiston());
        assertEquals(15, block.getRedstonePower());
        assertTrue(block.isEmissive());
        assertEquals(PackBlockType.RenderLayer.CUTOUT, block.getRenderLayer());
        assertEquals(PackBlockType.Orientation.AXIS, block.getOrientation());
        assertEquals(NoteBlockInstrument.BELL, block.getInstrument());
        assertSame(Blocks.BAMBOO, block.getSoundSource());
        assertSame(Blocks.RED_WOOL, block.getMapColourSource());
    }

    @Test
    void dropsCanBeNothingOrSeveralOfTheBlock()
    {
        assertEquals(0, load("ShortName dust", "Drops None").rollDrops(RandomSource.create()));
        PackBlockType pair = load("ShortName pair", "Drops Self 2");
        assertNull(pair.getDroppedItem());
        assertEquals(2, pair.rollDrops(RandomSource.create()));
    }

    @Test
    void readsParticleEmitters()
    {
        PackBlockType prop = load("ShortName lamp", "AddEmitter cloud 20 8 24 4", "AddEmitter endrod 5 8 8 8 16 8 4 0 1.6 0", "AddEmitter flame", "AddEmitter flame often 0 0 0");

        assertEquals(2, prop.getEmitters().size());
        ParticleEmitter steam = prop.getEmitters().get(0);
        assertEquals("cloud", steam.getParticleType());
        assertEquals(20, steam.getEmitRate());
        assertEquals(1.5F, steam.getOrigin().y);
        assertEquals(0F, steam.getVelocity());
        ParticleEmitter sparkle = prop.getEmitters().get(1);
        assertEquals(1F, sparkle.getExtents().x);
        assertEquals(0.1F, sparkle.getVelocityVector().y, 1.0E-6F);
    }

    @Test
    void anUnknownMinecraftBlockIsIgnored()
    {
        assertNull(load("ShortName odd", "Sounds minecraft:no_such_block").getSoundSource());
        assertNull(load("ShortName modded", "Sounds othermod:marble").getSoundSource());
    }

    @Test
    void facesWithoutATextureTakeTheSidesOrTheIcon()
    {
        JsonObject iconOnly = model(load("ShortName wall", "Icon bags"));
        for (String face : List.of("top", "bottom", "side", "particle"))
            assertEquals("flansmod:item/bags", iconOnly.getAsJsonObject("textures").get(face).getAsString(), face);

        JsonObject textured = model(load("ShortName crate", "Icon bags", "SideTexture Crate", "TopTexture crate_top"));
        assertEquals("flansmod:block/crate_top", textured.getAsJsonObject("textures").get("top").getAsString());
        assertEquals("flansmod:block/crate", textured.getAsJsonObject("textures").get("side").getAsString());
        assertEquals("flansmod:block/crate", textured.getAsJsonObject("textures").get("bottom").getAsString());

        JsonObject topOnly = model(load("ShortName lid", "TopTexture lid"));
        assertEquals("flansmod:block/lid", topOnly.getAsJsonObject("textures").get("side").getAsString());
        assertFalse(topOnly.has("render_type"));
    }

    @Test
    void turnedAndSeeThroughBlocksAreRecognizedAsGenerated()
    {
        JsonObject oven = model(load("ShortName oven", "SideTexture oven", "FrontTexture oven_front", "Orientation Horizontal", "RenderLayer Translucent"));

        assertEquals("minecraft:block/orientable_with_bottom", oven.get("parent").getAsString());
        assertEquals("flansmod:block/oven_front", oven.getAsJsonObject("textures").get("front").getAsString());
        assertEquals("minecraft:translucent", oven.get("render_type").getAsString());
        assertTrue(ResourceUtils.isGeneratedBlockModel(oven));
        oven.addProperty("ambientocclusion", false);
        assertFalse(ResourceUtils.isGeneratedBlockModel(oven));
    }

    @Test
    void glowTexturesFollowTheTexturesOfTheirFaces()
    {
        JsonObject lamp = model(load("ShortName lamp", "SideTexture lamp", "TopTexture lamp_top", "SideGlowTexture lamp_glow"));
        JsonObject textures = lamp.getAsJsonObject("textures");
        assertEquals("flansmod:block/glowing_cube", lamp.get("parent").getAsString());
        assertEquals("minecraft:cutout_mipped", lamp.get("render_type").getAsString());
        assertEquals("flansmod:block/lamp_glow", textures.get("side_glow").getAsString());
        assertEquals("flansmod:block/lamp_glow", textures.get("bottom_glow").getAsString());
        assertFalse(textures.has("top_glow"), "a face with a texture of its own has a glow of its own");
        assertTrue(ResourceUtils.isGeneratedBlockModel(lamp));

        JsonObject screen = model(load("ShortName screen", "SideTexture metal", "FrontTexture screen", "FrontGlowTexture screen_glow", "Orientation Horizontal", "RenderLayer Translucent"));
        assertEquals("flansmod:block/glowing_orientable", screen.get("parent").getAsString());
        assertEquals("minecraft:translucent", screen.get("render_type").getAsString());
        assertEquals("flansmod:block/screen_glow", screen.getAsJsonObject("textures").get("front_glow").getAsString());
        assertFalse(screen.getAsJsonObject("textures").has("side_glow"));

        assertEquals("minecraft:block/slab", model(load("ShortName ledge", "Shape Slab", "SideTexture metal", "SideGlowTexture metal_glow")).get("parent").getAsString());
        assertEquals("computer_glow", load("ShortName computer", "Model test.Computer", "GlowTexture computer_glow").getGlowTextureName());
    }

    /** A glass block draws its frame only towards sides without glass of the same kind; the item keeps the whole frame. */
    @Test
    void connectedBlocksDrawTheirFrameTowardsOtherBlocks()
    {
        PackBlockType glass = load(new UnregisteredBlock(), "Name Glass", "ShortName glass", "SideTexture glass", "ConnectedTexture glass_open", "RenderLayer Translucent");
        assertTrue(glass.isConnected());

        Gson gson = new Gson();
        Map<String, ResourceUtils.ModelJson> models = ResourceUtils.ModelJson.createBlockModels(glass);
        assertEquals(Set.of("", "_connected", "_frame"), models.keySet());
        for (Map.Entry<String, String> side : Map.of("", "flansmod:block/glass", "_connected", "flansmod:block/glass_open", "_frame", "flansmod:block/glass").entrySet())
        {
            JsonObject model = gson.toJsonTree(models.get(side.getKey())).getAsJsonObject();
            assertTrue(ResourceUtils.isGeneratedBlockModel(model), side.getKey());
            assertEquals("minecraft:translucent", model.get("render_type").getAsString());
            assertEquals(side.getValue(), model.getAsJsonObject("textures").get("side").getAsString());
        }

        JsonObject state = gson.toJsonTree(ResourceUtils.BlockStateJson.create(glass)).getAsJsonObject();
        assertFalse(state.has("variants"));
        Set<String> framed = new HashSet<>();
        for (JsonElement part : state.getAsJsonArray("multipart"))
        {
            JsonObject when = part.getAsJsonObject().getAsJsonObject("when");
            assertEquals(when == null ? "flansmod:block/glass_connected" : "flansmod:block/glass_frame", part.getAsJsonObject().getAsJsonObject("apply").get("model").getAsString());
            if (when != null)
                when.entrySet().forEach(condition -> assertTrue(condition.getValue().getAsString().equals("false") && framed.add(condition.getKey())));
        }
        assertEquals(Set.of("up", "down", "north", "east", "south", "west"), framed);

        assertFalse(load("Name Glass", "ShortName glass", "SideTexture glass").isConnected());
        assertFalse(load("Name Glass", "ShortName glass", "Shape Slab", "SideTexture glass", "ConnectedTexture glass_open").isConnected());
        assertFalse(load("Name Glass", "ShortName glass", "Orientation Axis", "SideTexture glass", "ConnectedTexture glass_open").isConnected());
    }

    /** Each loader has its own key for the light of a face, and NeoForge rejects the one of Forge. */
    @Test
    void theLoaderReadsTheLightOfTheGlowingModels() throws IOException
    {
        for (String name : List.of("glowing_cube", "glowing_orientable"))
        {
            try (InputStream file = PackBlockType.class.getResourceAsStream("/assets/flansmod/models/block/" + name + ".json"))
            {
                assertNotNull(file, name);
                List<BlockElement> elements = BlockModel.fromStream(new InputStreamReader(file, StandardCharsets.UTF_8)).getElements();
                assertEquals(2, elements.size(), name);
                assertEquals(0, elements.get(0).getFaceData().blockLight(), name);
                assertEquals(15, elements.get(1).getFaceData().blockLight(), name);
                assertEquals(15, elements.get(1).getFaceData().skyLight(), name);
                assertFalse(elements.get(1).shade, name);
            }
        }
    }

    @Test
    void turnedBlocksRotateLikeMinecraft() throws IOException
    {
        assertRotations(vanillaVariants("oak_log"), variants(ResourceUtils.BlockStateJson.axis("test")), "");
        assertRotations(vanillaVariants("furnace"), variants(ResourceUtils.BlockStateJson.frontFacing("test")), ",lit=false");
    }

    private static void assertRotations(JsonObject vanilla, JsonObject ours, String ending)
    {
        for (String key : ours.keySet())
        {
            for (String axis : List.of("x", "y"))
                assertEquals(rotation(vanilla.getAsJsonObject(key + ending), axis), rotation(ours.getAsJsonObject(key), axis), key);
        }
    }

    private static int rotation(JsonObject variant, String axis)
    {
        return variant.has(axis) ? variant.get(axis).getAsInt() : 0;
    }

    private static JsonObject variants(ResourceUtils.BlockStateJson blockState)
    {
        return new Gson().toJsonTree(blockState).getAsJsonObject().getAsJsonObject("variants");
    }

    private static JsonObject model(PackBlockType type)
    {
        return new Gson().toJsonTree(ResourceUtils.ModelJson.createBlockModels(type).get("")).getAsJsonObject();
    }

    @Test
    void aHitboxWithoutVolumeIsIgnored()
    {
        assertArrayEquals(FULL_BLOCK, load("ShortName flat", "Hitbox 0 0 0 16 0 16").getHitbox());
        assertArrayEquals(FULL_BLOCK, load("ShortName swapped", "Hitbox 16 16 16 0 0 0").getHitbox());
        assertArrayEquals(FULL_BLOCK, load("ShortName nan", "Hitbox NaN 0 0 16 16 16").getHitbox());
    }

    @Test
    void stairsTurnTheirModelsLikeMinecraft() throws IOException
    {
        Gson gson = new Gson();
        JsonObject ours = gson.toJsonTree(ResourceUtils.BlockStateJson.stairs("minecraft:block/oak_stairs")).getAsJsonObject().getAsJsonObject("variants");
        JsonObject vanilla = vanillaVariants("oak_stairs");

        assertEquals(vanilla.keySet(), ours.keySet());
        for (String key : vanilla.keySet())
        {
            JsonObject expected = vanilla.getAsJsonObject(key);
            JsonObject actual = ours.getAsJsonObject(key);
            assertEquals(expected.get("model"), actual.get("model"), key);
            for (String axis : List.of("x", "y"))
                assertEquals(expected.has(axis) ? expected.get(axis).getAsInt() : 0, actual.get(axis).getAsInt(), key);
        }
    }

    @Test
    void stairsGetAModelForEachCorner()
    {
        assertEquals(Set.of("", "_inner", "_outer"), ResourceUtils.ModelJson.createBlockModels(load("ShortName steps", "Icon bags", "Shape Stairs")).keySet());
        assertEquals(Set.of(""), ResourceUtils.ModelJson.createBlockModels(load("ShortName wall", "Icon bags", "Shape Cube")).keySet());
    }

    @Test
    void slabsGetAModelForEachHalfAndForBoth() throws IOException
    {
        Gson gson = new Gson();
        JsonObject ours = gson.toJsonTree(ResourceUtils.BlockStateJson.slab("minecraft:block/oak_slab")).getAsJsonObject().getAsJsonObject("variants");

        // Minecraft's own double slabs borrow the model of the full block, ours have one of their own.
        assertEquals(vanillaVariants("oak_slab").keySet(), ours.keySet());
        assertEquals(vanillaVariants("oak_slab").get("type=bottom"), ours.get("type=bottom"));
        assertEquals(vanillaVariants("oak_slab").get("type=top"), ours.get("type=top"));
        assertEquals("minecraft:block/oak_slab_double", ours.getAsJsonObject("type=double").get("model").getAsString());

        var models = ResourceUtils.ModelJson.createBlockModels(load("ShortName ledge", "Icon bags", "Shape Slab"));
        assertEquals(Set.of("", "_top", "_double"), models.keySet());
        models.forEach((ending, model) -> assertTrue(ResourceUtils.isGeneratedBlockModel(gson.toJsonTree(model).getAsJsonObject()), ending));
    }

    @Test
    void warfare44BlocksHaveTheirAssets() throws IOException
    {
        Path root = Files.isDirectory(WARFARE_44) ? WARFARE_44 : Path.of("..", "..").resolve(WARFARE_44);
        List<Path> definitions;
        try (Stream<Path> files = Files.list(root.resolve("flans_content/warfare44/definitions/blocks")))
        {
            definitions = files.sorted().toList();
        }
        assertEquals(76, definitions.size());

        Path assets = root.resolve("assets/flansmod");
        String translations = Files.readString(assets.resolve("lang/en_us.json"));
        for (Path definition : definitions)
        {
            PackBlockType prop = load(Files.readAllLines(definition).toArray(String[]::new));
            String id = prop.getOriginalShortName();
            assertEquals("44_", id.substring(0, 3), id);
            assertTrue(Files.exists(assets.resolve("blockstates/" + id + ".json")), id);
            assertTrue(Files.exists(assets.resolve("models/block/" + id + ".json")), id);
            assertTrue(Files.exists(assets.resolve("models/item/" + id + ".json")), id);
            assertTrue(Files.exists(assets.resolve("textures/item/" + prop.getIcon() + ".png")), id);
            for (String ending : ResourceUtils.ModelJson.createBlockModels(prop).keySet())
                assertTrue(Files.exists(assets.resolve("models/block/" + id + ending + ".json")), id + ending);
            if (prop.getShape() == PackBlockType.Shape.MODEL)
                assertTrue(Files.exists(assets.resolve("textures/skins/" + prop.textureName + ".png")), id);
            assertTrue(translations.contains("\"block.flansmod." + id + "\""), id);
            assertEquals(prop.getMount() == PackBlockType.Mount.WALL, id.contains("poster") || id.contains("banner"), id);
        }
    }

    /** The pack is a repository of its own, which not every checkout holds. */
    @Tag("starwars")
    @Test
    void starWarsBlocksMatchTheirAssets() throws IOException
    {
        Path pack = Files.isDirectory(STAR_WARS) ? STAR_WARS : Path.of("..", "..").resolve(STAR_WARS);
        Path folder = pack.resolve("resources/flans_content/wolffstarwars/definitions/blocks");
        assumeTrue(Files.isDirectory(folder));

        Path assets = pack.resolve("resources/assets/flansmod");
        JsonObject translations = readJson(assets.resolve("lang/en_us.json"));
        try (Stream<Path> files = Files.list(folder))
        {
            for (Path definition : files.sorted().toList())
            {
                PackBlockType block = load(new UnregisteredBlock(), Files.readAllLines(definition).toArray(String[]::new));
                String id = block.getOriginalShortName();
                Gson gson = new Gson();
                assertEquals(gson.toJsonTree(ResourceUtils.BlockStateJson.create(block)), readJson(assets.resolve("blockstates/" + id + ".json")), id);
                assertEquals(gson.toJsonTree(ResourceUtils.ModelJson.createItemModel(block)), readJson(assets.resolve("models/item/" + id + ".json")), id);
                for (Map.Entry<String, ResourceUtils.ModelJson> model : ResourceUtils.ModelJson.createBlockModels(block).entrySet())
                {
                    JsonObject shipped = readJson(assets.resolve("models/block/" + id + model.getKey() + ".json"));
                    // Models with geometry of their own are kept as they are.
                    if (!shipped.has("elements"))
                        assertEquals(gson.toJsonTree(model.getValue()), shipped, id + model.getKey());
                    for (Map.Entry<String, JsonElement> texture : shipped.getAsJsonObject("textures").entrySet())
                        assertTrue(hasTexture(assets, texture.getValue().getAsString()), id + model.getKey());
                }
                assertEquals(definition.getFileName().toString().replace(".txt", ""), translations.get("block.flansmod." + id).getAsString());
                if (block.getShape() == PackBlockType.Shape.MODEL)
                {
                    assertTrue(Files.exists(assets.resolve("textures/skins/" + block.textureName + ".png")), id);
                    if (StringUtils.isNotBlank(block.getGlowTextureName()))
                        assertTrue(Files.exists(assets.resolve("textures/skins/" + block.getGlowTextureName() + ".png")), id);
                    assertTrue(Files.exists(pack.resolve("java/com/flansmod/client/model/" + block.modelName.replace(".", "/Model") + ".java")), id);
                }
            }
        }
    }

    private static boolean hasTexture(Path assets, String texture)
    {
        if (texture.startsWith("minecraft:"))
            return Blocks.class.getResource("/assets/minecraft/textures/" + texture.replace("minecraft:", "") + ".png") != null;
        return Files.exists(assets.resolve("textures/" + texture.replace("flansmod:", "") + ".png"));
    }

    private static JsonObject readJson(Path file) throws IOException
    {
        return JsonParser.parseString(Files.readString(file)).getAsJsonObject();
    }

    private static JsonObject vanillaVariants(String block) throws IOException
    {
        try (InputStream file = Blocks.class.getResourceAsStream("/assets/minecraft/blockstates/" + block + ".json"))
        {
            assertNotNull(file);
            return JsonParser.parseReader(new InputStreamReader(file, StandardCharsets.UTF_8)).getAsJsonObject().getAsJsonObject("variants");
        }
    }

    private static PackBlockType load(String... lines)
    {
        return load(new PackBlockType(), lines);
    }

    private static PackBlockType load(PackBlockType prop, String... lines)
    {
        prop.load(new TypeFile("block", EnumType.BLOCK, new ContentPack("test", Path.of("build", "test-packs", "blocks")), List.of(lines)));
        return prop;
    }

    /** Has the ID it was written with, as no registry gives it another one. */
    private static class UnregisteredBlock extends PackBlockType
    {
        @Override
        public String getShortName()
        {
            return getOriginalShortName();
        }
    }
}
