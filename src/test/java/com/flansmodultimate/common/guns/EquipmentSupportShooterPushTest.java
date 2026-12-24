package com.flansmodultimate.common.guns;

import com.flansmodultimate.api.equipment.FlansEquipment;
import com.flansmodultimate.common.guns.handler.ShootingHandler;
import com.flansmodultimate.common.item.GunItem;
import com.flansmodultimate.common.item.GunItemHandler;
import com.flansmodultimate.common.item.ShootableItem;
import com.flansmodultimate.common.types.GunType;
import com.flansmodultimate.common.types.ShootableType;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import com.flansmodultimate.util.ModUtils;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class EquipmentSupportShooterPushTest
{
    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @Test
    void aMobIsNotPushedByTheKnockbackOfTheGunItFires()
    {
        LivingEntity holder = mock(LivingEntity.class);
        ServerLevel level = mock(ServerLevel.class);
        MinecraftServer server = mock(MinecraftServer.class);
        when(level.getServer()).thenReturn(server);
        when(server.isSameThread()).thenReturn(true);
        when(holder.level()).thenReturn(level);
        when(holder.isAlive()).thenReturn(true);
        when(holder.getDeltaMovement()).thenReturn(Vec3.ZERO);
        when(holder.getLookAngle()).thenReturn(new Vec3(1D, 0D, 0D));

        ShootableType round = mock(ShootableType.class);
        ShootableItem roundItem = mock(ShootableItem.class);
        when(roundItem.getConfigType()).thenReturn(round);
        ItemStack magazine = mock(ItemStack.class);
        when(magazine.getItem()).thenReturn(roundItem);

        GunType type = mock(GunType.class);
        when(type.getShooterKnockback()).thenReturn(5F);
        when(type.getKnockback()).thenReturn(5F);
        when(type.getNumAmmoItemsInGun(any())).thenReturn(1);
        when(type.getAmmoTypes()).thenReturn(List.of(round));
        GunItem gun = mock(GunItem.class);
        GunItemHandler handler = mock(GunItemHandler.class);
        when(gun.getConfigType()).thenReturn(type);
        when(gun.getGunItemHandler()).thenReturn(handler);
        when(gun.getAmmoItemStack(any(), anyInt(), any())).thenReturn(magazine);
        when(handler.gunCanBeHandled(holder)).thenReturn(true);
        ItemStack weapon = mock(ItemStack.class);
        when(weapon.getItem()).thenReturn(gun);
        when(holder.getItemInHand(any())).thenReturn(weapon);

        try (var guns = mockConstruction(FireableGun.class); var shooting = mockStatic(ShootingHelper.class); var rounds = mockStatic(ShootableItem.class);
            var drops = mockStatic(ModUtils.class); var poses = mockStatic(GunArmPoses.class))
        {
            rounds.when(() -> ShootableItem.hasRoundsLeft(magazine)).thenReturn(true);
            shooting.when(() -> ShootingHelper.fireWeapon(any(), any(), any(), anyInt(), any(), any(), any(), any(), anyInt(), any())).thenAnswer(call ->
            {
                call.<ShootingHandler>getArgument(9).onShoot();
                return null;
            });

            assertTrue(FlansEquipment.fire(holder, InteractionHand.MAIN_HAND, Vec3.ZERO, new Vec3(1D, 0D, 0D), false, false));

            rounds.verify(() -> ShootableItem.consumeRound(magazine));
        }
        verify(holder, never()).setDeltaMovement(any(Vec3.class));
        verify(holder, never()).setDeltaMovement(anyDouble(), anyDouble(), anyDouble());
        verify(holder, never()).push(anyDouble(), anyDouble(), anyDouble());
    }
}
