package com.flansmodultimate.client.distant;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Builds the shape a driveable is drawn with on far terrain that only takes boxes from the surface of its model:
 * the surface is sampled once into coloured points, and for each way the model is turned those points are sorted
 * into a grid of small cubes along the world's axes, which are then merged into as few boxes as their colours
 * allow. The shape so keeps the model's outline, its thin parts and the pattern of its skin, where the boxes of
 * {@link DistantProxyShapes} only show the bounds of its parts in one colour.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class DistantVoxelShapes
{
    /** Most boxes one driveable is drawn with. */
    public static final int MAX_BOXES = 640;
    /** Floats of a quad: four corners of a position and a texture coordinate each. */
    public static final int FLOATS_PER_QUAD = 20;
    /** Edge of the smallest cube, in blocks; about a pixel at the edge of twelve vanilla chunks. */
    static final float MIN_VOXEL = 0.25F;
    static final float MAX_VOXEL = 2F;
    /** Cubes along the longest side of a model. */
    private static final float VOXELS_ALONG = 28F;
    /** Most points a model's surface is sampled into. */
    static final int MAX_POINTS = 150_000;
    /** Most samples along one edge of a quad. */
    private static final int MAX_SAMPLES_PER_EDGE = 96;
    /** Most cells of the grid the points are sorted into. */
    private static final int MAX_CELLS = 300_000;
    /** Growth of the cubes each time a shape needs too many boxes. */
    private static final float COARSER = 1.4F;
    private static final int ATTEMPTS = 6;
    /** Bits each colour channel keeps, first and after a shape needed too many boxes; fewer colours merge further. */
    private static final int FINE_COLOR_BITS = 5;
    private static final int COARSE_COLOR_BITS = 4;
    /**
     * Least surface a cube must hold to be drawn for certain, as a share of one of its faces. A cube is as wide as its
     * grid however little lies in it, so an aerial or a wire would otherwise stand as a post as thick as a gun barrel.
     */
    static final float MIN_COVER = 0.4F;
    /**
     * Least surface a cube that holds less must have about it, itself and the 26 cubes around it, as a share of one
     * face: a gun barrel that runs along the border of two rows of cubes has too little in either, but enough here.
     */
    static final float MIN_COVER_AROUND = 1.5F;
    /** Share of the surface of its fullest neighbour that such a cube must hold, so that only the fuller of the two rows is drawn. */
    private static final float NEIGHBOUR_SHARE = 0.9F;

    /** The colours of a model's skin. */
    @FunctionalInterface
    public interface SkinColors
    {
        /** The ARGB colour at a texture coordinate; an alpha below half is a hole in the surface. */
        int at(float u, float v);
    }

    /** Points on the surface of one layer of a model: three coordinates in blocks, a colour and the surface in square blocks it stands for each. */
    @SuppressWarnings("java:S6218") // Held, never compared: two clouds are the same only when they are one
    public record Cloud(float[] positions, int[] colors, float[] areas)
    {
        int size()
        {
            return colors.length;
        }
    }

    /** The sampled layers of a model and the edge of the cubes they are meant for, in blocks. */
    @SuppressWarnings("java:S6218") // Held, never compared: two models are the same only when they are one
    public record Model(Cloud[] layers, float voxel)
    {}

    /** A layer as it lies about the origin of the shape: turned, then moved. */
    public record Placed(Cloud cloud, Quaternionf rotation, Vector3f shift)
    {}

    /** Edge in blocks of the cubes for a model whose longest side is {@code longest} blocks. */
    static float voxelSize(float longest)
    {
        return Mth.clamp(longest / VOXELS_ALONG, MIN_VOXEL, MAX_VOXEL);
    }

    /**
     * Samples the layers of a model, each given as quads of {@link #FLOATS_PER_QUAD} floats: four corners in drawing
     * order, each a position in blocks and a texture coordinate. Null when there is no surface to sample.
     */
    @Nullable
    public static Model model(float[][] layerQuads, SkinColors skin)
    {
        float longest = longestSide(layerQuads);
        if (longest <= 0F)
            return null;

        float voxel = voxelSize(longest);
        for (int attempt = 0; attempt < ATTEMPTS; attempt++)
        {
            Cloud[] layers = new Cloud[layerQuads.length];
            int points = 0;
            for (int layer = 0; layer < layerQuads.length && points <= MAX_POINTS; layer++)
            {
                layers[layer] = sample(layerQuads[layer], skin, voxel * 0.5F, MAX_POINTS - points);
                points = layers[layer] == null ? MAX_POINTS + 1 : points + layers[layer].size();
            }
            if (points > 0 && points <= MAX_POINTS)
                return new Model(layers, voxel);
            if (points == 0)
                return null;
            voxel *= COARSER;
        }
        return null;
    }

    /** The longest side in blocks of the bounds of every corner of the quads; 0 for none. */
    private static float longestSide(float[][] layerQuads)
    {
        float[] low = {Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY};
        float[] high = {Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY};
        for (float[] quads : layerQuads)
        {
            for (int corner = 0; corner + 4 < quads.length; corner += 5)
            {
                for (int axis = 0; axis < 3; axis++)
                {
                    float value = quads[corner + axis];
                    if (!Float.isFinite(value))
                        continue;
                    low[axis] = Math.min(low[axis], value);
                    high[axis] = Math.max(high[axis], value);
                }
            }
        }
        float longest = Math.max(high[0] - low[0], Math.max(high[1] - low[1], high[2] - low[2]));
        return Float.isFinite(longest) && longest > 0F ? longest : 0F;
    }

    /**
     * Samples quads at points no further apart than {@code spacing} blocks, leaving out those the skin has a hole at.
     * Null once more than {@code maxPoints} are needed.
     */
    @Nullable
    static Cloud sample(float[] quads, SkinColors skin, float spacing, int maxPoints)
    {
        FloatList positions = new FloatList();
        FloatList areas = new FloatList();
        IntList colors = new IntList();
        for (int quad = 0; quad + FLOATS_PER_QUAD <= quads.length; quad += FLOATS_PER_QUAD)
        {
            if (!finite(quads, quad))
                continue;
            int along = samples(Math.max(edge(quads, quad, 0, 1), edge(quads, quad, 3, 2)), spacing);
            int across = samples(Math.max(edge(quads, quad, 0, 3), edge(quads, quad, 1, 2)), spacing);
            if (colors.size + along * across > maxPoints)
                return null;
            float area = (edge(quads, quad, 0, 1) + edge(quads, quad, 3, 2)) * (edge(quads, quad, 0, 3) + edge(quads, quad, 1, 2)) * 0.25F / (along * across);
            for (int i = 0; i < along; i++)
            {
                float s = (i + 0.5F) / along;
                for (int j = 0; j < across; j++)
                {
                    float t = (j + 0.5F) / across;
                    int argb = skin.at(blend(quads, quad, 3, s, t), blend(quads, quad, 4, s, t));
                    if (argb >>> 24 < 128)
                        continue;
                    positions.add(blend(quads, quad, 0, s, t));
                    positions.add(blend(quads, quad, 1, s, t));
                    positions.add(blend(quads, quad, 2, s, t));
                    colors.add(argb);
                    areas.add(area);
                }
            }
        }
        return new Cloud(positions.toArray(), colors.toArray(), areas.toArray());
    }

    private static boolean finite(float[] quads, int quad)
    {
        for (int i = quad; i < quad + FLOATS_PER_QUAD; i++)
        {
            if (!Float.isFinite(quads[i]))
                return false;
        }
        return true;
    }

    private static int samples(float length, float spacing)
    {
        return Mth.clamp((int) Math.ceil(length / spacing), 1, MAX_SAMPLES_PER_EDGE);
    }

    /** Distance in blocks between two corners of a quad. */
    private static float edge(float[] quads, int quad, int from, int to)
    {
        float x = quads[quad + to * 5] - quads[quad + from * 5];
        float y = quads[quad + to * 5 + 1] - quads[quad + from * 5 + 1];
        float z = quads[quad + to * 5 + 2] - quads[quad + from * 5 + 2];
        return Mth.sqrt(x * x + y * y + z * z);
    }

    /** One of the five values of a corner, blended across the quad: {@code s} from its first corner to its second, {@code t} to its fourth. */
    private static float blend(float[] quads, int quad, int value, float s, float t)
    {
        float first = quads[quad + value];
        float second = quads[quad + 5 + value];
        float third = quads[quad + 10 + value];
        float fourth = quads[quad + 15 + value];
        return (1F - t) * ((1F - s) * first + s * second) + t * ((1F - s) * fourth + s * third);
    }

    /**
     * The boxes of a model whose layers lie as given, relative to the origin of the shape.
     *
     * @param voxel
     *            edge of the cubes in blocks; made coarser when the shape would need more than {@link #MAX_BOXES}
     * @param tint
     *            how much of its colour the shape keeps, between none and all
     * @param override
     *            the ARGB colour of every box, or 0 for the colours of the skin
     * @return null when there is nothing to draw, or the shape cannot be drawn with few enough boxes
     */
    @Nullable
    public static List<DistantBox> boxes(List<Placed> layers, float voxel, float tint, int override)
    {
        int points = 0;
        for (Placed layer : layers)
            points += layer.cloud().size();
        if (points == 0)
            return null;

        float[] turned = new float[points * 3];
        int[] colors = new int[points];
        float[] areas = new float[points];
        int written = 0;
        Matrix3f matrix = new Matrix3f();
        for (Placed layer : layers)
        {
            layer.rotation().get(matrix);
            float[] source = layer.cloud().positions();
            Vector3f shift = layer.shift();
            for (int point = 0; point < layer.cloud().size(); point++)
            {
                float x = source[point * 3];
                float y = source[point * 3 + 1];
                float z = source[point * 3 + 2];
                turned[written * 3] = matrix.m00() * x + matrix.m10() * y + matrix.m20() * z + shift.x();
                turned[written * 3 + 1] = matrix.m01() * x + matrix.m11() * y + matrix.m21() * z + shift.y();
                turned[written * 3 + 2] = matrix.m02() * x + matrix.m12() * y + matrix.m22() * z + shift.z();
                areas[written] = layer.cloud().areas()[point];
                colors[written++] = layer.cloud().colors()[point];
            }
        }

        float edge = voxel;
        int bits = override != 0 ? 0 : FINE_COLOR_BITS;
        for (int attempt = 0; attempt < ATTEMPTS; attempt++)
        {
            List<DistantBox> boxes = merged(new Points(turned, colors, areas), edge, bits, tint, override);
            if (boxes != null && !boxes.isEmpty())
                return boxes;
            // Fewer colours first, which costs less of the shape than larger cubes
            if (bits > COARSE_COLOR_BITS)
                bits = COARSE_COLOR_BITS;
            else
                edge *= COARSER;
        }
        return null;
    }

    /** The boxes for cubes of one size, or null when they are too many or their grid too large. */
    @Nullable
    private static List<DistantBox> merged(Points points, float edge, int bits, float tint, int override)
    {
        Grid grid = Grid.around(points.positions, edge);
        if (grid == null)
            return null;
        grid.fill(points, bits, tint, override);
        return grid.boxes();
    }

    /** Every point of a shape as it is turned: three coordinates in blocks, a colour and the surface it stands for each. */
    @SuppressWarnings("java:S6218") // Passed on, never compared
    private record Points(float[] positions, int[] colors, float[] areas)
    {}

    /** The cubes of a shape: the colour of each filled cell, by height, then depth, then width; 0 for an empty one. */
    private static final class Grid
    {
        private final float edge;
        private final int[] low;
        private final int nx;
        private final int ny;
        private final int nz;
        private final int[] cells;

        private Grid(float edge, int[] low, int nx, int ny, int nz)
        {
            this.edge = edge;
            this.low = low;
            this.nx = nx;
            this.ny = ny;
            this.nz = nz;
            this.cells = new int[nx * ny * nz];
        }

        /** A grid that holds every point, or null when one of them lies nowhere or the grid would be too large. */
        @Nullable
        private static Grid around(float[] points, float edge)
        {
            int[] low = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE};
            int[] high = {Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
            for (int i = 0; i < points.length; i++)
            {
                if (!Float.isFinite(points[i]))
                    return null;
                int cell = Mth.floor(points[i] / edge);
                low[i % 3] = Math.min(low[i % 3], cell);
                high[i % 3] = Math.max(high[i % 3], cell);
            }
            long sizeX = (long) high[0] - low[0] + 1L;
            long sizeY = (long) high[1] - low[1] + 1L;
            long sizeZ = (long) high[2] - low[2] + 1L;
            if (sizeX * sizeY * sizeZ > MAX_CELLS)
                return null;
            return new Grid(edge, low, (int) sizeX, (int) sizeY, (int) sizeZ);
        }

        private int index(int x, int y, int z)
        {
            return (y * nz + z) * nx + x;
        }

        /** Gives every cell that holds a point the average colour of its points, or {@code override} when that is not 0. */
        private void fill(Points shape, int bits, float tint, int override)
        {
            float[] points = shape.positions;
            int[] colors = shape.colors;
            float[] cover = new float[cells.length];
            float largest = 0F;
            int[] count = new int[cells.length];
            int[] red = new int[cells.length];
            int[] green = new int[cells.length];
            int[] blue = new int[cells.length];
            for (int point = 0; point < colors.length; point++)
            {
                int cell = index(Mth.floor(points[point * 3] / edge) - low[0], Mth.floor(points[point * 3 + 1] / edge) - low[1], Mth.floor(points[point * 3 + 2] / edge) - low[2]);
                count[cell]++;
                cover[cell] += shape.areas[point];
                largest = Math.max(largest, cover[cell]);
                red[cell] += colors[point] >> 16 & 0xFF;
                green[cell] += colors[point] >> 8 & 0xFF;
                blue[cell] += colors[point] & 0xFF;
            }
            // A shape that is thin all over keeps its cubes rather than losing every one
            boolean thin = largest < MIN_COVER * edge * edge;
            for (int cell = 0; cell < cells.length; cell++)
            {
                int filled = count[cell];
                if (filled == 0 || !thin && !drawn(cover, cell))
                    continue;
                // Opaque, so that no colour of a filled cell is the 0 of an empty one
                cells[cell] = override != 0
                    ? override | 0xFF000000
                    : 0xFF000000 | channel(red[cell] / filled, tint, bits) << 16 | channel(green[cell] / filled, tint, bits) << 8 | channel(blue[cell] / filled, tint, bits);
            }
        }

        /**
         * Whether a cell holds enough surface to be drawn: by itself, as the link between two cells that do, where a thin
         * part ends within it, or as the fullest of a few that share a thin part.
         */
        private boolean drawn(float[] cover, int cell)
        {
            float face = edge * edge;
            if (cover[cell] >= MIN_COVER * face)
                return true;
            int x = cell % nx;
            int z = cell / nx % nz;
            int y = cell / nx / nz;
            if (links(cover, x, y, z, MIN_COVER * face))
                return true;
            float around = 0F;
            float fullest = 0F;
            for (int dy = -1; dy <= 1; dy++)
            {
                for (int dz = -1; dz <= 1; dz++)
                {
                    for (int dx = -1; dx <= 1; dx++)
                    {
                        float other = coverAt(cover, x + dx, y + dy, z + dz);
                        around += other;
                        if (Math.abs(dx) + Math.abs(dy) + Math.abs(dz) == 1)
                            fullest = Math.max(fullest, other);
                    }
                }
            }
            return around >= MIN_COVER_AROUND * face && cover[cell] >= NEIGHBOUR_SHARE * fullest;
        }

        /** Whether the cells on two opposite sides of a cell both hold {@code enough} surface to be drawn. */
        private boolean links(float[] cover, int x, int y, int z, float enough)
        {
            return coverAt(cover, x - 1, y, z) >= enough && coverAt(cover, x + 1, y, z) >= enough || coverAt(cover, x, y - 1, z) >= enough && coverAt(cover, x, y + 1, z) >= enough
                || coverAt(cover, x, y, z - 1) >= enough && coverAt(cover, x, y, z + 1) >= enough;
        }

        private float coverAt(float[] cover, int x, int y, int z)
        {
            return x < 0 || y < 0 || z < 0 || x >= nx || y >= ny || z >= nz ? 0F : cover[index(x, y, z)];
        }

        /** Merges the cells into boxes of one colour each, emptying the grid; null once they are more than {@link #MAX_BOXES}. */
        @Nullable
        private List<DistantBox> boxes()
        {
            List<DistantBox> boxes = new ArrayList<>();
            for (int y = 0; y < ny; y++)
            {
                for (int z = 0; z < nz; z++)
                {
                    for (int x = 0; x < nx; x++)
                    {
                        if (cells[index(x, y, z)] == 0)
                            continue;
                        if (boxes.size() >= MAX_BOXES)
                            return null;
                        boxes.add(take(x, y, z));
                    }
                }
            }
            return boxes;
        }

        /** The largest box of the cell's colour grown from it along the width, then the depth, then the height, whose cells are emptied. */
        private DistantBox take(int x, int y, int z)
        {
            int color = cells[index(x, y, z)];
            int endX = x + 1;
            while (endX < nx && cells[index(endX, y, z)] == color)
                endX++;
            int endZ = z + 1;
            while (endZ < nz && rowMatches(x, endX, y, endZ, color))
                endZ++;
            int endY = y + 1;
            while (endY < ny && slabMatches(x, endX, endY, z, endZ, color))
                endY++;
            for (int clearY = y; clearY < endY; clearY++)
            {
                for (int clearZ = z; clearZ < endZ; clearZ++)
                    Arrays.fill(cells, index(x, clearY, clearZ), index(endX, clearY, clearZ), 0);
            }
            return new DistantBox((x + low[0]) * edge, (y + low[1]) * edge, (z + low[2]) * edge, (endX + low[0]) * edge, (endY + low[1]) * edge, (endZ + low[2]) * edge, color);
        }

        private boolean rowMatches(int fromX, int toX, int y, int z, int color)
        {
            for (int x = fromX; x < toX; x++)
            {
                if (cells[index(x, y, z)] != color)
                    return false;
            }
            return true;
        }

        private boolean slabMatches(int fromX, int toX, int y, int fromZ, int toZ, int color)
        {
            for (int z = fromZ; z < toZ; z++)
            {
                if (!rowMatches(fromX, toX, y, z, color))
                    return false;
            }
            return true;
        }
    }

    /** A colour channel darkened to {@code tint} of itself and rounded to the middle of one of {@code 2^bits} steps. */
    static int channel(int value, float tint, int bits)
    {
        int tinted = Mth.clamp(Math.round(value * tint), 0, 255);
        int shift = 8 - Mth.clamp(bits, 1, 8);
        return shift == 0 ? tinted : Math.min(255, (tinted >> shift << shift) + (1 << shift - 1));
    }

    private static final class FloatList
    {
        private float[] values = new float[3072];
        private int size;

        private void add(float value)
        {
            if (size == values.length)
                values = Arrays.copyOf(values, size * 2);
            values[size++] = value;
        }

        private float[] toArray()
        {
            return Arrays.copyOf(values, size);
        }
    }

    private static final class IntList
    {
        private int[] values = new int[1024];
        private int size;

        private void add(int value)
        {
            if (size == values.length)
                values = Arrays.copyOf(values, size * 2);
            values[size++] = value;
        }

        private int[] toArray()
        {
            return Arrays.copyOf(values, size);
        }
    }
}
