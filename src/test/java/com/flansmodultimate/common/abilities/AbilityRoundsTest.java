package com.flansmodultimate.common.abilities;

import com.flansmodultimate.api.teams.ClassAbility;
import com.flansmodultimate.common.PlayerData;
import com.flansmodultimate.common.teams.TeamsManager;
import com.flansmodultimate.common.types.AbilityType;
import com.flansmodultimate.common.types.PlayerClass;
import com.flansmodultimate.common.types.Team;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** Whose abilities count for a player who tries a class or fights in a round. */
class AbilityRoundsTest
{
    private ServerPlayer player;
    private final PlayerData data = mock(PlayerData.class);
    private final TeamsManager manager = mock(TeamsManager.class);
    private final Team team = mock(Team.class);
    private final AbilityState state = new AbilityState();
    private final AbilityType cloak = mock(AbilityType.class);
    private final PlayerClass droid = playerClass("cloak");
    private final PlayerClass rifleman = playerClass();
    private final List<MockedStatic<?>> statics = new ArrayList<>();

    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @BeforeEach
    void setUp()
    {
        player = mock(ServerPlayer.class);
        when(cloak.getShortName()).thenReturn("cloak");
        when(cloak.getMaxLevel()).thenReturn(1);
        when(data.getAbilities()).thenReturn(state);
        open(PlayerData.class).when(() -> PlayerData.getInstance(player)).thenReturn(data);
        open(TeamsManager.class).when(TeamsManager::getInstance).thenReturn(manager);
        open(AbilityRules.class).when(AbilityRules::slotCount).thenReturn(4);
        MockedStatic<AbilityType> types = open(AbilityType.class);
        types.when(() -> AbilityType.find(any())).thenReturn(Optional.empty());
        types.when(() -> AbilityType.find("cloak")).thenReturn(Optional.of(cloak));
        types.when(() -> AbilityType.get("cloak")).thenReturn(cloak);
        open(AbilityHolds.class);
        open(AbilitySupport.class);
    }

    @AfterEach
    void tearDown()
    {
        statics.forEach(MockedStatic::close);
    }

    @Test
    void aTriedClassLendsItsAbilitiesUntilItIsCleared()
    {
        assertEquals(1, tryOut(droid));
        AbilityRounds.tick(player);
        assertNotNull(state.getRound());
        assertTrue(state.getRound().knows(cloak));
        assertEquals(0, state.getRound().slotOf(cloak));

        assertEquals(0, tryOut(null));
        assertNull(state.getRound());
        assertNull(state.getTriedClass());
    }

    @Test
    void aTriedClassWithoutAbilitiesLeavesThePlayerTheirOwn()
    {
        assertEquals(0, tryOut(rifleman));
        assertNull(state.getRound());
        tryOut(droid);
        assertEquals(0, tryOut(rifleman));
        assertNull(state.getRound());
        assertEquals(0, tryOut(playerClass("from a missing pack")));
        assertNull(state.getRound());
    }

    @Test
    void losingTheTriedClassInAnotherWayGivesTheirOwnBack()
    {
        tryOut(droid);
        when(data.getPlayerClass()).thenReturn(null);
        AbilityRounds.tick(player);
        assertNull(state.getRound());
        assertNull(state.getTriedClass());
    }

    @Test
    void aRoundEndsTheTrialAndLeavesNothingBehind()
    {
        tryOut(droid);
        when(manager.isRoundRunning()).thenReturn(true);
        when(data.getTeam()).thenReturn(team);
        AbilityRounds.grant(player, droid);
        AbilityRounds.tick(player);
        assertNotNull(state.getRound());
        assertNull(state.getTriedClass());

        when(manager.isRoundRunning()).thenReturn(false);
        AbilityRounds.tick(player);
        assertNull(state.getRound());
    }

    @Test
    void inARoundAClassWithoutAbilitiesTakesThem()
    {
        when(manager.isRoundRunning()).thenReturn(true);
        when(data.getTeam()).thenReturn(team);
        assertEquals(0, tryOut(rifleman));
        assertNotNull(state.getRound());
        assertTrue(state.getRound().isEmpty());
        assertNull(state.getTriedClass());
    }

    /** As the command does it: the class is recorded on the player first. */
    private int tryOut(PlayerClass playerClass)
    {
        when(data.getPlayerClass()).thenReturn(playerClass);
        return AbilityRounds.tryOut(player, playerClass);
    }

    private static PlayerClass playerClass(String... abilities)
    {
        PlayerClass playerClass = mock(PlayerClass.class);
        when(playerClass.getAbilities()).thenReturn(Stream.of(abilities).map(ability -> new ClassAbility(ability, 1)).toList());
        return playerClass;
    }

    private <T> MockedStatic<T> open(Class<T> type)
    {
        MockedStatic<T> opened = mockStatic(type);
        statics.add(opened);
        return opened;
    }
}
