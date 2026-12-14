package com.flansmodultimate.client.model.legacy;

import lombok.Getter;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.Pattern;

/**
 * Stands in for Forge 1.7.10's {@code WavefrontObject}. The mesh is read on the first draw, on the render thread, so
 * constructing a model on a server that only measures it reads nothing.
 */
public final class LegacyObjModel implements LegacyModelCustom
{
    /** Values per quad vertex: position, texture coordinates and normal. */
    static final int FLOATS_PER_VERTEX = 8;
    private static final String TYPE = "obj";
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");
    private static final Pattern SLASH = Pattern.compile("/");

    @Getter
    private final LegacyResourceLocation location;

    /** One named group of the mesh, as quads whose triangles repeat their last vertex. */
    @SuppressWarnings("java:S6218") // Groups are compared by identity; the vertex array is never shared
    record Group(String name, float[] vertices)
    {
        int vertexCount()
        {
            return vertices.length / FLOATS_PER_VERTEX;
        }
    }

    /** The parsed groups, in file order. */
    record Mesh(List<Group> groups, Map<String, List<Group>> byName)
    {
        static final Mesh EMPTY = new Mesh(List.of(), Map.of());
    }

    public LegacyObjModel(LegacyResourceLocation location)
    {
        this.location = location;
    }

    @Override
    public String getType()
    {
        return TYPE;
    }

    @Override
    public void renderAll()
    {
        LegacyMeshRenderer.drawAll(this, Set.of());
    }

    @Override
    public void renderOnly(String... groupNames)
    {
        for (String name : groupNames)
            renderPart(name);
    }

    @Override
    public void renderPart(String partName)
    {
        LegacyMeshRenderer.drawGroup(this, partName);
    }

    @Override
    public void renderAllExcept(String... excludedGroupNames)
    {
        Set<String> excluded = new HashSet<>();
        for (String name : excludedGroupNames)
            excluded.add(name.toLowerCase(Locale.ROOT));
        LegacyMeshRenderer.drawAll(this, excluded);
    }

    /**
     * Reads a Wavefront mesh the way Forge 1.7.10 did: {@code g} and {@code o} start a group, texture V is flipped,
     * and the face normal is computed from the face itself. Faces of more than four corners are fanned.
     */
    static Mesh parse(InputStream input) throws IOException
    {
        List<float[]> positions = new ArrayList<>();
        List<float[]> uvs = new ArrayList<>();
        Map<String, FloatList> groups = new LinkedHashMap<>();
        FloatList current = null;
        String currentName = "";
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8)))
        {
            String line;
            while ((line = reader.readLine()) != null)
            {
                line = line.trim();
                if (line.isEmpty() || line.charAt(0) == '#')
                    continue;
                String[] tokens = WHITESPACE.split(line);
                switch (tokens[0])
                {
                    case "v" -> positions.add(new float[] {parse(tokens, 1), parse(tokens, 2), parse(tokens, 3)});
                    case "vt" -> uvs.add(new float[] {parse(tokens, 1), 1F - parse(tokens, 2)});
                    case "g", "o" -> {
                        currentName = tokens.length > 1 ? line.substring(tokens[0].length()).trim() : "";
                        current = groups.computeIfAbsent(currentName.toLowerCase(Locale.ROOT), ignored -> new FloatList());
                    }
                    case "f" -> {
                        if (current == null)
                            current = groups.computeIfAbsent(currentName, ignored -> new FloatList());
                        addFace(tokens, positions, uvs, current);
                    }
                    default -> {
                        // Normals are recomputed per face, and materials are chosen by the model's own texture binds.
                    }
                }
            }
        }
        List<Group> list = new ArrayList<>();
        Map<String, List<Group>> byName = new HashMap<>();
        groups.forEach((name, floats) -> {
            Group group = new Group(name, floats.toArray());
            list.add(group);
            byName.computeIfAbsent(name, ignored -> new ArrayList<>()).add(group);
        });
        return new Mesh(List.copyOf(list), Map.copyOf(byName));
    }

    private static float parse(String[] tokens, int index)
    {
        return index < tokens.length ? Float.parseFloat(tokens[index]) : 0F;
    }

    private static void addFace(String[] tokens, List<float[]> positions, List<float[]> uvs, FloatList out)
    {
        int corners = tokens.length - 1;
        if (corners < 3)
            return;
        float[][] position = new float[corners][];
        float[][] uv = new float[corners][];
        for (int i = 0; i < corners; i++)
        {
            String[] parts = SLASH.split(tokens[i + 1]);
            position[i] = positions.get(index(parts[0], positions.size()));
            uv[i] = parts.length > 1 && !parts[1].isEmpty() && !uvs.isEmpty() ? uvs.get(index(parts[1], uvs.size())) : new float[2];
        }
        if (corners == 4)
            addQuad(position, uv, new int[] {0, 1, 2, 3}, out);
        else
        {
            for (int i = 1; i + 1 < corners; i++)
                addQuad(position, uv, new int[] {0, i, i + 1, i + 1}, out);
        }
    }

    /** OBJ indices count from 1, or from the end when negative. */
    private static int index(String value, int size)
    {
        int index = Integer.parseInt(value);
        return index < 0 ? size + index : index - 1;
    }

    private static void addQuad(float[][] position, float[][] uv, int[] corners, FloatList out)
    {
        float[] a = position[corners[0]];
        float[] b = position[corners[1]];
        float[] c = position[corners[2]];
        float ux = b[0] - a[0];
        float uy = b[1] - a[1];
        float uz = b[2] - a[2];
        float vx = c[0] - a[0];
        float vy = c[1] - a[1];
        float vz = c[2] - a[2];
        float nx = uy * vz - uz * vy;
        float ny = uz * vx - ux * vz;
        float nz = ux * vy - uy * vx;
        float length = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (length > 0F)
        {
            nx /= length;
            ny /= length;
            nz /= length;
        }
        for (int corner : corners)
        {
            float[] p = position[corner];
            float[] t = uv[corner];
            out.add(p[0], p[1], p[2], t[0], t[1], nx, ny, nz);
        }
    }

    /** A growable float array without boxing. */
    private static final class FloatList
    {
        private float[] values = new float[256];
        private int size;

        void add(float... added)
        {
            if (size + added.length > values.length)
                values = Arrays.copyOf(values, Math.max(values.length * 2, size + added.length));
            System.arraycopy(added, 0, values, size, added.length);
            size += added.length;
        }

        float[] toArray()
        {
            return Arrays.copyOf(values, size);
        }
    }
}
