package com.flansmodultimate.network.server;

import com.flansmodultimate.common.inventory.PaintjobTableMenu;
import com.flansmodultimate.common.item.ArmorAttachments;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import com.flansmodultimate.platform.network.PacketBuffer;
import com.flansmodultimate.platform.network.TestPacketBuffers;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** What the server checks before it changes an armour piece in a paintjob table. */
class PacketArmorAttachmentTest
{
    private final ItemStack armor = new ItemStack(Items.IRON_CHESTPLATE);
    private final ItemStack dye = new ItemStack(Items.RED_DYE);
    private MockedStatic<ArmorAttachments> attachments;
    private ServerPlayer player;
    private PaintjobTableMenu menu;

    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @BeforeEach
    void openTable()
    {
        attachments = mockStatic(ArmorAttachments.class);
        attachments.when(() -> ArmorAttachments.putOn(any(), any(), any())).thenReturn(true);
        attachments.when(() -> ArmorAttachments.takeOff(any(), any(), anyInt(), any())).thenReturn(true);
        player = mock(ServerPlayer.class);
        Inventory inventory = new Inventory(player);
        inventory.setItem(4, dye);
        inventory.armor.set(2, dye.copy());
        when(player.getInventory()).thenReturn(inventory);
        menu = mock(PaintjobTableMenu.class);
        when(menu.getPaintableStack()).thenReturn(armor);
        when(menu.stillValid(player)).thenReturn(true);
        player.containerMenu = menu;
    }

    @AfterEach
    void closeTable()
    {
        attachments.close();
    }

    private void send(PacketArmorAttachment packet)
    {
        packet.handleServerSide(player, mock(ServerLevel.class));
    }

    private void assertNothingChanged()
    {
        attachments.verifyNoInteractions();
        verify(menu, never()).broadcastChanges();
    }

    @Test
    void theItemInTheSlotIsPutOn()
    {
        send(PacketArmorAttachment.putOn(0, 4, Items.RED_DYE));
        attachments.verify(() -> ArmorAttachments.putOn(player, armor, dye));
        verify(menu).broadcastChanges();
    }

    @Test
    void anItemIsTakenOff()
    {
        send(PacketArmorAttachment.takeOff(0, 1, Items.RED_DYE));
        attachments.verify(() -> ArmorAttachments.takeOff(player, armor, 1, Items.RED_DYE));
        verify(menu).broadcastChanges();
    }

    @Test
    void requestsSurviveTheTrip()
    {
        PacketBuffer buffer = new PacketBuffer(TestPacketBuffers.buffer());
        try
        {
            PacketArmorAttachment.takeOff(0, 2, Items.RED_DYE).encodeInto(buffer);
            PacketArmorAttachment decoded = new PacketArmorAttachment();
            decoded.decodeInto(buffer);
            assertEquals(0, buffer.readableBytes());
            send(decoded);
            attachments.verify(() -> ArmorAttachments.takeOff(player, armor, 2, Items.RED_DYE));
        }
        finally
        {
            buffer.release();
        }
    }

    @Test
    void slotsThatDoNotHoldTheItemAreRefused()
    {
        send(PacketArmorAttachment.putOn(0, 4, Items.WHITE_DYE));
        send(PacketArmorAttachment.putOn(0, 5, Items.RED_DYE));
        send(PacketArmorAttachment.putOn(0, -1, Items.RED_DYE));
        send(PacketArmorAttachment.putOn(0, 38, Items.RED_DYE));
        send(PacketArmorAttachment.putOn(0, 1000, Items.RED_DYE));
        assertNothingChanged();
    }

    @Test
    void onlyTheOpenTableInReachCounts()
    {
        send(PacketArmorAttachment.putOn(3, 4, Items.RED_DYE));
        when(menu.stillValid(player)).thenReturn(false);
        send(PacketArmorAttachment.putOn(0, 4, Items.RED_DYE));
        when(menu.stillValid(player)).thenReturn(true);
        when(player.isSpectator()).thenReturn(true);
        send(PacketArmorAttachment.takeOff(0, 0, Items.RED_DYE));
        when(player.isSpectator()).thenReturn(false);
        when(menu.getPaintableStack()).thenReturn(ItemStack.EMPTY);
        send(PacketArmorAttachment.takeOff(0, 0, Items.RED_DYE));
        player.containerMenu = mock(AbstractContainerMenu.class);
        send(PacketArmorAttachment.takeOff(0, 0, Items.RED_DYE));
        assertNothingChanged();
    }
}
