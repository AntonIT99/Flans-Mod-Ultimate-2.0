package com.flansmodultimate.client.model;

import com.flansmod.client.model.ModelCustomArmour;
import com.flansmod.client.tmt.ModelRendererTurbo;
import com.flansmod.client.tmt.PositionTextureVertex;
import com.flansmod.client.tmt.TexturedPolygon;
import com.flansmodultimate.common.types.ArmorPatch;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.function.ToDoubleFunction;

import static org.junit.jupiter.api.Assertions.*;

/** Which faces of an armour model take the small image of an attachment, and which part of the image each corner shows. */
class ArmorPatchOverlayTest
{
    private static final float EPSILON = 1.0E-3F;
    /** Boxes keep their texture a tenth of a pixel inside the edges of a face, which stretches it by that much. */
    private static final float INSET = 0.15F;

    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    /** A box of 8 x 12 x 4 pixels, whose front shows x 4 to 12 and y 4 to 16 of a sheet of 64 x 32. */
    private static ModelRendererTurbo box()
    {
        ModelRendererTurbo box = new ModelRendererTurbo(new ModelCustomArmour(), 0, 0, 64, 32);
        box.addBox(-4F, 0F, -2F, 8, 12, 4);
        return box;
    }

    private static double range(TexturedPolygon face, ToDoubleFunction<PositionTextureVertex> value)
    {
        var summary = Arrays.stream(face.vertexPositions).mapToDouble(value).summaryStatistics();
        return summary.getMax() - summary.getMin();
    }

    @Test
    void onlyThePartOfAFaceInsideTheAreaIsDrawn()
    {
        ModelRendererTurbo[] drawn = new ArmorPatchOverlay(new ArmorPatch.Area(6F, 5F, 4F, 6F), ArmorPatchOverlay.LIFT).of(new ModelRendererTurbo[]{box(), null});

        assertEquals(1, drawn.length);
        assertEquals(1, drawn[0].getRenderPolygons().length);
        TexturedPolygon face = drawn[0].getRenderPolygons()[0];
        assertEquals(4, face.nVertices);
        assertEquals(4D, range(face, vertex -> vertex.vector3D.x), INSET);
        assertEquals(6D, range(face, vertex -> vertex.vector3D.y), INSET);
        assertEquals(1D, range(face, vertex -> vertex.texturePositionX), EPSILON);
        assertEquals(1D, range(face, vertex -> vertex.texturePositionY), EPSILON);
        for (PositionTextureVertex vertex : face.vertexPositions)
            assertEquals(2F + ArmorPatchOverlay.LIFT, Math.abs(vertex.vector3D.z), EPSILON, "the face must lie just outside of the box");
    }

    @Test
    void theFacesLieCloserToTheClothForANearViewer()
    {
        ModelCustomArmour model = new ModelCustomArmour();
        ArmorPatch.Area area = new ArmorPatch.Area(6F, 5F, 4F, 6F);
        ArmorPatchOverlay near = model.getPatchOverlay(area, 3D);

        assertSame(near, model.getPatchOverlay(area, 4D));
        assertNotSame(near, model.getPatchOverlay(area, 1D));
        assertNotSame(near, model.getPatchOverlay(area, 20D));
        TexturedPolygon face = near.of(new ModelRendererTurbo[]{box()})[0].getRenderPolygons()[0];
        assertEquals(2F + ArmorPatchOverlay.CLOSE_LIFT, Math.abs(face.vertexPositions[0].vector3D.z), EPSILON);
        assertTrue(ArmorPatchOverlay.liftAt(0D) > ArmorPatchOverlay.liftAt(1D), "a screen has coarser depth");
    }

    @Test
    void anAreaAcrossTwoFacesIsContinuedOnBoth()
    {
        ModelRendererTurbo[] drawn = new ArmorPatchOverlay(new ArmorPatch.Area(2F, 6F, 4F, 4F), ArmorPatchOverlay.LIFT).of(new ModelRendererTurbo[]{box()});

        TexturedPolygon[] faces = drawn[0].getRenderPolygons();
        // Each face, and a strip beyond the edge between the two.
        assertEquals(4, faces.length);
        for (TexturedPolygon face : List.of(faces[0], faces[2]))
            assertEquals(0.5D, range(face, vertex -> vertex.texturePositionX), INSET / 4D);
    }

    @Test
    void aPieceReachesBeyondTheEdgesOfTheFaceOnly()
    {
        // The left half of the front, up to its left, upper and lower edges.
        TexturedPolygon[] faces = new ArmorPatchOverlay(new ArmorPatch.Area(4F, 4F, 4F, 12F), ArmorPatchOverlay.LIFT).of(new ModelRendererTurbo[]{box()})[0].getRenderPolygons();
        TexturedPolygon whole = new TexturedPolygon(Arrays.stream(faces).flatMap(face -> Arrays.stream(face.vertexPositions)).toArray(PositionTextureVertex[]::new));

        assertEquals(4, faces.length, "the piece and a strip beyond three of its edges");
        assertEquals(12D, range(faces[0], vertex -> vertex.vector3D.y), EPSILON);
        assertEquals(12D + 2D * ArmorPatchOverlay.OVERHANG, range(whole, vertex -> vertex.vector3D.y), EPSILON);
        assertEquals(range(faces[0], vertex -> vertex.vector3D.x) + ArmorPatchOverlay.OVERHANG, range(whole, vertex -> vertex.vector3D.x), EPSILON);
        assertEquals(range(faces[0], vertex -> vertex.texturePositionY), range(whole, vertex -> vertex.texturePositionY), EPSILON);
    }

    @Test
    void anAreaNoFaceShowsDrawsNothing()
    {
        ArmorPatchOverlay overlay = new ArmorPatchOverlay(new ArmorPatch.Area(40F, 20F, 8F, 8F), ArmorPatchOverlay.LIFT);

        assertFalse(overlay.isCut());
        assertEquals(0, overlay.of(new ModelRendererTurbo[]{box()}).length);
        assertTrue(overlay.isCut());
        assertEquals(0F, overlay.getLargestFace());
    }

    @Test
    void theFacesFollowThePartAndAreCutOnce()
    {
        ModelRendererTurbo[] models = {box()};
        ArmorPatchOverlay overlay = new ArmorPatchOverlay(new ArmorPatch.Area(6F, 5F, 3F, 4F), ArmorPatchOverlay.LIFT);
        ModelRendererTurbo[] first = overlay.of(models);
        models[0].rotationPointY = 7F;
        models[0].rotateAngleX = 0.5F;
        models[0].showModel = false;

        assertSame(first, overlay.of(models));
        assertEquals(7F, first[0].rotationPointY);
        assertEquals(0.5F, first[0].rotateAngleX);
        assertFalse(first[0].showModel);
        assertEquals(5F / 16F, overlay.getLargestFace(), INSET / 16F);
    }
}
