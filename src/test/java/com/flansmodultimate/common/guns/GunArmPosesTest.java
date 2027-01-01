package com.flansmodultimate.common.guns;

import com.flansmodultimate.api.equipment.IEquipmentPolicy;
import com.flansmodultimate.common.guns.GunArmPoses.Arm;
import com.flansmodultimate.common.guns.GunArmPoses.HandItem;
import com.flansmodultimate.common.guns.GunArmPoses.Result;
import com.flansmodultimate.common.item.GunItem;
import com.flansmodultimate.common.types.GunType;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class GunArmPosesTest
{
    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @Test
    void anExplicitEntityPreferenceOverridesTheGeneralRules()
    {
        LivingEntity entity = mock(LivingEntity.class, withSettings().extraInterfaces(IEquipmentPolicy.class));
        IEquipmentPolicy policy = (IEquipmentPolicy) entity;
        when(policy.flansmodultimateDynamicAimPose()).thenReturn(Optional.of(false));
        assertFalse(GunArmPoses.isDynamic(entity));
        when(policy.flansmodultimateDynamicAimPose()).thenReturn(Optional.of(true));
        assertTrue(GunArmPoses.isDynamic(entity));
    }

    @Test
    void aWeaponWithoutSupportArmLeavesTheEmptyArmAlone()
    {
        ItemStack saber = weapon(false);
        ItemStack rifle = weapon(true);
        assertEquals(new Result(Arm.BOW, Arm.NONE), GunArmPoses.resolve(raising(rifle, ItemStack.EMPTY)));
        assertEquals(new Result(Arm.ONE_ARM, Arm.NONE), GunArmPoses.resolve(raising(saber, ItemStack.EMPTY)));
        assertEquals(new Result(Arm.NONE, Arm.ONE_ARM), GunArmPoses.resolve(raising(ItemStack.EMPTY, saber)));
        assertEquals(new Result(Arm.BOTH, Arm.BOTH), GunArmPoses.resolve(raising(saber, saber)));
    }

    @Test
    void aMeleeBlockHoldsTheWeaponAcrossTheChest()
    {
        // A two-handed sword, a lightsaber, one in each hand, and a lightsaber beside a shield
        assertEquals(new Result(Arm.GUARD, Arm.GUARD_SUPPORT), GunArmPoses.guarding(new Result(Arm.BOW, Arm.NONE), InteractionHand.MAIN_HAND));
        assertEquals(new Result(Arm.NONE, Arm.GUARD), GunArmPoses.guarding(new Result(Arm.NONE, Arm.ONE_ARM), InteractionHand.OFF_HAND));
        assertEquals(new Result(Arm.GUARD, Arm.ONE_ARM), GunArmPoses.guarding(new Result(Arm.BOTH, Arm.BOTH), InteractionHand.MAIN_HAND));
        assertEquals(new Result(Arm.GUARD, Arm.ONE_ARM), GunArmPoses.guarding(new Result(Arm.ONE_ARM, Arm.ONE_ARM), InteractionHand.MAIN_HAND));
    }

    @Test
    void onlyTheEmptyArmBesideAStrikingWeaponWithoutSupportArmStaysSteady()
    {
        ItemStack saber = weapon(false);
        LivingEntity mainStrike = raising(saber, ItemStack.EMPTY);
        mainStrike.swingingArm = InteractionHand.MAIN_HAND;
        assertEquals(InteractionHand.OFF_HAND, GunArmPoses.steadyHand(mainStrike));
        LivingEntity offStrike = raising(ItemStack.EMPTY, saber);
        offStrike.swingingArm = InteractionHand.OFF_HAND;
        assertEquals(InteractionHand.MAIN_HAND, GunArmPoses.steadyHand(offStrike));
        assertNull(GunArmPoses.steadyHand(raising(saber, saber)));
        assertNull(GunArmPoses.steadyHand(raising(weapon(true), ItemStack.EMPTY)));
        assertNull(GunArmPoses.steadyHand(raising(ItemStack.EMPTY, ItemStack.EMPTY)));
    }

    /** An entity whose aim pose keeps every held gun raised. */
    private static LivingEntity raising(ItemStack main, ItemStack off)
    {
        LivingEntity entity = mock(LivingEntity.class, withSettings().extraInterfaces(IEquipmentPolicy.class));
        IEquipmentPolicy policy = (IEquipmentPolicy) entity;
        Level level = mock(Level.class);
        when(policy.flansmodultimateDynamicAimPose()).thenReturn(Optional.of(false));
        when(policy.flansWeaponAnimations()).thenReturn(true);
        when(entity.level()).thenReturn(level);
        when(entity.getMainHandItem()).thenReturn(main);
        when(entity.getOffhandItem()).thenReturn(off);
        return entity;
    }

    private static ItemStack weapon(boolean supportArm)
    {
        GunType type = mock(GunType.class);
        when(type.isSupportArm()).thenReturn(supportArm);
        GunItem item = mock(GunItem.class);
        when(item.getConfigType()).thenReturn(type);
        ItemStack stack = mock(ItemStack.class);
        when(stack.getItem()).thenReturn(item);
        return stack;
    }

    private static Result enforced(HandItem main, HandItem off)
    {
        return GunArmPoses.resolve(main, off, false, false, false);
    }

    private static Result dynamic(HandItem main, HandItem off, boolean mainActive, boolean offActive)
    {
        return GunArmPoses.resolve(main, off, true, mainActive, offActive);
    }

    @Test
    void gunWithFreeOtherHandTakesTheBowPose()
    {
        assertEquals(new Result(Arm.BOW, Arm.NONE), enforced(HandItem.GUN, HandItem.EMPTY));
        assertEquals(new Result(Arm.NONE, Arm.BOW), enforced(HandItem.EMPTY, HandItem.GUN));
    }

    @Test
    void shieldRaisesOnlyItsOwnArm()
    {
        assertEquals(new Result(Arm.ONE_ARM, Arm.NONE), enforced(HandItem.SHIELD, HandItem.EMPTY));
        assertEquals(new Result(Arm.NONE, Arm.ONE_ARM), enforced(HandItem.OTHER, HandItem.SHIELD));
    }

    @Test
    void twoGunsAimWithBothArms()
    {
        assertEquals(new Result(Arm.BOTH, Arm.BOTH), enforced(HandItem.GUN, HandItem.GUN));
    }

    @Test
    void shieldArmIsNeverDrawnIntoAGunPose()
    {
        Result eachOwnArm = new Result(Arm.ONE_ARM, Arm.ONE_ARM);
        assertEquals(eachOwnArm, enforced(HandItem.GUN, HandItem.SHIELD));
        assertEquals(eachOwnArm, enforced(HandItem.SHIELD, HandItem.GUN));
        assertEquals(eachOwnArm, enforced(HandItem.SHIELD, HandItem.SHIELD));
    }

    @Test
    void gunNextToAnotherItemRaisesOnlyItsOwnArm()
    {
        assertEquals(new Result(Arm.ONE_ARM, Arm.NONE), enforced(HandItem.GUN, HandItem.OTHER));
        assertEquals(new Result(Arm.NONE, Arm.ONE_ARM), enforced(HandItem.OTHER, HandItem.GUN));
    }

    @Test
    void nothingToRaise()
    {
        assertEquals(Result.NONE, enforced(HandItem.EMPTY, HandItem.EMPTY));
        assertEquals(Result.NONE, enforced(HandItem.OTHER, HandItem.OTHER));
    }

    @Test
    void dynamicGunIsLoweredUntilFiredOrAimed()
    {
        assertEquals(Result.NONE, dynamic(HandItem.GUN, HandItem.EMPTY, false, false));
        assertEquals(new Result(Arm.BOW, Arm.NONE), dynamic(HandItem.GUN, HandItem.EMPTY, true, false));
        assertEquals(new Result(Arm.ONE_ARM, Arm.NONE), dynamic(HandItem.GUN, HandItem.OTHER, true, false));
    }

    @Test
    void dynamicShieldStaysRaised()
    {
        assertEquals(new Result(Arm.ONE_ARM, Arm.NONE), dynamic(HandItem.SHIELD, HandItem.EMPTY, false, false));
        // The idle gun beside it stays down; firing it raises the gun arm alone
        assertEquals(new Result(Arm.NONE, Arm.ONE_ARM), dynamic(HandItem.GUN, HandItem.SHIELD, false, false));
        assertEquals(new Result(Arm.ONE_ARM, Arm.ONE_ARM), dynamic(HandItem.GUN, HandItem.SHIELD, true, false));
    }

    @Test
    void chargingThrowMovesOnlyTheThrowingArm()
    {
        // A shield, or a gun raised beside the throwable, stays as it was
        assertEquals(new Result(Arm.THROW, Arm.ONE_ARM), GunArmPoses.charging(enforced(HandItem.GUN, HandItem.SHIELD), InteractionHand.MAIN_HAND));
        assertEquals(new Result(Arm.BOTH, Arm.THROW), GunArmPoses.charging(enforced(HandItem.GUN, HandItem.GUN), InteractionHand.OFF_HAND));
        assertEquals(new Result(Arm.ONE_ARM, Arm.THROW), GunArmPoses.charging(dynamic(HandItem.SHIELD, HandItem.GUN, false, false), InteractionHand.OFF_HAND));
    }

    @Test
    void chargingThrowKeepsTheFreeArmSupporting()
    {
        assertEquals(new Result(Arm.THROW, Arm.SUPPORT), GunArmPoses.charging(enforced(HandItem.GUN, HandItem.EMPTY), InteractionHand.MAIN_HAND));
        assertEquals(new Result(Arm.SUPPORT, Arm.THROW), GunArmPoses.charging(enforced(HandItem.EMPTY, HandItem.GUN), InteractionHand.OFF_HAND));
        // A lowered throwable raised no free arm, so that arm stays down
        assertEquals(new Result(Arm.THROW, Arm.NONE), GunArmPoses.charging(dynamic(HandItem.GUN, HandItem.EMPTY, false, false), InteractionHand.MAIN_HAND));
    }

    @Test
    void dynamicDualGunsRaiseOnlyTheActiveOne()
    {
        assertEquals(new Result(Arm.NONE, Arm.ONE_ARM), dynamic(HandItem.GUN, HandItem.GUN, false, true));
        assertEquals(new Result(Arm.BOTH, Arm.BOTH), dynamic(HandItem.GUN, HandItem.GUN, true, true));
    }
}
