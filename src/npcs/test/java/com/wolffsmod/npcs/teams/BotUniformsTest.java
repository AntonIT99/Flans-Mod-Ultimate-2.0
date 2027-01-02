package com.wolffsmod.npcs.teams;

import com.flansmodultimate.api.FlansModApi;
import com.flansmodultimate.api.teams.IPlayerClass;
import com.flansmodultimate.api.teams.ITeam;
import com.wolffsmod.npcs.crew.CrewPost;
import com.wolffsmod.npcs.soldier.ContentNames;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import net.minecraft.nbt.CompoundTag;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class BotUniformsTest
{
    private static final UUID BATTLE = new UUID(3L, 7L);

    @Test
    void squadsDrawASetEachAndKeepIt()
    {
        ITeam team = team("heer", "", "Feldgrau", "Winter", "Camouflage");
        BotSettings.TeamForce force = new BotSettings.TeamForce();

        Set<String> drawn = IntStream.range(1, 40).mapToObj(squad -> BotUniforms.issued(team, force, BATTLE, squad)).collect(Collectors.toSet());

        assertEquals(Set.of("Feldgrau", "Winter", "Camouflage"), drawn);
        assertEquals(BotUniforms.issued(team, force, BATTLE, 5), BotUniforms.issued(team, force, BATTLE, 5));
        assertEquals("", BotUniforms.issued(team("plain", ""), force, BATTLE, 5));
    }

    @Test
    void aFixedSetDressesTheTeamAndSoldiersMayDrawTheirOwn()
    {
        ITeam team = team("heer", "", "Feldgrau", "Winter");
        ITeam winter = team("heer#winter", "Winter", "Feldgrau", "Winter");
        when(team.withUniform("Winter")).thenReturn(Optional.of(winter));
        BotSettings.TeamForce force = new BotSettings.TeamForce();

        force.setUniform("Winter");
        assertSame(winter, BotUniforms.dressed(team, force));
        assertEquals("Winter", BotUniforms.issued(team, force, BATTLE, 1));

        force.setUniform("Gone");
        assertSame(team, BotUniforms.dressed(team, force), "a set the pack no longer has leaves the team its classes");

        force.setUniform(BotUniforms.PER_SOLDIER);
        assertSame(team, BotUniforms.dressed(team, force));
        assertEquals("", BotUniforms.issued(team, force, BATTLE, 1));
    }

    @Test
    void aTeamIssuedASetKeepsItWhateverTheForceSays()
    {
        ITeam winter = team("heer#winter", "Winter", "Feldgrau", "Winter");
        BotSettings.TeamForce force = new BotSettings.TeamForce();
        for (String setting : List.of(BotUniforms.PER_SQUAD, BotUniforms.PER_SOLDIER, "Feldgrau"))
        {
            force.setUniform(setting);
            assertSame(winter, BotUniforms.dressed(winter, force));
            assertEquals("Winter", BotUniforms.issued(winter, force, BATTLE, 9));
        }
    }

    @Test
    void savedForcesFollowMergedClassesAndTeams()
    {
        BotSettings settings = new BotSettings();
        BotSettings.TeamForce force = settings.team("heer_camo");
        force.setUniform("Winter");
        force.setCommanderClass("rifle_forest");
        force.getClassWeights().put("rifle_forest", 2);
        force.getClassWeights().put("rifle_splinter", 3);
        force.getClassWeights().put("gunner", 1);
        force.getClassLimits().put("rifle_forest", new BotSettings.ClassLimit(2, -1F));
        force.getClassLimits().put("rifle_splinter", new BotSettings.ClassLimit(1, -1F));
        force.getClassRoles().put("rifle_forest", BotSettings.ClassRole.ASSAULT);
        force.setCrewClass(CrewPost.DRIVER, "rifle_forest|rifle_splinter|gunner");
        force.setCrewClass(CrewPost.GUNNER, BotSettings.TeamForce.NO_CREW);
        CompoundTag saved = settings.save();

        IPlayerClass rifle = mock(IPlayerClass.class);
        when(rifle.getShortName()).thenReturn("rifle");
        ITeam camouflage = team("heer#camouflage", "Camouflage");
        ITeam heer = team("heer", "");
        when(camouflage.getBase()).thenReturn(heer);
        try (MockedStatic<FlansModApi> api = mockStatic(FlansModApi.class))
        {
            api.when(() -> FlansModApi.getPlayerClass(anyString())).thenReturn(Optional.empty());
            api.when(() -> FlansModApi.getTeam(anyString())).thenReturn(Optional.empty());
            api.when(() -> FlansModApi.getPlayerClass("rifle_forest")).thenReturn(Optional.of(rifle));
            api.when(() -> FlansModApi.getPlayerClass("rifle_splinter")).thenReturn(Optional.of(rifle));
            api.when(() -> FlansModApi.getTeam("heer_camo")).thenReturn(Optional.of(camouflage));

            BotSettings loaded = BotSettings.load(saved);
            assertEquals(Set.of("heer#camouflage"), loaded.getTeams().keySet());
            BotSettings.TeamForce merged = loaded.team("heer#camouflage");
            assertEquals("Winter", merged.getUniform());
            assertEquals("rifle", merged.getCommanderClass());
            assertEquals(5, merged.getClassWeights().get("rifle"));
            assertEquals(1, merged.getClassWeights().get("gunner"));
            assertEquals(new BotSettings.ClassLimit(3, -1F), merged.getClassLimits().get("rifle"));
            assertEquals(BotSettings.ClassRole.ASSAULT, merged.getClassRoles().get("rifle"));
            assertEquals("rifle|gunner", merged.crewClass(CrewPost.DRIVER));
            assertEquals(BotSettings.TeamForce.NO_CREW, merged.crewClass(CrewPost.GUNNER));
            assertEquals("heer", ContentNames.baseTeam("heer_camo"));
            assertEquals("gone", ContentNames.team("gone"));
        }
    }

    private static ITeam team(String shortName, String uniform, String... sets)
    {
        ITeam team = mock(ITeam.class);
        when(team.getShortName()).thenReturn(shortName);
        when(team.getUniform()).thenReturn(uniform);
        when(team.getUniforms()).thenReturn(List.of(sets));
        when(team.withUniform(anyString())).thenReturn(Optional.empty());
        when(team.getBase()).thenReturn(team);
        return team;
    }
}
