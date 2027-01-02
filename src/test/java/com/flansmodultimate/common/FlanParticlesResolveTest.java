package com.flansmodultimate.common;

import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Short particle names are a convenience for commands and content packs, so they must never
 * change the meaning of a name that already exists on its own.
 */
class FlanParticlesResolveTest
{
    @Test
    void fullNamesResolveToThemselves()
    {
        assertEquals(Optional.of(FlanParticles.FM_FLARE), FlanParticles.resolve("flansmod.flare"));
        assertEquals(Optional.of(FlanParticles.SMOKE), FlanParticles.resolve("smoke"));
    }

    @Test
    void shortNamesResolveToThisModsParticle()
    {
        assertEquals(Optional.of(FlanParticles.FM_FLARE), FlanParticles.resolve("flare"));
        assertEquals(Optional.of(FlanParticles.FM_MUZZLE_FLASH), FlanParticles.resolve("muzzleflash"));
    }

    @Test
    void existingNamesWinOverShortForms()
    {
        // "flame" is the vanilla particle; the mod's own one is "flansmod.fmflame"
        assertEquals(Optional.of(FlanParticles.FLAME), FlanParticles.resolve("flame"));
        assertEquals(Optional.of(FlanParticles.FM_FLAME), FlanParticles.resolve("fmflame"));
    }

    @Test
    void namesAreCaseAndSpaceInsensitive()
    {
        assertEquals(Optional.of(FlanParticles.FM_FLARE), FlanParticles.resolve("  FlansMod.Flare "));
    }

    @Test
    void blockAndItemVariantsKeepTheirResourceId()
    {
        assertEquals(Optional.of("blockcrack_minecraft:stone"), FlanParticles.resolve("blockcrack_minecraft:stone"));
        assertEquals(Optional.of(FlanParticles.BLOCK_CRACK), FlanParticles.resolve("blockcrack"));
    }

    @Test
    void someParticlesTakeAColour()
    {
        assertEquals(Optional.of("flansmod.glint_3060ff"), FlanParticles.resolve("Glint_3060FF"));
        assertEquals(Optional.of("flansmod.mist_8c1414"), FlanParticles.resolve("flansmod.mist_8c1414"));
        assertEquals(0x3060FF, FlanParticles.colour("flansmod.glint_3060ff").orElseThrow());
        assertEquals(FlanParticles.FM_GLINT, FlanParticles.withoutColour("flansmod.glint_3060ff"));
        assertTrue(FlanParticles.colour(FlanParticles.FM_GLINT).isEmpty());
        assertEquals("blockcrack_facade", FlanParticles.withoutColour("blockcrack_facade"));

        assertTrue(FlanParticles.resolve("glint_3060f").isEmpty());
        assertTrue(FlanParticles.resolve("glint_3060fg").isEmpty());
        assertTrue(FlanParticles.resolve("flare_3060ff").isEmpty());
        assertTrue(FlanParticles.resolve("_3060ff").isEmpty());
    }

    @Test
    void namesOfLabjacPacksWorkWithoutPrefix()
    {
        assertEquals(Optional.of(FlanParticles.FM_POWDER_SMOKE), FlanParticles.resolve("smallSmoke"));
        assertEquals(Optional.of(FlanParticles.FM_FLAME), FlanParticles.resolve("protoFlame"));
        assertEquals(Optional.of(FlanParticles.FM_NUKE), FlanParticles.resolve("nuclear"));
        assertEquals(Optional.of(FlanParticles.FM_TANK_DEATH), FlanParticles.resolve("tankkuDeath"));
        assertEquals(Optional.of(FlanParticles.FM_SHIP_DEATH), FlanParticles.resolve("shippuDeath"));
        assertEquals(Optional.of(FlanParticles.FM_LOCKED), FlanParticles.resolve("lockederino"));
    }

    @Test
    void unknownNamesResolveToNothing()
    {
        assertTrue(FlanParticles.resolve("not_a_particle").isEmpty());
        assertTrue(FlanParticles.resolve("flansmod.not_a_particle").isEmpty());
        assertTrue(FlanParticles.resolve("blockcrack_").isEmpty());
        assertTrue(FlanParticles.resolve("").isEmpty());
        assertTrue(FlanParticles.resolve(null).isEmpty());
    }

    @Test
    void everyLabjacNameResolvesWithoutChangingVanillaNames()
    {
        for (String name : new String[]{"overkill", "blood", "tankDeath", "shipDeath", "FMNuke", "smokeShell", "smokeShellMustard", "smokeShellChlorine", "WaterSmoke", "WaterSmokeMini", "shipSmoke",
            "gunSmoke", "locked", "flasher", "NuFlash", "NuMuzzle", "NuSpark", "TurretTest"})
        {
            String expected = "flansmod." + name.toLowerCase(java.util.Locale.ROOT);
            assertEquals(Optional.of(expected), FlanParticles.resolve("flansmod." + name));
            assertEquals(Optional.of(expected), FlanParticles.resolve(name));
        }
        assertEquals(Optional.of(FlanParticles.FM_CASING), FlanParticles.resolve("casing"));
        assertEquals(Optional.of(FlanParticles.FM_CASING), FlanParticles.resolve("flansmod.casing"));
        assertEquals(Optional.of(FlanParticles.FM_GROUND_BLOOD), FlanParticles.resolve("flansmodultimate:ground_blood"));
        assertEquals(Optional.of(FlanParticles.FLAME), FlanParticles.resolve("flame"));
    }

}
