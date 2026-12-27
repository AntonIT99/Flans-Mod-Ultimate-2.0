package com.flansmodultimate.common.entity.bot;

import com.flansmodultimate.api.equipment.FlansEquipment;
import com.flansmodultimate.common.item.GrenadeItem;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import com.flansmodultimate.platform.item.ItemAttributes;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class BotWeaponsTest
{
    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @Test
    void theHardestHittingBladeIsCarried()
    {
        ItemStack sword = new ItemStack(Items.DIAMOND_SWORD);
        assertSame(sword, BotWeapons.pickBlade(List.of(new ItemStack(Items.BREAD), new ItemStack(Items.IRON_SWORD), sword)));
        assertTrue(BotWeapons.pickBlade(List.of(new ItemStack(Items.BREAD), new ItemStack(Items.ARROW, 16))).isEmpty());
    }

    @Test
    void grenadesAreNoBlades()
    {
        GrenadeItem item = mock(GrenadeItem.class);
        ItemStack grenade = mock(ItemStack.class);
        when(grenade.getItem()).thenReturn(item);
        ItemStack knife = new ItemStack(Items.WOODEN_SWORD);
        try (MockedStatic<FlansEquipment> kinds = mockStatic(FlansEquipment.class); MockedStatic<ItemAttributes> values = mockStatic(ItemAttributes.class))
        {
            kinds.when(() -> FlansEquipment.getWeaponKind(any())).thenReturn(Optional.empty());
            values.when(() -> ItemAttributes.mainHandValue(same(grenade), any(), anyDouble())).thenReturn(5D);
            values.when(() -> ItemAttributes.mainHandValue(same(knife), any(), anyDouble())).thenReturn(4D);
            assertSame(knife, BotWeapons.pickBlade(List.of(grenade, knife)), "the harder hitting grenade is left for throwing");
            assertTrue(BotWeapons.pickBlade(List.of(grenade)).isEmpty());
        }
    }

    @Test
    void soldiersNeedSomethingToFightWith()
    {
        assertTrue(BotWeapons.canArm(List.of(new ItemStack(Items.BREAD), new ItemStack(Items.IRON_SWORD))));
        assertFalse(BotWeapons.canArm(List.of(new ItemStack(Items.BREAD))));
        assertFalse(BotWeapons.canArm(List.of()));
    }

    @Test
    void strikesHurtAndRecoverLikeThoseOfAPlayer()
    {
        ItemStack sword = new ItemStack(Items.IRON_SWORD);
        assertEquals(6D, BotWeapons.strikeDamage(sword), 1.0E-6D);
        assertEquals(1D, BotWeapons.strikeDamage(ItemStack.EMPTY), 1.0E-6D);
        // 1.6 attacks a second.
        assertEquals(13, BotWeapons.strikeDelay(sword));
        assertEquals(12, BotWeapons.strikeDelay(ItemStack.EMPTY));
    }
}
