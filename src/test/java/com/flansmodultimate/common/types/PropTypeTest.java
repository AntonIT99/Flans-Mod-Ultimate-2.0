package com.flansmodultimate.common.types;

import com.flansmodultimate.content.ContentPack;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import com.flansmodultimate.util.ResourceUtils;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.world.level.block.Blocks;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class PropTypeTest
{
    private static final float[] FULL_BLOCK = {0F, 0F, 0F, 16F, 16F, 16F};
    private static final Path WARFARE_44 = Path.of("src", "warfare44pack", "resources");

    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @Test
    void aPlainPropIsASolidBlock()
    {
        PropType prop = load("ShortName plainprop");

        assertArrayEquals(FULL_BLOCK, prop.getHitbox());
        assertTrue(prop.isSolid());
        assertFalse(prop.isCrushable());
        assertEquals(PropType.Mount.FREE, prop.getMount());
        assertEquals(0F, prop.getContactDamage());
        assertEquals(prop.getHardness(), prop.getBlastResistance());
        assertEquals(PropType.Shape.MODEL, prop.getShape());
    }

    @Test
    void propsCanBeOrdinaryBlocksStairsOrSlabs()
    {
        assertEquals(PropType.Shape.CUBE, load("ShortName wall", "Shape Cube").getShape());
        assertEquals(PropType.Shape.STAIRS, load("ShortName steps", "Shape stairs").getShape());
        assertEquals(PropType.Shape.SLAB, load("ShortName ledge", "Shape Slab").getShape());
    }

    @Test
    void readsEveryKey()
    {
        PropType prop = load("ShortName testprop", "Material Metal", "Mount wall", "Hardness 4", "BlastResistance 9", "LightLevel 20", "Solid False", "Hitbox 0 -16 0 40 16 2", "ContactDamage 3",
            "ContactSlowdown 0.75", "Crushable True", "ModelOffset 0.5 1 -0.5", "ModelRotation -90");

        assertEquals(PropType.Material.METAL, prop.getMaterial());
        assertEquals(PropType.Mount.WALL, prop.getMount());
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
        assertEquals(Set.of("", "_inner", "_outer"), ResourceUtils.ModelJson.createIconBlockModels(load("ShortName steps", "Icon bags", "Shape Stairs")).keySet());
        assertEquals(Set.of(""), ResourceUtils.ModelJson.createIconBlockModels(load("ShortName wall", "Icon bags", "Shape Cube")).keySet());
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

        var models = ResourceUtils.ModelJson.createIconBlockModels(load("ShortName ledge", "Icon bags", "Shape Slab"));
        assertEquals(Set.of("", "_top", "_double"), models.keySet());
        models.forEach((ending, model) -> assertTrue(ResourceUtils.isGeneratedBlockModel(gson.toJsonTree(model).getAsJsonObject()), ending));
    }

    @Test
    void warfare44PropsHaveTheirAssets() throws IOException
    {
        Path root = Files.isDirectory(WARFARE_44) ? WARFARE_44 : Path.of("..", "..").resolve(WARFARE_44);
        List<Path> definitions;
        try (Stream<Path> files = Files.list(root.resolve("flans_content/warfare44/definitions/props")))
        {
            definitions = files.sorted().toList();
        }
        assertEquals(76, definitions.size());

        Path assets = root.resolve("assets/flansmod");
        String translations = Files.readString(assets.resolve("lang/en_us.json"));
        for (Path definition : definitions)
        {
            PropType prop = load(Files.readAllLines(definition).toArray(String[]::new));
            String id = prop.getOriginalShortName();
            assertEquals("44_", id.substring(0, 3), id);
            assertTrue(Files.exists(assets.resolve("blockstates/" + id + ".json")), id);
            assertTrue(Files.exists(assets.resolve("models/block/" + id + ".json")), id);
            assertTrue(Files.exists(assets.resolve("models/item/" + id + ".json")), id);
            assertTrue(Files.exists(assets.resolve("textures/item/" + prop.getIcon() + ".png")), id);
            for (String ending : ResourceUtils.ModelJson.createIconBlockModels(prop).keySet())
                assertTrue(Files.exists(assets.resolve("models/block/" + id + ending + ".json")), id + ending);
            if (prop.getShape() == PropType.Shape.MODEL)
                assertTrue(Files.exists(assets.resolve("textures/skins/" + prop.textureName + ".png")), id);
            assertTrue(translations.contains("\"block.flansmod." + id + "\""), id);
            assertEquals(prop.getMount() == PropType.Mount.WALL, id.contains("poster") || id.contains("banner"), id);
        }
    }

    private static JsonObject vanillaVariants(String block) throws IOException
    {
        try (InputStream file = Blocks.class.getResourceAsStream("/assets/minecraft/blockstates/" + block + ".json"))
        {
            assertNotNull(file);
            return JsonParser.parseReader(new InputStreamReader(file, StandardCharsets.UTF_8)).getAsJsonObject().getAsJsonObject("variants");
        }
    }

    private static PropType load(String... lines)
    {
        PropType prop = new PropType();
        prop.load(new TypeFile("prop", EnumType.PROP, new ContentPack("test", Path.of("build", "test-packs", "props")), List.of(lines)));
        return prop;
    }
}
