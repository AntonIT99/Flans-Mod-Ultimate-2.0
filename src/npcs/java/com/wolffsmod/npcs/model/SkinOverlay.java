package com.wolffsmod.npcs.model;

import lombok.Getter;
import lombok.Setter;
import org.jetbrains.annotations.Nullable;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;

import java.util.Arrays;

/**
 * One texture drawn over an NPC's skin, such as a faction insignia, a rank or camouflage on a skin that soldiers share. It is
 * drawn on the NPC's model, tinted, see-through or glowing, and can be enlarged, moved and scrolled across the model.
 */
@Getter
public final class SkinOverlay
{
    public static final int MIN_SIZE = 50;
    public static final int MAX_SIZE = 200;
    /** Farthest offset, in sixteenths of a block. */
    public static final int MAX_OFFSET = 32;
    /** Fastest scrolling, in hundredths of the texture a second. */
    public static final int MAX_SCROLL = 1000;
    public static final int MIN_TEXTURE_SCALE = 10;
    public static final int MAX_TEXTURE_SCALE = 1000;
    private static final String TEXTURE_TAG = "Texture";
    private static final String GLOWING_TAG = "Glowing";
    private static final String COLOR_TAG = "Color";
    private static final String OPACITY_TAG = "Opacity";
    private static final String SIZE_TAG = "Size";
    private static final String OFFSET_TAG = "Offset";
    private static final String SCROLL_TAG = "Scroll";
    private static final String TEXTURE_SCALE_TAG = "TextureScale";

    @Setter
    private String texture = "";
    /** Drawn at full brightness and added to what is below it, as glowing eyes are; otherwise blended by its opacity. */
    @Setter
    private boolean glowing = true;
    /** Tint as RGB. */
    private int color = 0xFFFFFF;
    /** Opacity in percent. */
    private int opacity = 100;
    /** Size in percent of the model. */
    private int size = 100;
    private int offsetX;
    private int offsetY;
    private int offsetZ;
    private int scrollX;
    private int scrollY;
    /** How large the texture is on the model, in percent; at 50 it repeats twice. */
    private int textureScaleX = 100;
    private int textureScaleY = 100;

    public void setColor(int color)
    {
        this.color = color & 0xFFFFFF;
    }

    public void setOpacity(int opacity)
    {
        this.opacity = clamp(opacity, 0, 100);
    }

    public void setSize(int size)
    {
        this.size = clamp(size, MIN_SIZE, MAX_SIZE);
    }

    public void setOffset(int x, int y, int z)
    {
        offsetX = clamp(x, -MAX_OFFSET, MAX_OFFSET);
        offsetY = clamp(y, -MAX_OFFSET, MAX_OFFSET);
        offsetZ = clamp(z, -MAX_OFFSET, MAX_OFFSET);
    }

    public void setScroll(int x, int y)
    {
        scrollX = clamp(x, -MAX_SCROLL, MAX_SCROLL);
        scrollY = clamp(y, -MAX_SCROLL, MAX_SCROLL);
    }

    public void setTextureScale(int x, int y)
    {
        textureScaleX = clamp(x, MIN_TEXTURE_SCALE, MAX_TEXTURE_SCALE);
        textureScaleY = clamp(y, MIN_TEXTURE_SCALE, MAX_TEXTURE_SCALE);
    }

    /** @return the texture to draw, or null while none or no valid one is set */
    @Nullable
    public ResourceLocation textureLocation()
    {
        return texture.isBlank() ? null : ResourceLocation.tryParse(texture.trim());
    }

    /** @return the texture coordinate offset along one axis after the given time, wrapped into one texture */
    public static float scrolled(int speed, float seconds)
    {
        float offset = speed / 100F * seconds;
        return offset - (float) Math.floor(offset);
    }

    public CompoundTag save()
    {
        CompoundTag tag = new CompoundTag();
        tag.putString(TEXTURE_TAG, texture);
        tag.putBoolean(GLOWING_TAG, glowing);
        tag.putInt(COLOR_TAG, color);
        tag.putInt(OPACITY_TAG, opacity);
        tag.putInt(SIZE_TAG, size);
        tag.putIntArray(OFFSET_TAG, new int[] {offsetX, offsetY, offsetZ});
        tag.putIntArray(SCROLL_TAG, new int[] {scrollX, scrollY});
        tag.putIntArray(TEXTURE_SCALE_TAG, new int[] {textureScaleX, textureScaleY});
        return tag;
    }

    public static SkinOverlay load(CompoundTag tag)
    {
        SkinOverlay overlay = new SkinOverlay();
        overlay.setTexture(tag.getString(TEXTURE_TAG));
        overlay.setGlowing(!tag.contains(GLOWING_TAG) || tag.getBoolean(GLOWING_TAG));
        overlay.setColor(tag.contains(COLOR_TAG) ? tag.getInt(COLOR_TAG) : 0xFFFFFF);
        overlay.setOpacity(tag.contains(OPACITY_TAG) ? tag.getInt(OPACITY_TAG) : 100);
        overlay.setSize(tag.contains(SIZE_TAG) ? tag.getInt(SIZE_TAG) : 100);
        int[] offset = padded(tag.getIntArray(OFFSET_TAG), 0);
        overlay.setOffset(offset[0], offset[1], offset[2]);
        int[] scroll = padded(tag.getIntArray(SCROLL_TAG), 0);
        overlay.setScroll(scroll[0], scroll[1]);
        int[] scale = padded(tag.getIntArray(TEXTURE_SCALE_TAG), 100);
        overlay.setTextureScale(scale[0], scale[1]);
        return overlay;
    }

    private static int clamp(int value, int min, int max)
    {
        return Math.max(min, Math.min(max, value));
    }

    /** @return the saved values padded to three with the fallback */
    private static int[] padded(int[] saved, int fallback)
    {
        int[] values = new int[3];
        Arrays.fill(values, fallback);
        System.arraycopy(saved, 0, values, 0, Math.min(saved.length, values.length));
        return values;
    }
}
