package com.flansmodultimate.common.entity.bot;

import org.junit.jupiter.api.Test;

import net.minecraft.nbt.CompoundTag;

import static org.junit.jupiter.api.Assertions.*;

class BotOrderTest
{
    @Test
    void survivesBeingWrittenOnAStack()
    {
        BotOrder squad = new BotOrder("heer", "", "Winter", BotSkill.VETERAN, 8, true);
        assertEquals(squad, BotOrder.fromTag(squad.toTag()));
        BotOrder soldier = new BotOrder("", "legionary", "", BotSkill.ELITE, 0, false);
        assertEquals(soldier, BotOrder.fromTag(soldier.toTag()));
    }

    @Test
    void readsMissingAndUnknownValuesAsDefaults()
    {
        CompoundTag tag = new CompoundTag();
        tag.putString("Skill", "legendary");
        assertEquals(new BotOrder("", "", "", BotSkill.REGULAR, 0, false), BotOrder.fromTag(tag));
    }

    @Test
    void keepsSquadsWithinTheirSizes()
    {
        assertEquals(BotOrder.MAX_SQUAD, new BotOrder("heer", "", "", BotSkill.REGULAR, 5000, false).squadSize());
        assertEquals(BotOrder.MIN_SQUAD, new BotOrder("heer", "", "", BotSkill.REGULAR, 1, false).squadSize());
        assertFalse(new BotOrder("heer", "rifleman", "", BotSkill.REGULAR, -3, false).isSquad());
    }

    @Test
    void refusesContentThatIsNotLoaded()
    {
        assertFalse(new BotOrder("no_such_team", "", "", BotSkill.REGULAR, 6, false).isValid());
        assertFalse(new BotOrder("", "no_such_class", "", BotSkill.REGULAR, 0, false).isValid());
        assertFalse(new BotOrder("spectators", "", "", BotSkill.REGULAR, 6, false).isValid());
    }
}
