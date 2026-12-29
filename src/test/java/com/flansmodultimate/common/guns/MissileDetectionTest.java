package com.flansmodultimate.common.guns;

import com.flansmodultimate.common.driveables.EnumWeaponType;
import com.flansmodultimate.common.types.BulletType;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MissileDetectionTest
{
    @Test
    void ordinaryRoundsAndUnguidedRocketsAreNoMissiles()
    {
        BulletType type = mock(BulletType.class);
        when(type.getWeaponType()).thenReturn(EnumWeaponType.GUN);
        assertFalse(ExternalProjectileSupport.isMissile(type));
    }

    @Test
    void theWeaponTypeASeekerOrGuidanceMakesAMissile()
    {
        BulletType declared = mock(BulletType.class);
        when(declared.getWeaponType()).thenReturn(EnumWeaponType.MISSILE);
        assertTrue(ExternalProjectileSupport.isMissile(declared));
        BulletType seeker = mock(BulletType.class);
        when(seeker.getWeaponType()).thenReturn(EnumWeaponType.GUN);
        when(seeker.isLockOnToPlanes()).thenReturn(true);
        assertTrue(ExternalProjectileSupport.isMissile(seeker));
        BulletType guided = mock(BulletType.class);
        when(guided.isEnableSACLOS()).thenReturn(true);
        assertTrue(ExternalProjectileSupport.isMissile(guided));
    }
}
