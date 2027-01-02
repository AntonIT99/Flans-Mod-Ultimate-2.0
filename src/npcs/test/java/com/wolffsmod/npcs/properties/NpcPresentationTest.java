package com.wolffsmod.npcs.properties;

import com.flansmodultimate.api.FlansModApi;
import com.flansmodultimate.api.entity.EngineSound;
import com.flansmodultimate.api.equipment.ArmPoseRule;
import com.flansmodultimate.api.equipment.HeldItemSettings;
import com.flansmodultimate.api.equipment.HeldItemTransform;
import com.flansmodultimate.api.equipment.WeaponPoseRules;
import com.flansmodultimate.api.teams.IPlayerClass;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import com.wolffsmod.npcs.combat.NpcWeaponSettings;
import com.wolffsmod.npcs.soldier.FlanSoldierSelection;
import com.wolffsmod.npcs.soldier.NpcBreathing;
import noppes.npcs.ModelData;
import noppes.npcs.entity.EntityCustomNpc;
import noppes.npcs.entity.data.DataStats;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.Level;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class NpcPresentationTest
{
    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @Test
    void handSettingsSurviveStatsReloadAndModelChangesIndependently()
    {
        NpcPresentation settings = new NpcPresentation();
        HeldItemSettings hand = new HeldItemSettings(new HeldItemTransform(4, -2, 0, 10, 20, 30),
            WeaponPoseRules.DEFAULT.with(WeaponPoseRules.State.IDLE, new ArmPoseRule(ArmPoseRule.Pose.CUSTOM, 3, -90, 45, 0)));
        settings.hand(InteractionHand.OFF_HAND, hand);
        settings.selectModel("wolffsmodnpcs:soldier", false);
        CompoundTag saved = new CompoundTag();
        settings.save(saved);
        NpcPresentation loaded = new NpcPresentation();
        loaded.load(saved);
        loaded.selectModel("wolffsmodnpcs:mecha", true);
        assertEquals(hand, loaded.hand(InteractionHand.OFF_HAND));
        assertEquals(HeldItemSettings.DEFAULT, loaded.hand(InteractionHand.MAIN_HAND));
        loaded.load(new CompoundTag());
        assertEquals(HeldItemSettings.DEFAULT, loaded.hand(InteractionHand.OFF_HAND));
    }

    @Test
    void bloodOptInSurvivesTransportButSelectingAnotherModelDisablesIt()
    {
        NpcPresentation settings = new NpcPresentation();
        settings.load(new CompoundTag());
        assertFalse(settings.isBloodEffects());
        settings.selectModel("", false);
        settings.setBloodEffects(true);
        CompoundTag saved = new CompoundTag();
        settings.save(saved);
        NpcPresentation restored = new NpcPresentation();
        restored.load(saved);
        assertFalse(restored.selectModel("", false));
        assertTrue(restored.isBloodEffects());
        restored.selectModel("wolffsmodnpcs:vehicle_tank", true);
        assertFalse(restored.isBloodEffects());
        restored.setBloodEffects(true);
        assertFalse(restored.selectModel("wolffsmodnpcs:vehicle_tank", true));
        assertTrue(restored.isBloodEffects());
    }

    private static EntityCustomNpc npc(NpcPresentation settings)
    {
        EntityCustomNpc npc = mock(EntityCustomNpc.class);
        npc.stats = mock(DataStats.class, withSettings().extraInterfaces(NpcWeaponSettings.class));
        when(((NpcWeaponSettings) npc.stats).wolffsmodnpcsPresentation()).thenReturn(settings);
        npc.modelData = mock(ModelData.class);
        npc.modelData.extra = new CompoundTag();
        Level level = mock(Level.class);
        when(npc.level()).thenReturn(level);
        return npc;
    }

    @Test
    void theNeedForAirFollowsWhatTheNpcShowsAndKeepsAnOwnChoiceUntilThatChanges()
    {
        NpcPresentation settings = new NpcPresentation();
        EntityCustomNpc npc = npc(settings);
        try (MockedStatic<NpcBreathing> body = mockStatic(NpcBreathing.class))
        {
            body.when(() -> NpcBreathing.bodyNeedsAir(npc)).thenReturn(true);
            assertTrue(NpcPresentation.needsAir(npc));
            body.when(() -> NpcBreathing.bodyNeedsAir(npc)).thenReturn(false);
            assertFalse(NpcPresentation.needsAir(npc));
            NpcPresentation.setNeedsAir(npc, true);
            assertTrue(NpcPresentation.needsAir(npc));
            CompoundTag saved = new CompoundTag();
            settings.save(saved);
            settings.load(new CompoundTag());
            assertFalse(NpcPresentation.needsAir(npc), "an NPC saved before the setting starts from what it is");
            settings.load(saved);
            assertTrue(NpcPresentation.needsAir(npc));
            body.when(() -> NpcBreathing.bodyNeedsAir(npc)).thenReturn(true);
            NpcPresentation.setNeedsAir(npc, false);
            assertFalse(NpcPresentation.needsAir(npc));
        }
    }

    @Test
    void choosingADroidClassSwitchesTheNeedForAirOff()
    {
        EntityCustomNpc npc = npc(new NpcPresentation());
        IPlayerClass droid = mock(IPlayerClass.class);
        try (MockedStatic<NpcBreathing> body = mockStatic(NpcBreathing.class); MockedStatic<FlansModApi> content = mockStatic(FlansModApi.class))
        {
            body.when(() -> NpcBreathing.bodyNeedsAir(npc)).thenReturn(true);
            body.when(() -> NpcBreathing.classNeedsAir(any())).thenAnswer(call -> ((FlanSoldierSelection) call.getArgument(0)).playerClass() != droid);
            content.when(() -> FlansModApi.getPlayerClass("b1")).thenReturn(Optional.of(droid));
            content.when(() -> FlansModApi.getUniform("b1")).thenReturn("");
            assertTrue(NpcPresentation.needsAir(npc));
            npc.modelData.extra.putString(FlanSoldierSelection.CLASS_KEY, "b1");
            assertFalse(NpcPresentation.needsAir(npc));
            npc.modelData.extra.remove(FlanSoldierSelection.CLASS_KEY);
            assertTrue(NpcPresentation.needsAir(npc));
        }
    }

    @Test
    void flanSelectionResetsVisualsButExplicitChoicesSurviveTicksAndReloads()
    {
        NpcPresentation settings = new NpcPresentation();
        assertTrue(settings.selectModel("wolffsmodnpcs:vehicle_tank", true));
        assertFalse(settings.isHurtFlash());
        assertFalse(settings.isDeathRotation());
        settings.setHurtFlash(true);
        settings.setDeathRotation(true);
        assertFalse(settings.selectModel("wolffsmodnpcs:vehicle_tank", true));
        assertTrue(settings.isHurtFlash());
        assertTrue(settings.isDeathRotation());
        CompoundTag root = new CompoundTag();
        settings.save(root);
        NpcPresentation restored = new NpcPresentation();
        restored.load(root);
        assertFalse(restored.selectModel("wolffsmodnpcs:vehicle_tank", true));
        assertTrue(restored.isHurtFlash());
        assertTrue(restored.isDeathRotation());
        assertTrue(restored.selectModel("wolffsmodnpcs:aa_gun", true));
        assertFalse(restored.isHurtFlash());
        assertFalse(restored.isDeathRotation());
    }

    @Test
    void oldFlanSavesReceiveNewDefaultsWhileOrdinarySavedChoicesArePreserved()
    {
        NpcPresentation settings = new NpcPresentation();
        settings.load(new CompoundTag());
        settings.selectModel("wolffsmodnpcs:mecha", true);
        assertFalse(settings.isHurtFlash());
        assertFalse(settings.isDeathRotation());
        settings.selectModel("minecraft:cow", false);
        assertTrue(settings.isHurtFlash());
        assertTrue(settings.isDeathRotation());
        settings.setHurtFlash(false);
        settings.setDeathRotation(false);
        CompoundTag saved = new CompoundTag();
        settings.save(saved);
        saved.getCompound(NpcPresentation.NBT_KEY).remove("DisplayModel");
        settings.load(saved);
        settings.selectModel("minecraft:cow", false);
        assertFalse(settings.isHurtFlash());
        assertFalse(settings.isDeathRotation());
    }

    @Test
    void oldSavesKeepNormalVisualsAndRequestedAudioDefaults()
    {
        NpcPresentation settings = new NpcPresentation();
        settings.load(new CompoundTag());
        assertTrue(settings.isHurtFlash());
        assertTrue(settings.isDeathRotation());
        NpcVehicleSounds sounds = settings.getVehicleSounds();
        assertFalse(sounds.isIdleEnabled());
        assertTrue(sounds.isMovementEnabled());
        assertTrue(sounds.isVariablePitch());
        assertTrue(sounds.isModelDefaults());
    }

    @Test
    void independentChannelEditsSurviveStatsAndSpawnTransport()
    {
        NpcPresentation settings = new NpcPresentation();
        settings.setHurtFlash(false);
        settings.setDeathRotation(false);
        NpcVehicleSounds sounds = settings.getVehicleSounds();
        sounds.setIdleEnabled(true);
        sounds.setMovementEnabled(false);
        sounds.setVariablePitch(false);
        sounds.setModelDefaults(false);
        sounds.getIdle().initialize(Optional.of(new EngineSound("idle", 96, 30)), 150);
        sounds.getIdle().setOverrideRepeat(true);
        sounds.getIdle().setRepeatTicks(81);
        sounds.getMovement().initialize(Optional.empty(), 150);
        sounds.getMovement().setSound("minecraft:block.note_block.bass");
        CompoundTag root = new CompoundTag();
        settings.save(root);
        NpcPresentation restored = new NpcPresentation();
        restored.load(root);
        assertFalse(restored.isHurtFlash());
        assertFalse(restored.isDeathRotation());
        NpcVehicleSounds audio = restored.getVehicleSounds();
        assertTrue(audio.isIdleEnabled());
        assertFalse(audio.isMovementEnabled());
        assertFalse(audio.isVariablePitch());
        assertFalse(audio.isModelDefaults());
        assertEquals(new EngineSound("flansmod:idle", 150, 81), audio.getIdle().resolve().orElseThrow());
        assertEquals("minecraft:block.note_block.bass", audio.getMovement().getSound());
        assertFalse(audio.getMovement().automaticRepeat());
    }

    @Test
    void switchingModelsDoesNotOverwriteCustomAudioAndClearMeansSilence()
    {
        NpcEngineSettings channel = new NpcEngineSettings();
        channel.initialize(Optional.of(new EngineSound("engine", 96, 60)), 123);
        assertEquals("flansmod:engine", channel.getSound());
        assertEquals(123, channel.getRange());
        channel.setSound("");
        channel.initialize(Optional.of(new EngineSound("another", 64, 30)), 456);
        assertTrue(channel.resolve().isEmpty());
        assertEquals(123, channel.getRange());
    }

    @Test
    void selectingVehicleDefaultsDiscardsConflictingCustomValues()
    {
        NpcEngineSettings channel = new NpcEngineSettings();
        channel.initialize(Optional.empty(), 50);
        channel.setSound("minecraft:block.note_block.bass");
        channel.setRange(200);
        channel.setOverrideRepeat(true);
        channel.setRepeatTicks(99);
        channel.resetToVehicle(Optional.of(new EngineSound("engine", 96, 60)), 50);
        assertEquals("flansmod:engine", channel.getSound());
        assertEquals(96, channel.getRange());
        assertEquals(60, channel.getRepeatTicks());
        assertFalse(channel.isOverrideRepeat());
        channel.resetToVehicle(Optional.empty(), 50);
        assertTrue(channel.resolve().isEmpty());
    }

    @Test
    void corruptedOverridesAreClampedAndMalformedSoundIdsRejected()
    {
        NpcEngineSettings channel = new NpcEngineSettings();
        channel.setSound("Bad Sound:broken");
        channel.setRange(Integer.MAX_VALUE);
        channel.setRepeatTicks(-1);
        assertTrue(channel.resolve().isEmpty());
        assertEquals(4096, channel.getRange());
        assertEquals(1, channel.getRepeatTicks());
    }

    @Test
    void legacyRangeOnlyOverrideKeepsTheVehicleSoundAndDuration()
    {
        CompoundTag old = new CompoundTag();
        old.putInt("EngineRange", 200);
        NpcVehicleSounds audio = new NpcVehicleSounds();
        audio.load(old);
        CompoundTag saved = new CompoundTag();
        audio.save(saved);
        audio.load(saved);
        audio.initializeCustom(Optional.empty(), Optional.of(new EngineSound("engine", 96, 60)), 50);
        assertEquals("flansmod:engine", audio.getMovement().getSound());
        assertEquals(200, audio.getMovement().getRange());
        assertEquals(60, audio.getMovement().getRepeatTicks());
        assertFalse(audio.getMovement().isOverrideRepeat());
    }

    @Test
    void earlierMovementOverridesMigrateWithoutLosingExplicitValues()
    {
        CompoundTag old = new CompoundTag();
        old.putBoolean("EngineEnabled", false);
        old.putString("EngineSound", "customengine");
        old.putInt("EngineRange", 120);
        old.putInt("EngineRepeatTicks", 81);
        NpcVehicleSounds audio = new NpcVehicleSounds();
        audio.load(old);
        assertFalse(audio.isMovementEnabled());
        assertFalse(audio.isModelDefaults());
        assertEquals(new EngineSound("flansmod:customengine", 120, 81), audio.getMovement().resolve().orElseThrow());
    }
}
