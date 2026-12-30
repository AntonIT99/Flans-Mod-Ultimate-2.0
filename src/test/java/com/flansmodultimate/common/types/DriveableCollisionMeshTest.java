package com.flansmodultimate.common.types;

import com.flansmodultimate.common.driveables.EnumDriveablePart;
import com.flansmodultimate.common.driveables.collision.CollisionMesh;
import com.flansmodultimate.common.driveables.collision.DriveableCollisionProfile;
import com.flansmodultimate.content.ContentPack;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class DriveableCollisionMeshTest
{
    private static final String CORNERS = " [0,0,0] [0,0,0] [0,0,0] [0,0,0] [0,0,0] [0,0,0] [0,0,0] [0,0,0]";

    @Test
    void shapesBelongToTheNamedPartOrToTheHull()
    {
        PlaneType type = read("AddCollisionMesh [0,-16,0] [16,16,16]" + CORNERS, "AddCollisionMesh [0,-16,16] [16,16,64]" + CORNERS + " leftWing",
            "AddCollisionMesh [0,-16,0] [16,16,16]" + CORNERS + " noSuchPart", "AddTurretCollisionMesh [0,-16,0] [16,16,16]" + CORNERS);

        assertEquals(List.of(EnumDriveablePart.CORE, EnumDriveablePart.LEFT_WING, EnumDriveablePart.CORE, EnumDriveablePart.TURRET),
            type.getCollisionMeshes().stream().map(CollisionMesh::part).toList());
    }

    @Test
    void shapesOfAnAircraftLieWhereItsPartBoxesDo()
    {
        // Shapes are written in model coordinates, bow at negative X and Y down; part boxes have the bow at positive X and Y up.
        PlaneType shaped = read("FancyCollision True", "AddCollisionMesh [-64,-32,16] [48,24,80]" + CORNERS + " leftWing");
        PlaneType boxed = read("SetupPart leftWing 100 16 8 -96 48 24 80");

        DriveableCollisionProfile.Shape shape = shaped.getCollisionProfile().getShapes().get(0);
        DriveableCollisionProfile.Shape box = boxed.getCollisionProfile().getShapes().stream().filter(part -> part.getPart() == EnumDriveablePart.LEFT_WING).findFirst().orElseThrow();
        assertEquals(box.getMinX(), shape.getMinX(), 1.0E-6D);
        assertEquals(box.getMaxX(), shape.getMaxX(), 1.0E-6D);
        assertEquals(box.getMinY(), shape.getMinY(), 1.0E-6D);
        assertEquals(box.getMaxY(), shape.getMaxY(), 1.0E-6D);
        assertEquals(box.getMinZ(), shape.getMinZ(), 1.0E-6D);
        assertEquals(box.getMaxZ(), shape.getMaxZ(), 1.0E-6D);
    }

    private static PlaneType read(String... lines)
    {
        PlaneType type = new PlaneType();
        type.read(new TypeFile("shapes", EnumType.PLANE, new ContentPack("test", Path.of("build", "test-packs", "shapes")), List.of(lines)));
        return type;
    }
}
