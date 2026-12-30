package com.flansmodultimate.common.entity;

import com.flansmodultimate.api.driveables.DriveableUse;
import com.flansmodultimate.api.driveables.DriveableUseRule;
import com.flansmodultimate.api.driveables.DriveableUseRule.Answer;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;

class DriveableUseRulesTest
{
    private static final DriveableUseRule ALLOW = (driveable, player, use) -> Answer.ALLOW;
    private static final DriveableUseRule DENY = (driveable, player, use) -> Answer.DENY;
    private static final DriveableUseRule UNDECIDED = (driveable, player, use) -> Answer.UNDECIDED;
    private static final DriveableUseRule PASSENGERS_ONLY = (driveable, player, use) -> use == DriveableUse.RIDE ? Answer.ALLOW : Answer.DENY;

    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @Test
    void theLockDecidesWhenNoRuleDoes()
    {
        assertEquals(Answer.UNDECIDED, ask(DriveableUse.DRIVE));
        assertEquals(Answer.UNDECIDED, ask(DriveableUse.DRIVE, UNDECIDED, UNDECIDED));
    }

    @Test
    void aRefusalWinsInAnyOrder()
    {
        assertEquals(Answer.ALLOW, ask(DriveableUse.DRIVE, UNDECIDED, ALLOW));
        assertEquals(Answer.DENY, ask(DriveableUse.DRIVE, ALLOW, DENY));
        assertEquals(Answer.DENY, ask(DriveableUse.DRIVE, DENY, ALLOW));
    }

    @Test
    void rulesTellTheUsesApart()
    {
        assertEquals(Answer.ALLOW, ask(DriveableUse.RIDE, PASSENGERS_ONLY));
        assertEquals(Answer.DENY, ask(DriveableUse.DRIVE, PASSENGERS_ONLY));
        assertEquals(Answer.DENY, ask(DriveableUse.CARGO, PASSENGERS_ONLY));
        assertEquals(Answer.DENY, ask(DriveableUse.PICK_UP, PASSENGERS_ONLY));
    }

    private static Answer ask(DriveableUse use, DriveableUseRule... rules)
    {
        return DriveableUseRules.decide(List.of(rules), mock(Entity.class), mock(Player.class), use);
    }
}
