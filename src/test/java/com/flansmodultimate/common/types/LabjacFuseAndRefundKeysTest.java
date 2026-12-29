package com.flansmodultimate.common.types;

import com.flansmodultimate.common.PlayerData;
import com.flansmodultimate.common.guns.EnumFireDecision;
import com.flansmodultimate.common.guns.EnumFireMode;
import com.flansmodultimate.common.item.GunItem;
import com.flansmodultimate.common.item.GunItemHandler;
import com.flansmodultimate.common.item.ShootableItem;
import com.flansmodultimate.content.ContentPack;
import com.flansmodultimate.content.IContentProvider;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** The Labjac fuse-lit gun, ram bonus and secondary round refund keys. */
class LabjacFuseAndRefundKeysTest
{
    private static final IContentProvider PACK = new ContentPack("test", Path.of("build", "test-packs", "test"));
    private static final InteractionHand HAND = InteractionHand.MAIN_HAND;

    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @Test
    void readsTheFuseAndItsLength()
    {
        assertFalse(load(new GunType(), EnumType.GUN).fuseLit);
        GunType matchlock = load(new GunType(), EnumType.GUN, "Mode SemiAuto", "hasLabigunDelay true", "labigunLimit 60");
        assertTrue(matchlock.fuseLit);
        assertEquals(15F, matchlock.getMinigunStartSpeed(), "labigunLimit does nothing, as in the fork");
        assertEquals(8F, load(new GunType(), EnumType.GUN, "hasLabigunDelay true", "MinigunStartSpeed 8").getMinigunStartSpeed());
    }

    @Test
    void aReleasedTriggerStillFiresTheLitGun()
    {
        ItemStack stack = mock(ItemStack.class);
        GunItemHandler handler = handler(mock(GunType.class), stack, EnumFireMode.SEMIAUTO);
        PlayerData data = PlayerData.getInstance(UUID.randomUUID());

        assertEquals(EnumFireDecision.NO_ACTION, handler.computeFireDecision(data, stack, HAND, null), "nobody pulled the trigger");
        data.setShootKeyPressed(HAND, true);
        assertEquals(EnumFireDecision.NO_ACTION, handler.computeFireDecision(data, stack, HAND, null), "lights the fuse");
        data.setShootKeyPressed(HAND, false);
        assertEquals(EnumFireDecision.NO_ACTION, handler.computeFireDecision(data, stack, HAND, null));
        assertEquals(EnumFireDecision.SHOOT, handler.computeFireDecision(data, stack, HAND, null));
        assertEquals(EnumFireDecision.NO_ACTION, handler.computeFireDecision(data, stack, HAND, null), "one shot for one fuse");
    }

    @Test
    void switchingToAModeWithoutAFusePutsItOut()
    {
        ItemStack stack = mock(ItemStack.class);
        GunType type = mock(GunType.class);
        GunItemHandler handler = handler(type, stack, EnumFireMode.SEMIAUTO);
        PlayerData data = PlayerData.getInstance(UUID.randomUUID());
        data.setShootKeyPressed(HAND, true);
        handler.computeFireDecision(data, stack, HAND, null);
        assertTrue(data.getGunFuse(HAND).isLit());
        data.setShootKeyPressed(HAND, false);
        when(type.getFuseTicks(stack)).thenReturn(0);

        assertEquals(EnumFireDecision.NO_ACTION, handler.computeFireDecision(data, stack, HAND, null));
        assertFalse(data.getGunFuse(HAND).isLit());
    }

    @Test
    void theRestOfABurstNeedsNoFuse()
    {
        ItemStack stack = mock(ItemStack.class);
        GunItemHandler handler = handler(mock(GunType.class), stack, EnumFireMode.BURST);
        PlayerData data = PlayerData.getInstance(UUID.randomUUID());
        data.setBurstRoundsRemaining(HAND, 2);

        assertEquals(EnumFireDecision.SHOOT, handler.computeFireDecision(data, stack, HAND, null));
        assertFalse(data.getGunFuse(HAND).isLit());
    }

    @Test
    void readsTheRamBonus()
    {
        assertEquals(0F, load(new PlaneType(), EnumType.PLANE).getRamBonusDamage());
        assertEquals(10000F, load(new PlaneType(), EnumType.PLANE, "kamikazeBonus 10000").getRamBonusDamage());
        assertEquals(0F, load(new PlaneType(), EnumType.PLANE, "kamikazeBonus -5").getRamBonusDamage());
    }

    @Test
    void readsTheSecondaryRoundRefund()
    {
        AttachmentType plain = load(new AttachmentType(), EnumType.ATTACHMENT);
        assertFalse(plain.isRefundAmmoOnSwitch());
        assertTrue(plain.isUnSwitchAnimationOnEmpty());
        AttachmentType cup = load(new AttachmentType(), EnumType.ATTACHMENT, "RefundAmmoOnSwitch true", "UnSwitchAnimationOnEmpty false");
        assertTrue(cup.isRefundAmmoOnSwitch());
        assertFalse(cup.isUnSwitchAnimationOnEmpty());
    }

    @Test
    @SuppressWarnings("java:S3011") // Frozen test registries require injecting the type without constructing an item.
    void unloadingEmptiesEverySlotAndReturnsOnlyLiveRounds() throws ReflectiveOperationException
    {
        ItemStack gun = mock(ItemStack.class);
        ItemStack live = mock(ItemStack.class);
        ItemStack spent = mock(ItemStack.class);
        GunType type = mock(GunType.class);
        when(type.getNumAmmoItemsInGun(gun)).thenReturn(3);
        GunItem item = mock(GunItem.class);
        var typeField = GunItem.class.getDeclaredField("configType");
        typeField.setAccessible(true);
        typeField.set(item, type);
        when(item.getAmmoItemStack(gun, 0, null)).thenReturn(live);
        when(item.getAmmoItemStack(gun, 1, null)).thenReturn(spent);
        when(item.getAmmoItemStack(gun, 2, null)).thenReturn(ItemStack.EMPTY);
        when(item.unloadLiveRounds(gun, null)).thenCallRealMethod();
        try (var rounds = mockStatic(ShootableItem.class))
        {
            rounds.when(() -> ShootableItem.hasRoundsLeft(live)).thenReturn(true);
            assertEquals(List.of(live), item.unloadLiveRounds(gun, null));
        }
        verify(item).setBulletItemStack(gun, ItemStack.EMPTY, 0, null);
        verify(item).setBulletItemStack(gun, ItemStack.EMPTY, 1, null);
        verify(item, never()).setBulletItemStack(gun, ItemStack.EMPTY, 2, null);
    }

    private static GunItemHandler handler(GunType type, ItemStack stack, EnumFireMode mode)
    {
        when(type.getFireMode(stack)).thenReturn(mode);
        when(type.getFuseTicks(stack)).thenReturn(2);
        GunItem item = mock(GunItem.class);
        when(item.getConfigType()).thenReturn(type);
        GunItemHandler handler = spy(new GunItemHandler(item));
        doReturn(false).when(handler).hasEmptyAmmo(stack, null);
        return handler;
    }

    private static <T extends InfoType> T load(T type, EnumType kind, String... lines)
    {
        List<String> all = new ArrayList<>(List.of("ShortName testFuse"));
        all.addAll(List.of(lines));
        type.load(new TypeFile("fuse", kind, PACK, all));
        return type;
    }
}
