package com.flansmodultimate.client.particle;

import com.flansmodultimate.common.cartridge.EnumCartridge;
import com.flansmodultimate.common.types.BulletType;
import com.flansmodultimate.common.types.GunType;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CaseLengthTest
{
    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @Test
    void cartridgesKnowTheirCaseLength()
    {
        assertEquals(0.057F, EnumCartridge.C_7_92X57.getCaseLength());
        assertEquals(0.05F, EnumCartridge.C_8X50R_LEBEL.getCaseLength());
        for (EnumCartridge cartridge : EnumCartridge.values())
            assertTrue(cartridge.getCaseLength() >= 0.017F && cartridge.getCaseLength() <= 0.114F, cartridge.getKey());
    }

    @Test
    void aWeaponEjectsTheCaseOfItsCartridge()
    {
        BulletType unnamed = mock(BulletType.class);
        BulletType pistol = mock(BulletType.class);
        when(pistol.getCartridge()).thenReturn(EnumCartridge.C_9X19);
        GunType gun = mock(GunType.class);

        when(gun.getAmmoTypes()).thenReturn(List.of(unnamed, pistol));
        assertEquals(0.019F, WeaponShotEffects.caseLength(gun, false));
        assertEquals(WeaponShotEffects.CANNON_CASE_LENGTH, WeaponShotEffects.caseLength(gun, true));

        when(gun.getAmmoTypes()).thenReturn(List.of(unnamed));
        assertEquals(WeaponShotEffects.DEFAULT_CASE_LENGTH, WeaponShotEffects.caseLength(gun, false));
        assertEquals(WeaponShotEffects.DEFAULT_CASE_LENGTH, WeaponShotEffects.caseLength(null, false));
    }
}
