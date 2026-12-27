package com.flansmodultimate.common.guns;

import com.flansmodultimate.common.types.BulletType;
import com.flansmodultimate.common.types.EnumType;
import com.flansmodultimate.common.types.GunType;
import com.flansmodultimate.common.types.TypeFile;
import com.flansmodultimate.content.ContentPack;
import com.flansmodultimate.content.IContentProvider;
import org.junit.jupiter.api.Test;

import net.minecraft.world.phys.Vec3;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class GlobalHitKnockbackTest
{
    private static final IContentProvider PACK = new ContentPack("test", Path.of("build", "test-packs", "hit-knockback"));
    private static final Vec3 BEFORE = new Vec3(0.1D, 0D, 0D);
    private static final Vec3 PUSHED = new Vec3(0.5D, 0.2D, 0D);

    @Test
    void zeroModifierCancelsHitKnockback()
    {
        assertVec(BEFORE, ShootingHelper.knockbackMotion(BEFORE, PUSHED, 0F));
    }

    @Test
    void modifierKeepsItsShareOfThePush()
    {
        assertVec(new Vec3(0.3D, 0.1D, 0D), ShootingHelper.knockbackMotion(BEFORE, PUSHED, 0.5F));
    }

    @Test
    void fullModifierLeavesVanillaKnockbackUntouched()
    {
        assertSame(PUSHED, ShootingHelper.knockbackMotion(BEFORE, PUSHED, 1F));
    }

    @Test
    void bulletsPushOnlyWhenTheirDefinitionSaysSo()
    {
        assertEquals(0F, bullet("Mass 9").getKnockbackModifier(false));
        assertEquals(0.5F, bullet("KnockbackModifier 0.5").getKnockbackModifier(false));
    }

    @Test
    void meleeStrikesPushInFullUnlessTheirDefinitionSaysOtherwise()
    {
        assertEquals(1F, bullet("Mass 9").getKnockbackModifier(true));
        assertEquals(0.5F, bullet("KnockbackModifier 0.5").getKnockbackModifier(true));
        assertEquals(0F, bullet("KnockbackModifier 0").getKnockbackModifier(true));
    }

    @Test
    void oneSwingPushesOnlyOnce()
    {
        assertEquals(1F, ShootingHelper.meleeKnockbackShare(1F, 0));
        assertEquals(0F, ShootingHelper.meleeKnockbackShare(1F, 10));
        assertEquals(0F, ShootingHelper.meleeKnockbackShare(1F, 1));
    }

    @Test
    void onlyShootMeleeWeaponsStrikeWithTheirProjectiles()
    {
        assertTrue(fireable("ShortName gunSword", "ShootMelee true").isMeleeStrike());
        assertFalse(fireable("ShortName rifle").isMeleeStrike());
    }

    private static FireableGun fireable(String... lines)
    {
        GunType type = new GunType();
        type.load(new TypeFile("knockbackGun", EnumType.GUN, PACK, List.of(lines)));
        return new FireableGun(type, 1F, 0F, 3F, EnumSpreadPattern.CIRCLE);
    }

    private static BulletType bullet(String... lines)
    {
        BulletType type = new BulletType();
        type.load(new TypeFile("knockbackRound", EnumType.BULLET, PACK, List.of(lines)));
        return type;
    }

    private static void assertVec(Vec3 expected, Vec3 actual)
    {
        assertEquals(expected.x, actual.x, 1E-9D);
        assertEquals(expected.y, actual.y, 1E-9D);
        assertEquals(expected.z, actual.z, 1E-9D);
    }
}
