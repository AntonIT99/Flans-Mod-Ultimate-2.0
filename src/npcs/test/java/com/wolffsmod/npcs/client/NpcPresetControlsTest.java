package com.wolffsmod.npcs.client;

import com.flansmodultimate.api.driveables.DriveableKind;
import com.flansmodultimate.api.driveables.IDriveableType;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import com.wolffsmod.npcs.combat.NpcWeaponSettings;
import com.wolffsmod.npcs.model.FlanModelEntity;
import com.wolffsmod.npcs.presets.*;
import com.wolffsmod.npcs.properties.NpcPresentation;
import com.wolffsmod.npcs.soldier.FlanSoldierSelection;
import com.wolffsmod.npcs.soldier.NpcBreathing;
import noppes.npcs.ModelData;
import noppes.npcs.entity.EntityCustomNpc;
import noppes.npcs.entity.data.DataStats;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class NpcPresetControlsTest
{
    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    private static EntityCustomNpc npc()
    {
        EntityCustomNpc npc = mock(EntityCustomNpc.class);
        npc.modelData = mock(ModelData.class);
        npc.modelData.extra = new CompoundTag();
        npc.stats = mock(DataStats.class, withSettings().extraInterfaces(NpcWeaponSettings.class));
        when(((NpcWeaponSettings) npc.stats).wolffsmodnpcsPresentation()).thenReturn(new NpcPresentation());
        Level level = mock(Level.class);
        when(npc.level()).thenReturn(level);
        when(npc.getArmorSlots()).thenReturn(List.of());
        return npc;
    }

    @Test
    void manualSelectionSurvivesSkinLayoutChangesAndChangesOnlyWhenAnotherClassIsSelected()
    {
        EntityCustomNpc npc = npc();
        npc.modelData.extra.putString(FlanSoldierSelection.CLASS_KEY, "rifleman");
        assertEquals(NpcPreset.HUMAN, NpcPresetControls.selected(npc));
        NpcPresetControls.select(npc, NpcPreset.PLAYER.ordinal());
        npc.modelData.extra.putInt(FlanSoldierSelection.SKIN_KEY, 1);
        when(npc.modelData.getEntityName()).thenReturn(ResourceLocation.tryParse("customnpcs:customnpc64x32"));
        assertEquals(NpcPreset.PLAYER, NpcPresetControls.selected(npc));
        assertEquals(NpcPreset.PLAYER, NpcPresetControls.selected(npc));
        npc.modelData.extra.putString(FlanSoldierSelection.CLASS_KEY, "medic");
        assertEquals(NpcPreset.HUMAN, NpcPresetControls.selected(npc));
    }

    @Test
    void becomingADroidSuggestsTheNonLivingPresetOnce()
    {
        EntityCustomNpc npc = npc();
        try (MockedStatic<NpcBreathing> body = mockStatic(NpcBreathing.class))
        {
            body.when(() -> NpcBreathing.bodyNeedsAir(npc)).thenReturn(true);
            assertEquals(NpcPreset.HUMAN, NpcPresetControls.selected(npc));
            body.when(() -> NpcBreathing.bodyNeedsAir(npc)).thenReturn(false);
            assertEquals(NpcPreset.NON_LIVING, NpcPresetControls.selected(npc));
            NpcPresetControls.select(npc, NpcPreset.PLAYER.ordinal());
            assertEquals(NpcPreset.PLAYER, NpcPresetControls.selected(npc));
        }
    }

    @Test
    void shipClassificationWinsOverVehicleAndPaintjobsPreserveManualSelection()
    {
        EntityCustomNpc npc = npc();
        FlanModelEntity model = mock(FlanModelEntity.class);
        IDriveableType definition = mock(IDriveableType.class);
        when(npc.modelData.getEntity(npc)).thenReturn(model);
        when(model.getInfoType()).thenReturn(definition);
        when(definition.getDriveableKind()).thenReturn(DriveableKind.VEHICLE);
        when(definition.isShip()).thenReturn(true);
        when(npc.modelData.getEntityName()).thenReturn(ResourceLocation.tryParse("wolffsmodnpcs:ship"));
        assertEquals(NpcPreset.SHIP, NpcPresetControls.selected(npc));
        NpcPresetControls.select(npc, NpcPreset.TURRET.ordinal());
        npc.modelData.extra.putInt(FlanModelEntity.PAINTJOB_KEY, 1);
        assertEquals(NpcPreset.TURRET, NpcPresetControls.selected(npc));
        when(npc.modelData.getEntityName()).thenReturn(ResourceLocation.tryParse("wolffsmodnpcs:other_ship"));
        assertEquals(NpcPreset.SHIP, NpcPresetControls.selected(npc));
    }

    @Test
    void aircraftPresetUsesHelicopterFlightAndCompatibleTacticsForRotorcraft()
    {
        EntityCustomNpc npc = npc();
        FlanModelEntity model = mock(FlanModelEntity.class);
        IDriveableType definition = mock(IDriveableType.class);
        when(npc.modelData.getEntity(npc)).thenReturn(model);
        when(model.getInfoType()).thenReturn(definition);
        when(definition.getDriveableKind()).thenReturn(DriveableKind.PLANE);
        when(definition.isHelicopter()).thenReturn(true);
        assertEquals(NpcPreset.PLANE, NpcPresetControls.selected(npc));
        assertEquals(com.wolffsmod.npcs.sim.NpcTuning.Flight.HELICOPTER.ordinal(), NpcPreset.PLANE.value(npc, new NpcPreset.Target(NpcPresetSetting.FLIGHT_TYPE, 1)));
        assertEquals(com.wolffsmod.npcs.sim.NpcTuning.Tactic.STRAFE.ordinal(), NpcPreset.PLANE.value(npc, new NpcPreset.Target(NpcPresetSetting.TACTIC, 0)));
    }
}
