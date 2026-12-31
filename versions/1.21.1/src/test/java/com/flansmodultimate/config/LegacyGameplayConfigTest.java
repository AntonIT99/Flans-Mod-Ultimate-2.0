package com.flansmodultimate.config;

import io.netty.buffer.Unpooled;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.ModConfigSpec.*;
import org.junit.jupiter.api.Test;

import net.minecraft.network.FriendlyByteBuf;

import java.lang.reflect.Constructor;
import java.lang.reflect.RecordComponent;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** The 1.7.10 gameplay settings restored in the common and client configs. */
class LegacyGameplayConfigTest
{
    @Test
    void defaultFlagpoleHeightIsTallerAndAcceptsOnlySupportedHeights()
    {
        assertSetting(ModCommonConfig.configSpec, 5, "Teams Settings", "defaultFlagpoleHeight");
        var spec = java.util.Objects.requireNonNull(ConfigSpecValues.valueSpec(ModCommonConfig.configSpec, List.of("Teams Settings", "defaultFlagpoleHeight")));
        assertTrue(spec.test(2) && spec.test(5) && spec.test(64));
        assertFalse(spec.test(1) || spec.test(65) || spec.test("5"));
    }

    @Test
    void vehicleThrottleDecayMultiplierKeepsTheFasterDefaultAndAcceptsOnlyItsRange()
    {
        assertSetting(ModCommonConfig.configSpec, 4D, "Vehicle Physics Settings", "vehicleThrottleDecayMultiplier");
        var spec = ConfigSpecValues.valueSpec(ModCommonConfig.configSpec, List.of("Vehicle Physics Settings", "vehicleThrottleDecayMultiplier"));
        assertTrue(spec.test(0D) && spec.test(1D) && spec.test(4D) && spec.test(100D));
        assertFalse(spec.test(-1D) || spec.test(101D) || spec.test(Double.NaN) || spec.test(Double.POSITIVE_INFINITY) || spec.test("4"));
    }

    @Test
    void distanceSettingsHaveBoundedDefaultsAndRejectUnsupportedValues()
    {
        assertSetting(ModCommonConfig.configSpec, 512, "Entity Tracking Settings", "driveableTrackingRange");
        assertSetting(ModCommonConfig.configSpec, 256, "Entity Tracking Settings", "flanNpcTrackingRange");
        for (String key : List.of("driveableTrackingRange", "flanNpcTrackingRange"))
        {
            var spec = ConfigSpecValues.valueSpec(ModCommonConfig.configSpec, List.of("Entity Tracking Settings", key));
            assertTrue(spec.test(16) && spec.test(512));
            assertFalse(spec.test(0) || spec.test(513) || spec.test("256"));
        }
        for (String key : List.of("driveableRenderDistanceMultiplier", "flanNpcRenderDistanceMultiplier"))
        {
            assertSetting(ModClientConfig.configSpec, 1D, "Entity Rendering Settings", key);
            var spec = ConfigSpecValues.valueSpec(ModClientConfig.configSpec, List.of("Entity Rendering Settings", key));
            assertTrue(spec.test(0.25D) && spec.test(4D));
            assertFalse(spec.test(0D) || spec.test(4.1D) || spec.test(Double.NaN) || spec.test(Double.POSITIVE_INFINITY));
        }
    }

    @Test
    void commonConfigDeclaresTheLegacySettingsWithTheirDefaults()
    {
        assertSetting(ModCommonConfig.configSpec, false, "General Settings", "parachutesCanBeHit");
        assertSetting(ModCommonConfig.configSpec, 20D, "General Settings", "maxPlayerHealth");
        assertSetting(ModCommonConfig.configSpec, true, "General Settings", "enableKillMessages");
        assertSetting(ModCommonConfig.configSpec, true, "General Settings", "showDistanceInKillMessage");
        assertSetting(ModCommonConfig.configSpec, false, "Gun Settings", "gunDevMode");
        assertSetting(ModCommonConfig.configSpec, 0, "Teams Settings", "bulletSnapshotMin");
        assertSetting(ModCommonConfig.configSpec, 50, "Teams Settings", "bulletSnapshotDivisor");

        ValueSpec min = ConfigSpecValues.valueSpec(ModCommonConfig.configSpec, List.of("Teams Settings", "bulletSnapshotMin"));
        assertTrue(min.test(100) && !min.test(101), "the legacy bltss command accepted 0 to 100");
        ValueSpec divisor = ConfigSpecValues.valueSpec(ModCommonConfig.configSpec, List.of("Teams Settings", "bulletSnapshotDivisor"));
        assertTrue(divisor.test(1000) && !divisor.test(1001), "the legacy bltss command accepted 0 to 1000");
    }

    /** Forge lists always accepted an empty list; NeoForge's defineList would replace it with the default. */
    @Test
    void commonListSettingsAcceptAnEmptyList()
    {
        for (String path : List.of("Penetration System Settings.blocks", "Digital Ammo System Settings.digitalAmmoSupplyBlocks", "World Physics Settings.dimensionGravityFactors",
            "World Physics Settings.dimensionDragFactors", "Vehicle Fuel Settings.fluidFuels", "Mod Compatibility Settings.foreignHitscanWeapons"))
        {
            var value = ConfigSpecValues.valueSpec(ModCommonConfig.configSpec, ConfigSpecValues.splitPath(path));
            assertNotNull(value, path + " is missing");
            assertTrue(value.test(List.of()), path + " rejects an empty list");
        }
    }

    @Test
    void clientConfigDeclaresTheHitMarkerAndTooltipSettings()
    {
        assertSetting(ModClientConfig.configSpec, true, "Item Descriptions", "showDetailedItemDescriptions");
        assertSetting(ModClientConfig.configSpec, true, "Hit Markers", "showHitMarker");
        for (String channel : List.of("hitMarkerRed", "hitMarkerGreen", "hitMarkerBlue", "hitMarkerAlpha"))
            assertSetting(ModClientConfig.configSpec, 1D, "Hit Markers", channel);
    }

    /** Every field must travel to the client in the order it is read back, or the snapshot shifts. */
    @Test
    void commonSnapshotSurvivesTheNetworkRoundTrip() throws ReflectiveOperationException
    {
        RecordComponent[] components = CommonConfigSnapshot.class.getRecordComponents();
        Object[] values = new Object[components.length];
        Class<?>[] types = new Class<?>[components.length];
        for (int i = 0; i < components.length; i++)
        {
            types[i] = components[i].getType();
            values[i] = sample(types[i], i);
        }
        values[0] = CommonConfigSnapshot.CURRENT_VERSION;
        Constructor<CommonConfigSnapshot> constructor = CommonConfigSnapshot.class.getDeclaredConstructor(types);
        CommonConfigSnapshot snapshot = constructor.newInstance(values);

        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        CommonConfigSnapshot.write(buffer, snapshot);
        assertEquals(snapshot, CommonConfigSnapshot.read(buffer));
        assertEquals(0, buffer.readableBytes());
    }

    /** A value of the component's type that differs from its neighbours, so a shifted field is noticed. */
    private static Object sample(Class<?> type, int index)
    {
        if (type == int.class)
            return index + 1;
        if (type == float.class)
            return index + 0.5F;
        if (type == double.class)
            return index + 0.25D;
        if (type == boolean.class)
            return index % 2 == 0;
        if (type == String.class)
            return "value" + index;
        if (type == List.class)
            return List.of("line" + index);
        if (type == AbilityConfigSnapshot.class)
            return new AbilityConfigSnapshot(3, 1.25D, 2.25D, 3.25D, true, false, 4.25D);
        if (type == SpeciesConfigSnapshot.class)
            return new SpeciesConfigSnapshot(EnumSpeciesChanges.AFTER_DEATH, EnumFreeSpeciesArmor.EVERYONE, false, List.of("example.com"));
        if (type == FlightConfigSnapshot.class)
            return new FlightConfigSnapshot(5.25D, true, 6);
        if (type == AmmoDetonationConfigSnapshot.class)
            return new AmmoDetonationConfigSnapshot(true, 12, 3);
        if (type.isEnum())
            return type.getEnumConstants()[index % type.getEnumConstants().length];
        throw new IllegalArgumentException("No sample for " + type);
    }

    private static void assertSetting(ModConfigSpec spec, Object expectedDefault, String... path)
    {
        ValueSpec value = ConfigSpecValues.valueSpec(spec, List.of(path));
        assertNotNull(value, String.join(".", path) + " is missing");
        assertEquals(expectedDefault, value.getDefault(), String.join(".", path));
    }
}
