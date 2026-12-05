package com.flansmodultimate.common;

import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** How the shots of other mods are recognised and weighed against driveable armour. */
class ForeignWeaponsTest
{
    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @Test
    void weaponPatternsMatchWholeIdsOrPrefixes()
    {
        List<String> patterns = Arrays.asList("pointblank:*", " Othermod:Rifle ", "", null);
        assertTrue(ForeignWeapons.matches(patterns, "pointblank:ak47"));
        assertTrue(ForeignWeapons.matches(patterns, "othermod:rifle"));
        assertFalse(ForeignWeapons.matches(patterns, "othermod:rifle_scope"));
        assertFalse(ForeignWeapons.matches(patterns, "minecraft:bow"));
        assertFalse(ForeignWeapons.matches(List.of(), "pointblank:ak47"));
    }

    @Test
    void unarmouredPartsTakeTheScaledDamage()
    {
        assertEquals(8F, ForeignWeapons.damageBehindArmor(8F, 0F, false, 1D, 1D));
        assertEquals(4F, ForeignWeapons.damageBehindArmor(8F, 0F, false, 1D, 0.5D));
        assertEquals(8F, ForeignWeapons.damageBehindArmor(8F, Float.NaN, false, 1D, 1D));
    }

    @Test
    void armourStopsShotsThatCannotDefeatIt()
    {
        assertEquals(0F, ForeignWeapons.damageBehindArmor(8F, 30F, false, 1D, 1D), "a rifle round stops on 30 mm");
        assertEquals(40F, ForeignWeapons.damageBehindArmor(40F, 30F, false, 1D, 1D));
        assertEquals(8F, ForeignWeapons.damageBehindArmor(8F, 30F, false, 4D, 1D), "a server may credit more penetration per damage");
    }

    @Test
    void armourBypassingDamagePenetratesTwiceAsMuch()
    {
        assertEquals(0F, ForeignWeapons.damageBehindArmor(10F, 30F, true, 1D, 1D));
        assertEquals(15F, ForeignWeapons.damageBehindArmor(15F, 30F, true, 1D, 1D));
    }

    @Test
    void uselessAmountsDealNothing()
    {
        assertEquals(0F, ForeignWeapons.damageBehindArmor(0F, 0F, false, 1D, 1D), "TACZ sends an empty half when a round ignores no armour");
        assertEquals(0F, ForeignWeapons.damageBehindArmor(-3F, 0F, false, 1D, 1D));
        assertEquals(0F, ForeignWeapons.damageBehindArmor(Float.NaN, 0F, false, 1D, 1D));
    }
}
