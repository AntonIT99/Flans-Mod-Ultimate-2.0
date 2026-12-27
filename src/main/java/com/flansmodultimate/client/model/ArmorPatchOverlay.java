package com.flansmodultimate.client.model;

import com.flansmod.client.tmt.ModelRendererTurbo;
import com.flansmod.client.tmt.PositionTextureVertex;
import com.flansmod.client.tmt.TexturedPolygon;
import com.flansmodultimate.common.types.ArmorPatch;
import lombok.RequiredArgsConstructor;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * The faces of an armour model that show one rectangle of its texture sheet, cut to that rectangle and mapped to a small image
 * of their own. Drawing them over the model puts an armour attachment onto the cloth without a second texture sheet. The faces
 * are found once, for each array of parts when it is first drawn, and follow the parts they are cut from.
 */
@RequiredArgsConstructor
public final class ArmorPatchOverlay
{
    /** Pixels of the model the faces lie above the cloth, so that they do not flicker with it. */
    static final float LIFT = 0.03F;
    private static final double EPSILON = 1.0E-4D;

    private final ArmorPatch.Area area;
    private final Map<ModelRendererTurbo[], Parts> parts = new IdentityHashMap<>();
    private float largestFace;

    /** The parts that show the area, and their faces that do, in the same order. */
    @SuppressWarnings("java:S6218") // Never compared; it only keeps the two arrays together.
    private record Parts(ModelRendererTurbo[] sources, ModelRendererTurbo[] overlays)
    {}

    /** A corner of a face, with its place in the area as 0 to 1. */
    private record Corner(double x, double y, double z, double u, double v)
    {
        private Corner towards(Corner other, double share)
        {
            return new Corner(x + (other.x - x) * share, y + (other.y - y) * share, z + (other.z - z) * share, u + (other.u - u) * share, v + (other.v - v) * share);
        }
    }

    /** @return the faces to draw in the place of an array of model parts, placed as those are now; empty when none shows the area */
    public ModelRendererTurbo[] of(ModelRendererTurbo[] models)
    {
        Parts found = parts.computeIfAbsent(models, this::cut);
        for (int i = 0; i < found.overlays.length; i++)
            follow(found.sources[i], found.overlays[i]);
        return found.overlays;
    }

    /** @return whether the faces have been looked for, which happens as they are first drawn */
    public boolean isCut()
    {
        return !parts.isEmpty();
    }

    /** @return the length of the largest face in blocks, 0 when nothing drawn so far shows the area */
    public float getLargestFace()
    {
        return largestFace / 16F;
    }

    private static void follow(ModelRendererTurbo source, ModelRendererTurbo overlay)
    {
        overlay.offsetX = source.offsetX;
        overlay.offsetY = source.offsetY;
        overlay.offsetZ = source.offsetZ;
        overlay.rotationPointX = source.rotationPointX;
        overlay.rotationPointY = source.rotationPointY;
        overlay.rotationPointZ = source.rotationPointZ;
        overlay.rotateAngleX = source.rotateAngleX;
        overlay.rotateAngleY = source.rotateAngleY;
        overlay.rotateAngleZ = source.rotateAngleZ;
        overlay.showModel = source.showModel;
        overlay.isHidden = source.isHidden;
    }

    private Parts cut(ModelRendererTurbo[] models)
    {
        List<ModelRendererTurbo> sources = new ArrayList<>();
        List<ModelRendererTurbo> overlays = new ArrayList<>();
        // The new parts belong to a model of their own, so they do not turn up among the boxes of the armour.
        ModelBase owner = new ModelBase()
        {};
        for (ModelRendererTurbo model : models)
        {
            boolean cloth = model != null && !model.glow && !model.glowAdditive && !model.glowNoDepthWrite;
            TexturedPolygon[] faces = cloth ? cut(model) : new TexturedPolygon[0];
            if (faces.length == 0)
                continue;
            ModelRendererTurbo overlay = new ModelRendererTurbo(owner);
            overlay.adoptGeometry(Arrays.stream(faces).flatMap(face -> Arrays.stream(face.vertexPositions)).toArray(PositionTextureVertex[]::new), faces);
            sources.add(model);
            overlays.add(overlay);
        }
        return new Parts(sources.toArray(ModelRendererTurbo[]::new), overlays.toArray(ModelRendererTurbo[]::new));
    }

    private TexturedPolygon[] cut(ModelRendererTurbo model)
    {
        TexturedPolygon[] faces = model.getRenderPolygons();
        Vec3 center = center(faces);
        List<TexturedPolygon> pieces = new ArrayList<>();
        for (TexturedPolygon face : faces)
        {
            if (face.nVertices < 3)
                continue;
            List<Corner> corners = new ArrayList<>();
            for (int i = 0; i < face.nVertices; i++)
            {
                PositionTextureVertex vertex = face.vertexPositions[i];
                corners.add(new Corner(vertex.vector3D.x, vertex.vector3D.y, vertex.vector3D.z, (vertex.texturePositionX * model.textureWidth - area.x()) / area.width(),
                    (vertex.texturePositionY * model.textureHeight - area.y()) / area.height()));
            }
            Vector3f normal = face.getFlatNormal();
            if (isParallelogram(corners))
                addPiece(pieces, corners, normal, center);
            else
                // The texture runs evenly only across each of the triangles the face is drawn as.
                for (int i = 1; i + 1 < corners.size(); i++)
                    addPiece(pieces, List.of(corners.get(0), corners.get(i), corners.get(i + 1)), normal, center);
        }
        return pieces.toArray(TexturedPolygon[]::new);
    }

    private static Vec3 center(TexturedPolygon[] faces)
    {
        Vec3 sum = Vec3.ZERO;
        int count = 0;
        for (TexturedPolygon face : faces)
        {
            for (int i = 0; i < face.nVertices; i++)
                sum = sum.add(face.vertexPositions[i].vector3D);
            count += face.nVertices;
        }
        return count == 0 ? sum : sum.scale(1D / count);
    }

    private static boolean isParallelogram(List<Corner> corners)
    {
        if (corners.size() != 4)
            return false;
        Corner middle = corners.get(0).towards(corners.get(2), 0.5D);
        Corner other = corners.get(1).towards(corners.get(3), 0.5D);
        return Math.abs(middle.x - other.x) < EPSILON && Math.abs(middle.y - other.y) < EPSILON && Math.abs(middle.z - other.z) < EPSILON && Math.abs(middle.u - other.u) < EPSILON
            && Math.abs(middle.v - other.v) < EPSILON;
    }

    private void addPiece(List<TexturedPolygon> pieces, List<Corner> face, Vector3f normal, Vec3 center)
    {
        List<Corner> piece = clip(clip(clip(clip(face, false, false), false, true), true, false), true, true);
        if (!hasSurface(piece))
            return;

        Corner first = piece.get(0);
        // Legacy models have faces wound either way round, so away from the middle of the part is what counts as outside.
        double outwards = (first.x - center.x) * normal.x + (first.y - center.y) * normal.y + (first.z - center.z) * normal.z;
        double lift = outwards < -EPSILON ? -LIFT : LIFT;
        PositionTextureVertex[] vertices = new PositionTextureVertex[piece.size()];
        for (int i = 0; i < vertices.length; i++)
        {
            Corner corner = piece.get(i);
            vertices[i] = new PositionTextureVertex(new Vec3(corner.x + normal.x * lift, corner.y + normal.y * lift, corner.z + normal.z * lift), (float) corner.u, (float) corner.v);
            for (Corner other : piece)
                largestFace = Math.max(largestFace, (float) Math.sqrt(distanceSquared(corner, other)));
        }
        TexturedPolygon polygon = new TexturedPolygon(vertices);
        polygon.setNormals(normal.x, normal.y, normal.z);
        pieces.add(polygon);
    }

    /** Whether anything is left of a face, in the model and on the image; a face that only touches the area leaves a line. */
    private static boolean hasSurface(List<Corner> piece)
    {
        double image = 0D;
        for (int i = 0; i < piece.size(); i++)
        {
            Corner corner = piece.get(i);
            Corner next = piece.get((i + 1) % piece.size());
            image += corner.u * next.v - next.u * corner.v;
        }
        return piece.size() >= 3 && Math.abs(image) > EPSILON * EPSILON;
    }

    private static double distanceSquared(Corner a, Corner b)
    {
        return (a.x - b.x) * (a.x - b.x) + (a.y - b.y) * (a.y - b.y) + (a.z - b.z) * (a.z - b.z);
    }

    /** Cuts off what lies beyond one edge of the area: below 0 or above 1, across or along the image. */
    private static List<Corner> clip(List<Corner> face, boolean vertical, boolean upper)
    {
        List<Corner> kept = new ArrayList<>(face.size() + 1);
        for (int i = 0; i < face.size(); i++)
        {
            Corner corner = face.get(i);
            Corner next = face.get((i + 1) % face.size());
            double inside = inside(corner, vertical, upper);
            double nextInside = inside(next, vertical, upper);
            if (inside >= 0D)
                kept.add(corner);
            if (inside > 0D && nextInside < 0D || inside < 0D && nextInside > 0D)
                kept.add(corner.towards(next, inside / (inside - nextInside)));
        }
        return kept;
    }

    private static double inside(Corner corner, boolean vertical, boolean upper)
    {
        double position = vertical ? corner.v : corner.u;
        return upper ? 1D - position : position;
    }

    /** @return the parts to draw: the model's own, or their faces in the area while an overlay is drawn */
    public static ModelRendererTurbo[] select(@Nullable ArmorPatchOverlay overlay, ModelRendererTurbo[] models)
    {
        return overlay == null || models.length == 0 ? models : overlay.of(models);
    }
}
