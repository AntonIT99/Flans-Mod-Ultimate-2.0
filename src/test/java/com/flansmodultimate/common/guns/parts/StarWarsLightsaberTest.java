package com.flansmodultimate.common.guns.parts;

import com.flansmod.client.model.ModelAttachment;
import com.flansmod.client.tmt.ModelRendererTurbo;
import com.flansmod.client.tmt.PositionTextureVertex;
import com.flansmod.client.tmt.TexturedPolygon;
import com.flansmodultimate.common.paintjob.Paintjob;
import com.flansmodultimate.common.types.AttachmentType;
import com.flansmodultimate.common.types.BladeEffects;
import com.flansmodultimate.common.types.EnumType;
import com.flansmodultimate.common.types.GunType;
import com.flansmodultimate.common.types.InfoType;
import com.flansmodultimate.common.types.PaintableType;
import com.flansmodultimate.common.types.TypeFile;
import com.flansmodultimate.content.ContentManager;
import com.flansmodultimate.content.ContentPack;
import com.flansmodultimate.platform.PlatformPaths;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import com.flansmodultimate.util.DynamicReference;
import com.flansmodultimate.util.ModUtils;
import com.flansmodultimate.util.ResourceUtils;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.MockedStatic;

import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.lang.reflect.Field;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/** The lightsabers of the Star Wars pack, which was split into parts. The pack is a repository of its own, which not every checkout holds. */
@Tag("starwars")
class StarWarsLightsaberTest
{
    private static final Path PACK = Path.of("src", "wolffstarwarspack", "resources");
    private static final Path DEFINITIONS = PACK.resolve("flans_content/wolffstarwars/definitions");
    private static final Path ASSETS = PACK.resolve("assets/flansmod");
    private static final ContentPack CONTENT = new ContentPack("Star Wars Lightsaber Test", Path.of("build/test-packs/lightsabers"));
    private static final int PRESETS = 87;
    private static final float EPSILON = 1E-4F;
    private static final int ICON_SIZE = 32;
    private static final int TINT_TOLERANCE = 12;
    private static final int WHITE_TOLERANCE = 45;

    @TempDir
    static Path gameFolder;
    private static MockedStatic<ContentManager> content;
    private static MockedStatic<ModUtils> utils;
    private static final Map<String, DynamicReference> REFERENCES = new HashMap<>();
    private static final List<AttachmentType> PARTS = new ArrayList<>();
    private static final List<GunType> WEAPONS = new ArrayList<>();
    private static JsonObject translations;

    @BeforeAll
    static void loadPack() throws ReflectiveOperationException, IOException
    {
        assumeTrue(Files.isDirectory(DEFINITIONS));
        EntityTestBootstrap.initialize();
        try (MockedStatic<PlatformPaths> paths = mockStatic(PlatformPaths.class))
        {
            paths.when(PlatformPaths::gameDir).thenReturn(gameFolder);
            paths.when(PlatformPaths::configDir).thenReturn(gameFolder.resolve("config"));
            content = mockStatic(ContentManager.class);
        }
        content.when(() -> ContentManager.getShortnameAliasInContentPack(anyString(), any())).thenAnswer(call -> call.getArgument(0));
        content.when(ContentManager::getShortnameReferences).thenReturn(Map.of(CONTENT, REFERENCES));
        utils = mockStatic(ModUtils.class, CALLS_REAL_METHODS);
        utils.when(() -> ModUtils.getItem(any(InfoType.class))).thenReturn(Optional.of(Items.STICK));

        for (List<String> lines : definitions("attachments", "PartSlot "))
        {
            AttachmentType part = new AttachmentType();
            load(part, EnumType.ATTACHMENT, lines);
            PARTS.add(part);
        }
        for (List<String> lines : definitions("guns", "PartSlot "))
        {
            GunType weapon = new GunType();
            load(weapon, EnumType.GUN, lines);
            WEAPONS.add(weapon);
        }
        translations = readJson(ASSETS.resolve("lang/en_us.json"));
    }

    @AfterAll
    static void releaseMocks()
    {
        if (utils != null)
            utils.close();
        if (content != null)
            content.close();
    }

    private static List<List<String>> definitions(String folder, String key) throws IOException
    {
        List<List<String>> found = new ArrayList<>();
        try (Stream<Path> files = Files.list(DEFINITIONS.resolve(folder)))
        {
            for (Path file : files.sorted().toList())
            {
                List<String> lines = Files.readAllLines(file);
                if (lines.stream().anyMatch(line -> line.startsWith(key)))
                    found.add(lines);
            }
        }
        return found;
    }

    private static void load(InfoType type, EnumType kind, List<String> lines)
    {
        String name = lines.stream().filter(line -> line.startsWith("ShortName ")).findFirst().orElseThrow().substring(10).trim().toLowerCase(Locale.ROOT);
        REFERENCES.put(name, new DynamicReference(name));
        type.load(new TypeFile(name, kind, CONTENT, lines));
        type.onItemRegistration(name);
    }

    private static JsonObject readJson(Path file) throws IOException
    {
        return JsonParser.parseString(Files.readString(file)).getAsJsonObject();
    }

    /** Crystals and lenses are not seen on the hilt, so they have neither a model nor a layer. */
    private static boolean isInside(AttachmentType part)
    {
        return part.getPartSlot().equals("crystal") || part.getPartSlot().equals("lens");
    }

    private static GunType weapon(String name)
    {
        return WEAPONS.stream().filter(weapon -> weapon.getOriginalShortName().equalsIgnoreCase(name)).findFirst().orElseThrow();
    }

    /** Colours are those of the blades before the split: shell and core from 0 to 255, then the glow. No line of this table may go away. */
    @ParameterizedTest(name = "{0}")
    @CsvSource(textBlock = """
        LightSaberBlue,         Classic,    SilverBrass,   40 95 255,   255 255 255, 0.1 0.28 1.0,   0.1,  11
        LightSaberGreen,        Classic,    SilverCopper,  30 215 50,   255 255 255, 0.08 0.85 0.12, 0.1,  11
        LightSaberCyan,         Classic,    PaleBrass,     35 240 205,  255 255 255, 0.04 0.95 0.74, 0.1,  11
        LightSaberBluelight,    Consular,   PaleSteel,     90 205 255,  255 255 255, 0.22 0.68 1.0,  0.1,  11
        LightSaberGreenlight,   Consular,   SilverGreen,   130 255 90,  255 255 255, 0.38 1.0 0.22,  0.1,  11
        LightSaberWhite,        Consular,   White,         225 235 255, 255 255 255, 0.62 0.68 0.8,  0.1,  11
        LightSaberIndigo,       Consular,   BlueGold,      80 45 245,   255 255 255, 0.27 0.1 1.0,   0.1,  11
        LightSaberPurple,       Consular,   GunmetalGold,  150 50 255,  255 255 255, 0.52 0.12 1.0,  0.1,  11
        LightSaberYellow,       Sentinel,   SandLeather,   255 220 40,  255 255 240, 1.0 0.72 0.08,  0.1,  11
        LightSaberGrey,         Sentinel,   Gunmetal,      165 172 185, 240 242 248, 0.42 0.45 0.52, 0.1,  7
        LightSaberRed,          Sith,       GunmetalBlack, 255 30 25,   255 255 255, 1.0 0.06 0.04,  0.18, 11
        LightSaberOrange,       Sith,       Bronze,        255 120 15,  255 255 235, 1.0 0.36 0.03,  0.18, 11
        LightSaberMagenta,      Sith,       Violet,        255 45 225,  255 255 255, 1.0 0.1 0.75,   0.18, 11
        LightSaberBlack,        Dark,       Black,         255 255 255, 6 6 10,      0.7 0.74 0.85,  0.25, 7
        LightSaberDoubleBlue,   StaffJedi,  SilverBrass,   40 95 255,   255 255 255, 0.1 0.28 1.0,   0.1,  11
        LightSaberDoubleGreen,  StaffJedi,  SilverCopper,  30 215 50,   255 255 255, 0.08 0.85 0.12, 0.1,  11
        LightSaberDoublePurple, StaffJedi,  GunmetalGold,  150 50 255,  255 255 255, 0.52 0.12 1.0,  0.1,  11
        LightSaberDoubleWhite,  StaffJedi,  WhiteLeather,  225 235 255, 255 255 255, 0.62 0.68 0.8,  0.1,  11
        LightSaberDoubleYellow, StaffGuard, SandLeather,   255 220 40,  255 255 240, 1.0 0.72 0.08,  0.1,  11
        LightSaberDoubleRed,    StaffSith,  GunmetalBlack, 255 30 25,   255 255 255, 1.0 0.06 0.04,  0.18, 11
        """)
    void everyOldLightsaberKeepsItsBladeAndItsHilt(String oldName, String hilt, String finish, String shell, String core, String glow, float flicker, int light)
    {
        boolean twin = oldName.contains("Double");
        GunType type = weapon(twin ? "lightsaberdouble" : "lightsaber");
        WeaponParts weapon = type.getWeaponParts();
        String name = oldName.toLowerCase(Locale.ROOT);
        assertEquals(name, type.getReplacedNames().entrySet().stream().filter(entry -> entry.getKey().equalsIgnoreCase(oldName)).findFirst().orElseThrow().getValue());

        List<FittedPart> parts = weapon.getParts(weapon.findPreset(name));
        List<String> wanted = twin ? List.of("saberGrip", "saberEmitter") : List.of("saberGrip", "saberEmitter", "saberPommel");
        assertEquals(wanted.stream().map(part -> (part + hilt + "@" + finish).toLowerCase(Locale.ROOT)).toList(),
            parts.stream().limit(wanted.size()).map(part -> (part.type().getOriginalShortName() + "@" + part.paintjob().getDisplayName()).toLowerCase(Locale.ROOT)).toList());
        assertEquals("crystal", parts.get(wanted.size()).slot().name());

        BladeEffects weaponEffects = BladeEffects.read(new TypeFile("plain", EnumType.GUN, CONTENT, List.of("BladeGlowSize 3.2", "BladeTrailTime 4", "MeleeSparks 12", "MeleeSparkSize 0.8")));
        WeaponAssembly assembly = WeaponAssembly.of(weapon, parts, weaponEffects, null);
        assertNull(assembly.missing());
        BladeEffects effects = assembly.effects();
        assertColour(shell, 255F, effects.tint().shell());
        assertColour(core, 255F, effects.tint().core());
        assertColour(glow, 1F, new BladeEffects.Colour(effects.glow().red(), effects.glow().green(), effects.glow().blue()));
        assertEquals(flicker, effects.glow().flicker(), EPSILON);
        assertEquals(light, effects.heldLight());

        assertEquals(twin ? 2 : 1, assembly.blades().size());
        for (WeaponAssembly.Blade blade : assembly.blades())
        {
            assertEquals(twin ? 15.7F : 16.9F, blade.length(), 0.01F);
            assertEquals(hilt.equals("Dark") ? BladeShape.FLAT : BladeShape.ROUND, blade.shape());
        }
    }

    private static void assertColour(String expected, float scale, BladeEffects.Colour actual)
    {
        String[] values = expected.split(" ");
        assertEquals(Float.parseFloat(values[0]) / scale, actual.red(), EPSILON);
        assertEquals(Float.parseFloat(values[1]) / scale, actual.green(), EPSILON);
        assertEquals(Float.parseFloat(values[2]) / scale, actual.blue(), EPSILON);
    }

    @Test
    void everyPresetIsCompleteAndNamed()
    {
        assertEquals(2, WEAPONS.size());
        int presets = 0;
        for (GunType weapon : WEAPONS)
        {
            WeaponParts parts = weapon.getWeaponParts();
            for (WeaponPreset preset : parts.getPresets())
            {
                presets++;
                assertEquals(preset.partReferences().size(), parts.getParts(preset).size(), preset.name() + " names a part or a paintjob that is missing or does not fit");
                assertNull(WeaponAssembly.of(parts, parts.getParts(preset), weapon.getBladeEffects(), preset).missing(), preset.name());
                for (int i = 0; i < preset.partReferences().size(); i++)
                {
                    String[] reference = preset.partReferences().get(i).split("@");
                    if (reference.length > 1)
                        assertTrue(
                            parts.getParts(preset).stream()
                                .anyMatch(part -> part.type().getOriginalShortName().equalsIgnoreCase(reference[0]) && part.paintjob().getDisplayName().equalsIgnoreCase(reference[1])),
                            preset.name() + ": " + String.join("@", reference));
                }
                assertEquals(preset.title(), translations.get("item.flansmod." + preset.name()).getAsString());
            }
        }
        assertEquals(PRESETS, presets);
    }

    /** A class with a misspelled preset would hand out the default lightsaber without any error. */
    @Test
    void everyLightsaberOfAClassNamesAPreset() throws IOException
    {
        List<String> named = new ArrayList<>();
        for (List<String> lines : definitions("classes", "AddItem Lightsaber"))
        {
            for (String line : lines.stream().filter(item -> item.startsWith("AddItem Lightsaber")).toList())
            {
                String[] reference = line.substring("AddItem ".length()).trim().split("@");
                assertEquals(2, reference.length, line);
                WeaponPreset preset = weapon(reference[0]).getWeaponParts().findPreset(reference[1]);
                assertNotNull(preset, line);
                named.add(preset.title());
            }
        }
        assertTrue(named.containsAll(List.of("Darth Vader's Lightsaber", "Darth Malgus's Lightsaber", "Darth Sidious's Lightsaber", "Mandalorian Darksaber", "Jedi Temple Guard's Lightsaber")));
    }

    @Test
    void everyCrystalHasASingleAndADoubleBladedPreset()
    {
        List<AttachmentType> crystals = PARTS.stream().filter(part -> part.getPartSlot().equals("crystal")).toList();
        assertEquals(19, crystals.size());
        for (GunType weapon : WEAPONS)
        {
            WeaponParts parts = weapon.getWeaponParts();
            for (AttachmentType crystal : crystals)
                assertTrue(parts.getPresets().stream().anyMatch(preset -> parts.getParts(preset).stream().anyMatch(part -> part.type() == crystal)),
                    weapon.getOriginalShortName() + " with " + crystal.getOriginalShortName());
        }
    }

    @Test
    void partsMatchTheirAssets() throws IOException
    {
        List<PaintableType> types = new ArrayList<>(PARTS);
        types.addAll(WEAPONS);
        Gson gson = new Gson();
        for (PaintableType type : types)
        {
            String id = type.getOriginalShortName().toLowerCase(Locale.ROOT);
            ResourceUtils.ModelJson model = ResourceUtils.ModelJson.createItemModel(type);
            if (type instanceof GunType weapon)
            {
                List<WeaponPreset> presets = weapon.getWeaponParts().getPresets();
                for (int i = 1; i < presets.size(); i++)
                    model.addPreset(i, presets.get(i).name());
                model.addPreset(presets.size(), weapon.getWeaponParts().getCoreIcon());
                assertIcon(weapon.getWeaponParts().getCoreIcon());
                for (WeaponPreset preset : presets)
                    assertIcon(preset.name());
            }
            assertEquals(gson.toJsonTree(model), readJson(ASSETS.resolve("models/item/" + id + ".json")), id);
            assertTrue(translations.has("item.flansmod." + id), id);
            for (Paintjob paintjob : type.getPaintjobs().values())
            {
                assertIcon(paintjob.getIcon().toLowerCase(Locale.ROOT));
                if (type instanceof AttachmentType part && !isInside(part))
                {
                    assertTrue(Files.exists(ASSETS.resolve("textures/skins/" + paintjob.getTextureName().toLowerCase(Locale.ROOT) + ".png")), id);
                    assertTrue(translations.has("paintjob.flansmod." + paintjob.getDisplayName().toLowerCase(Locale.ROOT)), paintjob.getDisplayName());
                }
            }
        }
        for (AttachmentType part : PARTS)
        {
            assertTrue(WEAPONS.stream().anyMatch(weapon -> weapon.getWeaponParts().findSlot(part) != null), part.getOriginalShortName() + " fits no lightsaber");
            assertTrue(translations.has("part_slot.flansmod." + part.getPartSlot()), part.getPartSlot());
        }
    }

    private static void assertIcon(String icon) throws IOException
    {
        JsonElement texture = readJson(ASSETS.resolve("models/item/" + icon + ".json")).getAsJsonObject("textures").get("layer0");
        assertEquals("flansmod:item/" + icon, texture.getAsString());
        assertTrue(Files.exists(ASSETS.resolve("textures/item/" + icon + ".png")), icon);
    }

    @Test
    void theLayersOfAPresetGiveItsIcon() throws IOException
    {
        for (GunType weapon : WEAPONS)
        {
            WeaponParts parts = weapon.getWeaponParts();
            for (WeaponPreset preset : parts.getPresets())
            {
                WeaponAssembly assembly = WeaponAssembly.of(parts, parts.getParts(preset), weapon.getBladeEffects(), preset);
                List<IconLayer> layers = IconLayer.of(parts, assembly, icon -> !icon.equals(preset.name()) && hasIcon(icon));
                assertEquals(parts.getParts(preset).stream().filter(part -> !isInside(part.type())).count() + 2, layers.size(), preset.name());
                assertSameIcon(preset.name(), layers, assembly.effects());
            }
        }
    }

    private static void assertSameIcon(String name, List<IconLayer> layers, BladeEffects effects) throws IOException
    {
        BufferedImage icon = readIcon(name);
        // The white blades have darker edges in their own icons, so that they stand out from a light background
        int tolerance = name.contains("white") ? WHITE_TOLERANCE : TINT_TOLERANCE;
        BufferedImage composed = new BufferedImage(ICON_SIZE, ICON_SIZE, BufferedImage.TYPE_INT_ARGB);
        for (IconLayer layer : layers)
        {
            BufferedImage image = readIcon(layer.icon());
            int colour = layer.tint().getColour(effects);
            for (int i = 0; i < ICON_SIZE * ICON_SIZE; i++)
                composed.setRGB(i % ICON_SIZE, i / ICON_SIZE, blend(composed.getRGB(i % ICON_SIZE, i / ICON_SIZE), image.getRGB(i % ICON_SIZE, i / ICON_SIZE), colour));
        }
        for (int i = 0; i < ICON_SIZE * ICON_SIZE; i++)
        {
            int expected = icon.getRGB(i % ICON_SIZE, i / ICON_SIZE);
            int actual = composed.getRGB(i % ICON_SIZE, i / ICON_SIZE);
            String place = name + " at " + i % ICON_SIZE + ", " + i / ICON_SIZE;
            assertEquals(expected >>> 24, actual >>> 24, place);
            for (int shift = 0; shift < 24 && expected >>> 24 > 0; shift += 8)
                assertEquals(expected >> shift & 255, actual >> shift & 255, tolerance, place);
        }
    }

    /** Lays a tinted pixel over an opaque or empty one. */
    private static int blend(int below, int above, int tint)
    {
        int alpha = above >>> 24;
        int result = Math.max(below >>> 24, alpha) << 24;
        for (int shift = 0; shift < 24; shift += 8)
            result |= Math.round(((above >> shift & 255) * (tint >> shift & 255) / 255F * alpha + (below >> shift & 255) * (255 - alpha)) / 255F) << shift;
        return result;
    }

    private static BufferedImage readIcon(String name) throws IOException
    {
        BufferedImage image = ImageIO.read(ASSETS.resolve("textures/item/" + name + ".png").toFile());
        assertEquals(ICON_SIZE, image.getWidth(), name);
        assertEquals(ICON_SIZE, image.getHeight(), name);
        return image;
    }

    private static boolean hasIcon(String name)
    {
        return Files.exists(ASSETS.resolve("textures/item/" + name + ".png"));
    }

    @Test
    void everyPartHasALayerForEveryLightsaberItFits() throws IOException
    {
        for (GunType weapon : WEAPONS)
        {
            String base = weapon.getWeaponParts().getIconLayers();
            for (String layer : List.of("_blade", "_bladecore", "_blade_flat", "_bladecore_flat", "_blade_short", "_bladecore_short", "_blade_crossguard", "_bladecore_crossguard", "_inside"))
                readIcon("layers/" + base + layer);
            for (AttachmentType part : PARTS)
                if (!isInside(part) && weapon.getWeaponParts().findSlot(part) != null)
                    for (Paintjob paintjob : part.getPaintjobs().values())
                        readIcon("layers/" + paintjob.getIcon().toLowerCase(Locale.ROOT) + "_" + base);
        }
    }

    /** Upright cylinders are wound inside out unless they are flipped, which shows the inner back wall of the hilt instead of its outside. */
    @Test
    void everyTubeAndBoxLooksOutwards() throws ReflectiveOperationException, IOException
    {
        Field faces = ModelRendererTurbo.class.getDeclaredField("faces");
        faces.setAccessible(true);
        Map<AttachmentType, ModelRendererTurbo[]> models = models();
        for (Map.Entry<AttachmentType, ModelRendererTurbo[]> model : models.entrySet())
            for (ModelRendererTurbo piece : model.getValue())
                assertLooksOutwards(model.getKey().getOriginalShortName(), (TexturedPolygon[]) faces.get(piece));
        assertEquals(129, models.size());
    }

    /** Pieces that do not touch leave a slit through which the blade or the background shines. */
    @Test
    void noStraightPartHasASlit() throws ReflectiveOperationException, IOException
    {
        Field faces = ModelRendererTurbo.class.getDeclaredField("faces");
        faces.setAccessible(true);
        int checked = 0;
        for (Map.Entry<AttachmentType, ModelRendererTurbo[]> model : models().entrySet())
        {
            PartShape shape = model.getKey().getPartShape();
            // The pieces of a bent grip follow a curve instead of one upright axis
            if (shape.jointAngle() != 0F || shape.jointBottomAngle() != 0F)
                continue;
            List<double[]> spans = new ArrayList<>();
            for (ModelRendererTurbo piece : model.getValue())
                if (piece.rotateAngleZ == 0F)
                    addSpanOnAxis(spans, (TexturedPolygon[]) faces.get(piece));
            assertClosed(model.getKey(), spans);
            checked++;
        }
        assertTrue(checked > 100, () -> "only a few parts were checked");
    }

    /** Adds the heights between which a piece surrounds the axis of the hilt. */
    private static void addSpanOnAxis(List<double[]> spans, TexturedPolygon[] faces)
    {
        AABB box = Arrays.stream(faces).flatMap(face -> Arrays.stream(face.vertexPositions)).map(corner -> new AABB(corner.vector3D, corner.vector3D)).reduce(AABB::minmax).orElseThrow();
        if (box.minX < 0D && box.maxX > 0D && box.minZ < 0D && box.maxZ > 0D)
            spans.add(new double[]{box.minY, box.maxY});
    }

    private static void assertClosed(AttachmentType part, List<double[]> spans)
    {
        String name = part.getOriginalShortName();
        PartShape shape = part.getPartShape();
        spans.sort(Comparator.comparingDouble(span -> span[0]));
        assertFalse(spans.isEmpty(), name);
        // An emitter begins and a pommel ends at height 0, where they meet the grip
        double bottom = Float.isNaN(shape.jointBottom()) ? 0D : shape.jointBottom();
        double top = part.getPartSlot().equals("pommel") ? spans.get(0)[0] : bottom;
        for (double[] span : spans)
        {
            assertTrue(span[0] <= top + 0.01D, name + " is open between " + top + " and " + span[0]);
            top = Math.max(top, span[1]);
        }
        assertTrue(top >= (Float.isNaN(shape.jointTop()) ? 0D : shape.jointTop()) - 0.01D, name + " ends at " + top);
    }

    private static Map<AttachmentType, ModelRendererTurbo[]> models() throws ReflectiveOperationException, IOException
    {
        Path classes = Path.of(System.getProperty("fmu.versionDirectory", "versions/1.20.1"), "build/classes/java/wolffstarwarspack");
        Field pieces = ModelAttachment.class.getDeclaredField("attachmentModel");
        pieces.setAccessible(true);
        Map<AttachmentType, ModelRendererTurbo[]> models = new HashMap<>();
        try (URLClassLoader loader = new URLClassLoader(new URL[]{classes.toUri().toURL()}, StarWarsLightsaberTest.class.getClassLoader()))
        {
            for (AttachmentType part : PARTS)
            {
                if (isInside(part))
                    continue;
                String name = "com.flansmod.client.model." + part.getModelName().replace("wolffstarwars.", "wolffstarwars.Model");
                assumeTrue(Files.exists(classes.resolve(name.replace('.', '/') + ".class")), "the pack is not compiled");
                models.put(part, (ModelRendererTurbo[]) pieces.get(loader.loadClass(name).getConstructor().newInstance()));
            }
        }
        return models;
    }

    private static void assertLooksOutwards(String name, TexturedPolygon[] faces)
    {
        assertTrue(faces.length > 0, name);
        Vec3 middle = middle(Arrays.stream(faces).flatMap(face -> Arrays.stream(face.vertexPositions)).toArray(PositionTextureVertex[]::new));
        for (TexturedPolygon face : faces)
        {
            PositionTextureVertex[] corners = face.vertexPositions;
            // Summed over all corners, as an end of a cone may have two in the same place
            Vec3 normal = Vec3.ZERO;
            for (int i = 0; i < corners.length; i++)
                normal = normal.add(corners[i].vector3D.cross(corners[(i + 1) % corners.length].vector3D));
            assertTrue(normal.dot(middle(corners).subtract(middle)) > 0D, name);
        }
    }

    private static Vec3 middle(PositionTextureVertex[] corners)
    {
        Vec3 sum = Vec3.ZERO;
        for (PositionTextureVertex corner : corners)
            sum = sum.add(corner.vector3D);
        return sum.scale(1D / corners.length);
    }
}
