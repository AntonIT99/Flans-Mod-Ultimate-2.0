package com.flansmodultimate.network.server;

import com.flansmodultimate.common.inventory.PaintjobTableMenu;
import com.flansmodultimate.common.item.ArmorAttachments;
import com.flansmodultimate.network.IServerPacket;
import com.flansmodultimate.platform.network.PacketBuffer;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.NotNull;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Puts an attachment onto the armour piece in the paintjob table a player has open, or takes one off. */
@NoArgsConstructor
public class PacketArmorAttachment implements IServerPacket
{
    private int containerId;
    private boolean putOn;
    private int index;
    /** The item the player saw at the index, so that a click that comes late moves nothing else. */
    private ResourceLocation item;

    private PacketArmorAttachment(int containerId, boolean putOn, int index, Item item)
    {
        this.containerId = containerId;
        this.putOn = putOn;
        this.index = index;
        this.item = BuiltInRegistries.ITEM.getKey(item);
    }

    /** Puts on an attachment from a slot of the player's inventory. */
    public static PacketArmorAttachment putOn(int containerId, int inventorySlot, Item item)
    {
        return new PacketArmorAttachment(containerId, true, inventorySlot, item);
    }

    /** Takes off one of the {@linkplain ArmorAttachments#getItems items} the piece wears. */
    public static PacketArmorAttachment takeOff(int containerId, int index, Item item)
    {
        return new PacketArmorAttachment(containerId, false, index, item);
    }

    @Override
    public void encodeInto(PacketBuffer data)
    {
        data.writeVarInt(containerId);
        data.writeBoolean(putOn);
        data.writeVarInt(index);
        data.writeResourceLocation(item);
    }

    @Override
    public void decodeInto(PacketBuffer data)
    {
        containerId = data.readVarInt();
        putOn = data.readBoolean();
        index = data.readVarInt();
        item = data.readResourceLocation();
    }

    @Override
    public void handleServerSide(@NotNull ServerPlayer player, @NotNull ServerLevel level)
    {
        if (player.isSpectator() || !(player.containerMenu instanceof PaintjobTableMenu menu) || menu.containerId != containerId || !menu.stillValid(player))
            return;
        ItemStack armor = menu.getPaintableStack();
        if (!armor.isEmpty() && (putOn ? putOn(player, armor) : ArmorAttachments.takeOff(player, armor, index, BuiltInRegistries.ITEM.get(item))))
            menu.broadcastChanges();
    }

    private boolean putOn(ServerPlayer player, ItemStack armor)
    {
        // Only the hotbar and the backpack, not what the player wears.
        if (index < 0 || index >= Inventory.INVENTORY_SIZE)
            return false;
        ItemStack attachment = player.getInventory().getItem(index);
        return !attachment.isEmpty() && attachment.is(BuiltInRegistries.ITEM.get(item)) && ArmorAttachments.putOn(player, armor, attachment);
    }
}
