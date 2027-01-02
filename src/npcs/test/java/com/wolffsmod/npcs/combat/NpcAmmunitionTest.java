package com.wolffsmod.npcs.combat;

import com.flansmodultimate.api.equipment.FlansEquipment;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import noppes.npcs.entity.EntityNPCInterface;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class NpcAmmunitionTest
{
    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @Test
    void onlyAnOffHandWeaponBesideADifferentGunHoldsBothGunsToFittingAmmunition()
    {
        ItemStack gun = new ItemStack(Items.BOW);
        ItemStack armCannon = new ItemStack(Items.CROSSBOW);
        assertFalse(heldSlotChoice(gun, armCannon, true));
        assertTrue(heldSlotChoice(gun, armCannon, false));
        assertTrue(heldSlotChoice(armCannon, armCannon.copy(), true));
        assertTrue(heldSlotChoice(ItemStack.EMPTY, armCannon, true));
    }

    private static boolean heldSlotChoice(ItemStack mainHand, ItemStack offHand, boolean offHandWeapon)
    {
        EntityNPCInterface npc = mock(EntityNPCInterface.class);
        when(npc.getMainHandItem()).thenReturn(mainHand);
        when(npc.getOffhandItem()).thenReturn(offHand);
        try (var equipment = mockStatic(FlansEquipment.class); var settings = mockStatic(NpcEquipment.class))
        {
            equipment.when(() -> FlansEquipment.isOffHandWeapon(offHand)).thenReturn(offHandWeapon);
            settings.when(() -> NpcEquipment.ranged(mainHand)).thenReturn(!mainHand.isEmpty());
            return NpcAmmunition.heldSlotChoice(npc);
        }
    }

    @Test
    void theHardestHittingWeaponIsPickedAndTheFirstOfEquals()
    {
        assertEquals(2, NpcAmmunition.best(List.of(1D, 4D, 7D, 7D, 3D), Double::doubleValue, 1D));
        assertEquals(0, NpcAmmunition.best(List.of(5D), Double::doubleValue, 1D));
    }

    @Test
    void nothingIsPickedWhenNoItemBeatsAnEmptyHand()
    {
        assertEquals(-1, NpcAmmunition.best(List.of(1D, 0D, 1D), Double::doubleValue, 1D));
        assertEquals(-1, NpcAmmunition.best(List.of(), Double::doubleValue, 1D));
    }
}
