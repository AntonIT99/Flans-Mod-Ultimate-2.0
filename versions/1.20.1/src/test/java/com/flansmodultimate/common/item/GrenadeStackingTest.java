package com.flansmodultimate.common.item;

import com.flansmodultimate.common.types.GrenadeType;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.Mockito.*;

class GrenadeStackingTest
{
    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    /** The game asks for the modifiers of every held item, and whatever that writes into the stack keeps it from merging with others. */
    @Test
    // Inject the type without registering an item in the frozen plain-JUnit registry.
    @SuppressWarnings("java:S3011")
    void holdingAGrenadeLeavesItsStackAsItWas() throws ReflectiveOperationException
    {
        GrenadeType type = mock(GrenadeType.class);
        when(type.getMeleeDamage()).thenReturn(4);
        GrenadeItem item = mock(GrenadeItem.class, CALLS_REAL_METHODS);
        var field = GrenadeItem.class.getDeclaredField("configType");
        field.setAccessible(true);
        field.set(item, type);
        ItemStack stack = new ItemStack(Items.SNOWBALL);

        var modifier = item.getAttributeModifiers(EquipmentSlot.MAINHAND, stack).get(Attributes.ATTACK_DAMAGE).iterator().next();

        assertEquals(4D, modifier.getAmount());
        assertFalse(stack.hasTag());
    }
}
