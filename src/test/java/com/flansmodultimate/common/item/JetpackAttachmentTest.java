package com.flansmodultimate.common.item;

import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import com.flansmodultimate.platform.item.ItemStackData;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import static org.junit.jupiter.api.Assertions.*;

/** How an attached jetpack is kept in the data of the armour piece; vanilla items stand in for both. */
class JetpackAttachmentTest
{
    private static HolderLookup.Provider registries;

    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
        registries = ItemStackData.builtInRegistries();
    }

    @Test
    void aJetpackComesOffAsItWentOn()
    {
        ItemStack armor = new ItemStack(Items.IRON_CHESTPLATE);
        ItemStackData.update(armor, tag -> tag.putInt("Own", 1));
        ItemStack untouched = armor.copy();
        ItemStack jetpacks = new ItemStack(Items.LEATHER, 3);
        ItemStackData.update(jetpacks, tag -> tag.putInt("Worn", 7));

        JetpackAttachment.attach(armor, jetpacks, registries);

        assertEquals(2, jetpacks.getCount());
        assertFalse(ItemStackData.isSameItemSameData(armor, untouched));
        ItemStack taken = JetpackAttachment.detach(armor, registries);
        assertEquals(1, taken.getCount());
        assertTrue(ItemStackData.isSameItemSameData(jetpacks, taken));
        assertTrue(ItemStackData.isSameItemSameData(armor, untouched));
        assertTrue(JetpackAttachment.detach(armor, registries).isEmpty());
    }

    @Test
    void aJetpackThatNoLongerExistsStaysOnThePiece()
    {
        ItemStack armor = new ItemStack(Items.IRON_CHESTPLATE);
        JetpackAttachment.attach(armor, new ItemStack(Items.LEATHER), registries);
        ItemStackData.update(armor, tag -> tag.getCompound(JetpackAttachment.NBT_JETPACK).putString("id", "flansmod:removed_jetpack"));
        ItemStack before = armor.copy();

        assertNull(JetpackAttachment.getAttached(armor));
        assertTrue(JetpackAttachment.detach(armor, registries).isEmpty());
        assertTrue(ItemStackData.isSameItemSameData(before, armor));
    }

    @Test
    void onlyFlanArmourTakesAJetpack()
    {
        assertFalse(JetpackAttachment.fits(new ItemStack(Items.LEATHER), new ItemStack(Items.IRON_CHESTPLATE)));
        assertNull(JetpackAttachment.getJetpack(new ItemStack(Items.IRON_CHESTPLATE)));
        assertFalse(JetpackAttachment.negatesFallDamage(new ItemStack(Items.IRON_CHESTPLATE)));
    }
}
