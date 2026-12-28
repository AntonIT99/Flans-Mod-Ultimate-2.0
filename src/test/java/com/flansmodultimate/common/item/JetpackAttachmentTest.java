package com.flansmodultimate.common.item;

import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import static org.junit.jupiter.api.Assertions.*;

/** Which items take part in attaching jetpacks; how they are kept is in {@link ArmorAttachmentsTest}. */
class JetpackAttachmentTest
{
    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @Test
    void onlyFlanArmourTakesAJetpack()
    {
        assertFalse(JetpackAttachment.fits(new ItemStack(Items.LEATHER), new ItemStack(Items.IRON_CHESTPLATE)));
        assertNull(JetpackAttachment.getJetpack(new ItemStack(Items.IRON_CHESTPLATE)));
        assertFalse(JetpackAttachment.negatesFallDamage(new ItemStack(Items.IRON_CHESTPLATE)));
    }
}
