package com.flansmodultimate.common.types;

import com.flansmodultimate.common.driveables.WingStores;
import com.flansmodultimate.content.ContentPack;
import com.flansmodultimate.content.IContentProvider;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Labjac {@code missileVisible} and {@code wingVisible}: which loaded round an aircraft shows under its wings, and where. */
class LabjacWingStoresTest
{
    private static final IContentProvider PACK = new ContentPack("test", Path.of("build", "test-packs", "test"));

    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    private static BulletType round(String name, String... lines)
    {
        BulletType type = new BulletType();
        type.read(new TypeFile(name, EnumType.BULLET, PACK, List.of(lines)));
        return type;
    }

    @Test
    void theLastLoadedRoundShowsWhenItIsWingVisible()
    {
        BulletType torpedo = round("airdropTorpedo", "ShortName airdropTorpedo", "wingVisible true");
        BulletType bomb = round("plainBomb", "ShortName plainBomb");
        assertTrue(torpedo.isWingVisible());
        assertEquals(torpedo.getShortName(), WingStores.visibleStore(List.of(bomb, torpedo)));
        assertEquals("", WingStores.visibleStore(List.of(torpedo, bomb)), "the fork drew only the last round it found");
        assertEquals("", WingStores.visibleStore(List.of()));
    }

    @Test
    void aircraftReadWhereTheirStoresHang()
    {
        PlaneType plain = new PlaneType();
        plain.read(new TypeFile("testPlane", EnumType.PLANE, PACK, List.of("Driver 0 0 0")));
        assertFalse(plain.isMissileVisible());
        assertEquals(4F, plain.getMissileWingSpan());
        assertEquals(-1F, plain.getMissileForward());
        assertEquals(-1F, plain.getMissileElevation());

        PlaneType torpedoBomber = new PlaneType();
        torpedoBomber.read(new TypeFile("testBomber", EnumType.PLANE, PACK,
            List.of("Driver 0 0 0", "missileVisible true", "missileWingSpan 0", "missileForward 2.2", "missileElevation 0.65")));
        assertTrue(torpedoBomber.isMissileVisible());
        assertEquals(0F, torpedoBomber.getMissileWingSpan());
        assertEquals(2.2F, torpedoBomber.getMissileForward());
        assertEquals(0.65F, torpedoBomber.getMissileElevation());
    }
}
