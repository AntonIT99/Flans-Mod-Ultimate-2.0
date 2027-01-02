package com.flansmodultimate.common.types;

import com.flansmodultimate.common.driveables.AccessPoint;
import com.flansmodultimate.common.driveables.DriveableData;
import com.flansmodultimate.config.Category;
import com.flansmodultimate.content.ContentPack;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import com.flansmodultimate.util.StringOrNumberListMapAdapter;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.*;

/** What a definition or a category says about a ship in space, and the categories of the Star Wars fighters. */
class PlaneTypeSpaceTest
{
    private static final Gson GSON = new GsonBuilder().registerTypeAdapter(StringOrNumberListMapAdapter.targetType(), new StringOrNumberListMapAdapter()).create();

    @Test
    void anAircraftStaysInTheAtmosphereUnlessItSaysOtherwise()
    {
        PlaneType jet = read(file("jet"));
        assertFalse(jet.isCanReachOrbit());
        assertFalse(jet.isShotsInheritSpeed());
        assertEquals(0F, jet.getHyperdriveClass());
        assertEquals(0F, jet.getSpaceSpeedMglt());
    }

    @Test
    void aDefinitionSaysWhatAShipCanDo()
    {
        PlaneType ship = read(file("ship", "CanReachOrbit True", "SpaceSpeedMglt 75", "HyperdriveClass 0.5", "ShotsInheritSpeed True"));
        assertTrue(ship.isCanReachOrbit());
        assertTrue(ship.isShotsInheritSpeed());
        assertEquals(0.5F, ship.getHyperdriveClass());
        assertEquals(75F, ship.getSpaceSpeedMglt());
        assertEquals(2F, read(file("ship", "HyperdriveClass 2")).getHyperdriveClass(), "counts without an orbit too");
    }

    @Test
    void droneFlightAndRotorsRuleHoveringOut()
    {
        assertTrue(read(file("ship", "HasHover True")).canHover());
        assertFalse(read(file("jet")).canHover());
        assertFalse(read(file("drone", "HasHover True", "RemoteDrone True")).canHover());
        assertFalse(read(file("helicopter", "HasHover True", "Mode HELI")).canHover());
    }

    @Test
    void onlyAnAircraftThatHoversKeepsItselfOffTheGround()
    {
        assertTrue(read(file("ship", "HasHover True", "HasCrashPrevention True")).isHasCrashPrevention());
        assertFalse(read(file("ship", "HasCrashPrevention True")).isHasCrashPrevention(), "could not stop where it is too late");
        assertFalse(read(file("ship", "HasHover True")).isHasCrashPrevention());
    }

    @Test
    void aDefinitionNamesTheRoomsInsideAndTheWayIn()
    {
        PlaneType ship = read(file("ship", "RoomsPlan fury", "AccessPoint -216 -22 0 -160 18 0"));
        assertEquals("fury", ship.getRoomsPlan());
        assertEquals(new AccessPoint(new Vec3(-13.5D, -1.375D, 0D), new Vec3(-10D, 1.125D, 0D)), ship.getAccessPoint());

        assertEquals("", read(file("jet")).getRoomsPlan());
        assertNull(read(file("jet")).getAccessPoint());
        assertNull(read(file("ship", "AccessPoint a b c d e f")).getAccessPoint());
        assertNull(read(file("ship", "AccessPoint 0 0 0 0 16 0")).getAccessPoint(), "nobody could walk up there");
    }

    @Test
    void someShipsOnlyComeDownFromOrbit()
    {
        assertTrue(read(file("ship", "CanReachOrbit True")).isCanClimbToOrbit());
        PlaneType diver = read(file("ship", "CanReachOrbit True", "CanClimbToOrbit False"));
        assertTrue(diver.isCanReachOrbit(), "still a ship");
        assertFalse(diver.isCanClimbToOrbit());
    }

    @Test
    void onlyAnAircraftThatHoversCanWalk()
    {
        PlaneType walker = read(file("walker", "HasHover True", "WalkSpeedKmh 15", "WheelPosition 0 -20 0 -10 tailWheel", "WheelPosition 1 13 0 12 coreWheel"));
        assertEquals(15F, walker.getWalkSpeedKmh());
        assertEquals(0.75D, walker.getWalkTrack(), 1.0E-6D, "the widest legs, in blocks");
        assertEquals(0F, read(file("walker", "WalkSpeedKmh 15")).getWalkSpeedKmh());
        assertEquals(0F, read(file("walker", "HasHover True")).getWalkSpeedKmh());
    }

    @Test
    void onlyAWalkerWithAnAutopilotIsACompanion()
    {
        assertTrue(read(file("droid", "HasHover True", "HasAutopilot True", "WalkSpeedKmh 15", "IsCompanion True")).isCompanion());
        assertFalse(read(file("droid", "HasHover True", "HasAutopilot True", "WalkSpeedKmh 15")).isCompanion());
        assertFalse(read(file("droid", "HasHover True", "WalkSpeedKmh 15", "IsCompanion True")).isCompanion());
        assertFalse(read(file("droid", "HasHover True", "HasAutopilot True", "IsCompanion True")).isCompanion());
    }

    @Test
    void onlyAHyperdriveHoldsHyperdriveFuel()
    {
        assertEquals(0, read(file("jet", "HyperdriveTankSize 500")).getHyperdriveTankSize());
        assertEquals(1000, read(file("ship", "CanReachOrbit True", "HyperdriveClass 1")).getHyperdriveTankSize());
        assertEquals(500, read(file("ship", "CanReachOrbit True", "HyperdriveClass 1", "HyperdriveTankSize 500")).getHyperdriveTankSize());
    }

    @Test
    void theHyperdriveKeepsItsFuelApartFromTheTank() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
        PlaneType ship = read(file("ship", "CanReachOrbit True", "HyperdriveClass 1", "FuelTankSize 300"));
        DriveableData data = new DriveableData(ship, RegistryAccess.EMPTY);
        data.setFuelInTank(200F);
        data.setHyperdriveFuel(5000F);
        assertEquals(1000F, data.getHyperdriveFuel());
        data.setHyperdriveFuel(640F);
        CompoundTag saved = data.save(new CompoundTag());
        assertEquals(640F, saved.getCompound(DriveableData.NBT_DATA).getFloat(DriveableData.NBT_HYPERDRIVE_FUEL), "where a jump takes its price");
        DriveableData loaded = new DriveableData(ship, saved, RegistryAccess.EMPTY);
        assertEquals(200F, loaded.getFuelInTank());
        assertEquals(640F, loaded.getHyperdriveFuel());

        PlaneType jet = read(file("jet", "FuelTankSize 300"));
        assertFalse(new DriveableData(jet, RegistryAccess.EMPTY).save(new CompoundTag()).getCompound(DriveableData.NBT_DATA).contains(DriveableData.NBT_HYPERDRIVE_FUEL));
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "NaN", "Infinity", "fast"})
    void anImpossibleNumberIsLeftOut(String value)
    {
        PlaneType ship = read(file("ship", "CanReachOrbit True", "SpaceSpeedMglt " + value, "HyperdriveClass " + value));
        assertEquals(0F, ship.getHyperdriveClass());
        assertEquals(0F, ship.getSpaceSpeedMglt());
    }

    @ParameterizedTest
    @CsvSource({"xwing, 1050, 2, 100, 1", "starwarsbattle_xwing, 1050, 2, 100, 1", "tiefighter, 1200, 2.3, 100, 0", "legacymanustiefighter, 1200, 2.3, 100, 0", "tieinterceptor, 1250, 2.6, 110, 0",
        "legacymanustieinter, 1250, 2.6, 110, 0"})
    void theCategoriesReachEveryFighter(String shortName, String speed, float turning, float mglt, float hyperdrive) throws IOException
    {
        TypeFile file = file(shortName);
        for (Category category : categoriesOf(shortName))
            file.addCategoryConfigMap(category, shortName);
        assertEquals(Float.parseFloat(speed), Float.parseFloat(file.getConfigLines("RealMaxSpeedKmh").get(0)));
        PlaneType fighter = read(file);
        assertTrue(fighter.isCanReachOrbit());
        assertTrue(fighter.isHasHover());
        assertTrue(fighter.isShotsInheritSpeed());
        assertEquals(turning, fighter.getLookUpModifier());
        assertEquals(turning, fighter.getTurnLeftModifier());
        assertEquals(turning, fighter.getRollRightModifier());
        assertEquals(mglt, fighter.getSpaceSpeedMglt());
        assertEquals(hyperdrive, fighter.getHyperdriveClass());
    }

    private static List<Category> categoriesOf(String shortName) throws IOException
    {
        List<Category> found = new ArrayList<>();
        try (Reader reader = new InputStreamReader(Objects.requireNonNull(PlaneTypeSpaceTest.class.getResourceAsStream("/config/plane_categories.json")), StandardCharsets.UTF_8))
        {
            JsonObject categories = GSON.fromJson(reader, JsonObject.class);
            for (var entry : categories.entrySet())
            {
                JsonElement items = entry.getValue().isJsonObject() ? entry.getValue().getAsJsonObject().get("items") : null;
                if (items == null || !items.toString().contains('"' + shortName + '"'))
                    continue;
                Category category = GSON.fromJson(entry.getValue(), Category.class);
                category.setName(entry.getKey());
                category.setType(EnumType.PLANE);
                found.add(category);
            }
        }
        assertFalse(found.isEmpty(), "No category for " + shortName);
        return found;
    }

    private static PlaneType read(TypeFile file)
    {
        PlaneType type = new PlaneType();
        type.read(file);
        return type;
    }

    private static TypeFile file(String shortName, String... lines)
    {
        List<String> definition = new ArrayList<>(List.of("ShortName " + shortName, "Driver 0 0 0"));
        definition.addAll(List.of(lines));
        return new TypeFile(shortName, EnumType.PLANE, new ContentPack("test", Path.of("build", "test-packs", "test")), definition);
    }
}
