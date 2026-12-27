package com.flansmodultimate.common.cartridge;

import com.flansmodultimate.common.types.BulletType;
import com.flansmodultimate.common.types.EnumType;
import com.flansmodultimate.common.types.TypeFile;
import com.flansmodultimate.content.ContentPack;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CartridgeConversionTest
{
    @Test
    void ammunitionNamesItsCartridgeInAnyCase()
    {
        BulletType magazine = bullet("RoundsPerItem 30", "Cartridge 5.56X45MM");
        assertEquals(EnumCartridge.C_5_56X45, magazine.getCartridge());
        assertEquals(30, CartridgeConversion.cartridgesPerItem(magazine));
    }

    @Test
    void ammunitionWithoutAKnownCartridgeIsNotConvertible()
    {
        assertNull(bullet("RoundsPerItem 30").getCartridge());
        assertNull(bullet("RoundsPerItem 30", "Cartridge 5.56x46mm").getCartridge());
    }

    @Test
    void aMixedBeltIsNotConvertible()
    {
        assertNull(bullet("RoundsPerItem 100", "AddRound Ball 4 10", "AddRound Tracer 1 10", "Cartridge 7.62x51mm").getCartridge());
    }

    @Test
    void aLooseRoundIsOneCartridge()
    {
        assertEquals(1, CartridgeConversion.cartridgesPerItem(bullet("Cartridge 18.5x70mmR")));
        assertEquals(16, CartridgeConversion.cartridgesIn(16, 1, 1));
    }

    @Test
    void unloadingNeverGivesMoreThanTheStackHolds()
    {
        assertEquals(90, CartridgeConversion.cartridgesIn(3, 30, 30));
        assertEquals(30, CartridgeConversion.cartridgesIn(3, 10, 30), "ten rounds in each, not two full magazines behind the first");
        assertEquals(0, CartridgeConversion.cartridgesIn(4, 0, 30));
        assertEquals(0, CartridgeConversion.cartridgesIn(1, -5, 30));
        assertEquals(30, CartridgeConversion.cartridgesIn(1, 500, 30), "a stored count above the capacity is not honoured");
    }

    private static BulletType bullet(String... lines)
    {
        BulletType type = new BulletType();
        List<String> all = new ArrayList<>(List.of("ShortName cartridgeTestAmmo"));
        all.addAll(List.of(lines));
        type.load(new TypeFile("cartridgeTestAmmo", EnumType.BULLET, new ContentPack("test", Path.of("build", "test-packs", "cartridge")), all));
        return type;
    }
}
