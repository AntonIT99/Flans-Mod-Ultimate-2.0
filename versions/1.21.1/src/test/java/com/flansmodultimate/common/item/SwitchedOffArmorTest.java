package com.flansmodultimate.common.item;

import com.flansmodultimate.FlansMod;
import com.flansmodultimate.common.types.ArmorType;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Armor with {@code DisabledWhileSprinting}, such as the shield of a droideka. */
class SwitchedOffArmorTest
{
    private final ArmorType type = mock(ArmorType.class);
    private final CustomArmorItem armor = mock(CustomArmorItem.class);
    private final ItemStack stack = mock(ItemStack.class);
    private final LivingEntity wearer = mock(LivingEntity.class);

    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @BeforeEach
    void wear()
    {
        when(armor.getConfigType()).thenReturn(type);
        when(armor.isInactive(any(), any())).thenCallRealMethod();
        when(stack.getItem()).thenReturn(armor);
        when(type.isDisabledWhileSprinting()).thenReturn(true);
        when(wearer.getItemBySlot(any(EquipmentSlot.class))).thenReturn(ItemStack.EMPTY);
        when(wearer.getItemBySlot(EquipmentSlot.CHEST)).thenReturn(stack);
        when(wearer.getArmorSlots()).thenReturn(List.of(stack));
    }

    @Test
    void onlyASprintingWearerSwitchesItOff()
    {
        assertFalse(CustomArmorItem.isSwitchedOff(stack, wearer));
        assertFalse(armor.isInactive(stack, wearer));

        when(wearer.isSprinting()).thenReturn(true);
        assertTrue(CustomArmorItem.isSwitchedOff(stack, wearer));
        assertTrue(armor.isInactive(stack, wearer));

        when(type.isDisabledWhileSprinting()).thenReturn(false);
        assertFalse(armor.isInactive(stack, wearer));
    }

    @Test
    void armorPointsAreWithheldForTheSprintAndReturnedAfterwards()
    {
        AttributeInstance points = new AttributeInstance(Attributes.ARMOR, changed ->
        {
        });
        points.addTransientModifier(new AttributeModifier(ResourceLocation.fromNamespaceAndPath(FlansMod.MOD_ID, "armor/chest"), 9D, AttributeModifier.Operation.ADD_VALUE));
        when(wearer.getAttribute(Attributes.ARMOR)).thenReturn(points);

        when(wearer.isSprinting()).thenReturn(true);
        CustomArmorItem.handleSwitchedOffArmor(wearer);
        CustomArmorItem.handleSwitchedOffArmor(wearer);
        assertEquals(0D, points.getValue());

        when(wearer.isSprinting()).thenReturn(false);
        CustomArmorItem.handleSwitchedOffArmor(wearer);
        assertEquals(9D, points.getValue());
    }

    @Test
    void anNpcKeepingItsOwnArmorValuesLosesNothing()
    {
        AttributeInstance points = new AttributeInstance(Attributes.ARMOR, changed ->
        {
        });
        points.setBaseValue(4D);
        when(wearer.getAttribute(Attributes.ARMOR)).thenReturn(points);
        when(wearer.isSprinting()).thenReturn(true);

        CustomArmorItem.handleSwitchedOffArmor(wearer);

        assertEquals(4D, points.getValue());
    }

    @Test
    void aPieceThatProtectsAloneTakesTheArmorPointsOfOtherModsToo()
    {
        ItemStack leggings = new ItemStack(Items.DIAMOND_LEGGINGS);
        when(wearer.getItemBySlot(EquipmentSlot.LEGS)).thenReturn(leggings);
        when(wearer.getArmorSlots()).thenReturn(List.of(leggings, stack));
        AttributeInstance points = new AttributeInstance(Attributes.ARMOR, changed ->
        {
        });
        leggings.forEachModifier(EquipmentSlot.LEGS, (attribute, modifier) ->
        {
            if (attribute.equals(Attributes.ARMOR))
                points.addTransientModifier(modifier);
        });
        when(wearer.getAttribute(Attributes.ARMOR)).thenReturn(points);

        CustomArmorItem.handleSwitchedOffArmor(wearer);
        assertEquals(6D, points.getValue());

        when(type.isProtectsAlone()).thenReturn(true);
        CustomArmorItem.handleSwitchedOffArmor(wearer);
        CustomArmorItem.handleSwitchedOffArmor(wearer);
        assertEquals(0D, points.getValue());

        when(wearer.getArmorSlots()).thenReturn(List.of(leggings));
        CustomArmorItem.handleSwitchedOffArmor(wearer);
        assertEquals(6D, points.getValue());
    }

    @Test
    void theBodyIsHiddenWhileAnInvisiblePieceWorks()
    {
        assertFalse(CustomArmorItem.hidesBody(wearer));
        when(type.isInvisible()).thenReturn(true);
        assertTrue(CustomArmorItem.hidesBody(wearer));
        when(wearer.isSprinting()).thenReturn(true);
        assertFalse(CustomArmorItem.hidesBody(wearer));
    }
}
