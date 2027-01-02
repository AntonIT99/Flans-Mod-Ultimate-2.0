package com.flansmodultimate.common.types;

import com.flansmodultimate.config.Category;
import com.flansmodultimate.content.ContentPack;
import org.junit.jupiter.api.Test;

import net.minecraft.world.phys.Vec3;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class VehicleTypeSteeringTest
{
    @Test
    void labjacRepairAliasesAndDurationAreParsed()
    {
        assertTrue(vehicle("Driver 0 0 0").isCanRepair());
        assertFalse(vehicle("canRepair false").isCanRepair());
        assertFalse(vehicle("NewRepairSystem false").isCanRepair());
        assertEquals(200, vehicle("Driver 0 0 0").getRepairTime());
        assertEquals(800, vehicle("Driver 0 0 0").getShipRepairTime());
        assertEquals(400, vehicle("ShipRepairTime 400").getShipRepairTime());
        assertEquals(40, vehicle("RepairTime 40").getRepairTime());
        assertEquals(1, vehicle("RepairTime -20").getRepairTime());
        assertEquals(0F, vehicle("Driver 0 0 0").getRepairRange());
        assertEquals(8F, vehicle("RepairRange 8").getRepairRange());
        assertEquals(0F, vehicle("RepairRange -3").getRepairRange());
        assertEquals(32F, vehicle("RepairRange 500").getRepairRange());
        assertEquals(0F, vehicle("Driver 0 0 0").getSupplyRange());
        assertEquals(10F, vehicle("SupplyRange 10").getSupplyRange());
        assertEquals(32F, vehicle("SupplyRange 500").getSupplyRange());
    }

    @Test
    void towPointsAreGivenInModelUnits()
    {
        VehicleType plain = vehicle("Driver 0 0 0");
        assertNull(plain.getTowHook());
        assertNull(plain.getTowEye());
        VehicleType truck = vehicle("TowHook -40 8 0", "TowCapacity 2000");
        assertEquals(new Vec3(-2.5D, 0.5D, 0D), truck.getTowHook());
        assertEquals(2000F, truck.getTowCapacityKg());
        VehicleType gun = vehicle("TowEye -32 4 0", "TowLift 8", "TowDeployTime 5");
        assertEquals(new Vec3(-2D, 0.25D, 0D), gun.getTowEye());
        assertEquals(0.5F, gun.getTowLift());
        assertEquals(0F, plain.getTowLift());
        assertEquals(100, gun.getTowDeployTicks());
    }

    @Test
    void onlyADefinitionThatSaysSoIsAWalker()
    {
        assertTrue(vehicle("Tank true", "Walker true").isWalker());
        assertFalse(vehicle("Tank true").isWalker());
    }

    @Test
    void onlyAWalkerWithAJumpHeightLeaps()
    {
        assertEquals(3F, vehicle("Walker true", "JumpHeight 3").getJumpHeight());
        assertEquals(0F, vehicle("Walker true").getJumpHeight());
        assertEquals(0F, vehicle("JumpHeight 3").getJumpHeight());
        assertEquals(0F, vehicle("Walker true", "JumpHeight -2").getJumpHeight());
    }

    @Test
    void categoryRateAppliesOverAnExistingLegacyDefinition()
    {
        TypeFile file = new TypeFile("steering", EnumType.VEHICLE, new ContentPack("test", Path.of("build", "test-packs", "test")),
            List.of("Driver 0 0 0", "Tank true", "TurnLeftSpeed 0.35", "TurnRightSpeed 0.35"));
        Category category = new Category(EnumType.VEHICLE, "Test tank");
        category.setProperties(Map.of("RealTurnRateDegPerSec", List.of("12")));
        file.addCategoryConfigMap(category, "steering");
        VehicleType type = new VehicleType();
        type.read(file);
        assertTrue(type.usesRealTurnRate(false, false, type.isTank()));
        assertEquals(12F, type.getRealTurnRateDegPerSec());
        assertEquals(0.35F, type.getTurnLeftModifier());
    }

    @Test
    void realRateOverridesLegacySteeringWithoutRequiringAPropulsionProfile()
    {
        VehicleType type = vehicle("RealTurnRateDegPerSec 12", "TurnLeftSpeed 0.01", "TurnRightSpeed 2");
        assertEquals(12F, type.getRealTurnRateDegPerSec());
        assertTrue(type.usesRealTurnRate(false, false, true));
        assertFalse(type.usesRealTurnRate(true, false, true), "forced legacy retains its original formula");
        assertFalse(type.usesRealTurnRate(false, true, true), "crew-pushed steering stays separate");
        assertFalse(type.getResolvedPhysics().hasGroundPropulsion());
        assertEquals(0.01F, type.getTurnLeftModifier());
        assertEquals(2F, type.getTurnRightModifier());
    }

    @Test
    void rollingRateRequiresARealReferenceSpeed()
    {
        assertFalse(vehicle("RealTurnRateDegPerSec 12").usesRealTurnRate(false, false, false));
        assertTrue(vehicle("RealTurnRateDegPerSec 12", "RealMaxSpeedKmh 38").usesRealTurnRate(false, false, false));
    }

    @Test
    void absentInvalidAndAliasedValuesPreserveCompatibility()
    {
        assertFalse(vehicle().usesRealTurnRate(false, false, true));
        for (String value : List.of("0", "-1", "NaN", "Infinity"))
            assertFalse(vehicle("RealTurnRateDegPerSec " + value).usesRealTurnRate(false, false, true));
        assertEquals(12F, vehicle("turnratedegpersec 12").getRealTurnRateDegPerSec());
        assertEquals(14F, vehicle("TurnRateDegPerSec 12", "RealTurnRateDegPerSec 14").getRealTurnRateDegPerSec());
        assertEquals(0F, vehicle("TurnRateDegPerSec 12", "RealTurnRateDegPerSec NaN").getRealTurnRateDegPerSec());
    }

    private static VehicleType vehicle(String... lines)
    {
        List<String> definition = new ArrayList<>(List.of("Driver 0 0 0"));
        definition.addAll(List.of(lines));
        VehicleType type = new VehicleType();
        type.read(new TypeFile("steering", EnumType.VEHICLE, new ContentPack("test", Path.of("build", "test-packs", "test")), definition));
        return type;
    }
}
