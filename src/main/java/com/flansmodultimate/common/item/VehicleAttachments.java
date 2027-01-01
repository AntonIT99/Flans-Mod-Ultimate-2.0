package com.flansmodultimate.common.item;

import com.flansmodultimate.FlansMod;
import com.flansmodultimate.common.driveables.DriveableData;
import com.flansmodultimate.common.eras.EraEnforcement;
import com.flansmodultimate.common.item.tooltip.TooltipKeys;
import com.flansmodultimate.common.types.DriveableType;
import com.flansmodultimate.common.types.InfoType;
import com.flansmodultimate.common.types.VehicleAttachmentType;
import com.flansmodultimate.platform.item.ItemStackData;
import com.flansmodultimate.util.ModUtils;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.SlotAccess;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * What a vehicle carries on its attachment points. The whole items are kept in the data of the vehicle, in the order they went on.
 * A vehicle without such data carries the default attachments of its definition; data that is there, even an empty list, is all it
 * carries. {@link DriveableData} holds the list for items and placed vehicles alike.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class VehicleAttachments
{
    /** Item model property that is 1 for a vehicle with attachment points that carries nothing on them. */
    public static final ResourceLocation BARE_PROPERTY = ResourceLocation.fromNamespaceAndPath(FlansMod.FLANSMOD_ID, "bare");

    private static final String NBT_ATTACHMENTS = "FlansVehicleAttachments";

    /** @return the attachments a vehicle item carries, in the order they went on; those whose content pack is gone are left out */
    public static List<VehicleAttachmentType> getAttached(DriveableType type, ItemStack vehicle)
    {
        if (!type.hasAttachmentPoints())
            return List.of();
        CompoundTag data = ItemStackData.view(vehicle);
        ListTag saved = read(data);
        return saved == null ? type.getDefaultAttachments(data.getInt(IPaintableItem.NBT_PAINTJOB_ID)) : typesOf(saved);
    }

    /** @return the saved list, or null when the definition tells what the vehicle carries */
    @Nullable
    public static ListTag read(CompoundTag data)
    {
        return data.contains(NBT_ATTACHMENTS, Tag.TAG_LIST) ? data.getList(NBT_ATTACHMENTS, Tag.TAG_COMPOUND).copy() : null;
    }

    public static void write(CompoundTag data, @Nullable ListTag attachments)
    {
        if (attachments == null)
            data.remove(NBT_ATTACHMENTS);
        else
            data.put(NBT_ATTACHMENTS, attachments.copy());
    }

    /** Leaves a new vehicle item without its default attachments. */
    public static ItemStack strip(ItemStack vehicle)
    {
        ItemStackData.update(vehicle, data -> write(data, new ListTag()));
        return vehicle;
    }

    /** @return the known attachments among saved items */
    public static List<VehicleAttachmentType> typesOf(ListTag saved)
    {
        List<VehicleAttachmentType> types = new ArrayList<>(saved.size());
        for (int i = 0; i < saved.size(); i++)
        {
            VehicleAttachmentType type = typeOf(saved.getCompound(i));
            if (type != null)
                types.add(type);
        }
        return types;
    }

    @Nullable
    public static VehicleAttachmentType typeOf(CompoundTag savedStack)
    {
        ResourceLocation id = ResourceLocation.tryParse(savedStack.getString("id"));
        return id != null && InfoType.getInfoType(id.getPath()) instanceof VehicleAttachmentType type ? type : null;
    }

    /** @return whether a player may put the held item onto a vehicle, and it fits there */
    public static boolean fits(Player player, DriveableData vehicle, ItemStack held)
    {
        return held.getItem() instanceof VehicleAttachmentItem attachment && vehicle.hasRoomFor(attachment.getConfigType()) && !EraEnforcement.refuses(player, attachment.getConfigType());
    }

    /**
     * Puts one held attachment onto a placed vehicle. Runs on both sides.
     *
     * @return whether it fits, so that the click is used up
     */
    public static boolean mount(Player player, DriveableData vehicle, ItemStack held)
    {
        if (!fits(player, vehicle, held))
            return false;
        if (!player.level().isClientSide)
        {
            vehicle.attach(player.getAbilities().instabuild ? held.copyWithCount(1) : held.split(1));
            player.level().playSound(null, player.blockPosition(), SoundEvents.ANVIL_PLACE, player.getSoundSource(), 0.4F, 1.3F);
        }
        return true;
    }

    /**
     * A click on a vehicle item in an inventory: a carried attachment goes to its free point, and a right click with nothing carried
     * takes the last one off again. Runs on both sides, as every inventory click does.
     *
     * @return whether the click is used up, so that it does not swap or pick up the vehicle
     */
    static boolean click(ItemStack stack, DriveableType type, ItemStack carried, Slot slot, ClickAction action, Player player, SlotAccess carriedAccess)
    {
        if (!type.hasAttachmentPoints() || !slot.allowModification(player) || carried.isEmpty() && action != ClickAction.SECONDARY)
            return false;
        if (!carried.isEmpty() && !(carried.getItem() instanceof VehicleAttachmentItem))
            return false;
        DriveableData vehicle = DriveableData.fromStack(type, stack, player.level().registryAccess());
        if (carried.isEmpty())
        {
            ItemStack attachment = vehicle.detachLast();
            if (attachment.isEmpty())
                return false;
            carriedAccess.set(attachment);
            List<ItemStack> rounds = vehicle.takeIdleRounds();
            if (!player.level().isClientSide)
                rounds.forEach(player.getInventory()::placeItemBackInInventory);
            player.playSound(SoundEvents.BUNDLE_REMOVE_ONE, 0.8F, 0.8F);
        }
        else
        {
            if (!fits(player, vehicle, carried))
                return false;
            vehicle.attach(carried.split(1));
            player.playSound(SoundEvents.BUNDLE_INSERT, 0.8F, 0.8F);
        }
        vehicle.copyToStack(stack);
        return true;
    }

    /** Names what the vehicle carries, and tells how to take it off or that there is room for more. */
    static void appendHoverText(DriveableData vehicle, List<Component> tooltip)
    {
        if (!vehicle.getDriveableType().hasAttachmentPoints())
            return;
        List<VehicleAttachmentType> attached = vehicle.getMountedAttachments().types();
        for (VehicleAttachmentType attachment : attached)
            tooltip.add(Component.translatable(TooltipKeys.VEHICLE_ATTACHMENT_ATTACHED, ModUtils.getDisplayName(attachment)).withStyle(ChatFormatting.GRAY));
        String hint = TooltipKeys.VEHICLE_ATTACHMENT_ROOM;
        if (!attached.isEmpty())
            hint = vehicle.isLastAttachmentWhole() ? TooltipKeys.VEHICLE_ATTACHMENT_DETACH : TooltipKeys.VEHICLE_ATTACHMENT_REPAIR;
        tooltip.add(Component.translatable(hint).withStyle(ChatFormatting.DARK_GRAY));
    }
}
