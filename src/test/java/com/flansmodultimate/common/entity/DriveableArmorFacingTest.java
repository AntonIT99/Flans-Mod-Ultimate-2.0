package com.flansmodultimate.common.entity;

import com.flansmodultimate.common.driveables.DriveableData;
import com.flansmodultimate.common.driveables.DriveablePart;
import com.flansmodultimate.common.driveables.EnumDriveablePart;
import com.flansmodultimate.common.driveables.armor.EnumArmorFacing;
import com.flansmodultimate.common.raytracing.hits.DriveableHit;
import com.flansmodultimate.common.types.DriveableType;
import com.flansmodultimate.common.types.EnumType;
import com.flansmodultimate.common.types.PlaneType;
import com.flansmodultimate.common.types.TypeFile;
import com.flansmodultimate.common.types.VehicleType;
import com.flansmodultimate.content.ContentPack;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.Vec3;

import java.nio.file.Path;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Which armour a hit on each end and flank meets. Both kinds are authored with the front at +X and the left at -Z. */
class DriveableArmorFacingTest
{
    private static final List<String> DEFINITION = List.of("ShortName testFacing", "SetupPart core 100 -32 0 -8 64 16 16", "SetupPart nose 100 32 0 -8 16 16 16",
        "SetupPart tail 100 -48 0 -8 16 16 16", "SetupPart leftWing 100 -16 0 -48 32 16 40", "SetupPart rightWing 100 -16 0 8 32 16 40", "ArmorFrontMm 50", "ArmorSideMm 20",
        "ArmorRearMm 10");

    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @ParameterizedTest
    @CsvSource({"true, NOSE, FRONT, 50", "true, TAIL, REAR, 10", "true, LEFT_WING, LEFT, 20", "true, RIGHT_WING, RIGHT, 20", "false, NOSE, FRONT, 50", "false, TAIL, REAR, 10",
        "false, LEFT_WING, LEFT, 20", "false, RIGHT_WING, RIGHT, 20"})
    void shotsAndBlastsMeetTheArmorOfTheSideTheyComeFrom(boolean plane, EnumDriveablePart part, EnumArmorFacing facing, float armor)
    {
        try (EntityTestWorld world = new EntityTestWorld())
        {
            Driveable driveable = plane ? new Plane(EntityType.ARMOR_STAND, world.level) : new Vehicle(EntityType.ARMOR_STAND, world.level);
            DriveableType type = plane ? new PlaneType() : new VehicleType();
            type.load(new TypeFile("facing", plane ? EnumType.PLANE : EnumType.VEHICLE, new ContentPack("test", Path.of("build", "test-packs", "test")), DEFINITION));
            Map<EnumDriveablePart, DriveablePart> parts = new EnumMap<>(EnumDriveablePart.class);
            type.getHealth().forEach((name, box) -> parts.put(name, new DriveablePart(name, box)));
            driveable.configType = type;
            driveable.driveableData = mock(DriveableData.class);
            when(driveable.driveableData.getParts()).thenReturn(parts);
            when(driveable.driveableData.getPart(any())).thenAnswer(call -> parts.get(call.<EnumDriveablePart>getArgument(0)));

            Vec3 middle = driveable.modelLocalToWorld(driveable.partBoxModelLocal(type.getHealth().get(EnumDriveablePart.CORE)).getCenter());
            Vec3 outwards = driveable.modelLocalToWorld(driveable.partBoxModelLocal(type.getHealth().get(part)).getCenter()).subtract(middle).normalize();
            Vec3 outside = middle.add(outwards.scale(5D));

            DriveableHit hit = (DriveableHit) driveable.attackFromBullet(outside, outwards.scale(-4D)).get(0);
            assertEquals(part, hit.getPart());
            assertEquals(facing, hit.getFacing());
            assertEquals(armor, type.getResolvedArmor().resolveHit(part, hit.getFacing(), hit.getLocalProjectileDirection(), 80D).effectiveArmorMm(), 1.0E-3F);
            assertEquals(1D, driveable.modelLocalDirectionToWorld(driveable.armorFrameToModelLocal(facing.outwardNormal())).dot(outwards), 1.0E-6D, "the struck face looks at the shooter");
            assertEquals(facing, driveable.resolveExplosionTargets(outside).get(0).facing());
        }
    }
}
