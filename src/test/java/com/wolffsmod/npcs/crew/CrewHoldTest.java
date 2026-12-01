package com.wolffsmod.npcs.crew;

import com.flansmodultimate.api.content.IContentType;
import com.flansmodultimate.api.driveables.IDriveableType;
import com.flansmodultimate.api.driveables.MountAim;
import com.flansmodultimate.api.driveables.WeaponMount;
import com.flansmodultimate.api.entity.IBotType;
import com.wolffsmod.npcs.soldier.FlanSoldierSelection;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Test;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CrewHoldTest
{
    @Test
    void holdSeatsAreTheirOwnPostWhateverTheyOffer()
    {
        IContentType gun = mock(IContentType.class);
        assertEquals(CrewPost.HOLD, CrewPost.of(mount(9, false, null), true));
        assertEquals(CrewPost.HOLD, CrewPost.of(mount(9, false, gun), true));
        assertEquals(CrewPost.PASSENGER, CrewPost.of(mount(9, false, null), false));
        assertEquals(CrewPost.GUNNER, CrewPost.of(mount(9, false, gun), false));
        assertEquals(CrewPost.PASSENGER, CrewPost.of((IContentType) null, mount(9, false, null)));
        assertTrue(CrewPost.HOLD.carried());
        assertTrue(CrewPost.PASSENGER.carried());
        assertFalse(CrewPost.GUNNER.carried());
        assertFalse(CrewPost.ROLES.contains(CrewPost.HOLD));
    }

    @Test
    void playersNeverTakeHoldSeatsAndNpcsTakeThemLast()
    {
        Player player = mock(Player.class);
        Entity npc = mock(Entity.class);
        assertEquals(NpcCrew.NEVER, NpcCrew.rank(player, CrewPost.HOLD));
        assertTrue(NpcCrew.rank(player, CrewPost.DRIVER) < NpcCrew.NEVER);
        assertTrue(NpcCrew.rank(npc, CrewPost.HOLD) > NpcCrew.rank(npc, CrewPost.PASSENGER));
        assertTrue(NpcCrew.rank(npc, CrewPost.HOLD) > NpcCrew.rank(npc, CrewPost.GUNNER));
        assertTrue(NpcCrew.yieldRank(CrewPost.PASSENGER) < NpcCrew.yieldRank(CrewPost.GUNNER));
        assertTrue(NpcCrew.yieldRank(CrewPost.GUNNER) < NpcCrew.yieldRank(CrewPost.HOLD));
    }

    @Test
    void aTransportsHoldIsCrewedWithSoldiersOfItsBotTypeByDefault()
    {
        IBotType bot = mock(IBotType.class);
        when(bot.getShortName()).thenReturn("labjac_trooper");
        IDriveableType transport = mock(IDriveableType.class);
        when(transport.getTroopCapacity()).thenReturn(6);
        when(transport.getTroopBotType()).thenReturn(Optional.of(bot));
        CrewSource source = CrewHold.defaultSource(transport);
        assertEquals(CrewSource.Kind.CLASS, source.kind());
        assertEquals(FlanSoldierSelection.BOT_TEAM, source.team());
        assertEquals(List.of("labjac_trooper"), source.classes());
        assertEquals(CrewSource.RANDOM_SKIN, source.skin());
        assertTrue(source.names());

        IDriveableType empty = mock(IDriveableType.class);
        when(empty.getTroopCapacity()).thenReturn(6);
        assertEquals(CrewSource.NONE, CrewHold.defaultSource(empty));
        IDriveableType noHold = mock(IDriveableType.class);
        when(noHold.getTroopBotType()).thenReturn(Optional.of(bot));
        assertEquals(CrewSource.NONE, CrewHold.defaultSource(noHold));
        assertEquals(CrewSource.NONE, CrewHold.defaultSource((IContentType) null));
    }

    @Test
    void theHoldDefaultFillsOnlyHoldSeatsNothingIsChosenFor()
    {
        CrewSource troops = new CrewSource(CrewSource.Kind.CLASS, 1, "", FlanSoldierSelection.BOT_TEAM, "trooper", CrewSource.RANDOM_SKIN);
        CrewSource rifleman = new CrewSource(CrewSource.Kind.CLASS, 1, "", "army", "rifleman");
        NpcCrewSettings settings = new NpcCrewSettings();
        assertEquals(troops, settings.source(5, CrewPost.HOLD, troops));
        assertEquals(CrewSource.NONE, settings.source(1, CrewPost.PASSENGER, troops));
        assertFalse(settings.namesAnyone());
        assertTrue(settings.namesAnyone(List.of(5, 6), troops), "Crew on spawn counts the hold's default");
        assertFalse(settings.namesAnyone(List.of(), troops));
        assertFalse(settings.namesAnyone(List.of(5, 6), CrewSource.NONE));

        // An explicit choice, Nobody included, replaces the default for that seat only.
        settings.setSource(5, CrewSource.NONE);
        assertEquals(CrewSource.NONE, settings.source(5, CrewPost.HOLD, troops));
        assertEquals(troops, settings.source(6, CrewPost.HOLD, troops));
        settings.setSource(6, CrewSource.NONE);
        assertFalse(settings.namesAnyone(List.of(5, 6), troops));
        settings.clearSeatSource(6);
        settings.setSource(CrewPost.HOLD, rifleman);
        assertEquals(rifleman, settings.source(6, CrewPost.HOLD, troops));
    }

    @Test
    void holdCrewGetOutToFightAsPassengersDo()
    {
        NpcCrewSettings settings = new NpcCrewSettings();
        assertTrue(settings.disembarks(7, CrewPost.HOLD));
        assertFalse(settings.disembarks(1, CrewPost.GUNNER));
        settings.setPassengersDisembark(false);
        assertFalse(settings.disembarks(7, CrewPost.HOLD));
        settings.setSeatDisembarks(7, true);
        assertTrue(settings.disembarks(7, CrewPost.HOLD));
    }

    private static WeaponMount mount(int seat, boolean driver, @Nullable IContentType gun)
    {
        return new WeaponMount(seat, driver, false, MountAim.REST, MountAim.REST, 1F, 1F, Vec3.ZERO, Vec3.ZERO, Optional.ofNullable(gun));
    }
}
