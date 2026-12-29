package com.flansmodultimate.client.model;

import com.flansmod.client.tmt.ModelRendererTurbo;
import com.flansmod.client.tmt.PositionTextureVertex;
import com.flansmod.client.tmt.TexturedPolygon;
import com.flansmodultimate.common.types.ArmorPatch;
import lombok.RequiredArgsConstructor;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import net.minecraft.util.Mth;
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
    /** The same for a nearer viewer, for whom depth is finer; less than the 0.01 pixels legacy models leave between two parts. */
    static final float MEDIUM_LIFT = 0.009F;
    /** The same for a near viewer, who would see the cloth through the gap along an edge. */
    static final float CLOSE_LIFT = 0.005F;
    /** The same for a viewer at arm's length. */
    static final float CLOSEST_LIFT = 0.0015F;
    /** Pixels of the model a face reaches beyond the edge of the cloth, which would show below it from a flat angle. */
    static final float OVERHANG = 0.025F;
    /** Blocks up to which the faces are drawn at the closest lift. */
    private static final double CLOSEST_DISTANCE = 2.5D;
    /** The same for the close lift. */
    private static final double CLOSE_DISTANCE = 5D;
    /** The same for the medium lift. */
    private static final double MEDIUM_DISTANCE = 10D;
    private static final double EPSILON = 1.0E-4D;
    /** Pixels of the sheet a face must show of the area; the neighbour of a face often reaches a little into it. */
    private static final double SLIVER = 0.25D;

    private final ArmorPatch.Area area;
    private final float lift;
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

    /** @return the pixels of the model the faces of an overlay lie above the cloth for a viewer that many blocks away, 0 for a screen */
    public static float liftAt(double distance)
    {
        // Depth is coarser on a screen than close by in the world.
        if (distance <= 0D)
            return MEDIUM_LIFT;
        if (distance <= CLOSEST_DISTANCE)
            return CLOSEST_LIFT;
        if (distance <= CLOSE_DISTANCE)
            return CLOSE_LIFT;
        return distance <= MEDIUM_DISTANCE ? MEDIUM_LIFT : LIFT;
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
                addPiece(pieces, corners, corners, normal, center);
            else
                // The texture runs evenly only across each of the triangles the face is drawn as.
                for (int i = 1; i + 1 < corners.size(); i++)
                    addPiece(pieces, List.of(corners.get(0), corners.get(i), corners.get(i + 1)), corners, normal, center);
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

    private void addPiece(List<TexturedPolygon> pieces, List<Corner> part, List<Corner> face, Vector3f normal, Vec3 center)
    {
        List<Corner> piece = clip(clip(clip(clip(part, false, false), false, true), true, false), true, true);
        if (!hasSurface(piece))
            return;

        Corner first = piece.get(0);
        // Legacy models have faces wound either way round, so away from the middle of the part is what counts as outside.
        double outwards = (first.x - center.x) * normal.x + (first.y - center.y) * normal.y + (first.z - center.z) * normal.z;
        double raise = outwards < -EPSILON ? -lift : lift;
        PositionTextureVertex[] vertices = new PositionTextureVertex[piece.size()];
        for (int i = 0; i < vertices.length; i++)
        {
            Corner corner = piece.get(i);
            vertices[i] = new PositionTextureVertex(new Vec3(corner.x + normal.x * raise, corner.y + normal.y * raise, corner.z + normal.z * raise), (float) corner.u, (float) corner.v);
            for (Corner other : piece)
                largestFace = Math.max(largestFace, (float) Math.sqrt(distanceSquared(corner, other)));
        }
        TexturedPolygon polygon = new TexturedPolygon(vertices);
        polygon.setNormals(normal.x, normal.y, normal.z);
        pieces.add(polygon);
        addOverhangs(pieces, piece, vertices, face, normal);
    }

    /** Adds a narrow strip along each edge a piece shares with the whole face, in the colours the image has at that edge. */
    private void addOverhangs(List<TexturedPolygon> pieces, List<Corner> piece, PositionTextureVertex[] vertices, List<Corner> face, Vector3f normal)
    {
        double middleU = piece.stream().mapToDouble(Corner::u).average().orElse(0D);
        double middleV = piece.stream().mapToDouble(Corner::v).average().orElse(0D);
        for (int i = 0; i < vertices.length; i++)
        {
            int next = (i + 1) % vertices.length;
            if (distanceSquared(piece.get(i), piece.get(next)) <= EPSILON * EPSILON || !isOutline(piece, i, 1, face))
                continue;
            PositionTextureVertex start = inside(vertices[i], middleU, middleV);
            PositionTextureVertex end = inside(vertices[next], middleU, middleV);
            TexturedPolygon strip = new TexturedPolygon(new PositionTextureVertex[]{end, start, moved(start, overhang(piece, i, face, normal)), moved(end, overhang(piece, next, face, normal))});
            strip.setNormals(normal.x, normal.y, normal.z);
            pieces.add(strip);
        }
    }

    /** @return a corner that shows the middle of the outermost pixel, as its edge could show the pixel beyond */
    private PositionTextureVertex inside(PositionTextureVertex vertex, double middleU, double middleV)
    {
        double u = vertex.texturePositionX + Mth.clamp(middleU - vertex.texturePositionX, -0.5D / area.width(), 0.5D / area.width());
        double v = vertex.texturePositionY + Mth.clamp(middleV - vertex.texturePositionY, -0.5D / area.height(), 0.5D / area.height());
        return new PositionTextureVertex(vertex.vector3D, (float) u, (float) v);
    }

    private static PositionTextureVertex moved(PositionTextureVertex vertex, Vec3 way)
    {
        return new PositionTextureVertex(vertex.vector3D.add(way), vertex.texturePositionX, vertex.texturePositionY);
    }

    /** @return how far to move a corner of a piece, so that the edges it shares with the whole face reach a little beyond that */
    private static Vec3 overhang(List<Corner> piece, int index, List<Corner> face, Vector3f normal)
    {
        Vec3 before = outwards(piece, index, -1, normal);
        Vec3 after = outwards(piece, index, 1, normal);
        if (before == null || after == null)
            return Vec3.ZERO;
        double first = isOutline(piece, index, -1, face) ? OVERHANG : 0D;
        double second = isOutline(piece, index, 1, face) ? OVERHANG : 0D;
        double cosine = before.dot(after);
        double divisor = 1D - cosine * cosine;
        if (divisor < 0.1D)
            // Two edges in line, or a needle, whose tip must not grow long.
            return cosine > 0D ? before.scale(Math.max(first, second)) : Vec3.ZERO;
        return before.scale((first - second * cosine) / divisor).add(after.scale((second - first * cosine) / divisor));
    }

    /** @return the next corner in a direction that lies elsewhere, or null; legacy boxes have corners that fall together */
    @Nullable
    private static Corner neighbour(List<Corner> piece, int index, int step)
    {
        Corner corner = piece.get(index);
        for (int i = 1; i < piece.size(); i++)
        {
            Corner other = piece.get(Math.floorMod(index + i * step, piece.size()));
            if (distanceSquared(corner, other) > EPSILON * EPSILON)
                return other;
        }
        return null;
    }

    /** @return the direction within the face that leads out of a piece across the edge before or after a corner, or null */
    @Nullable
    private static Vec3 outwards(List<Corner> piece, int index, int step, Vector3f normal)
    {
        Corner corner = piece.get(index);
        Corner other = neighbour(piece, index, step);
        if (other == null)
            return null;
        Vec3 across = new Vec3(other.x - corner.x, other.y - corner.y, other.z - corner.z).cross(new Vec3(normal.x, normal.y, normal.z)).normalize();
        double side = 0D;
        for (Corner inside : piece)
            side += (inside.x - corner.x) * across.x + (inside.y - corner.y) * across.y + (inside.z - corner.z) * across.z;
        return side > 0D ? across.scale(-1D) : across;
    }

    /** Whether the edge before or after a corner of a piece lies on an edge of the whole face, and was not made by cutting it. */
    private static boolean isOutline(List<Corner> piece, int index, int step, List<Corner> face)
    {
        Corner corner = piece.get(index);
        Corner other = neighbour(piece, index, step);
        for (int i = 0; i < face.size(); i++)
        {
            Corner start = face.get(i);
            Corner end = face.get((i + 1) % face.size());
            if (other != null && distanceSquared(start, end) > EPSILON * EPSILON && isOnLine(corner, start, end) && isOnLine(other, start, end))
                return true;
        }
        return false;
    }

    private static boolean isOnLine(Corner corner, Corner start, Corner end)
    {
        Vec3 line = new Vec3(end.x - start.x, end.y - start.y, end.z - start.z);
        return new Vec3(corner.x - start.x, corner.y - start.y, corner.z - start.z).cross(line).length() < EPSILON * line.length();
    }

    /** Whether anything is left of a face, in the model and on the image; one that only touches the area leaves a line or a sliver. */
    private boolean hasSurface(List<Corner> piece)
    {
        var across = piece.stream().mapToDouble(Corner::u).summaryStatistics();
        var along = piece.stream().mapToDouble(Corner::v).summaryStatistics();
        return piece.size() >= 3 && (across.getMax() - across.getMin()) * area.width() > SLIVER && (along.getMax() - along.getMin()) * area.height() > SLIVER;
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
