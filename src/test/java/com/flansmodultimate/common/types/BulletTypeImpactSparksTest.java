package com.flansmodultimate.common.types;

import com.flansmodultimate.common.guns.ImpactSparks;
import com.flansmodultimate.content.ContentPack;
import com.flansmodultimate.content.IContentProvider;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class BulletTypeImpactSparksTest
{
    private static final IContentProvider PACK = new ContentPack("test", Path.of("build", "test-packs", "impact-sparks"));

    @Test
    void roundsStrikeWithoutSparksUnlessAsked()
    {
        assertFalse(sparks().visible());
        assertFalse(sparks("ImpactSparkColor 0 0 1").visible());
    }

    @Test
    void sparksAreReadWithTheirColourAndSize()
    {
        assertEquals(new ImpactSparks(6, 0.15F, 0.41F, 1F, 1.4F), sparks("ImpactSparks 6", "ImpactSparkColor 0.15 0.41 1", "ImpactSparkSize 1.4"));
    }

    @Test
    void missingOrBrokenColoursFallBackToHotMetal()
    {
        ImpactSparks expected = new ImpactSparks(6, ImpactSparks.DEFAULT.red(), ImpactSparks.DEFAULT.green(), ImpactSparks.DEFAULT.blue(), 1F);
        assertEquals(expected, sparks("ImpactSparks 6"));
        assertEquals(expected, sparks("ImpactSparks 6", "ImpactSparkColor 1 0"));
        assertEquals(expected, sparks("ImpactSparks 6", "ImpactSparkColor blue green red"));
    }

    private static ImpactSparks sparks(String... lines)
    {
        BulletType type = new BulletType();
        type.read(new TypeFile("testBullet", EnumType.BULLET, PACK, List.of(lines)));
        return type.getImpactSparks();
    }
}
