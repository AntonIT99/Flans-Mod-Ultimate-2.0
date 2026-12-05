package com.flansmodultimate.common.driveables;

import com.flansmodultimate.common.item.ShootableItem;
import com.flansmodultimate.common.types.BulletType;
import com.flansmodultimate.common.types.InfoType;

import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * Labjac {@code missileVisible}: the store an aircraft shows under its wings is the last missile or bomb it has loaded,
 * missile slots first and bomb slots after, as the fork found it; and only a round marked {@code wingVisible} is drawn.
 */
public final class WingStores
{
    private WingStores()
    {}

    /** @return the short name of the store to draw under the wings, or an empty string for none */
    public static String visibleStore(DriveableData data)
    {
        List<InfoType> loaded = new ArrayList<>();
        for (int index = 0; index < data.getNumMissileSlots(); index++)
            add(loaded, data.getMissile(index));
        for (int index = 0; index < data.getNumBombSlots(); index++)
            add(loaded, data.getBomb(index));
        return visibleStore(loaded);
    }

    /** @param loaded the rounds loaded, in the order the fork looked through them */
    public static String visibleStore(List<? extends InfoType> loaded)
    {
        if (loaded.isEmpty())
            return "";
        return loaded.get(loaded.size() - 1) instanceof BulletType bullet && bullet.isWingVisible() ? bullet.getShortName() : "";
    }

    private static void add(List<InfoType> loaded, ItemStack stack)
    {
        if (!stack.isEmpty() && stack.getItem() instanceof ShootableItem item && item.getConfigType() != null)
            loaded.add(item.getConfigType());
    }
}
