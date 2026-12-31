package com.flansmodultimate.client.render.item;

import com.flansmodultimate.FlansMod;
import com.flansmodultimate.common.guns.parts.WeaponParts;
import com.flansmodultimate.common.item.AttachmentItem;
import com.flansmodultimate.common.item.DriveableItem;
import com.flansmodultimate.common.item.GrenadeItem;
import com.flansmodultimate.common.item.GunItem;
import com.flansmodultimate.common.item.ICustomRendereredItem;
import com.flansmodultimate.common.item.MechaAddonItem;
import com.flansmodultimate.common.item.MechaItem;
import com.flansmodultimate.common.item.PlaneItem;
import com.flansmodultimate.common.item.PropItem;
import com.flansmodultimate.common.item.ReplacedGunItem;
import com.flansmodultimate.common.item.VehicleAttachments;
import com.flansmodultimate.common.item.VehicleItem;
import com.flansmodultimate.common.types.EnumType;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.world.item.Item;

import java.util.EnumSet;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class CustomItemRenderers
{
    public static final ThreadLocal<Boolean> SKIP_BEWLR = ThreadLocal.withInitial(() -> false);
    private static final Map<Class<?>, ICustomItemRenderer> RENDERERS = new ConcurrentHashMap<>();

    public static void registerAll()
    {
        register(GunItem.class, GunItemRenderer::renderItem);
        register(ReplacedGunItem.class, GunItemRenderer::renderItem);
        register(GrenadeItem.class, GrenadeItemRenderer::renderItem);
        register(AttachmentItem.class, AttachmentItemRenderer::renderItem);
        register(PlaneItem.class, DriveableItemRenderer::renderItem);
        register(VehicleItem.class, DriveableItemRenderer::renderItem);
        register(MechaItem.class, DriveableItemRenderer::renderItem);
        register(MechaAddonItem.class, MechaAddonItemRenderer::renderItem);
        register(PropItem.class, PropItemRenderer::renderItem);
        registerPresetIcons();
        registerBareIcons();
    }

    /** Lets a weapon that is put together from parts show the icon of its preset. */
    private static void registerPresetIcons()
    {
        for (Supplier<? extends Item> item : FlansMod.getItems(EnumType.GUN))
        {
            if (item.get() instanceof GunItem gun && gun.getConfigType().getWeaponParts().isModular())
                ItemProperties.register(gun, WeaponParts.PRESET_PROPERTY, (stack, level, entity, seed) -> gun.getConfigType().getWeaponParts().getIconPreset(stack));
        }
    }

    /** Lets a vehicle that usually carries attachments show an icon without them. */
    private static void registerBareIcons()
    {
        for (Supplier<? extends Item> item : FlansMod.getItems(EnumSet.of(EnumType.VEHICLE, EnumType.PLANE, EnumType.MECHA)))
        {
            if (item.get() instanceof DriveableItem<?, ?> driveable && driveable.getConfigType().hasAttachmentPoints())
                ItemProperties.register(driveable, VehicleAttachments.BARE_PROPERTY,
                    (stack, level, entity, seed) -> VehicleAttachments.getAttached(driveable.getConfigType(), stack).isEmpty() ? 1F : 0F);
        }
    }

    public static void register(Class<? extends ICustomRendereredItem<?>> itemClass, ICustomItemRenderer renderer)
    {
        RENDERERS.put(itemClass, renderer);
    }

    public static ICustomItemRenderer get(Item item)
    {
        return RENDERERS.get(item.getClass());
    }
}
