package com.wolffsmod.npcs.model;

import org.junit.jupiter.api.Test;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;

import static org.junit.jupiter.api.Assertions.*;

class SkinOverlaysTest
{
    @Test
    void layersSaveAndLoadWithTheDisplayData()
    {
        SkinOverlays overlays = new SkinOverlays();
        SkinOverlay insignia = overlays.add();
        assertNotNull(insignia);
        insignia.setTexture("customnpcs:textures/overlays/goggles.png");
        insignia.setGlowing(false);
        insignia.setColor(0x12AB34);
        insignia.setOpacity(40);
        insignia.setSize(110);
        insignia.setOffset(-2, 3, 4);
        insignia.setScroll(-50, 25);
        insignia.setTextureScale(50, 200);
        overlays.add();
        CompoundTag display = new CompoundTag();
        overlays.save(display);

        SkinOverlays loaded = new SkinOverlays();
        loaded.load(display);
        assertEquals(2, loaded.layers().size());
        SkinOverlay first = loaded.layers().get(0);
        assertEquals("customnpcs:textures/overlays/goggles.png", first.getTexture());
        assertFalse(first.isGlowing());
        assertEquals(0x12AB34, first.getColor());
        assertEquals(40, first.getOpacity());
        assertEquals(110, first.getSize());
        assertArrayEquals(new int[] {-2, 3, 4}, new int[] {first.getOffsetX(), first.getOffsetY(), first.getOffsetZ()});
        assertArrayEquals(new int[] {-50, 25}, new int[] {first.getScrollX(), first.getScrollY()});
        assertArrayEquals(new int[] {50, 200}, new int[] {first.getTextureScaleX(), first.getTextureScaleY()});
        assertTrue(loaded.layers().get(1).isGlowing(), "a new layer glows, as Custom NPCs' own overlay does by default");
    }

    @Test
    void noLayersLeaveTheDisplayDataAsItWas()
    {
        CompoundTag display = new CompoundTag();
        new SkinOverlays().save(display);
        assertTrue(display.isEmpty());
        SkinOverlays loaded = new SkinOverlays();
        loaded.load(display);
        assertTrue(loaded.layers().isEmpty());
    }

    @Test
    void anNpcHasAtMostEightLayers()
    {
        SkinOverlays overlays = new SkinOverlays();
        for (int i = 0; i < SkinOverlays.MAX_LAYERS; i++)
            assertNotNull(overlays.add());
        assertNull(overlays.add());
        overlays.remove(0);
        assertEquals(SkinOverlays.MAX_LAYERS - 1, overlays.layers().size());
    }

    @Test
    void valuesStayInRange()
    {
        SkinOverlay layer = new SkinOverlay();
        layer.setOpacity(150);
        layer.setSize(10);
        layer.setOffset(99, -99, 0);
        layer.setColor(0xFF123456);
        assertEquals(100, layer.getOpacity());
        assertEquals(SkinOverlay.MIN_SIZE, layer.getSize());
        assertEquals(SkinOverlay.MAX_OFFSET, layer.getOffsetX());
        assertEquals(-SkinOverlay.MAX_OFFSET, layer.getOffsetY());
        assertEquals(0x123456, layer.getColor());
    }

    @Test
    void aTextureNeedsAValidLocation()
    {
        SkinOverlay layer = new SkinOverlay();
        assertNull(layer.textureLocation());
        layer.setTexture("Not A Location!");
        assertNull(layer.textureLocation());
        layer.setTexture(" customnpcs:textures/overlays/goggles.png ");
        assertEquals(ResourceLocation.tryParse("customnpcs:textures/overlays/goggles.png"), layer.textureLocation());
    }

    @Test
    void scrollingWrapsWithinOneTexture()
    {
        assertEquals(0F, SkinOverlay.scrolled(0, 12.3F));
        assertEquals(0.5F, SkinOverlay.scrolled(50, 1F), 1e-6F);
        assertEquals(0.5F, SkinOverlay.scrolled(50, 3F), 1e-6F);
        assertEquals(0.75F, SkinOverlay.scrolled(-25, 1F), 1e-6F);
    }
}
