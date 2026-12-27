package com.flansmodultimate.network.server;

import com.flansmodultimate.common.cartridge.CartridgeBench;
import com.flansmodultimate.common.inventory.AmmoBenchMenu;
import com.flansmodultimate.common.item.BulletItem;
import com.flansmodultimate.common.item.CartridgeItem;
import com.flansmodultimate.network.IServerPacket;
import com.flansmodultimate.platform.network.PacketBuffer;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.NotNull;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** A player's order at the ammo bench they have open. */
@NoArgsConstructor
public class PacketAmmoBench implements IServerPacket
{
    private static final int MAKE = 0;
    private static final int UNLOAD = 1;
    private static final int FILL = 2;

    private int containerId;
    private int action;
    private ResourceLocation item;
    private boolean all;

    private PacketAmmoBench(int containerId, int action, Item item, boolean all)
    {
        this.containerId = containerId;
        this.action = action;
        this.item = BuiltInRegistries.ITEM.getKey(item);
        this.all = all;
    }

    /** Fills a magazine from cartridges, or makes cartridges from materials, depending on the item. */
    public static PacketAmmoBench make(int containerId, Item item, boolean all)
    {
        return new PacketAmmoBench(containerId, MAKE, item, all);
    }

    public static PacketAmmoBench unload(int containerId, boolean all)
    {
        return new PacketAmmoBench(containerId, UNLOAD, Items.AIR, all);
    }

    public static PacketAmmoBench fill(int containerId)
    {
        return new PacketAmmoBench(containerId, FILL, Items.AIR, false);
    }

    @Override
    public void encodeInto(PacketBuffer data)
    {
        data.writeVarInt(containerId);
        data.writeVarInt(action);
        data.writeResourceLocation(item);
        data.writeBoolean(all);
    }

    @Override
    public void decodeInto(PacketBuffer data)
    {
        containerId = data.readVarInt();
        action = data.readVarInt();
        item = data.readResourceLocation();
        all = data.readBoolean();
    }

    @Override
    public void handleServerSide(@NotNull ServerPlayer player, @NotNull ServerLevel level)
    {
        if (player.isSpectator() || !(player.containerMenu instanceof AmmoBenchMenu menu) || menu.containerId != containerId || !menu.stillValid(player))
            return;
        if (perform(player, menu.getWorkStack()))
            menu.broadcastChanges();
    }

    private boolean perform(ServerPlayer player, ItemStack work)
    {
        return switch (action)
        {
            case MAKE -> make(player, work);
            case UNLOAD -> CartridgeBench.unload(player, work, all);
            case FILL -> CartridgeBench.fill(player, work);
            default -> false;
        };
    }

    private boolean make(ServerPlayer player, ItemStack work)
    {
        Item made = BuiltInRegistries.ITEM.get(item);
        if (made instanceof CartridgeItem cartridge)
            return CartridgeBench.craft(player, cartridge.getCartridge(), all);
        return made instanceof BulletItem ammo && CartridgeBench.load(player, work, ammo.getConfigType(), all);
    }
}
