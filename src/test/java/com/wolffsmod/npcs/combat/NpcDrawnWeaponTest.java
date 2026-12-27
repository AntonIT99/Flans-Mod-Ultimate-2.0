package com.wolffsmod.npcs.combat;

import com.flansmodultimate.api.equipment.FlansEquipment;
import com.flansmodultimate.api.equipment.WeaponKind;
import com.flansmodultimate.api.projectiles.FlansProjectiles;
import org.junit.jupiter.api.Test;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

/** NPCs and bots draw a Flan bow for its own time before each shot, which is what players see them do. */
class NpcDrawnWeaponTest
{
    @Test
    void aBowIsDrawnAndAGunIsNot()
    {
        ItemStack bow = mock(ItemStack.class);
        ItemStack gun = mock(ItemStack.class);
        LivingEntity holder = mock(LivingEntity.class);
        try (var equipment = mockStatic(FlansEquipment.class); var projectiles = mockStatic(FlansProjectiles.class))
        {
            projectiles.when(() -> FlansProjectiles.isGrenade(any())).thenReturn(false);
            equipment.when(() -> FlansEquipment.getWeaponKind(any())).thenReturn(Optional.of(new WeaponKind(true, false, false)));
            equipment.when(() -> FlansEquipment.getDrawTime(bow)).thenReturn(30);

            assertEquals(30, NpcEquipment.chargeTime(bow, holder));
            assertEquals(0, NpcEquipment.chargeTime(gun, holder));
        }
    }
}
