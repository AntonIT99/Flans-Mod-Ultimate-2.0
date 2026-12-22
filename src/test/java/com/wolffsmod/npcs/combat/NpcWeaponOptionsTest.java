package com.wolffsmod.npcs.combat;

import com.wolffsmod.npcs.combat.NpcWeaponOptions.Feature;
import org.junit.jupiter.api.Test;

import net.minecraft.nbt.CompoundTag;

import java.util.EnumSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class NpcWeaponOptionsTest
{
    /**
     * Display states of the model, a frozen turret, extra chunk ticking, running out of ammunition, drawn hitboxes, taking driveables, a firing range other than its own, immunity to its
     * own blast, being held still or left alone and the switches Teams bots brought to every NPC are never what an untouched NPC wants.
     */
    private static final Set<Feature> STARTS_DISABLED = EnumSet.of(Feature.SECONDARY_BANK, Feature.INVULNERABLE, Feature.TURRET_LOCKED, Feature.DOORS_OPEN, Feature.GEAR_UP, Feature.WINGS_FOLDED,
        Feature.FULL_THROTTLE, Feature.STAY_ACTIVE, Feature.PATH_DEBUG, Feature.CONSUME_AMMO, Feature.HITBOX_OUTLINES, Feature.MELEE_DUAL_WIELD, Feature.ADVANCED_SEARCH_INTERVALS,
        Feature.STAGGER_NEAR_SEARCH, Feature.FITTING_SLOT_AMMO, Feature.AIM_DEBUG, Feature.UNMANNED_GUNS_FIRE, Feature.RETURN_WHEN_INACTIVE, Feature.WEAPON_FIRING_RANGE, Feature.NON_LETHAL,
        Feature.SUPPRESSIBLE, Feature.ALLY_NAME_TAGS, Feature.GUN_STABILISER, Feature.KEEP_CORPSE, Feature.WAIT_FOR_SIGNAL, Feature.OWN_BLAST_IMMUNE, Feature.NEVER_TARGETED, Feature.FROZEN, Feature.SPARE_VEHICLE_AMMO);

    @Test
    void driverGunChoiceSurvivesSaveAndReload()
    {
        NpcWeaponOptions options = new NpcWeaponOptions();
        options.set(Feature.DRIVER_GUNS, false);
        CompoundTag tag = new CompoundTag();
        options.save(tag);
        NpcWeaponOptions restored = new NpcWeaponOptions();
        restored.load(tag);
        assertFalse(restored.enabled(Feature.DRIVER_GUNS));
    }

    @Test
    void physicalReturnChoiceSurvivesSaveAndReload()
    {
        NpcWeaponOptions options = new NpcWeaponOptions();
        options.set(Feature.RETURN_HOME_TELEPORT, false);
        CompoundTag tag = new CompoundTag();
        options.save(tag);
        NpcWeaponOptions restored = new NpcWeaponOptions();
        restored.load(tag);
        assertFalse(restored.enabled(Feature.RETURN_HOME_TELEPORT));
    }

    @Test
    void oldNpcSavesEnableTheUsefulFeaturesAndSelectThePrimaryBank()
    {
        NpcWeaponOptions options = new NpcWeaponOptions();
        for (Feature feature : Feature.values())
        {
            // Only switches that would change an untouched NPC's behavior against the builder's intent start disabled.
            if (STARTS_DISABLED.contains(feature))
                assertFalse(options.enabled(feature), feature.name());
            else
                assertTrue(options.enabled(feature), feature.name());
        }
    }

    @Test
    void gearPutUpBeforeDynamicGearStaysUpWhileGearLeftDownBecomesDynamic()
    {
        CompoundTag up = new CompoundTag();
        up.putBoolean(Feature.GEAR_UP.name(), true);
        CompoundTag npc = new CompoundTag();
        npc.put(NpcWeaponOptions.NBT_KEY, up);
        NpcWeaponOptions options = new NpcWeaponOptions();
        options.load(npc);
        assertFalse(options.enabled(Feature.GEAR_DYNAMIC));
        assertTrue(options.enabled(Feature.GEAR_UP));
        up.putBoolean(Feature.GEAR_UP.name(), false);
        options.load(npc);
        assertTrue(options.enabled(Feature.GEAR_DYNAMIC));
        // Once saved, the dynamic switch is what counts.
        up.putBoolean(Feature.GEAR_DYNAMIC.name(), false);
        options.load(npc);
        assertFalse(options.enabled(Feature.GEAR_DYNAMIC));
    }

    @Test
    void theModelWeaponSwitchKeepsWhatWasSavedUnderItsEarlierName()
    {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("WEAPON_STATS", false);
        CompoundTag npc = new CompoundTag();
        npc.put(NpcWeaponOptions.NBT_KEY, tag);
        NpcWeaponOptions options = new NpcWeaponOptions();
        options.load(npc);
        assertFalse(options.enabled(Feature.MODEL_WEAPON_STATS));
        // Once saved under the current name, that name is what counts.
        tag.putBoolean("MODEL_WEAPON_STATS", true);
        options.load(npc);
        assertTrue(options.enabled(Feature.MODEL_WEAPON_STATS));
    }

    @Test
    void disabledFeaturesAndSecondarySelectionSurviveSavingAndCloning()
    {
        NpcWeaponOptions options = new NpcWeaponOptions();
        options.set(Feature.PROJECTILES, false);
        options.set(Feature.TYPE_PROPERTIES, false);
        options.set(Feature.FIRE_SOUNDS, false);
        options.set(Feature.ITEM_ARMOR, false);
        options.set(Feature.ARMOR_POTION_EFFECTS, false);
        options.set(Feature.WEAPON_ANIMATIONS, false);
        options.set(Feature.SECONDARY_BANK, true);
        CompoundTag npc = new CompoundTag();
        npc.putInt("pDamage", 19);
        options.save(npc);
        NpcWeaponOptions clone = new NpcWeaponOptions();
        clone.load(npc.copy());
        assertFalse(clone.enabled(Feature.PROJECTILES));
        assertFalse(clone.enabled(Feature.TYPE_PROPERTIES));
        assertFalse(clone.enabled(Feature.FIRE_SOUNDS));
        assertFalse(clone.enabled(Feature.ITEM_ARMOR));
        assertFalse(clone.enabled(Feature.ARMOR_POTION_EFFECTS));
        assertFalse(clone.enabled(Feature.WEAPON_ANIMATIONS));
        assertTrue(clone.enabled(Feature.ITEM_WEAPONS));
        assertTrue(clone.enabled(Feature.ARMOR_ANIMATIONS));
        assertTrue(clone.enabled(Feature.SECONDARY_BANK));
        assertTrue(clone.enabled(Feature.BALLISTIC_AIM));
        assertEquals(19, npc.getInt("pDamage"));
    }

    @Test
    void legacySoundSwitchMigratesAndExplicitChannelSettingsWin()
    {
        CompoundTag root = new CompoundTag();
        CompoundTag settings = new CompoundTag();
        settings.putBoolean("FLAN_SOUNDS", false);
        settings.putBoolean("RELOAD_SOUNDS", true);
        root.put(NpcWeaponOptions.NBT_KEY, settings);
        NpcWeaponOptions options = new NpcWeaponOptions();
        options.load(root);
        assertFalse(options.enabled(Feature.FIRE_SOUNDS));
        assertTrue(options.enabled(Feature.RELOAD_SOUNDS));
        assertFalse(options.enabled(Feature.THROW_SOUNDS));
        assertFalse(options.enabled(Feature.MODEL_SOUNDS));
        assertFalse(options.enabled(Feature.MELEE_SOUNDS));
        // The former switch only governed sounds.
        assertTrue(options.enabled(Feature.RELOAD_CYCLE));
        assertTrue(options.enabled(Feature.GUN_RELOAD_ANIMATION));
        options.set(Feature.THROW_SOUNDS, true);
        options.save(root);
        assertFalse(root.getCompound(NpcWeaponOptions.NBT_KEY).contains("FLAN_SOUNDS"));
        NpcWeaponOptions clone = new NpcWeaponOptions();
        clone.load(root);
        assertFalse(clone.enabled(Feature.FIRE_SOUNDS));
        assertTrue(clone.enabled(Feature.RELOAD_SOUNDS));
        assertTrue(clone.enabled(Feature.THROW_SOUNDS));
        assertFalse(clone.enabled(Feature.MODEL_SOUNDS));
    }

    @Test
    void partialSettingsFromOlderVersionsKeepDefaultsForNewFeatures()
    {
        CompoundTag root = new CompoundTag();
        CompoundTag old = new CompoundTag();
        old.putBoolean("PROJECTILES", false);
        old.putString("GRENADES", "invalid");
        root.put(NpcWeaponOptions.NBT_KEY, old);
        NpcWeaponOptions options = new NpcWeaponOptions();
        options.load(root);
        assertFalse(options.enabled(Feature.PROJECTILES));
        assertTrue(options.enabled(Feature.GRENADES));
        assertTrue(options.enabled(Feature.LEAD_TARGET));
        assertTrue(options.enabled(Feature.TYPE_PROPERTIES));
        options.load(new CompoundTag());
        assertTrue(options.enabled(Feature.PROJECTILES));
    }

    @Test
    void theMasterSwitchHoldsEverySwitchOffWithoutLosingWhatItWasGiven()
    {
        NpcWeaponOptions options = new NpcWeaponOptions();
        options.set(Feature.CONSUME_AMMO, true);
        options.set(Feature.MOD_FEATURES, false);
        for (Feature feature : Feature.values())
            assertFalse(options.enabled(feature), feature.name());
        assertTrue(options.stored(Feature.CONSUME_AMMO));
        assertTrue(options.stored(Feature.PROJECTILES));
        assertFalse(options.stored(Feature.SECONDARY_BANK));
        options.set(Feature.MOD_FEATURES, true);
        assertTrue(options.enabled(Feature.CONSUME_AMMO));
        assertTrue(options.enabled(Feature.PROJECTILES));
        assertFalse(options.enabled(Feature.SECONDARY_BANK));
    }

    @Test
    void anNpcHeldToCustomNpcsIsSavedWithTheSwitchesItWasGiven()
    {
        NpcWeaponOptions options = new NpcWeaponOptions();
        options.set(Feature.CONSUME_AMMO, true);
        options.set(Feature.PROJECTILES, false);
        options.set(Feature.MOD_FEATURES, false);
        CompoundTag tag = new CompoundTag();
        options.save(tag);
        NpcWeaponOptions restored = new NpcWeaponOptions();
        restored.load(tag);
        assertFalse(restored.enabled(Feature.MOD_FEATURES));
        assertTrue(restored.stored(Feature.CONSUME_AMMO));
        assertFalse(restored.stored(Feature.PROJECTILES));
        restored.set(Feature.MOD_FEATURES, true);
        assertTrue(restored.enabled(Feature.CONSUME_AMMO));
        assertFalse(restored.enabled(Feature.PROJECTILES));
    }
}
