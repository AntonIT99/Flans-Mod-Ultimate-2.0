package com.flansmodultimate.common.raytracing;

import com.flansmodultimate.common.item.CustomArmorItem;
import com.flansmodultimate.common.types.ArmorType;
import com.flansmodultimate.common.types.EnumType;
import com.flansmodultimate.common.types.TypeFile;
import com.flansmodultimate.content.ContentPack;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Armor with {@code HeadHitsAsBody}, such as a droid that fights on without its head. */
class HeadHitsTest
{
    private final ArmorType droidType = mock(ArmorType.class);
    private final CustomArmorItem droid = mock(CustomArmorItem.class);
    private final ItemStack droidStack = mock(ItemStack.class);
    private final LivingEntity wearer = mock(LivingEntity.class);

    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @BeforeEach
    void wear()
    {
        when(droid.getConfigType()).thenReturn(droidType);
        when(droidStack.getItem()).thenReturn(droid);
        when(wearer.getArmorSlots()).thenReturn(List.of(droidStack));
    }

    @Test
    void theKeyIsReadAndOffByDefault()
    {
        assertTrue(armor("Type Head", "HeadHitsAsBody True").isHeadHitsAsBody());
        assertFalse(armor("Type Head").isHeadHitsAsBody());
    }

    @Test
    void withoutTheKeyEveryZoneKeepsItsDamage()
    {
        for (EnumHitboxType type : EnumHitboxType.values())
            assertEquals(type, HeadHits.damageZone(type, wearer));
    }

    @Test
    void theKeyTurnsOnlyHeadZonesIntoTheBody()
    {
        when(droidType.isHeadHitsAsBody()).thenReturn(true);

        for (EnumHitboxType type : EnumHitboxType.values())
            assertEquals(type.isHead() ? EnumHitboxType.BODY : type, HeadHits.damageZone(type, wearer));
    }

    @Test
    void aBrokenPieceNoLongerProtectsTheHead()
    {
        when(droidType.isHeadHitsAsBody()).thenReturn(true);
        when(droid.isInactive(droidStack, wearer)).thenReturn(true);

        assertEquals(EnumHitboxType.HEAD, HeadHits.damageZone(EnumHitboxType.HEAD, wearer));
    }

    private static ArmorType armor(String... lines)
    {
        ArmorType type = new ArmorType();
        type.load(new TypeFile("droid", EnumType.ARMOR, new ContentPack("test", Path.of("build", "test-packs", "head-hits")), List.of(lines)));
        return type;
    }
}
