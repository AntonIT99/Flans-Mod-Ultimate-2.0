package com.flansmodultimate.common.types;

import com.flansmodultimate.common.item.IPaintableItem;
import com.flansmodultimate.common.paintjob.Paintjob;
import com.flansmodultimate.content.ContentManager;
import com.flansmodultimate.content.ContentPack;
import com.flansmodultimate.platform.PlatformPaths;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import com.flansmodultimate.platform.item.ItemStackData;
import com.flansmodultimate.util.DynamicReference;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.MockedStatic;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mockStatic;

/** Grenades come in several colours and still stack; other ammunition takes no paintjobs. */
class GrenadePaintjobsTest
{
    private static final ContentPack PACK = new ContentPack("Grenade Paintjob Test", Path.of("build/test-packs/grenade-paintjobs"));

    @TempDir
    static Path gameFolder;
    private static MockedStatic<ContentManager> content;
    private static GrenadeType grenade;
    private static BulletType bullet;

    /** Looking up a type asks the content manager, which reads the game and config folders as it initializes. */
    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
        try (MockedStatic<PlatformPaths> paths = mockStatic(PlatformPaths.class))
        {
            paths.when(PlatformPaths::gameDir).thenReturn(gameFolder);
            paths.when(PlatformPaths::configDir).thenReturn(gameFolder.resolve("config"));
            content = mockStatic(ContentManager.class);
        }
        content.when(() -> ContentManager.getShortnameAliasInContentPack(anyString(), any())).thenAnswer(call -> call.getArgument(0));
        content.when(ContentManager::getShortnameReferences)
            .thenReturn(Map.of(PACK, Map.of("paintgrenade", new DynamicReference("paintgrenade"), "paintbullet", new DynamicReference("paintbullet"))));

        grenade = load(new GrenadeType(), "paintGrenade", EnumType.GRENADE);
        bullet = load(new BulletType(), "paintBullet", EnumType.BULLET);
    }

    @AfterAll
    static void releaseContentManager()
    {
        content.close();
    }

    private static <T extends InfoType> T load(T type, String name, EnumType kind)
    {
        List<String> lines = new ArrayList<>(List.of("ShortName " + name, "Name " + name, "Icon greenIcon", "Texture greenSkin", "AdvPaintJob Tan tanIcon tanSkin yellow 1"));
        type.load(new TypeFile(name, kind, PACK, lines));
        type.onItemRegistration(name.toLowerCase(Locale.ROOT));
        return type;
    }

    @Test
    void aGrenadeReadsItsPaintjobs()
    {
        assertTrue(grenade.isPaintable());
        assertEquals(2, grenade.getPaintjobs().size());
        assertEquals("greenskin", grenade.getDefaultPaintjob().getTextureName().toLowerCase(Locale.ROOT));
        Paintjob tan = grenade.findPaintjob("Tan");
        assertEquals(1, tan.getId());
        assertEquals("tanskin", tan.getTextureName());
        PaintedType painted = PaintedType.resolve("paintGrenade@Tan", PACK);
        assertNotNull(painted);
        assertSame(tan, painted.paintjob());
    }

    @Test
    void aGrenadePaintedBackStacksWithOneNeverPainted()
    {
        ItemStack plain = new ItemStack(Items.SNOWBALL);
        ItemStack painted = plain.copy();
        grenade.applyPaintjobToStack(painted, grenade.findPaintjob("Tan"));
        assertEquals(1, grenade.getPaintjobId(painted));
        assertFalse(ItemStackData.isSameItemSameData(plain, painted));

        grenade.applyPaintjobToStack(painted, grenade.getDefaultPaintjob());
        assertFalse(ItemStackData.view(painted).contains(IPaintableItem.NBT_PAINTJOB_ID));
        assertTrue(ItemStackData.isSameItemSameData(plain, painted));
        assertTrue(grenade.getPaintjob(plain).isDefault());
    }

    @Test
    void otherAmmunitionTakesNoPaintjobs()
    {
        assertFalse(bullet.isPaintable());
        assertTrue(bullet.getPaintjobs().isEmpty());
        assertNull(bullet.getDefaultPaintjob());
        PaintedType resolved = PaintedType.resolve("paintBullet@Tan", PACK);
        assertNotNull(resolved);
        assertSame(bullet, resolved.type());
        assertNull(resolved.paintjob());
    }
}
