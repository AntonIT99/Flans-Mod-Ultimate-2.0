package com.wolffsmod.npcs.soldier;

import com.flansmodultimate.api.FlansModApi;
import com.flansmodultimate.api.content.IContentPack;
import com.flansmodultimate.api.entity.IBotType;
import com.flansmodultimate.api.teams.IPlayerClass;
import com.flansmodultimate.api.teams.ITeam;
import com.flansmodultimate.api.teams.SkinOverrideVariant;
import com.wolffsmod.npcs.client.FlanSoldierBrowser;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class FlanSoldierSkinsTest
{
    @Test
    void unassignedServerClassAppearsAndResolvesWithoutATeam()
    {
        IPlayerClass playerClass = mock(IPlayerClass.class);
        IContentPack pack = mock(IContentPack.class);
        when(pack.getName()).thenReturn("Server editor");
        when(pack.getPath()).thenReturn(Path.of("server-editor"));
        when(playerClass.getContentPack()).thenReturn(pack);
        when(playerClass.getName()).thenReturn("Custom Rifleman");
        when(playerClass.getNameComponent()).thenReturn(Component.literal("Custom Rifleman"));
        when(playerClass.getShortName()).thenReturn("custom:rifleman");
        when(playerClass.getSkinOverrideVariants()).thenReturn(List.of());
        try (MockedStatic<FlansModApi> api = mockStatic(FlansModApi.class))
        {
            api.when(FlansModApi::getTeams).thenReturn(List.of());
            api.when(FlansModApi::getPlayerClasses).thenReturn(List.of(playerClass));
            api.when(() -> FlansModApi.getPlayerClass("custom:rifleman")).thenReturn(Optional.of(playerClass));
            api.when(() -> FlansModApi.getUniform(anyString())).thenReturn("");
            FlanSoldierBrowser browser = new FlanSoldierBrowser();
            assertEquals(List.of("Server editor"), browser.labels());
            assertTrue(browser.open(0).isEmpty());
            assertEquals(1, browser.labels().size());
            assertTrue(browser.open(0).isEmpty());
            assertEquals(List.of("Custom Rifleman"), browser.labels());
            FlanSoldierSelection selection = browser.open(0).orElseThrow();
            assertNull(selection.team());
            CompoundTag extra = new CompoundTag();
            selection.write(extra);
            assertEquals(selection, FlanSoldierSelection.read(extra).orElseThrow());
            assertTrue(browser.back());
            assertEquals(1, browser.labels().size());
        }
    }

    @Test
    void botTypesAppearUnderTheirPackAndResolveWithTheBotTeamKey()
    {
        IBotType bot = mock(IBotType.class);
        IContentPack pack = mock(IContentPack.class);
        when(pack.getName()).thenReturn("Tyrants");
        when(pack.getPath()).thenReturn(Path.of("tyrants"));
        when(bot.getContentPack()).thenReturn(pack);
        when(bot.getName()).thenReturn("Panzer Grenadier");
        when(bot.getNameComponent()).thenReturn(Component.literal("Panzer Grenadier"));
        when(bot.getShortName()).thenReturn("panzergrenadier");
        when(bot.getSkinOverrideVariants()).thenReturn(List.of());
        try (MockedStatic<FlansModApi> api = mockStatic(FlansModApi.class))
        {
            api.when(FlansModApi::getTeams).thenReturn(List.of());
            api.when(FlansModApi::getPlayerClasses).thenReturn(List.of());
            api.when(FlansModApi::getBotTypes).thenReturn(List.of(bot));
            api.when(() -> FlansModApi.getBotType("panzergrenadier")).thenReturn(Optional.of(bot));
            FlanSoldierBrowser browser = new FlanSoldierBrowser();
            assertEquals(List.of("Tyrants"), browser.labels());
            assertTrue(browser.open(0).isEmpty());
            assertEquals(List.of(Component.translatable("wolffsmodnpcs.soldier.bot_types").getString()), browser.labels());
            assertTrue(browser.open(0).isEmpty());
            assertEquals(List.of("Panzer Grenadier"), browser.labels());
            FlanSoldierSelection selection = browser.open(0).orElseThrow();
            assertNull(selection.team());
            assertEquals(FlanSoldierSelection.BOT_TEAM, selection.teamKey());
            assertEquals(0, browser.selectedRow(selection));
            CompoundTag extra = new CompoundTag();
            selection.write(extra);
            assertEquals(selection, FlanSoldierSelection.read(extra).orElseThrow());
            // A class of the same name is a different choice: the bot key never resolves a class.
            assertTrue(FlanSoldierSelection.resolve("", "panzergrenadier").isEmpty());
            assertTrue(browser.back());
            assertTrue(browser.back());
            assertEquals(List.of("Tyrants"), browser.labels());
        }
    }

    @Test
    void multiSkinClassesOpenAVariantFolderAndBackReturnsToTheClasses()
    {
        IPlayerClass playerClass = mock(IPlayerClass.class);
        ITeam team = mock(ITeam.class);
        when(team.getBase()).thenReturn(team);
        IContentPack pack = mock(IContentPack.class);
        when(pack.getName()).thenReturn("Test pack");
        when(pack.getPath()).thenReturn(Path.of("test-pack"));
        when(team.getContentPack()).thenReturn(pack);
        when(team.getName()).thenReturn("Team");
        when(team.getNameComponent()).thenReturn(Component.translatableWithFallback("team.test", "Team"));
        doReturn(List.of(playerClass)).when(team).getClasses();
        when(playerClass.getName()).thenReturn("Rifleman");
        when(playerClass.getNameComponent()).thenReturn(Component.translatableWithFallback("class.test", "Rifleman"));
        when(playerClass.getSkinOverrideVariants()).thenReturn(List.of(new SkinOverrideVariant("first", null), new SkinOverrideVariant("second", null)));
        try (MockedStatic<FlansModApi> api = mockStatic(FlansModApi.class))
        {
            api.when(FlansModApi::getTeams).thenReturn(List.of(team));
            FlanSoldierBrowser browser = new FlanSoldierBrowser();
            assertEquals(List.of("Test pack"), browser.labels());
            assertTrue(browser.open(0).isEmpty());
            assertEquals(List.of("Team"), browser.labels());
            assertTrue(browser.open(0).isEmpty());
            assertEquals(List.of("Rifleman"), browser.labels());
            assertEquals(0, browser.open(0).orElseThrow().skin());
            assertTrue(browser.browsingSkins());
            assertEquals(List.of("first", "second"), browser.labels());
            FlanSoldierSelection selected = browser.open(1).orElseThrow();
            assertEquals(1, selected.skin());
            assertEquals(1, browser.selectedRow(selected));
            assertTrue(browser.back());
            assertFalse(browser.browsingSkins());
            assertEquals(List.of("Rifleman"), browser.labels());
            assertEquals(0, browser.selectedRow(selected));
            when(playerClass.getSkinOverrideVariants()).thenReturn(List.of(new SkinOverrideVariant("only", null)));
            assertEquals(0, browser.open(0).orElseThrow().skin());
            assertFalse(browser.browsingSkins());
        }
    }

    @Test
    void selectedSkinSurvivesSavingWhileOldAndInvalidSelectionsUseTheFirstSkin()
    {
        IPlayerClass playerClass = mock(IPlayerClass.class);
        ITeam team = mock(ITeam.class);
        when(team.getBase()).thenReturn(team);
        when(team.getUniform()).thenReturn("");
        when(team.getShortName()).thenReturn("team");
        when(playerClass.getShortName()).thenReturn("class");
        doReturn(List.of(playerClass)).when(team).getClasses();
        when(playerClass.getSkinOverrideVariants()).thenReturn(List.of(new SkinOverrideVariant("first", null), new SkinOverrideVariant("second", null)));
        try (MockedStatic<FlansModApi> api = mockStatic(FlansModApi.class))
        {
            api.when(() -> FlansModApi.getTeam("team")).thenReturn(Optional.of(team));
            api.when(() -> FlansModApi.getUniform(anyString())).thenReturn("");
            CompoundTag extra = new CompoundTag();
            FlanSoldierSelection selected = new FlanSoldierSelection(team, playerClass, 1);
            selected.write(extra);
            assertEquals(selected, FlanSoldierSelection.read(extra).orElseThrow());
            extra.remove(FlanSoldierSelection.SKIN_KEY);
            assertEquals(0, FlanSoldierSelection.read(extra).orElseThrow().skin());
            extra.putInt(FlanSoldierSelection.SKIN_KEY, 999);
            assertEquals(0, FlanSoldierSelection.read(extra).orElseThrow().skin());
            extra.putInt(FlanSoldierSelection.SKIN_KEY, -1);
            assertEquals(0, FlanSoldierSelection.read(extra).orElseThrow().skin());
        }
    }
}
