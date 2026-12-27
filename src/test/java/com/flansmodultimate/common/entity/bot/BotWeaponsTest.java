package com.flansmodultimate.common.entity.bot;

import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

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
