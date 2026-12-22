package com.wolffsmod.npcs.model;

import noppes.npcs.entity.data.DataDisplay;
import org.jetbrains.annotations.Nullable;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The textures drawn over an NPC's skin, in the order they are drawn, besides the one overlay Custom NPCs has. Kept with the
 * NPC's display data, so that it is saved, copied with clones and sent to clients with the rest of it.
 */
public final class SkinOverlays
{
    public static final int MAX_LAYERS = 8;
    private static final String TAG = "WolffsModOverlays";

    private final List<SkinOverlay> layers = new ArrayList<>();

    /** Added to Custom NPCs' display data. */
    public interface Holder
    {
        SkinOverlays wolffsmodnpcsOverlays();
    }

    public static SkinOverlays of(DataDisplay display)
    {
        return ((Holder) display).wolffsmodnpcsOverlays();
    }

    public List<SkinOverlay> layers()
    {
        return Collections.unmodifiableList(layers);
    }

    /** @return the new layer, or null when the NPC has as many as it may */
    @Nullable
    public SkinOverlay add()
    {
        if (layers.size() >= MAX_LAYERS)
            return null;
        SkinOverlay layer = new SkinOverlay();
        layers.add(layer);
        return layer;
    }

    public void remove(int index)
    {
        if (index >= 0 && index < layers.size())
            layers.remove(index);
    }

    public void save(CompoundTag display)
    {
        display.remove(TAG);
        if (layers.isEmpty())
            return;
        ListTag list = new ListTag();
        layers.forEach(layer -> list.add(layer.save()));
        display.put(TAG, list);
    }

    public void load(CompoundTag display)
    {
        layers.clear();
        ListTag list = display.getList(TAG, Tag.TAG_COMPOUND);
        for (int index = 0; index < list.size() && index < MAX_LAYERS; index++)
            layers.add(SkinOverlay.load(list.getCompound(index)));
    }
}
