package com.flansmodultimate.platform.item;

import com.flansmodultimate.hooks.ClientHooks;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import org.jetbrains.annotations.NotNull;

import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;

import java.util.function.Consumer;

/** Base of the mod's armour. Forge attaches client extensions to the item; NeoForge registers them in an event. */
public abstract class FlanArmorItem extends ArmorItem
{
    protected FlanArmorItem(ArmorMaterial material, Type type, Properties properties)
    {
        super(material, type, properties);
    }

    @Override
    public void initializeClient(@NotNull Consumer<IClientItemExtensions> consumer)
    {
        consumer.accept(ClientHooks.RENDER.armorItemExtensions());
    }
}
