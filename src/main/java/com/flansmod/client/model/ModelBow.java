package com.flansmod.client.model;

import com.flansmodultimate.client.render.EnumRenderPass;
import com.flansmodultimate.platform.render.VertexPlatform;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Vector3f;

import net.minecraft.util.Mth;

/**
 * Base of bows whose limbs bend and whose string and arrow follow the hand while they are drawn.
 * <p>
 * The bow lies in the plane of X, the way the arrow flies, and Y, along the upper limb. The arrow passes through the origin, so
 * the grip belongs just below it. One model unit is a sixteenth of a block. A model describes the strung bow at rest; the bend
 * of the drawn one follows from its string, which keeps its length.
 * </p>
 * <p>
 * In the texture the bow is one upright strip with its sides unrolled, the tip of the upper limb at the top, measured along the
 * wood. The string and the arrow have strips of their own, with the point of the arrow at the top.
 * </p>
 */
public abstract class ModelBow extends ModelGun
{
    /** Columns of the values that describe a cross-section of the grip */
    private static final int GRIP_COLUMNS = 4;
    private static final int LIMB_COLUMNS = 5;
    private static final int BOW_SIDES = 8;
    private static final int THIN_SIDES = 4;
    private static final int BISECTIONS = 18;
    private static final float MAX_BEND = 1.6F;
    private static final float UNIT = 1F / 16F;

    private final int textureX;
    private final int textureY;
    /** Texture pixels per model unit along the wood */
    private final float pixels;
    /** Distance of the string behind the origin at rest and at the full draw */
    private final float brace;
    private final float fullDraw;

    private float[][] grip = new float[0][];
    private float[][] upper = new float[0][];
    private float[][] lower = new float[0][];
    /** Length of the string between the nock of the arrow and each tip */
    private float upperString;
    private float lowerString;
    private float upperLength;

    private float bowU;
    private float bowStrip;
    private float stringU;
    private float stringRadius = 0.09F;
    private float arrowU;
    private float arrowLength;
    private float arrowRadius;
    private float headLength;
    private float headRadius;
    private float vaneU;
    private float vaneLength;
    private float vaneHeight;

    /** Points of the tube being drawn: middle, half depth, half width, texture row */
    private final float[][] path = new float[64][5];
    private int pathLength;
    /** Sideways drift of the tube being drawn per unit ahead of the nock, which takes the arrow past the wood */
    private float slant;
    private float nockX;

    protected ModelBow(int textureX, int textureY, float pixels, float brace, float fullDraw)
    {
        this.textureX = textureX;
        this.textureY = textureY;
        this.pixels = pixels;
        this.brace = brace;
        this.fullDraw = fullDraw;
        bow = true;
    }

    /**
     * The stiff middle of the bow.
     *
     * @param stripU
     *            left edge of the strip of the whole bow in the texture, in pixels
     * @param stripWidth
     *            its width
     * @param rings
     *            height, distance ahead of the origin, half depth and half width of each cross-section, from bottom to top
     */
    protected void grip(float stripU, float stripWidth, float[][] rings)
    {
        require(rings, GRIP_COLUMNS);
        bowU = stripU;
        bowStrip = stripWidth;
        grip = rings;
    }

    /**
     * Both limbs, each continuing its end of the grip.
     *
     * @param segments
     *            length, angle towards the string in degrees at rest, share of the bend at the joint before it, half depth and half
     *            width at its end, from the grip to the tip
     */
    protected void limbs(float[][] upperSegments, float[][] lowerSegments)
    {
        require(upperSegments, LIMB_COLUMNS);
        require(lowerSegments, LIMB_COLUMNS);
        upper = upperSegments;
        lower = lowerSegments;
        upperLength = 0F;
        for (float[] segment : upper)
            upperLength += segment[0];
        upperString = distanceToNock(true, 0F, brace);
        lowerString = distanceToNock(false, 0F, brace);
    }

    protected void string(float stripU, float radius)
    {
        stringU = stripU;
        stringRadius = radius;
    }

    /**
     * The arrow on the string, seen while the bow is drawn.
     *
     * @param stripU
     *            left edge of its strip in the texture, 8 pixels wide
     * @param length
     *            from the nock to the point
     * @param pointLength
     *            length of the head
     * @param pointRadius
     *            half its greatest width
     */
    protected void arrow(float stripU, float length, float radius, float pointLength, float pointRadius)
    {
        arrowU = stripU;
        arrowLength = length;
        arrowRadius = radius;
        headLength = pointLength;
        headRadius = pointRadius;
    }

    /** The three feathers of the arrow, painted once with the shaft along the left edge and the front at the top. */
    protected void feathers(float u, float length, float height)
    {
        vaneU = u;
        vaneLength = length;
        vaneHeight = height;
    }

    @Override
    @SuppressWarnings("java:S107") // Given by the overridden method
    public void renderCustom(PoseStack poseStack, VertexConsumer vertexConsumer, int packedLight, int packedOverlay, float red, float green, float blue, float alpha, float scale, GunAnimations anims,
        EnumRenderPass renderPass)
    {
        if (renderPass != EnumRenderPass.DEFAULT || grip.length == 0 || upper.length == 0)
            return;
        Pen pen = new Pen(poseStack.last(), vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale * UNIT);
        float nock = nockDistance(anims.getDrawProgress());
        float upperBend = bend(true, nock);
        float lowerBend = bend(false, nock);

        drawBow(pen, upperBend, lowerBend);
        drawString(pen, nock, upperBend, lowerBend);
        if (anims.isDrawing() && arrowLength > 0F)
            drawArrow(pen, nock);
    }

    /** Distance of the middle of the string behind the origin at a share of the full draw. */
    protected final float nockDistance(float progress)
    {
        return Mth.lerp(progress, brace, fullDraw);
    }

    /** The bend in radians that brings the tip of a limb as far from the nock as the string is long. */
    protected final float bend(boolean upperLimb, float nock)
    {
        float string = upperLimb ? upperString : lowerString;
        if (nock <= brace)
            return 0F;
        float low = 0F;
        float high = MAX_BEND;
        for (int step = 0; step < BISECTIONS; step++)
        {
            float middle = (low + high) / 2F;
            if (distanceToNock(upperLimb, middle, nock) > string)
                low = middle;
            else
                high = middle;
        }
        return (low + high) / 2F;
    }

    protected final float distanceToNock(boolean upperLimb, float bend, float nock)
    {
        float[] tip = tip(upperLimb, bend);
        return Mth.sqrt((tip[0] + nock) * (tip[0] + nock) + tip[1] * tip[1]);
    }

    /** Where a limb ends when it is bent, ahead of the origin and above it. */
    protected final float[] tip(boolean upperLimb, float bend)
    {
        float[] root = grip[upperLimb ? grip.length - 1 : 0];
        float x = root[1];
        float y = root[0];
        float side = upperLimb ? 1F : -1F;
        float bent = 0F;
        for (float[] segment : upperLimb ? upper : lower)
        {
            bent += segment[2] * bend;
            float angle = segment[1] * Mth.DEG_TO_RAD + bent;
            x -= segment[0] * Mth.sin(angle);
            y += side * segment[0] * Mth.cos(angle);
        }
        return new float[]{x, y};
    }

    private void drawBow(Pen pen, float upperBend, float lowerBend)
    {
        pathLength = 0;
        addLimb(false, lowerBend);
        // Bottom to top: the lower limb was collected from the grip outwards
        for (int i = 0; i < pathLength / 2; i++)
        {
            float[] swapped = path[i];
            path[i] = path[pathLength - 1 - i];
            path[pathLength - 1 - i] = swapped;
        }
        float top = grip[grip.length - 1][0];
        for (float[] ring : grip)
            addPoint(ring[1], ring[0], ring[2], ring[3], (upperLength + top - ring[0]) * pixels);
        addLimb(true, upperBend);
        tube(pen, BOW_SIDES, bowU, bowStrip);
    }

    private void addLimb(boolean upperLimb, float bend)
    {
        float[] root = grip[upperLimb ? grip.length - 1 : 0];
        float x = root[1];
        float y = root[0];
        float side = upperLimb ? 1F : -1F;
        float bent = 0F;
        float along = upperLimb ? upperLength : upperLength + grip[grip.length - 1][0] - grip[0][0];
        for (float[] segment : upperLimb ? upper : lower)
        {
            bent += segment[2] * bend;
            float angle = segment[1] * Mth.DEG_TO_RAD + bent;
            x -= segment[0] * Mth.sin(angle);
            y += side * segment[0] * Mth.cos(angle);
            along -= side * segment[0];
            addPoint(x, y, segment[3], segment[4], along * pixels);
        }
    }

    private void drawString(Pen pen, float nock, float upperBend, float lowerBend)
    {
        float[] lowerTip = tip(false, lowerBend);
        float[] upperTip = tip(true, upperBend);
        // Two straight parts, so that the angle at the nock stays sharp
        pathLength = 0;
        addPoint(lowerTip[0], lowerTip[1], stringRadius, stringRadius, lowerString * pixels);
        addPoint(-nock, 0F, stringRadius, stringRadius, 0F);
        tube(pen, THIN_SIDES, stringU, 4F);
        pathLength = 0;
        addPoint(-nock, 0F, stringRadius, stringRadius, 0F);
        addPoint(upperTip[0], upperTip[1], stringRadius, stringRadius, upperString * pixels);
        tube(pen, THIN_SIDES, stringU, 4F);
    }

    private void drawArrow(Pen pen, float nock)
    {
        float neck = arrowLength - headLength;
        slant = (grip[grip.length - 1][3] + arrowRadius) / nock;
        nockX = -nock;
        pathLength = 0;
        addPoint(-nock - 0.3F, 0F, 0F, 0F, (arrowLength + 0.3F) * pixels);
        addPoint(-nock - 0.3F, 0F, arrowRadius, arrowRadius, (arrowLength + 0.3F) * pixels);
        addPoint(-nock + neck, 0F, arrowRadius, arrowRadius, headLength * pixels);
        addPoint(-nock + neck + headLength * 0.3F, 0F, headRadius, headRadius, headLength * 0.7F * pixels);
        addPoint(-nock + arrowLength, 0F, 0F, 0F, 0F);
        tube(pen, THIN_SIDES, arrowU, 8F);

        for (int vane = 0; vane < 3 && vaneLength > 0F; vane++)
        {
            float angle = Mth.TWO_PI * vane / 3F;
            float y = Mth.cos(angle);
            float z = Mth.sin(angle);
            float inner = arrowRadius * 0.7F;
            float outer = arrowRadius + vaneHeight;
            float back = -nock + 0.7F;
            float front = back + vaneLength;
            float width = vaneHeight * pixels;
            float length = vaneLength * pixels;
            // The feathers sit so close to the string that the slant of the arrow does not show on them
            float[][] corners = {{back, y * inner, z * inner, vaneU, length}, {front, y * inner, z * inner, vaneU, 0F}, {front - vaneLength * 0.35F, y * outer, z * outer, vaneU + width, length * 0.35F},
                {back - 0.1F, y * outer, z * outer, vaneU + width, length}};
            pen.quad(corners[0], corners[1], corners[2], corners[3]);
            pen.quad(corners[3], corners[2], corners[1], corners[0]);
        }
        slant = 0F;
    }

    private void addPoint(float x, float y, float halfDepth, float halfWidth, float v)
    {
        float[] point = path[pathLength++];
        point[0] = x;
        point[1] = y;
        point[2] = halfDepth;
        point[3] = halfWidth;
        point[4] = v;
    }

    /** Draws a closed skin around the collected points, with its sides unrolled across a strip of the texture. */
    private void tube(Pen pen, int sides, float u, float stripWidth)
    {
        float[][] low = new float[sides + 1][];
        float[][] high = new float[sides + 1][];
        for (int point = 0; point < pathLength; point++)
        {
            float[] before = path[Math.max(0, point - 1)];
            float[] after = path[Math.min(pathLength - 1, point + 1)];
            float[] here = path[point];
            float alongX = after[0] - before[0];
            float alongY = after[1] - before[1];
            float length = Mth.sqrt(alongX * alongX + alongY * alongY);
            alongX = length > 0F ? alongX / length : 0F;
            alongY = length > 0F ? alongY / length : 1F;
            for (int side = 0; side <= sides; side++)
            {
                float angle = Mth.TWO_PI * (side % sides + 0.5F) / sides;
                float depth = Mth.cos(angle) * here[2];
                high[side] = new float[]{here[0] + alongY * depth, here[1] - alongX * depth, slant * (here[0] - nockX) - Mth.sin(angle) * here[3], u + stripWidth * side / sides, here[4]};
            }
            for (int side = 0; point > 0 && side < sides; side++)
                pen.quad(low[side], low[side + 1], high[side + 1], high[side]);
            float[][] swapped = low;
            low = high;
            high = swapped;
        }
    }

    private static void require(float[][] rows, int columns)
    {
        for (float[] row : rows)
        {
            if (row.length != columns)
                throw new IllegalArgumentException("Expected " + columns + " values, got " + row.length);
        }
    }

    /** Writes textured faces with the light and tint of one model. */
    private final class Pen
    {
        private final PoseStack.Pose pose;
        private final VertexConsumer consumer;
        private final int packedLight;
        private final int packedOverlay;
        private final float red;
        private final float green;
        private final float blue;
        private final float alpha;
        private final float scale;
        private final Vector3f position = new Vector3f();
        private final Vector3f normal = new Vector3f();

        @SuppressWarnings("java:S107") // The render state of the overridden render method
        private Pen(PoseStack.Pose pose, VertexConsumer consumer, int packedLight, int packedOverlay, float red, float green, float blue, float alpha, float scale)
        {
            this.pose = pose;
            this.consumer = consumer;
            this.packedLight = packedLight;
            this.packedOverlay = packedOverlay;
            this.red = red;
            this.green = green;
            this.blue = blue;
            this.alpha = alpha;
            this.scale = scale;
        }

        /** A face whose corners, as position and texture pixels, run counterclockwise seen from outside. */
        private void quad(float[] a, float[] b, float[] c, float[] d)
        {
            // The diagonals also give the direction of faces that taper to a point
            float x1 = c[0] - a[0];
            float y1 = c[1] - a[1];
            float z1 = c[2] - a[2];
            float x2 = d[0] - b[0];
            float y2 = d[1] - b[1];
            float z2 = d[2] - b[2];
            float normalX = y1 * z2 - z1 * y2;
            float normalY = z1 * x2 - x1 * z2;
            float normalZ = x1 * y2 - y1 * x2;
            float length = Mth.sqrt(normalX * normalX + normalY * normalY + normalZ * normalZ);
            if (length < 1.0E-7F)
                return;
            pose.normal().transform(normalX / length, normalY / length, normalZ / length, normal);
            vertex(a);
            vertex(b);
            vertex(c);
            vertex(d);
        }

        private void vertex(float[] corner)
        {
            pose.pose().transformPosition(corner[0] * scale, corner[1] * scale, corner[2] * scale, position);
            VertexPlatform.vertex(consumer, position.x, position.y, position.z, red, green, blue, alpha, corner[3] / textureX, corner[4] / textureY, packedOverlay, packedLight, normal.x, normal.y,
                normal.z);
        }
    }
}
