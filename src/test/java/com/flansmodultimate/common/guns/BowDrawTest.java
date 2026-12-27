package com.flansmodultimate.common.guns;

import com.flansmodultimate.api.equipment.FlansEquipment;
import com.flansmodultimate.common.item.GunItem;
import com.flansmodultimate.common.types.GunType;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class BowDrawTest
{
    private static final float EPSILON = 1.0E-5F;

    private LivingEntity archer;
    private ItemStack bow;
    private GunType type;

    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @BeforeEach
    void prepareArcher()
    {
        type = mock(GunType.class);
        when(type.isDrawn()).thenReturn(true);
        when(type.getDrawTime()).thenReturn(30);
        GunItem item = mock(GunItem.class);
        when(item.getConfigType()).thenReturn(type);
        bow = mock(ItemStack.class);
        when(bow.getItem()).thenReturn(item);
        archer = mock(LivingEntity.class);
        when(archer.getItemInHand(any())).thenReturn(ItemStack.EMPTY);
        when(archer.getItemInHand(InteractionHand.OFF_HAND)).thenReturn(bow);
        when(archer.getUsedItemHand()).thenReturn(InteractionHand.OFF_HAND);
        when(archer.isUsingItem()).thenReturn(true);
        when(archer.getTicksUsingItem()).thenReturn(15);
    }

    @Test
    void powerGrowsToFullAtTheDrawTimeAndStaysThere()
    {
        assertEquals(0F, BowDraw.power(0F, 20), EPSILON);
        assertEquals(1.25F / 3F, BowDraw.power(10F, 20), EPSILON, "half way through a vanilla bow's draw");
        assertEquals(1F, BowDraw.power(20F, 20), EPSILON);
        assertEquals(1F, BowDraw.power(500F, 20), EPSILON);
        assertEquals(0F, BowDraw.power(-5F, 20), EPSILON);
    }

    @Test
    void theHandThatUsesTheBowDrawsIt()
    {
        assertEquals(InteractionHand.OFF_HAND, BowDraw.drawingHand(archer));
        assertEquals(1.25F / 3F, BowDraw.power(archer, InteractionHand.OFF_HAND, 0F), EPSILON);
        assertEquals(0F, BowDraw.power(archer, InteractionHand.MAIN_HAND, 0F), EPSILON);
    }

    @Test
    void nothingIsDrawnWithoutUsingABow()
    {
        when(type.isDrawn()).thenReturn(false);
        assertNull(BowDraw.drawingHand(archer), "raising a shield or charging a throw");
        when(type.isDrawn()).thenReturn(true);
        when(archer.isUsingItem()).thenReturn(false);
        assertNull(BowDraw.drawingHand(archer));
    }

    @Test
    void theApiTellsHowLongAWeaponIsDrawn()
    {
        assertEquals(30, FlansEquipment.getDrawTime(bow));
        when(type.isDrawn()).thenReturn(false);
        assertEquals(0, FlansEquipment.getDrawTime(bow));
        assertEquals(0, FlansEquipment.getDrawTime(ItemStack.EMPTY));
    }
}
