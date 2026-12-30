package com.flansmodultimate.common.types;

import com.flansmodultimate.common.guns.ImpactSparks;
import com.flansmodultimate.content.ContentPack;
import com.flansmodultimate.content.IContentProvider;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class GunTypeBladeEffectsTest
{
    private static final IContentProvider PACK = new ContentPack("test", Path.of("build", "test-packs", "blade-effects"));

    @Test
    void weaponsHaveNoBladeEffectsUnlessAsked()
    {
        assertEquals(BladeEffects.NONE, effects());
        assertFalse(BladeEffects.NONE.glow().visible());
        assertFalse(BladeEffects.NONE.lightning().visible());
        assertFalse(BladeEffects.NONE.trail().visible());
        assertFalse(BladeEffects.NONE.visible());
        assertFalse(BladeEffects.NONE.sparks().visible());
        assertFalse(effects("BladeGlowColor 0 0 1").glow().visible());
    }

    @Test
    void everyEffectIsReadFromTheDefinition()
    {
        BladeEffects effects = effects("ToggleOnTime 5", "ToggleOffTime 7", "BladeGlowColor 0.1 0.3 1", "BladeGlowSize 3", "BladeFlicker 0.2", "BladeLightning 4", "BladeLightningColor 0.6 0.2 1", "BladeLightningSize 1.3", "BladeTrailColor 0.5 0.6 0.7", "BladeTrailTime 4",
            "MeleeSparks 8", "MeleeSparkColor 1 0.9 0.5", "MeleeSparkSize 1.2", "HeldLight 11", "BladeWidth 0.5");
        assertEquals(new BladeEffects(5, 7, new BladeEffects.Glow(0.1F, 0.3F, 1F, 3F, 0.2F), new BladeEffects.Lightning(0.6F, 0.2F, 1F, 4, 1.3F),
            new BladeEffects.Trail(0.5F, 0.6F, 0.7F, 4F), new ImpactSparks(8, 1F, 0.9F, 0.5F, 1.2F), 11, BladeEffects.Tint.NONE, 0.5F), effects);
    }

    @Test
    void theTrailTakesTheColourOfTheGlow()
    {
        assertEquals(new BladeEffects.Trail(0F, 1F, 0F, 3F), effects("BladeGlowColor 0 1 0", "BladeTrailTime 3").trail());
        assertEquals(new BladeEffects.Trail(0F, 1F, 0F, 3F), effects("BladeGlowColor 0 1 0", "BladeTrailColor green", "BladeTrailTime 3").trail());
    }

    @Test
    void theLightningTakesTheColourOfTheGlowAndNeedsNoGlow()
    {
        BladeEffects effects = effects("BladeGlowColor 0.6 0.2 1", "BladeLightning 3");
        assertEquals(new BladeEffects.Lightning(0.6F, 0.2F, 1F, 3, BladeEffects.Lightning.NONE.size()), effects.lightning());
        assertFalse(effects.glow().visible());
        assertTrue(effects.lightning().visible());
        assertTrue(effects.visible());
    }

    @Test
    void valuesOutOfRangeAreLimited()
    {
        BladeEffects effects = effects("ToggleOnTime -5", "ToggleOffTime 9999", "BladeGlowColor 2 -1 0.5", "BladeGlowSize NaN", "BladeFlicker 3", "BladeLightning 500", "BladeLightningSize -2", "BladeTrailTime -1", "HeldLight 99", "BladeWidth 50");
        assertEquals(new BladeEffects(0, 200, new BladeEffects.Glow(1F, 0F, 0.5F, 0F, 1F), new BladeEffects.Lightning(1F, 0F, 0.5F, 12, 0F),
            new BladeEffects.Trail(1F, 0F, 0.5F, 0F), ImpactSparks.DEFAULT, 15, BladeEffects.Tint.NONE, 4F), effects);
    }

    @Test
    void bothBladesCanBePlacedInTheDefinition()
    {
        GunAnimationConfig config = animations("animBladeBase 0 0.25 0", "animBladeTip 0 1.25 0", "animSecondBladeBase 0 -0.25 0", "animSecondBladeTip 0 -1.25 0");
        assertEquals(1.25F, config.getBladeTip().y);
        assertEquals(-0.25F, config.getSecondBladeBase().y);
        assertEquals(-1.25F, config.getSecondBladeTip().y);

        GunAnimationConfig single = animations("animBladeBase 0 0.25 0", "animBladeTip 0 1.25 0");
        assertNull(single.getSecondBladeBase());
        assertNull(single.getSecondBladeTip());
    }

    private static BladeEffects effects(String... lines)
    {
        GunType type = new GunType();
        type.read(new TypeFile("testBlade", EnumType.GUN, PACK, List.of(lines)));
        return type.getBladeEffects();
    }

    private static GunAnimationConfig animations(String... lines)
    {
        GunAnimationConfig config = new GunAnimationConfig();
        config.read(new TypeFile("testBlade", EnumType.GUN, PACK, List.of(lines)));
        return config;
    }
}
