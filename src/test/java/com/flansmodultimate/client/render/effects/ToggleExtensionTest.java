package com.flansmodultimate.client.render.effects;

import com.flansmod.client.model.GunAnimations;
import com.flansmodultimate.common.types.EnumType;
import com.flansmodultimate.common.types.GunType;
import com.flansmodultimate.common.types.TypeFile;
import com.flansmodultimate.content.ContentPack;
import com.flansmodultimate.content.IContentProvider;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ToggleExtensionTest
{
    private static final IContentProvider PACK = new ContentPack("test", Path.of("build", "test-packs", "toggle-extension"));

    @Test
    void theBladeExtendsAndRetractsOverItsOwnTimes()
    {
        GunType saber = type("saber", "Toggleable True", "ToggleOnTime 4", "ToggleOffTime 2");
        GunAnimations animations = new GunAnimations();
        animations.followToggle(saber, false);
        assertEquals(0F, animations.getToggleExtension(1F));

        animations.followToggle(saber, true);
        assertEquals(0F, animations.getToggleExtension(1F));
        animations.update();
        assertEquals(0.125F, animations.getToggleExtension(0.5F));
        for (int i = 0; i < 4; i++)
            animations.update();
        assertEquals(1F, animations.getToggleExtension(0F));

        animations.followToggle(saber, false);
        animations.update();
        assertEquals(0.5F, animations.getToggleExtension(1F));
        animations.update();
        animations.update();
        assertEquals(0F, animations.getToggleExtension(0F));
    }

    @Test
    void weaponsWithoutTimesAndWeaponsJustDrawnShowTheirStateAtOnce()
    {
        GunType plain = type("plain", "Toggleable True");
        GunType saber = type("saber", "Toggleable True", "ToggleOnTime 4", "ToggleOffTime 2");
        GunAnimations animations = new GunAnimations();
        animations.followToggle(plain, true);
        assertEquals(1F, animations.getToggleExtension(0F));
        animations.followToggle(plain, false);
        assertEquals(0F, animations.getToggleExtension(0F));
        animations.followToggle(saber, true);
        assertEquals(1F, animations.getToggleExtension(0F));
    }

    private static GunType type(String name, String... lines)
    {
        GunType type = new GunType();
        type.load(new TypeFile(name, EnumType.GUN, PACK, List.of(lines)));
        return type;
    }
}
