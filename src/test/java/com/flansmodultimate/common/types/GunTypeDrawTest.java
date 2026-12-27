package com.flansmodultimate.common.types;

import com.flansmodultimate.common.guns.EnumFunction;
import com.flansmodultimate.content.ContentPack;
import com.flansmodultimate.content.IContentProvider;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** {@code SecondaryFunction Draw} turns a weapon into a bow that is drawn with the use key and shoots when it is let go. */
class GunTypeDrawTest
{
    private static final IContentProvider PACK = new ContentPack("test", Path.of("build", "test-packs", "guns"));

    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @Test
    void aBowIsDrawnWithItsSecondaryFunctionAndStrikesWithItsPrimaryOne()
    {
        GunType type = read("ShortName testBow", "Ammo testArrow", "SecondaryFunction Draw", "DrawTime 30", "DrawSound testDraw");

        assertTrue(type.isDrawn());
        assertEquals(EnumFunction.DRAW, type.getSecondaryFunction());
        assertEquals(EnumFunction.MELEE, type.getPrimaryFunction(), "the attack key must not shoot it like a gun");
        assertEquals(30, type.getDrawTime());
        assertEquals("testdraw", type.getDrawSound());
    }

    @Test
    void theDrawTimeDefaultsToThatOfAVanillaBowAndIsNeverZero()
    {
        assertEquals(20, read("ShortName testBow", "SecondaryFunction Draw").getDrawTime());
        assertEquals(1, read("ShortName testBow", "SecondaryFunction Draw", "DrawTime 0").getDrawTime());
    }

    @Test
    void drawIsMovedToTheSecondaryFunction()
    {
        GunType type = read("ShortName testBow", "PrimaryFunction Draw");

        assertTrue(type.isDrawn());
        assertEquals(EnumFunction.MELEE, type.getPrimaryFunction());
    }

    @Test
    void anOrdinaryGunIsNotDrawn()
    {
        assertFalse(read("ShortName testGun", "Ammo testBullet").isDrawn());
    }

    @Test
    void onlyRoundsThatSaySoStickInBlocks()
    {
        assertTrue(bullet("ShortName testArrow", "StickInBlocks True").isStickInBlocks());
        assertFalse(bullet("ShortName testBullet").isStickInBlocks());
    }

    private static GunType read(String... lines)
    {
        GunType type = new GunType();
        type.read(new TypeFile("testBow", EnumType.GUN, PACK, List.of(lines)));
        return type;
    }

    private static BulletType bullet(String... lines)
    {
        BulletType type = new BulletType();
        type.read(new TypeFile("testArrow", EnumType.BULLET, PACK, List.of(lines)));
        return type;
    }
}
