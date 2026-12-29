package com.flansmodultimate.common.driveables.damage;

import com.flansmodultimate.client.render.hud.KillMessageData;
import com.flansmodultimate.common.driveables.damage.DriveableKillFeed.Party;
import org.junit.jupiter.api.Test;

import net.minecraft.ChatFormatting;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class DriveableKillFeedTest
{
    private static final Party PLAYER = party("Alex", ChatFormatting.BLUE, true);
    private static final Party NPC = party("Hans", ChatFormatting.RED, false);
    private static final Party OTHER_NPC = party("Ivan", ChatFormatting.GREEN, false);

    private final DriveableKillFeed feed = new DriveableKillFeed();

    @Test
    void namesTheKillerTheirWeaponTheCrewAndTheDriveable()
    {
        feed.noteCrew(NPC, 100L);
        feed.noteAttack(PLAYER, "panzerfaust", 100L);
        assertEquals(new KillMessageData(false, "panzerfaust", "Alex", ChatFormatting.BLUE, "Hans", ChatFormatting.RED, "tiger"), feed.message("tiger", 120L, true));
    }

    @Test
    void anUncrewedOrUnattackedDriveableIsNobodysKill()
    {
        assertNull(feed.message("tiger", 0L, true));
        feed.noteAttack(PLAYER, "panzerfaust", 0L);
        assertNull(feed.message("tiger", 0L, true), "nobody was aboard");

        DriveableKillFeed crashed = new DriveableKillFeed();
        crashed.noteCrew(PLAYER, 0L);
        assertNull(crashed.message("tiger", 0L, true), "nobody attacked it");
    }

    @Test
    void aDriverWhoGotOutAndDestroyedTheirOwnDriveableHasNoKill()
    {
        feed.noteCrew(PLAYER, 0L);
        feed.noteAttack(PLAYER, "panzerfaust", 10L);
        assertNull(feed.message("tiger", 10L, true));
    }

    @Test
    void attackerAndCrewAreForgottenAfterAWhile()
    {
        long limit = DriveableKillFeed.MEMORY_TICKS;
        feed.noteCrew(NPC, 0L);
        feed.noteAttack(PLAYER, "rifle", 0L);
        assertNotNull(feed.message("tiger", limit, true));
        assertNull(feed.message("tiger", limit + 1L, true));

        feed.noteCrew(NPC, limit + 1L);
        assertNull(feed.message("tiger", limit + 1L, true), "an old scratch claims nothing");
        feed.noteAttack(PLAYER, "rifle", 3L * limit);
        assertNull(feed.message("tiger", 3L * limit, true), "nor does an abandoned driveable count for its last crew");
    }

    @Test
    void aFireKeepsTheWeaponThatStartedItButNotAnotherAttackers()
    {
        feed.noteCrew(NPC, 0L);
        feed.noteAttack(PLAYER, "flamethrower", 0L);
        feed.noteAttack(PLAYER, "", 20L);
        assertEquals("flamethrower", feed.message("tiger", 20L, true).weaponShortName());
        feed.noteAttack(OTHER_NPC, "", 40L);
        assertEquals("", feed.message("tiger", 40L, true).weaponShortName());
    }

    @Test
    void killsBetweenBotsCanBeLeftOut()
    {
        feed.noteCrew(NPC, 0L);
        feed.noteAttack(OTHER_NPC, "rifle", 0L);
        assertNotNull(feed.message("tiger", 0L, true));
        assertNull(feed.message("tiger", 0L, false));
        feed.noteAttack(PLAYER, "rifle", 0L);
        assertNotNull(feed.message("tiger", 0L, false), "a player's kill always shows");
        feed.noteCrew(PLAYER, 0L);
        feed.noteAttack(OTHER_NPC, "rifle", 0L);
        assertNotNull(feed.message("tiger", 0L, false), "and so does a player's loss");
    }

    private static Party party(String name, ChatFormatting colour, boolean player)
    {
        return new Party(UUID.nameUUIDFromBytes(name.getBytes()), name, colour, player, false);
    }
}
