package com.flansmod.client.tmt;

import com.flansmodultimate.client.model.ModelBase;
import com.flansmodultimate.client.model.ModelRenderer;
import com.flansmodultimate.client.render.EntityVertexBatch;
import com.flansmodultimate.client.render.EnumRenderPass;
import com.flansmodultimate.client.render.gpu.GeometryRevision;
import com.flansmodultimate.client.render.gpu.GpuModelCache;
import com.flansmodultimate.client.render.gpu.RenderDiagnostics;
import com.flansmodultimate.client.render.gpu.RigidGeometry;
import com.flansmodultimate.client.render.gpu.RigidGeometryConsumer;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.wolffsmod.api.client.model.IModelBase;
import com.wolffsmod.api.client.model.TexturedQuad;
import lombok.Getter;
import lombok.Setter;
import org.jetbrains.annotations.NotNull;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.atomic.AtomicReference;

/**
 * An extension to the ModelRenderer class. It basically is a copy of ModelRenderer,
 * however, it contains various new methods to make your models.
 * <br />
 * <br />
 * Since the ModelRendererTurbo class gets loaded during startup, the models made
 * can be very complex. This is why I can afford to add, for example, Wavefront OBJ
 * support or have the addSprite method, methods that add a lot of vertices and
 * polygons.
 *
 * @author GaryCXJk - original implementation
 * @author Wolff - modernized implementation
 */
@SuppressWarnings({"unused", "java:S1104"})
public class ModelRendererTurbo extends ModelRenderer
{
    public static final int MR_FRONT = 0;
    public static final int MR_BACK = 1;
    public static final int MR_LEFT = 2;
    public static final int MR_RIGHT = 3;
    public static final int MR_TOP = 4;
    public static final int MR_BOTTOM = 5;

    public boolean glow;
    public boolean glowAdditive;
    public boolean glowNoDepthWrite;
    public boolean flip;
    public boolean forcedRecompile;
    public boolean useLegacyCompiler;

    /** Render-thread sequence used to deduplicate shared transform vertices per part draw. */
    private static long transformationSequence;
    private static final ThreadLocal<ScreenSpaceCullingState> SCREEN_SPACE_CULLING = ThreadLocal.withInitial(ScreenSpaceCullingState::new);
    private static final AtomicReference<CullingOwner> cullingOwner = new AtomicReference<>();

    private int textureOffsetX;
    private int textureOffsetY;
    private PositionTextureVertex[] vertices;
    private TexturedPolygon[] faces;
    private int vertexCount;
    private int faceCount;
    /** Whether the last box added starts at the part's origin, so that only the rotation point places it. */
    @Getter
    private boolean builtAtOrigin;
    private TexturedPolygon[] renderFaces;
    private RenderPoseCache renderPoseCache;
    private Quaternionf rotationScratch;
    private RigidGeometry gpuGeometry;
    private long observedGeometryEpoch = -1;
    private long[] renderFaceRevisions = new long[0];
    private boolean renderFacesDirty = true;
    private boolean externallyMutableGeometry;
    private boolean boundsDirty = true;
    private boolean hasStaticBounds;
    private float boundsCenterX;
    private float boundsCenterY;
    private float boundsCenterZ;
    private float boundsRadius;
    /** Counts bound recomputations, so bounds derived from them know when to refresh. */
    private int boundsVersion;
    /** Changes whenever the part's baked render state does, so cached copies of it can tell they are stale. */
    private int renderPathRevision;
    private TransformGroup currentGroup;
    private TextureGroup currentTextureGroup;
    @Setter
    private String defaultTexture;

    private final Map<String, TransformGroup> transformGroup;
    private final Map<String, TextureGroup> textureGroup;

    public ModelRendererTurbo(IModelBase modelbase, String s)
    {
        super(modelbase, s);
        flip = false;
        mirror = false;
        showModel = true;
        isHidden = false;
        vertices = new PositionTextureVertex[0];
        faces = new TexturedPolygon[0];
        vertexCount = faceCount = 0;
        renderFaces = new TexturedPolygon[0];
        forcedRecompile = false;
        transformGroup = new HashMap<>();
        transformGroup.put("0", new TransformGroupBone(new Bone(0, 0, 0, 0), 1D));
        textureGroup = new HashMap<>();
        textureGroup.put("0", new TextureGroup());
        currentTextureGroup = textureGroup.get("0");
        defaultTexture = "";
        useLegacyCompiler = false;
    }

    public ModelRendererTurbo(IModelBase modelbase)
    {
        this(modelbase, null);
    }

    /**
     * Creates a new ModelRenderTurbo object. It requires the coordinates of the
     * position of the texture.
     *
     * @param textureX
     *            the x-coordinate on the texture
     * @param textureY
     *            the y-coordinate on the texture
     */
    public ModelRendererTurbo(IModelBase modelbase, int textureX, int textureY)
    {
        this(modelbase, textureX, textureY, 64, 32);
    }

    /**
     * Creates a new ModelRenderTurbo object. It requires the coordinates of the
     * position of the texture, but also allows you to specify the width and height
     * of the texture, allowing you to use bigger textures instead.
     */
    public ModelRendererTurbo(IModelBase modelbase, int textureX, int textureY, int textureU, int textureV)
    {
        this(modelbase);
        textureOffsetX = textureX;
        textureOffsetY = textureY;
        textureWidth = textureU;
        textureHeight = textureV;
    }

    public ModelRendererTurbo(ModelBase modelbase)
    {
        this((IModelBase) modelbase);
    }

    public ModelRendererTurbo(ModelBase modelbase, String s)
    {
        this((IModelBase) modelbase, s);
    }

    public ModelRendererTurbo(ModelBase modelbase, int textureX, int textureY)
    {
        this((IModelBase) modelbase, textureX, textureY);
    }

    public ModelRendererTurbo(ModelBase modelbase, int textureX, int textureY, int textureU, int textureV)
    {
        this((IModelBase) modelbase, textureX, textureY, textureU, textureV);
    }

    /**
     * Creates a new polygon.
     *
     * @param verts
     *            an array of vertices
     */
    public void addPolygon(PositionTextureVertex[] verts)
    {
        exposeGeometry();
        appendGeometry(verts, new TexturedPolygon[]{new TexturedPolygon(verts)});
    }

    /**
     * Creates a new polygon, and adds UV mapping to it.
     *
     * @param verts
     *            an array of vertices
     * @param uv
     *            an array of UV coordinates
     */
    public void addPolygon(PositionTextureVertex[] verts, int[][] uv)
    {
        try
        {
            for (int i = 0; i < verts.length; i++)
            {
                verts[i] = verts[i].setTexturePosition(uv[i][0] / textureWidth, uv[i][1] / textureHeight);
            }
        }
        finally
        {
            addPolygon(verts);
        }
    }

    /**
     * Creates a new polygon with a given UV.
     *
     * @param verts
     *            an array of vertices
     */
    public void addPolygon(PositionTextureVertex[] verts, int u1, int v1, int u2, int v2)
    {
        exposeGeometry();
        appendGeometry(verts, new TexturedPolygon[]{addPolygonReturn(verts, u1, v1, u2, v2)});
    }

    private TexturedPolygon addPolygonReturn(PositionTextureVertex[] verts, int u1, int v1, int u2, int v2, float q1, float q2, float q3, float q4)
    {
        if (verts.length < 3)
            return null;
        float uOffs = 1.0F / (textureWidth * 10.0F);
        float vOffs = 1.0F / (textureHeight * 10.0F);
        if (verts.length < 4)
        {
            float xMin = -1;
            float yMin = -1;
            float xMax = 0;
            float yMax = 0;

            for (PositionTextureVertex vert : verts)
            {
                float xPos = vert.texturePositionX;
                float yPos = vert.texturePositionY;
                xMax = Math.max(xMax, xPos);
                xMin = (xMin < -1 ? xPos : Math.min(xMin, xPos));
                yMax = Math.max(yMax, yPos);
                yMin = (yMin < -1 ? yPos : Math.min(yMin, yPos));
            }
            float uMin = u1 / textureWidth + uOffs;
            float vMin = v1 / textureHeight + vOffs;
            float uSize = (u2 - u1) / textureWidth - uOffs * 2;
            float vSize = (v2 - v1) / textureHeight - vOffs * 2;

            float xSize = xMax - xMin;
            float ySize = yMax - yMin;
            for (int i = 0; i < verts.length; i++)
            {
                float xPos = verts[i].texturePositionX;
                float yPos = verts[i].texturePositionY;
                xPos = (xPos - xMin) / xSize;
                yPos = (yPos - yMin) / ySize;
                verts[i] = verts[i].setTexturePosition(uMin + (xPos * uSize), vMin + (yPos * vSize));
            }
        }
        else
        {
            verts[0] = verts[0].setTexturePosition((u2 / textureWidth - uOffs) * q1, (v1 / textureHeight + vOffs) * q1, q1);
            verts[1] = verts[1].setTexturePosition((u1 / textureWidth + uOffs) * q2, (v1 / textureHeight + vOffs) * q2, q2);
            verts[2] = verts[2].setTexturePosition((u1 / textureWidth + uOffs) * q3, (v2 / textureHeight - vOffs) * q3, q3);
            verts[3] = verts[3].setTexturePosition((u2 / textureWidth - uOffs) * q4, (v2 / textureHeight - vOffs) * q4, q4);
        }
        return new TexturedPolygon(verts);
    }

    private TexturedPolygon addPolygonReturn(PositionTextureVertex[] verts, int u1, int v1, int u2, int v2)
    {
        if (verts.length < 3)
            return null;
        float uOffs = 1.0F / (textureWidth * 10.0F);
        float vOffs = 1.0F / (textureHeight * 10.0F);
        if (verts.length < 4)
        {
            float xMin = -1;
            float yMin = -1;
            float xMax = 0;
            float yMax = 0;

            for (PositionTextureVertex vert : verts)
            {
                float xPos = vert.texturePositionX;
                float yPos = vert.texturePositionY;
                xMax = Math.max(xMax, xPos);
                xMin = (xMin < -1 ? xPos : Math.min(xMin, xPos));
                yMax = Math.max(yMax, yPos);
                yMin = (yMin < -1 ? yPos : Math.min(yMin, yPos));
            }
            float uMin = u1 / textureWidth + uOffs;
            float vMin = v1 / textureHeight + vOffs;
            float uSize = (u2 - u1) / textureWidth - uOffs * 2;
            float vSize = (v2 - v1) / textureHeight - vOffs * 2;

            float xSize = xMax - xMin;
            float ySize = yMax - yMin;
            for (int i = 0; i < verts.length; i++)
            {
                float xPos = verts[i].texturePositionX;
                float yPos = verts[i].texturePositionY;
                xPos = (xPos - xMin) / xSize;
                yPos = (yPos - yMin) / ySize;
                verts[i] = verts[i].setTexturePosition(uMin + (xPos * uSize), vMin + (yPos * vSize));
            }
        }
        else
        {
            verts[0] = verts[0].setTexturePosition(u2 / textureWidth - uOffs, v1 / textureHeight + vOffs);
            verts[1] = verts[1].setTexturePosition(u1 / textureWidth + uOffs, v1 / textureHeight + vOffs);
            verts[2] = verts[2].setTexturePosition(u1 / textureWidth + uOffs, v2 / textureHeight - vOffs);
            verts[3] = verts[3].setTexturePosition(u2 / textureWidth - uOffs, v2 / textureHeight - vOffs);
        }
        return new TexturedPolygon(verts);
    }

    /**
     * Adds a rectangular shape. Basically, you can make any eight-pointed shape you want,
     * as the method requires eight vector coordinates.
     *
     * @param v
     *            a float array with three values, the x, y and z coordinates of the vertex
     * @param v1
     *            a float array with three values, the x, y and z coordinates of the vertex
     * @param v2
     *            a float array with three values, the x, y and z coordinates of the vertex
     * @param v3
     *            a float array with three values, the x, y and z coordinates of the vertex
     * @param v4
     *            a float array with three values, the x, y and z coordinates of the vertex
     * @param v5
     *            a float array with three values, the x, y and z coordinates of the vertex
     * @param v6
     *            a float array with three values, the x, y and z coordinates of the vertex
     * @param v7
     *            a float array with three values, the x, y and z coordinates of the vertex
     * @param w
     *            the width of the shape, used in determining the texture
     * @param h
     *            the height of the shape, used in determining the texture
     * @param d
     *            the depth of the shape, used in determining the texture
     */
    public void addRectShape(float[] v, float[] v1, float[] v2, float[] v3, float[] v4, float[] v5, float[] v6, float[] v7, int w, int h, int d)
    {
        float[] var1 = new float[]{1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1};
        addRectShape(v, v1, v2, v3, v4, v5, v6, v7, w, h, d, var1);
    }

    /**
     * Adds a rectangular shape. Basically, you can make any eight-pointed shape you want,
     * as the method requires eight vector coordinates. Also does some special texture mapping.
     *
     * @param v
     *            a float array with three values, the x, y and z coordinates of the vertex
     * @param v1
     *            a float array with three values, the x, y and z coordinates of the vertex
     * @param v2
     *            a float array with three values, the x, y and z coordinates of the vertex
     * @param v3
     *            a float array with three values, the x, y and z coordinates of the vertex
     * @param v4
     *            a float array with three values, the x, y and z coordinates of the vertex
     * @param v5
     *            a float array with three values, the x, y and z coordinates of the vertex
     * @param v6
     *            a float array with three values, the x, y and z coordinates of the vertex
     * @param v7
     *            a float array with three values, the x, y and z coordinates of the vertex
     * @param w
     *            the width of the shape, used in determining the texture
     * @param h
     *            the height of the shape, used in determining the texture
     * @param d
     *            the depth of the shape, used in determining the texture
     * @param qParam
     *            Array containing the q parameters in the order xBack, xBottom, xFront, xTop, yBack, yFront, yLeft, yRight, zBottom, zLeft, zRight, zTop
     */
    public void addRectShape(float[] v, float[] v1, float[] v2, float[] v3, float[] v4, float[] v5, float[] v6, float[] v7, int w, int h, int d, float[] qParam)
    {
        PositionTextureVertex[] verts = new PositionTextureVertex[8];
        TexturedPolygon[] poly = new TexturedPolygon[6];
        PositionTextureVertex positionTexturevertex = new PositionTextureVertex(v[0], v[1], v[2], 0.0F, 0.0F);
        PositionTextureVertex positionTexturevertex1 = new PositionTextureVertex(v1[0], v1[1], v1[2], 0.0F, 8F);
        PositionTextureVertex positionTexturevertex2 = new PositionTextureVertex(v2[0], v2[1], v2[2], 8F, 8F);
        PositionTextureVertex positionTexturevertex3 = new PositionTextureVertex(v3[0], v3[1], v3[2], 8F, 0.0F);
        PositionTextureVertex positionTexturevertex4 = new PositionTextureVertex(v4[0], v4[1], v4[2], 0.0F, 0.0F);
        PositionTextureVertex positionTexturevertex5 = new PositionTextureVertex(v5[0], v5[1], v5[2], 0.0F, 8F);
        PositionTextureVertex positionTexturevertex6 = new PositionTextureVertex(v6[0], v6[1], v6[2], 8F, 8F);
        PositionTextureVertex positionTexturevertex7 = new PositionTextureVertex(v7[0], v7[1], v7[2], 8F, 0.0F);
        verts[0] = positionTexturevertex;
        verts[1] = positionTexturevertex1;
        verts[2] = positionTexturevertex2;
        verts[3] = positionTexturevertex3;
        verts[4] = positionTexturevertex4;
        verts[5] = positionTexturevertex5;
        verts[6] = positionTexturevertex6;
        verts[7] = positionTexturevertex7;
        poly[0] = addPolygonReturn(new PositionTextureVertex[]{positionTexturevertex5, positionTexturevertex1, positionTexturevertex2, positionTexturevertex6}, textureOffsetX + d + w,
            textureOffsetY + d, textureOffsetX + d + w + d, textureOffsetY + d + h, 1F, qParam[7], qParam[10] * qParam[7], qParam[10]);
        poly[1] = addPolygonReturn(new PositionTextureVertex[]{positionTexturevertex, positionTexturevertex4, positionTexturevertex7, positionTexturevertex3}, textureOffsetX, textureOffsetY + d,
            textureOffsetX + d, textureOffsetY + d + h, qParam[9] * qParam[6], qParam[9], 1F, qParam[6]);
        poly[2] = addPolygonReturn(new PositionTextureVertex[]{positionTexturevertex5, positionTexturevertex4, positionTexturevertex, positionTexturevertex1}, textureOffsetX + d, textureOffsetY,
            textureOffsetX + d + w, textureOffsetY + d, 1F, qParam[8], qParam[1] * qParam[8], qParam[1]);
        poly[3] = addPolygonReturn(new PositionTextureVertex[]{positionTexturevertex2, positionTexturevertex3, positionTexturevertex7, positionTexturevertex6}, textureOffsetX + d + w, textureOffsetY,
            textureOffsetX + d + w + w, textureOffsetY + d, qParam[3], qParam[3] * qParam[11], qParam[11], 1F);
        poly[4] = addPolygonReturn(new PositionTextureVertex[]{positionTexturevertex1, positionTexturevertex, positionTexturevertex3, positionTexturevertex2}, textureOffsetX + d, textureOffsetY + d,
            textureOffsetX + d + w, textureOffsetY + d + h, qParam[0], qParam[0] * qParam[4], qParam[4], 1F);
        poly[5] = addPolygonReturn(new PositionTextureVertex[]{positionTexturevertex4, positionTexturevertex5, positionTexturevertex6, positionTexturevertex7}, textureOffsetX + d + w + d,
            textureOffsetY + d, textureOffsetX + d + w + d + w, textureOffsetY + d + h, qParam[2] * qParam[5], qParam[2], 1F, qParam[5]);
        if (mirror ^ flip)
        {
            for (TexturedPolygon aPoly : poly)
            {
                aPoly.flipFace();
            }

        }

        appendGeometry(verts, poly);
    }

    /**
     * Adds a new box to the model.
     *
     * @param x
     *            the starting x-position
     * @param y
     *            the starting y-position
     * @param z
     *            the starting z-position
     * @param w
     *            the width (over the x-direction)
     * @param h
     *            the height (over the y-direction)
     * @param d
     *            the depth (over the z-direction)
     */
    @Override
    public ModelRendererTurbo addBox(float x, float y, float z, int w, int h, int d)
    {
        addBox(x, y, z, w, h, d, 0.0F);
        return this;
    }

    /**
     * Adds a new box to the model.
     *
     * @param x
     *            the starting x-position
     * @param y
     *            the starting y-position
     * @param z
     *            the starting z-position
     * @param w
     *            the width (over the x-direction)
     * @param h
     *            the height (over the y-direction)
     * @param d
     *            the depth (over the z-direction)
     * @param expansion
     *            the expansion of the box. It increases the size in each direction by that many.
     */
    @Override
    public void addBox(float x, float y, float z, int w, int h, int d, float expansion)
    {
        addBox(x, y, z, w, h, d, expansion, 1F);
    }

    /**
     * Adds a new box to the model.
     *
     * @param x
     *            the starting x-position
     * @param y
     *            the starting y-position
     * @param z
     *            the starting z-position
     * @param w
     *            the width (over the x-direction)
     * @param h
     *            the height (over the y-direction)
     * @param d
     *            the depth (over the z-direction)
     * @param expansion
     *            the expansion of the box. It increases the size in each direction by that many. It's independent from the scale.
     */
    public void addBox(float x, float y, float z, int w, int h, int d, float expansion, float scale)
    {
        builtAtOrigin = x == 0F && y == 0F && z == 0F;

        float scaleX = w * scale;
        float scaleY = h * scale;
        float scaleZ = d * scale;

        float x1 = x + scaleX;
        float y1 = y + scaleY;
        float z1 = z + scaleZ;

        float expX = expansion + scaleX - w;
        float expY = expansion + scaleY - h;
        float expZ = expansion + scaleZ - d;

        x -= expX;
        y -= expY;
        z -= expZ;
        x1 += expansion;
        y1 += expansion;
        z1 += expansion;
        if (mirror)
        {
            float xTemp = x1;
            x1 = x;
            x = xTemp;
        }

        float[] v = {x, y, z};
        float[] v1 = {x1, y, z};
        float[] v2 = {x1, y1, z};
        float[] v3 = {x, y1, z};
        float[] v4 = {x, y, z1};
        float[] v5 = {x1, y, z1};
        float[] v6 = {x1, y1, z1};
        float[] v7 = {x, y1, z1};
        addRectShape(v, v1, v2, v3, v4, v5, v6, v7, w, h, d);
    }

    /**
     * Adds a trapezoid-like shape. It's achieved by expanding the shape on one side.
     * You can use the static variables <code>MR_RIGHT</code>, <code>MR_LEFT</code>,
     * <code>MR_FRONT</code>, <code>MR_BACK</code>, <code>MR_TOP</code> and
     * <code>MR_BOTTOM</code>.
     *
     * @param x
     *            the starting x-position
     * @param y
     *            the starting y-position
     * @param z
     *            the starting z-position
     * @param w
     *            the width (over the x-direction)
     * @param h
     *            the height (over the y-direction)
     * @param d
     *            the depth (over the z-direction)
     * @param scale
     *            the "scale" of the box. It only increases the size in each direction by that many.
     * @param bottomScale
     *            the "scale" of the bottom
     * @param dir
     *            the side the scaling is applied to
     */
    public void addTrapezoid(float x, float y, float z, int w, int h, int d, float scale, float bottomScale, int dir)
    {
        float f4 = x + w;
        float f5 = y + h;
        float f6 = z + d;
        x -= scale;
        y -= scale;
        z -= scale;
        f4 += scale;
        f5 += scale;
        f6 += scale;

        int m = (mirror ? -1 : 1);
        if (mirror)
        {
            float f7 = f4;
            f4 = x;
            x = f7;
        }

        float[] v = {x, y, z};
        float[] v1 = {f4, y, z};
        float[] v2 = {f4, f5, z};
        float[] v3 = {x, f5, z};
        float[] v4 = {x, y, f6};
        float[] v5 = {f4, y, f6};
        float[] v6 = {f4, f5, f6};
        float[] v7 = {x, f5, f6};

        switch (dir)
        {
            case MR_RIGHT :
                v[1] -= bottomScale;
                v[2] -= bottomScale;
                v3[1] += bottomScale;
                v3[2] -= bottomScale;
                v4[1] -= bottomScale;
                v4[2] += bottomScale;
                v7[1] += bottomScale;
                v7[2] += bottomScale;
                break;
            case MR_LEFT :
                v1[1] -= bottomScale;
                v1[2] -= bottomScale;
                v2[1] += bottomScale;
                v2[2] -= bottomScale;
                v5[1] -= bottomScale;
                v5[2] += bottomScale;
                v6[1] += bottomScale;
                v6[2] += bottomScale;
                break;
            case MR_FRONT :
                v[0] -= m * bottomScale;
                v[1] -= bottomScale;
                v1[0] += m * bottomScale;
                v1[1] -= bottomScale;
                v2[0] += m * bottomScale;
                v2[1] += bottomScale;
                v3[0] -= m * bottomScale;
                v3[1] += bottomScale;
                break;
            case MR_BACK :
                v4[0] -= m * bottomScale;
                v4[1] -= bottomScale;
                v5[0] += m * bottomScale;
                v5[1] -= bottomScale;
                v6[0] += m * bottomScale;
                v6[1] += bottomScale;
                v7[0] -= m * bottomScale;
                v7[1] += bottomScale;
                break;
            case MR_TOP :
                v[0] -= m * bottomScale;
                v[2] -= bottomScale;
                v1[0] += m * bottomScale;
                v1[2] -= bottomScale;
                v4[0] -= m * bottomScale;
                v4[2] += bottomScale;
                v5[0] += m * bottomScale;
                v5[2] += bottomScale;
                break;
            case MR_BOTTOM :
                v2[0] += m * bottomScale;
                v2[2] -= bottomScale;
                v3[0] -= m * bottomScale;
                v3[2] -= bottomScale;
                v6[0] += m * bottomScale;
                v6[2] += bottomScale;
                v7[0] -= m * bottomScale;
                v7[2] += bottomScale;
                break;
            default :
                break;
        }

        addRectShape(v, v1, v2, v3, v4, v5, v6, v7, w, h, d);
    }

    /**
     * Adds a trapezoid-like shape. It's achieved by expanding the shape on one side.
     * You can use the static variables <code>MR_RIGHT</code>, <code>MR_LEFT</code>,
     * <code>MR_FRONT</code>, <code>MR_BACK</code>, <code>MR_TOP</code> and
     * <code>MR_BOTTOM</code>.
     *
     * @param x
     *            the starting x-position
     * @param y
     *            the starting y-position
     * @param z
     *            the starting z-position
     * @param w
     *            the width (over the x-direction)
     * @param h
     *            the height (over the y-direction)
     * @param d
     *            the depth (over the z-direction)
     * @param scale
     *            the "scale" of the box. It only increases the size in each direction by that many.
     * @param bScale1
     *            the "scale" of the bottom - Top
     * @param bScale2
     *            the "scale" of the bottom - Bottom
     * @param bScale3
     *            the "scale" of the bottom - Left
     * @param bScale4
     *            the "scale" of the bottom - Right
     * @param dir
     *            the side the scaling is applied to
     */
    public void addFlexBox(float x, float y, float z, int w, int h, int d, float scale, float bScale1, float bScale2, float bScale3, float bScale4, int dir)
    {
        float f4 = x + w;
        float f5 = y + h;
        float f6 = z + d;
        x -= scale;
        y -= scale;
        z -= scale;
        f4 += scale;
        f5 += scale;
        f6 += scale;

        int m = (mirror ? -1 : 1);
        if (mirror)
        {
            float f7 = f4;
            f4 = x;
            x = f7;
        }

        float[] v = {x, y, z};
        float[] v1 = {f4, y, z};
        float[] v2 = {f4, f5, z};
        float[] v3 = {x, f5, z};
        float[] v4 = {x, y, f6};
        float[] v5 = {f4, y, f6};
        float[] v6 = {f4, f5, f6};
        float[] v7 = {x, f5, f6};

        switch (dir)
        {
            case MR_RIGHT :
                v[1] -= bScale1;
                v[2] -= bScale3;
                v3[1] += bScale2;
                v3[2] -= bScale3;
                v4[1] -= bScale1;
                v4[2] += bScale4;
                v7[1] += bScale2;
                v7[2] += bScale4;
                break;
            case MR_LEFT :
                v1[1] -= bScale1;
                v1[2] -= bScale3;
                v2[1] += bScale2;
                v2[2] -= bScale3;
                v5[1] -= bScale1;
                v5[2] += bScale4;
                v6[1] += bScale2;
                v6[2] += bScale4;
                break;
            case MR_FRONT :
                v[0] -= m * bScale4;
                v[1] -= bScale1;
                v1[0] += m * bScale3;
                v1[1] -= bScale1;
                v2[0] += m * bScale3;
                v2[1] += bScale2;
                v3[0] -= m * bScale4;
                v3[1] += bScale2;
                break;
            case MR_BACK :
                v4[0] -= m * bScale4;
                v4[1] -= bScale1;
                v5[0] += m * bScale3;
                v5[1] -= bScale1;
                v6[0] += m * bScale3;
                v6[1] += bScale2;
                v7[0] -= m * bScale4;
                v7[1] += bScale2;
                break;
            case MR_TOP :
                v[0] -= m * bScale1;
                v[2] -= bScale3;
                v1[0] += m * bScale2;
                v1[2] -= bScale3;
                v4[0] -= m * bScale1;
                v4[2] += bScale4;
                v5[0] += m * bScale2;
                v5[2] += bScale4;
                break;
            case MR_BOTTOM :
                v2[0] += m * bScale2;
                v2[2] -= bScale3;
                v3[0] -= m * bScale1;
                v3[2] -= bScale3;
                v6[0] += m * bScale2;
                v6[2] += bScale4;
                v7[0] -= m * bScale1;
                v7[2] += bScale4;
                break;
            default :
                break;
        }

        addRectShape(v, v1, v2, v3, v4, v5, v6, v7, w, h, d);
    }

    /**
     * Adds a trapezoid-like shape. It's achieved by expanding the shape on one side.
     * You can use the static variables <code>MR_RIGHT</code>, <code>MR_LEFT</code>,
     * <code>MR_FRONT</code>, <code>MR_BACK</code>, <code>MR_TOP</code> and
     * <code>MR_BOTTOM</code>.
     *
     * @param x
     *            the starting x-position
     * @param y
     *            the starting y-position
     * @param z
     *            the starting z-position
     * @param w
     *            the width (over the x-direction)
     * @param h
     *            the height (over the y-direction)
     * @param d
     *            the depth (over the z-direction)
     * @param scale
     *            the "scale" of the box. It only increases the size in each direction by that many.
     * @param bScale1
     *            the "scale" of the bottom - Top
     * @param bScale2
     *            the "scale" of the bottom - Bottom
     * @param bScale3
     *            the "scale" of the bottom - Left
     * @param bScale4
     *            the "scale" of the bottom - Right
     * @param fScale1
     *            the "scale" of the top - Left
     * @param fScale2
     *            the "scale" of the top - Right
     * @param dir
     *            the side the scaling is applied to
     */
    public void addFlexTrapezoid(float x, float y, float z, int w, int h, int d, float scale, float bScale1, float bScale2, float bScale3, float bScale4, float fScale1, float fScale2, int dir)
    {
        float f4 = x + w;
        float f5 = y + h;
        float f6 = z + d;
        x -= scale;
        y -= scale;
        z -= scale;
        f4 += scale;
        f5 += scale;
        f6 += scale;

        int m = (mirror ? -1 : 1);
        if (mirror)
        {
            float f7 = f4;
            f4 = x;
            x = f7;
        }

        float[] v = {x, y, z};
        float[] v1 = {f4, y, z};
        float[] v2 = {f4, f5, z};
        float[] v3 = {x, f5, z};
        float[] v4 = {x, y, f6};
        float[] v5 = {f4, y, f6};
        float[] v6 = {f4, f5, f6};
        float[] v7 = {x, f5, f6};

        switch (dir)
        {
            case MR_RIGHT :
                v[2] -= fScale1;
                v1[2] -= fScale1;
                v4[2] += fScale2;
                v5[2] += fScale2;

                v[1] -= bScale1;
                v[2] -= bScale3;
                v3[1] += bScale2;
                v3[2] -= bScale3;
                v4[1] -= bScale1;
                v4[2] += bScale4;
                v7[1] += bScale2;
                v7[2] += bScale4;
                break;
            case MR_LEFT :
                v[2] -= fScale1;
                v1[2] -= fScale1;
                v4[2] += fScale2;
                v5[2] += fScale2;

                v1[1] -= bScale1;
                v1[2] -= bScale3;
                v2[1] += bScale2;
                v2[2] -= bScale3;
                v5[1] -= bScale1;
                v5[2] += bScale4;
                v6[1] += bScale2;
                v6[2] += bScale4;
                break;
            case MR_FRONT :
                v1[1] -= fScale1;
                v5[1] -= fScale1;
                v2[1] += fScale2;
                v6[1] += fScale2;

                v[0] -= m * bScale4;
                v[1] -= bScale1;
                v1[0] += m * bScale3;
                v1[1] -= bScale1;
                v2[0] += m * bScale3;
                v2[1] += bScale2;
                v3[0] -= m * bScale4;
                v3[1] += bScale2;
                break;
            case MR_BACK :
                v1[1] -= fScale1;
                v5[1] -= fScale1;
                v2[1] += fScale2;
                v6[1] += fScale2;

                v4[0] -= m * bScale4;
                v4[1] -= bScale1;
                v5[0] += m * bScale3;
                v5[1] -= bScale1;
                v6[0] += m * bScale3;
                v6[1] += bScale2;
                v7[0] -= m * bScale4;
                v7[1] += bScale2;
                break;
            case MR_TOP :
                v1[2] -= fScale1;
                v2[2] -= fScale1;
                v5[2] += fScale2;
                v6[2] += fScale2;

                v[0] -= m * bScale1;
                v[2] -= bScale3;
                v1[0] += m * bScale2;
                v1[2] -= bScale3;
                v4[0] -= m * bScale1;
                v4[2] += bScale4;
                v5[0] += m * bScale2;
                v5[2] += bScale4;
                break;
            case MR_BOTTOM :
                v1[2] -= fScale1;
                v2[2] -= fScale1;
                v5[2] += fScale2;
                v6[2] += fScale2;

                v2[0] += m * bScale2;
                v2[2] -= bScale3;
                v3[0] -= m * bScale1;
                v3[2] -= bScale3;
                v6[0] += m * bScale2;
                v6[2] += bScale4;
                v7[0] -= m * bScale1;
                v7[2] += bScale4;
                break;
            default :
                break;
        }

        addRectShape(v, v1, v2, v3, v4, v5, v6, v7, w, h, d);
    }

    /**
     * Adds a box with float width, height and depth. Who knows what it will do to the texture.
     *
     * @param x
     *            the starting x-positions
     * @param y
     *            the starting y-position
     * @param z
     *            the starting z-position
     * @param w
     *            the width (over the x-direction)
     * @param h
     *            the height (over the y-direction)
     * @param d
     *            the depth (over the z-direction)
     */
    public void addBox(float x, float y, float z, float w, float h, float d)
    {
        int rw = Mth.ceil(w);
        int rh = Mth.ceil(h);
        int rd = Mth.ceil(d);
        w -= rw;
        h -= rh;
        d -= rd;
        addShapeBox(x, y, z, rw, rh, rd, 0F, 0F, 0F, 0F, w, 0F, 0F, w, 0F, d, 0F, 0F, d, 0F, h, 0F, w, h, 0F, w, h, d, 0F, h, d);
    }

    /**
     * Adds a trapezoid-like shape. It's achieved by expanding the shape on one side.
     * You can use the static variables <code>MR_RIGHT</code>, <code>MR_LEFT</code>,
     * <code>MR_FRONT</code>, <code>MR_BACK</code>, <code>MR_TOP</code> and
     * <code>MR_BOTTOM</code>.
     *
     * @param x
     *            the starting x-position
     * @param y
     *            the starting y-position
     * @param z
     *            the starting z-position
     * @param w
     *            the width (over the x-direction)
     * @param h
     *            the height (over the y-direction)
     * @param d
     *            the depth (over the z-direction)
     * @param scale
     *            the "scale" of the box. It only increases the size in each direction by that many.
     * @param x0,y0,z0
     *            - x7,y7,z7 the modifiers of the box corners. each corner can changed seperat by x/y/z values
     */
    public void addShapeBox(float x, float y, float z, int w, int h, int d, float scale, float x0, float y0, float z0, float x1, float y1, float z1, float x2, float y2, float z2, float x3, float y3,
        float z3, float x4, float y4, float z4, float x5, float y5, float z5, float x6, float y6, float z6, float x7, float y7, float z7)
    {
        builtAtOrigin = x == 0F && y == 0F && z == 0F;

        float f4 = x + w;
        float f5 = y + h;
        float f6 = z + d;
        x -= scale;
        y -= scale;
        z -= scale;
        f4 += scale;
        f5 += scale;
        f6 += scale;

        if (mirror)
        {
            float f7 = f4;
            f4 = x;
            x = f7;
        }

        float[] v = {x - x0, y - y0, z - z0};
        float[] v1 = {f4 + x1, y - y1, z - z1};
        float[] v2 = {f4 + x5, f5 + y5, z - z5};
        float[] v3 = {x - x4, f5 + y4, z - z4};
        float[] v4 = {x - x3, y - y3, f6 + z3};
        float[] v5 = {f4 + x2, y - y2, f6 + z2};
        float[] v6 = {f4 + x6, f5 + y6, f6 + z6};
        float[] v7 = {x - x7, f5 + y7, f6 + z7};

        addRectShape(v, v1, v2, v3, v4, v5, v6, v7, w, h, d);
    }

    /**
     * Creates a shape from a 2D vector shape.
     *
     * @param x
     *            the starting x position
     * @param y
     *            the starting y position
     * @param z
     *            the starting z position
     * @param coordinates
     *            an array of coordinates that form the shape
     * @param depth
     *            the depth of the shape
     * @param shapeTextureWidth
     *            the width of the texture of one side of the shape
     * @param shapeTextureHeight
     *            the height of the texture the shape
     * @param sideTextureWidth
     *            the width of the texture of the side of the shape
     * @param sideTextureHeight
     *            the height of the texture of the side of the shape
     * @param direction
     *            the direction the starting point of the shape is facing
     */
    public void addShape3D(float x, float y, float z, Coord2D[] coordinates, float depth, int shapeTextureWidth, int shapeTextureHeight, int sideTextureWidth, int sideTextureHeight, int direction)
    {
        addShape3D(x, y, z, coordinates, depth, shapeTextureWidth, shapeTextureHeight, sideTextureWidth, sideTextureHeight, direction, null);
    }

    /**
     * Creates a shape from a 2D vector shape.
     *
     * @param x
     *            the starting x position
     * @param y
     *            the starting y position
     * @param z
     *            the starting z position
     * @param coordinates
     *            an array of coordinates that form the shape
     * @param depth
     *            the depth of the shape
     * @param shapeTextureWidth
     *            the width of the texture of one side of the shape
     * @param shapeTextureHeight
     *            the height of the texture the shape
     * @param sideTextureWidth
     *            the width of the texture of the side of the shape
     * @param sideTextureHeight
     *            the height of the texture of the side of the shape
     * @param direction
     *            the direction the starting point of the shape is facing
     * @param faceLengths
     *            An array with the length of each face. Used to set
     *            the texture width of each face on the side manually.
     */
    public void addShape3D(float x, float y, float z, Coord2D[] coordinates, float depth, int shapeTextureWidth, int shapeTextureHeight, int sideTextureWidth, int sideTextureHeight, int direction,
        float[] faceLengths)
    {
        addShape3D(x, y, z, new Shape2D(coordinates), depth, shapeTextureWidth, shapeTextureHeight, sideTextureWidth, sideTextureHeight, direction, faceLengths);
    }

    /**
     * Creates a shape from a 2D vector shape.
     *
     * @param x
     *            the starting x position
     * @param y
     *            the starting y position
     * @param z
     *            the starting z position
     * @param coordinates
     *            an ArrayList of coordinates that form the shape
     * @param depth
     *            the depth of the shape
     * @param shapeTextureWidth
     *            the width of the texture of one side of the shape
     * @param shapeTextureHeight
     *            the height of the texture the shape
     * @param sideTextureWidth
     *            the width of the texture of the side of the shape
     * @param sideTextureHeight
     *            the height of the texture of the side of the shape
     * @param direction
     *            the direction the starting point of the shape is facing
     */
    public void addShape3D(float x, float y, float z, ArrayList<Coord2D> coordinates, float depth, int shapeTextureWidth, int shapeTextureHeight, int sideTextureWidth, int sideTextureHeight,
        int direction)
    {
        addShape3D(x, y, z, coordinates, depth, shapeTextureWidth, shapeTextureHeight, sideTextureWidth, sideTextureHeight, direction, null);
    }

    /**
     * Creates a shape from a 2D vector shape.
     *
     * @param x
     *            the starting x position
     * @param y
     *            the starting y position
     * @param z
     *            the starting z position
     * @param coordinates
     *            an ArrayList of coordinates that form the shape
     * @param depth
     *            the depth of the shape
     * @param shapeTextureWidth
     *            the width of the texture of one side of the shape
     * @param shapeTextureHeight
     *            the height of the texture the shape
     * @param sideTextureWidth
     *            the width of the texture of the side of the shape
     * @param sideTextureHeight
     *            the height of the texture of the side of the shape
     * @param direction
     *            the direction the starting point of the shape is facing
     * @param faceLengths
     *            An array with the length of each face. Used to set
     *            the texture width of each face on the side manually.
     */
    @SuppressWarnings("java:S1319")
    public void addShape3D(float x, float y, float z, ArrayList<Coord2D> coordinates, float depth, int shapeTextureWidth, int shapeTextureHeight, int sideTextureWidth, int sideTextureHeight,
        int direction, float[] faceLengths)
    {
        addShape3D(x, y, z, new Shape2D(coordinates), depth, shapeTextureWidth, shapeTextureHeight, sideTextureWidth, sideTextureHeight, direction, faceLengths);
    }

    /**
     * Creates a shape from a 2D vector shape.
     *
     * @param x
     *            the starting x position
     * @param y
     *            the starting y position
     * @param z
     *            the starting z position
     * @param shape
     *            a Shape2D which contains the coordinates of the shape points
     * @param depth
     *            the depth of the shape
     * @param shapeTextureWidth
     *            the width of the texture of one side of the shape
     * @param shapeTextureHeight
     *            the height of the texture the shape
     * @param sideTextureWidth
     *            the width of the texture of the side of the shape
     * @param sideTextureHeight
     *            the height of the texture of the side of the shape
     * @param direction
     *            the direction the starting point of the shape is facing
     */
    public void addShape3D(float x, float y, float z, Shape2D shape, float depth, int shapeTextureWidth, int shapeTextureHeight, int sideTextureWidth, int sideTextureHeight, int direction)
    {
        addShape3D(x, y, z, shape, depth, shapeTextureWidth, shapeTextureHeight, sideTextureWidth, sideTextureHeight, direction, null);
    }

    /**
     * Creates a shape from a 2D vector shape.
     *
     * @param x
     *            the starting x position
     * @param y
     *            the starting y position
     * @param z
     *            the starting z position
     * @param shape
     *            a Shape2D which contains the coordinates of the shape points
     * @param depth
     *            the depth of the shape
     * @param shapeTextureWidth
     *            the width of the texture of one side of the shape
     * @param shapeTextureHeight
     *            the height of the texture the shape
     * @param sideTextureWidth
     *            the width of the texture of the side of the shape
     * @param sideTextureHeight
     *            the height of the texture of the side of the shape
     * @param direction
     *            the direction the starting point of the shape is facing
     * @param faceLengths
     *            An array with the length of each face. Used to set
     *            the texture width of each face on the side manually.
     */
    public void addShape3D(float x, float y, float z, Shape2D shape, float depth, int shapeTextureWidth, int shapeTextureHeight, int sideTextureWidth, int sideTextureHeight, int direction,
        float[] faceLengths)
    {
        float rotX = 0;
        float rotY = 0;
        float rotZ = 0;
        switch (direction)
        {
            case MR_LEFT :
                rotY = Mth.PI / 2;
                break;
            case MR_RIGHT :
                rotY = -Mth.PI / 2;
                break;
            case MR_TOP :
                rotX = Mth.PI / 2;
                break;
            case MR_BOTTOM :
                rotX = -Mth.PI / 2;
                break;
            case MR_FRONT :
                rotY = Mth.PI;
                break;
            default :
                break;
        }
        addShape3D(x, y, z, shape, depth, shapeTextureWidth, shapeTextureHeight, sideTextureWidth, sideTextureHeight, rotX, rotY, rotZ, faceLengths);
    }

    /**
     * Creates a shape from a 2D vector shape.
     *
     * @param x
     *            the starting x position
     * @param y
     *            the starting y position
     * @param z
     *            the starting z position
     * @param shape
     *            a Shape2D which contains the coordinates of the shape points
     * @param depth
     *            the depth of the shape
     * @param shapeTextureWidth
     *            the width of the texture of one side of the shape
     * @param shapeTextureHeight
     *            the height of the texture the shape
     * @param sideTextureWidth
     *            the width of the texture of the side of the shape
     * @param sideTextureHeight
     *            the height of the texture of the side of the shape
     * @param rotX
     *            the rotation around the x-axis
     * @param rotY
     *            the rotation around the y-axis
     * @param rotZ
     *            the rotation around the z-axis
     */
    public void addShape3D(float x, float y, float z, Shape2D shape, float depth, int shapeTextureWidth, int shapeTextureHeight, int sideTextureWidth, int sideTextureHeight, float rotX, float rotY,
        float rotZ)
    {
        addShape3D(x, y, z, shape, depth, shapeTextureWidth, shapeTextureHeight, sideTextureWidth, sideTextureHeight, rotX, rotY, rotZ, null);
    }

    public void addShape3D(float x, float y, float z, Shape2D shape, float depth, int shapeTextureWidth, int shapeTextureHeight, int sideTextureWidth, int sideTextureHeight, float rotX, float rotY,
        float rotZ, float[] faceLengths)
    {
        Shape3D shape3D = shape.extrude(x, y, z, rotX, rotY, rotZ, depth, textureOffsetX, textureOffsetY, textureWidth, textureHeight, shapeTextureWidth, shapeTextureHeight, sideTextureWidth,
            sideTextureHeight, faceLengths);

        if (flip)
        {
            for (int idx = 0; idx < shape3D.faces.length; idx++)
            {
                shape3D.faces[idx].flipFace();
            }
        }

        appendGeometry(shape3D.vertices, shape3D.faces);
    }

    /**
     * Adds a cube the size of one pixel. It will take a pixel from the texture and
     * uses that as the texture of said cube. The accurate name would actually be
     * "addVoxel". This method has been added to make it more compatible with Techne,
     * and allows for easy single-colored boxes.
     *
     * @param x
     *            the starting x-position
     * @param y
     *            the starting y-position
     * @param z
     *            the starting z-position
     * @param width
     *            the width of the box
     * @param height
     *            the height of the box
     * @param length
     *            the length of the box
     */
    public void addPixel(float x, float y, float z, float width, float height, float length)
    {
        addPixel(x, y, z, new float[]{width, height, length}, textureOffsetX, textureOffsetY);
    }

    /**
     * Adds a cube the size of one pixel. It will take a pixel from the texture and
     * uses that as the texture of said cube. The accurate name would actually be
     * "addVoxel". It will not overwrite the model data, but rather, it will add to
     * the model.
     *
     * @param x
     *            the starting x-position
     * @param y
     *            the starting y-position
     * @param z
     *            the starting z-position
     * @param scale
     *            the "scale" of the cube, where scale is a float integer consisting of three values
     * @param w
     *            the x-coordinate on the texture
     * @param h
     *            the y-coordinate on the texture
     */
    public void addPixel(float x, float y, float z, float[] scale, int w, int h)
    {
        PositionTextureVertex[] verts = new PositionTextureVertex[8];
        TexturedPolygon[] poly = new TexturedPolygon[6];

        float x1 = x + scale[0];
        float y1 = y + scale[1];
        float z1 = z + scale[2];

        float[] f = {x, y, z};
        float[] f1 = {x1, y, z};
        float[] f2 = {x1, y1, z};
        float[] f3 = {x, y1, z};
        float[] f4 = {x, y, z1};
        float[] f5 = {x1, y, z1};
        float[] f6 = {x1, y1, z1};
        float[] f7 = {x, y1, z1};
        PositionTextureVertex positionTexturevertex = new PositionTextureVertex(f[0], f[1], f[2], 0.0F, 0.0F);
        PositionTextureVertex positionTexturevertex1 = new PositionTextureVertex(f1[0], f1[1], f1[2], 0.0F, 8F);
        PositionTextureVertex positionTexturevertex2 = new PositionTextureVertex(f2[0], f2[1], f2[2], 8F, 8F);
        PositionTextureVertex positionTexturevertex3 = new PositionTextureVertex(f3[0], f3[1], f3[2], 8F, 0.0F);
        PositionTextureVertex positionTexturevertex4 = new PositionTextureVertex(f4[0], f4[1], f4[2], 0.0F, 0.0F);
        PositionTextureVertex positionTexturevertex5 = new PositionTextureVertex(f5[0], f5[1], f5[2], 0.0F, 8F);
        PositionTextureVertex positionTexturevertex6 = new PositionTextureVertex(f6[0], f6[1], f6[2], 8F, 8F);
        PositionTextureVertex positionTexturevertex7 = new PositionTextureVertex(f7[0], f7[1], f7[2], 8F, 0.0F);

        verts[0] = positionTexturevertex;
        verts[1] = positionTexturevertex1;
        verts[2] = positionTexturevertex2;
        verts[3] = positionTexturevertex3;
        verts[4] = positionTexturevertex4;
        verts[5] = positionTexturevertex5;
        verts[6] = positionTexturevertex6;
        verts[7] = positionTexturevertex7;

        poly[0] = addPolygonReturn(new PositionTextureVertex[]{positionTexturevertex5, positionTexturevertex1, positionTexturevertex2, positionTexturevertex6}, w, h, w + 1, h + 1);
        poly[1] = addPolygonReturn(new PositionTextureVertex[]{positionTexturevertex, positionTexturevertex4, positionTexturevertex7, positionTexturevertex3}, w, h, w + 1, h + 1);
        poly[2] = addPolygonReturn(new PositionTextureVertex[]{positionTexturevertex5, positionTexturevertex4, positionTexturevertex, positionTexturevertex1}, w, h, w + 1, h + 1);
        poly[3] = addPolygonReturn(new PositionTextureVertex[]{positionTexturevertex2, positionTexturevertex3, positionTexturevertex7, positionTexturevertex6}, w, h, w + 1, h + 1);
        poly[4] = addPolygonReturn(new PositionTextureVertex[]{positionTexturevertex1, positionTexturevertex, positionTexturevertex3, positionTexturevertex2}, w, h, w + 1, h + 1);
        poly[5] = addPolygonReturn(new PositionTextureVertex[]{positionTexturevertex4, positionTexturevertex5, positionTexturevertex6, positionTexturevertex7}, w, h, w + 1, h + 1);

        appendGeometry(verts, poly);
    }

    /**
     * Creates a model shaped like the exact image on the texture. Note that this method will
     * increase the amount of quads on your model, which could effectively slow down your
     * PC, so unless it is really a necessity to use it, I'd suggest you avoid using this
     * method to create your model.
     *
     * @param x
     *            the starting x-position
     * @param y
     *            the starting y-position
     * @param z
     *            the starting z-position
     * @param w
     *            the width of the sprite
     * @param h
     *            the height of the sprite
     * @param expansion
     *            the expansion of the sprite. It only increases the size in each direction by that many.
     */
    public void addSprite(float x, float y, float z, int w, int h, float expansion)
    {
        addSprite(x, y, z, w, h, 1, false, false, false, false, false, expansion);
    }

    /**
     * Creates a model shaped like the exact image on the texture. Note that this method will
     * increase the amount of quads on your model, which could effectively slow down your
     * PC, so unless it is really a necessity to use it, I'd suggest you avoid using this
     * method to create your model.
     *
     * @param x
     *            the starting x-position
     * @param y
     *            the starting y-position
     * @param z
     *            the starting z-position
     * @param w
     *            the width of the sprite
     * @param h
     *            the height of the sprite
     * @param rotX
     *            a boolean to define if it rotates 90 degrees around its yaw-axis
     * @param rotY
     *            a boolean to define if it rotates 90 degrees around its pitch-axis
     * @param rotZ
     *            a boolean to define if it rotates 90 degrees around its roll-axis
     * @param mirrorX
     *            a boolean to define if the sprite should be mirrored
     * @param mirrorY
     *            a boolean to define if the sprite should be flipped
     * @param expansion
     *            the expansion of the sprite. It only increases the size in each direction by that many.
     */
    public void addSprite(float x, float y, float z, int w, int h, boolean rotX, boolean rotY, boolean rotZ, boolean mirrorX, boolean mirrorY, float expansion)
    {
        addSprite(x, y, z, w, h, 1, rotX, rotY, rotZ, mirrorX, mirrorY, expansion);
    }

    /**
     * Creates a model shaped like the exact image on the texture. Note that this method will
     * increase the amount of quads on your model, which could effectively slow down your
     * PC, so unless it is really a necessity to use it, I'd suggest you avoid using this
     * method to create your model.
     *
     * @param x
     *            the starting x-position
     * @param y
     *            the starting y-position
     * @param z
     *            the starting z-position
     * @param w
     *            the width of the sprite
     * @param h
     *            the height of the sprite
     * @param d
     *            the depth of the shape itself
     * @param rotX
     *            a boolean to define if it rotates 90 degrees around its yaw-axis
     * @param rotY
     *            a boolean to define if it rotates 90 degrees around its pitch-axis
     * @param rotZ
     *            a boolean to define if it rotates 90 degrees around its roll-axis
     * @param mirrorX
     *            a boolean to define if the sprite should be mirrored
     * @param mirrorY
     *            a boolean to define if the sprite should be flipped
     * @param expansion
     *            the expansion of the sprite. It only increases the size in each direction by that many.
     */
    public void addSprite(float x, float y, float z, int w, int h, int d, boolean rotX, boolean rotY, boolean rotZ, boolean mirrorX, boolean mirrorY, float expansion)
    {
        addSprite(x, y, z, w, h, d, 1.0F, rotX, rotY, rotZ, mirrorX, mirrorY, expansion);
    }

    /**
     * Creates a model shaped like the exact image on the texture. Note that this method will
     * increase the amount of quads on your model, which could effectively slow down your
     * PC, so unless it is really a necessity to use it, I'd suggest you avoid using this
     * method to create your model.
     *
     * @param x
     *            the starting x-position
     * @param y
     *            the starting y-position
     * @param z
     *            the starting z-position
     * @param w
     *            the width of the sprite
     * @param h
     *            the height of the sprite
     * @param d
     *            the depth of the shape itself
     * @param pixelScale
     *            the scale of each individual pixel
     * @param rotX
     *            a boolean to define if it rotates 90 degrees around its yaw-axis
     * @param rotY
     *            a boolean to define if it rotates 90 degrees around its pitch-axis
     * @param rotZ
     *            a boolean to define if it rotates 90 degrees around its roll-axis
     * @param mirrorX
     *            a boolean to define if the sprite should be mirrored
     * @param mirrorY
     *            a boolean to define if the sprite should be flipped
     * @param expansion
     *            the expansion of the sprite. It only increases the size in each direction by that many.
     */
    public void addSprite(float x, float y, float z, int w, int h, int d, float pixelScale, boolean rotX, boolean rotY, boolean rotZ, boolean mirrorX, boolean mirrorY, float expansion)
    {
        String[] mask = new String[h];
        char[] str = new char[w];
        Arrays.fill(str, '1');
        Arrays.fill(mask, new String(str));

        addSprite(x, y, z, mask, d, pixelScale, rotX, rotY, rotZ, mirrorX, mirrorY, expansion);
    }

    /**
     * Creates a model shaped like the exact image on the texture. Note that this method will
     * increase the amount of quads on your model, which could effectively slow down your
     * PC, so unless it is really a necessity to use it, I'd suggest you avoid using this
     * method to create your model.
     * <br />
     * <br />
     * This method uses a mask string. This way you can reduce the amount of quads used. To
     * use this, create a String array, where you use a 1 to signify that the pixel will be
     * drawn. Any other character will cause that pixel to not be drawn.
     *
     * @param x
     *            the starting x-position
     * @param y
     *            the starting y-position
     * @param z
     *            the starting z-position
     * @param mask
     *            an array with the mask string
     * @param d
     *            the depth of the shape itself
     * @param pixelScale
     *            the scale of each individual pixel
     * @param rotX
     *            a boolean to define if it rotates 90 degrees around its yaw-axis
     * @param rotY
     *            a boolean to define if it rotates 90 degrees around its pitch-axis
     * @param rotZ
     *            a boolean to define if it rotates 90 degrees around its roll-axis
     * @param mirrorX
     *            a boolean to define if the sprite should be mirrored
     * @param mirrorY
     *            a boolean to define if the sprite should be flipped
     * @param expansion
     *            the expansion of the sprite. It only increases the size in each direction by that many.
     */
    public void addSprite(float x, float y, float z, String[] mask, int d, float pixelScale, boolean rotX, boolean rotY, boolean rotZ, boolean mirrorX, boolean mirrorY, float expansion)
    {
        int w = mask[0].length();
        int h = mask.length;

        float x1 = x - expansion;
        float y1 = y - expansion;
        float z1 = z - expansion;

        int wDir;
        int hDir;
        int dDir;

        float wScale = 1F + (expansion / (w * pixelScale));
        float hScale = 1F + (expansion / (h * pixelScale));

        if (!rotX)
        {
            if (!rotY)
            {
                if (!rotZ)
                {
                    wDir = 0;
                    hDir = 1;
                }
                else
                {
                    wDir = 1;
                    hDir = 0;
                }
                dDir = 2;
            }
            else
            {
                if (!rotZ)
                {
                    wDir = 2;
                    hDir = 1;
                    dDir = 0;
                }
                else
                {
                    wDir = 2;
                    hDir = 0;
                    dDir = 1;
                }
            }
        }
        else
        {
            if (!rotY)
            {
                if (!rotZ)
                {
                    wDir = 0;
                    hDir = 2;
                    dDir = 1;
                }
                else
                {
                    wDir = 1;
                    hDir = 2;
                    dDir = 0;
                }
            }
            else
            {
                if (!rotZ)
                {
                    wDir = 2;
                    hDir = 0;
                    dDir = 1;
                }
                else
                {
                    wDir = 2;
                    hDir = 1;
                    dDir = 0;
                }
            }
        }

        int texStartX = textureOffsetX + (mirrorX ? w - 1 : 0);
        int texStartY = textureOffsetY + (mirrorY ? h - 1 : 0);
        int texDirX = (mirrorX ? -1 : 1);
        int texDirY = (mirrorY ? -1 : 1);

        float wVoxSize = getPixelSize(wScale, hScale, d * pixelScale + expansion * 2, 0, 1, wDir, 1, 1);
        float hVoxSize = getPixelSize(wScale, hScale, d * pixelScale + expansion * 2, 0, 1, hDir, 1, 1);
        float dVoxSize = getPixelSize(wScale, hScale, d * pixelScale + expansion * 2, 0, 1, dDir, 1, 1);

        for (int i = 0; i < w; i++)
        {
            for (int j = 0; j < h; j++)
            {
                if (mask[j].charAt(i) == '1')
                {
                    addPixel(x1 + getPixelSize(wScale, hScale, 0, wDir, hDir, 0, i, j), y1 + getPixelSize(wScale, hScale, 0, wDir, hDir, 1, i, j),
                        z1 + getPixelSize(wScale, hScale, 0, wDir, hDir, 2, i, j), new float[]{wVoxSize, hVoxSize, dVoxSize}, texStartX + texDirX * i, texStartY + texDirY * j);
                }
            }
        }
    }

    private float getPixelSize(float wScale, float hScale, float dScale, int wDir, int hDir, int checkDir, int texPosX, int texPosY)
    {
        if (wDir == checkDir)
            return wScale * texPosX;
        if (hDir == checkDir)
            return hScale * texPosY;
        return dScale;
    }

    /**
     * Adds a spherical shape.
     */
    public void addSphere(float x, float y, float z, float r, int segs, int rings, int textureW, int textureH)
    {
        if (segs < 3)
            segs = 3;
        rings++;
        PositionTextureVertex[] tempVerts = new PositionTextureVertex[segs * (rings - 1) + 2];
        TexturedPolygon[] poly = new TexturedPolygon[segs * rings];

        tempVerts[0] = new PositionTextureVertex(x, y - r, z, 0, 0);
        tempVerts[tempVerts.length - 1] = new PositionTextureVertex(x, y + r, z, 0, 0);

        float uOffs = 1.0F / (textureWidth * 10.0F);
        float vOffs = 1.0F / (textureHeight * 10.0F);
        float texW = textureW / textureWidth - 2F * uOffs;
        float texH = textureH / textureHeight - 2F * vOffs;
        float segW = texW / segs;
        float segH = texH / rings;
        float startU = textureOffsetX / textureWidth;
        float startV = textureOffsetY / textureHeight;

        int currentFace = 0;

        for (int j = 1; j < rings; j++)
        {
            for (int i = 0; i < segs; i++)
            {
                float yWidth = Mth.cos(-Mth.PI / 2 + (Mth.PI / rings) * j);
                float yHeight = Mth.sin(-Mth.PI / 2 + (Mth.PI / rings) * j);
                float xSize = Mth.sin((Mth.PI / segs) * i * 2F + Mth.PI) * yWidth;
                float zSize = -Mth.cos((Mth.PI / segs) * i * 2F + Mth.PI) * yWidth;
                int curVert = 1 + i + segs * (j - 1);
                tempVerts[curVert] = new PositionTextureVertex(x + xSize * r, y + yHeight * r, z + zSize * r, 0, 0);
                if (i > 0)
                {
                    PositionTextureVertex[] verts;
                    if (j == 1)
                    {
                        verts = new PositionTextureVertex[4];
                        verts[0] = tempVerts[curVert].setTexturePosition(startU + segW * i, startV + segH * j);
                        verts[1] = tempVerts[curVert - 1].setTexturePosition(startU + segW * (i - 1), startV + segH * j);
                        verts[2] = tempVerts[0].setTexturePosition(startU + segW * (i - 1), startV);
                        verts[3] = tempVerts[0].setTexturePosition(startU + segW + segW * i, startV);
                    }
                    else
                    {
                        verts = new PositionTextureVertex[4];
                        verts[0] = tempVerts[curVert].setTexturePosition(startU + segW * i, startV + segH * j);
                        verts[1] = tempVerts[curVert - 1].setTexturePosition(startU + segW * (i - 1), startV + segH * j);
                        verts[2] = tempVerts[curVert - 1 - segs].setTexturePosition(startU + segW * (i - 1), startV + segH * (j - 1));
                        verts[3] = tempVerts[curVert - segs].setTexturePosition(startU + segW * i, startV + segH * (j - 1));
                    }
                    poly[currentFace] = new TexturedPolygon(verts);
                    currentFace++;
                }
            }
            PositionTextureVertex[] verts;
            verts = new PositionTextureVertex[4];

            if (j == 1)
            {
                verts[0] = tempVerts[1].setTexturePosition(startU + segW * segs, startV + segH * j);
                verts[1] = tempVerts[segs].setTexturePosition(startU + segW * (segs - 1), startV + segH * j);
                verts[2] = tempVerts[0].setTexturePosition(startU + segW * (segs - 1), startV);
                verts[3] = tempVerts[0].setTexturePosition(startU + segW * segs, startV);
            }
            else
            {
                verts[0] = tempVerts[1 + segs * (j - 1)].setTexturePosition(startU + texW, startV + segH * j);
                verts[1] = tempVerts[segs * (j - 1) + segs].setTexturePosition(startU + texW - segW, startV + segH * j);
                verts[2] = tempVerts[segs * (j - 1)].setTexturePosition(startU + texW - segW, startV + segH * (j - 1));
                verts[3] = tempVerts[1 + segs * (j - 1) - segs].setTexturePosition(startU + texW, startV + segH * (j - 1));
            }
            poly[currentFace] = new TexturedPolygon(verts);
            currentFace++;
        }
        for (int i = 0; i < segs; i++)
        {
            PositionTextureVertex[] verts = new PositionTextureVertex[3];
            int curVert = tempVerts.length - (segs + 1);
            verts[0] = tempVerts[tempVerts.length - 1].setTexturePosition(startU + segW * (i + 0.5F), startV + texH);
            verts[1] = tempVerts[curVert + i].setTexturePosition(startU + segW * i, startV + texH - segH);
            verts[2] = tempVerts[curVert + ((i + 1) % segs)].setTexturePosition(startU + segW * (i + 1), startV + texH - segH);
            poly[currentFace] = new TexturedPolygon(verts);
            currentFace++;
        }

        appendGeometry(tempVerts, poly);
    }

    /**
     * Adds a cone.
     *
     * @param x
     *            the x-position of the base
     * @param y
     *            the y-position of the base
     * @param z
     *            the z-position of the base
     * @param radius
     *            the radius of the cylinder
     * @param length
     *            the length of the cylinder
     * @param segments
     *            the amount of segments the cylinder is made of
     */
    public void addCone(float x, float y, float z, float radius, float length, int segments)
    {
        addCone(x, y, z, radius, length, segments, 1F);
    }

    /**
     * Adds a cone.
     * <p>
     * baseScale cannot be zero. If it is, it will automatically be set to 1F.
     *
     * @param x
     *            the x-position of the base
     * @param y
     *            the y-position of the base
     * @param z
     *            the z-position of the base
     * @param radius
     *            the radius of the cylinder
     * @param length
     *            the length of the cylinder
     * @param segments
     *            the amount of segments the cylinder is made of
     * @param baseScale
     *            the scaling of the base. Can be negative.
     */
    public void addCone(float x, float y, float z, float radius, float length, int segments, float baseScale)
    {
        addCone(x, y, z, radius, length, segments, baseScale, MR_TOP);
    }

    /**
     * Adds a cone.
     * <p>
     * baseScale cannot be zero. If it is, it will automatically be set to 1F.
     * <p>
     * Setting the baseDirection to either MR_LEFT, MR_BOTTOM or MR_BACK will result in
     * the top being placed at the (x,y,z).
     *
     * @param x
     *            the x-position of the base
     * @param y
     *            the y-position of the base
     * @param z
     *            the z-position of the base
     * @param radius
     *            the radius of the cylinder
     * @param length
     *            the length of the cylinder
     * @param segments
     *            the amount of segments the cylinder is made of
     * @param baseScale
     *            the scaling of the base. Can be negative.
     * @param baseDirection
     *            the direction it faces
     */
    public void addCone(float x, float y, float z, float radius, float length, int segments, float baseScale, int baseDirection)
    {
        addCone(x, y, z, radius, length, segments, baseScale, baseDirection, Mth.floor(radius * 2F), Mth.floor(radius * 2F));
    }

    /**
     * Adds a cone.
     * <p>
     * baseScale cannot be zero. If it is, it will automatically be set to 1F.
     * <p>
     * Setting the baseDirection to either MR_LEFT, MR_BOTTOM or MR_BACK will result in
     * the top being placed at the (x,y,z).
     * <p>
     * The textures for the sides are placed next to each other.
     *
     * @param x
     *            the x-position of the base
     * @param y
     *            the y-position of the base
     * @param z
     *            the z-position of the base
     * @param radius
     *            the radius of the cylinder
     * @param length
     *            the length of the cylinder
     * @param segments
     *            the amount of segments the cylinder is made of
     * @param baseScale
     *            the scaling of the base. Can be negative.
     * @param baseDirection
     *            the direction it faces
     * @param textureCircleDiameterW
     *            the diameter width of the circle on the texture
     * @param textureCircleDiameterH
     *            the diameter height of the circle on the texture
     */
    public void addCone(float x, float y, float z, float radius, float length, int segments, float baseScale, int baseDirection, int textureCircleDiameterW, int textureCircleDiameterH)
    {
        addCylinder(x, y, z, radius, length, segments, baseScale, 0.0F, baseDirection, textureCircleDiameterW, textureCircleDiameterH, 1);
    }

    /**
     * Adds a cylinder.
     *
     * @param x
     *            the x-position of the base
     * @param y
     *            the y-position of the base
     * @param z
     *            the z-position of the base
     * @param radius
     *            the radius of the cylinder
     * @param length
     *            the length of the cylinder
     * @param segments
     *            the amount of segments the cylinder is made of
     */
    public void addCylinder(float x, float y, float z, float radius, float length, int segments)
    {
        addCylinder(x, y, z, radius, length, segments, 1F, 1F);
    }

    /**
     * Adds a cylinder.
     * <p>
     * You can make cones by either setting baseScale or topScale to zero. Setting both
     * to zero will set the baseScale to 1F.
     *
     * @param x
     *            the x-position of the base
     * @param y
     *            the y-position of the base
     * @param z
     *            the z-position of the base
     * @param radius
     *            the radius of the cylinder
     * @param length
     *            the length of the cylinder
     * @param segments
     *            the amount of segments the cylinder is made of
     * @param baseScale
     *            the scaling of the base. Can be negative.
     * @param topScale
     *            the scaling of the top. Can be negative.
     */
    public void addCylinder(float x, float y, float z, float radius, float length, int segments, float baseScale, float topScale)
    {
        addCylinder(x, y, z, radius, length, segments, baseScale, topScale, MR_TOP);
    }

    /**
     * Adds a cylinder.
     * <p>
     * You can make cones by either setting baseScale or topScale to zero. Setting both
     * to zero will set the baseScale to 1F.
     * <p>
     * Setting the baseDirection to either MR_LEFT, MR_BOTTOM or MR_BACK will result in
     * the top being placed at the (x,y,z).
     *
     * @param x
     *            the x-position of the base
     * @param y
     *            the y-position of the base
     * @param z
     *            the z-position of the base
     * @param radius
     *            the radius of the cylinder
     * @param length
     *            the length of the cylinder
     * @param segments
     *            the amount of segments the cylinder is made of
     * @param baseScale
     *            the scaling of the base. Can be negative.
     * @param topScale
     *            the scaling of the top. Can be negative.
     * @param baseDirection
     *            the direction it faces
     */
    public void addCylinder(float x, float y, float z, float radius, float length, int segments, float baseScale, float topScale, int baseDirection)
    {
        addCylinder(x, y, z, radius, length, segments, baseScale, topScale, baseDirection, Mth.floor(radius * 2F), Mth.floor(radius * 2F), Mth.floor(length));
    }

    /**
     * Adds a cylinder.
     * <p>
     * You can make cones by either setting baseScale or topScale to zero. Setting both
     * to zero will set the baseScale to 1F.
     * <p>
     * Setting the baseDirection to either MR_LEFT, MR_BOTTOM or MR_BACK will result in
     * the top being placed at the (x,y,z).
     * <p>
     * The textures for the base and top are placed next to each other, while the body
     * will be placed below the circles.
     *
     * @param x
     *            the x-position of the base
     * @param y
     *            the y-position of the base
     * @param z
     *            the z-position of the base
     * @param radius
     *            the radius of the cylinder
     * @param length
     *            the length of the cylinder
     * @param segments
     *            the amount of segments the cylinder is made of
     * @param baseScale
     *            the scaling of the base. Can be negative.
     * @param topScale
     *            the scaling of the top. Can be negative.
     * @param baseDirection
     *            the direction it faces
     * @param textureCircleDiameterW
     *            the diameter width of the circle on the texture
     * @param textureCircleDiameterH
     *            the diameter height of the circle on the texture
     * @param textureH
     *            the height of the texture of the body
     */
    public void addCylinder(float x, float y, float z, float radius, float length, int segments, float baseScale, float topScale, int baseDirection, int textureCircleDiameterW,
        int textureCircleDiameterH, int textureH)
    {
        boolean dirTop = (baseDirection == MR_TOP || baseDirection == MR_BOTTOM);
        boolean dirSide = (baseDirection == MR_RIGHT || baseDirection == MR_LEFT);
        boolean dirFront = (baseDirection == MR_FRONT || baseDirection == MR_BACK);
        boolean dirMirror = (baseDirection == MR_LEFT || baseDirection == MR_BOTTOM || baseDirection == MR_BACK);

        boolean coneBase = (baseScale == 0);
        boolean coneTop = (topScale == 0);

        if (coneBase && coneTop)
        {
            baseScale = 1F;
            coneBase = false;
        }

        PositionTextureVertex[] tempVerts = new PositionTextureVertex[segments * (coneBase || coneTop ? 1 : 2) + 2];
        TexturedPolygon[] poly = new TexturedPolygon[segments * (coneBase || coneTop ? 2 : 3)];

        float xLength = (dirSide ? length : 0);
        float yLength = (dirTop ? length : 0);
        float zLength = (dirFront ? length : 0);

        float xStart = (dirMirror ? x + xLength : x);
        float yStart = (dirMirror ? y + yLength : y);
        float zStart = (dirMirror ? z + zLength : z);
        float xEnd = (!dirMirror ? x + xLength : x);
        float yEnd = (!dirMirror ? y + yLength : y);
        float zEnd = (!dirMirror ? z + zLength : z);
        float xSign = mirror ^ dirMirror ? -1F : 1F;
        float angleStep = (Mth.PI / segments) * 2F;

        tempVerts[0] = new PositionTextureVertex(xStart, yStart, zStart, 0, 0);
        tempVerts[tempVerts.length - 1] = new PositionTextureVertex(xEnd, yEnd, zEnd, 0, 0);

        float xCur = xStart;
        float yCur = yStart;
        float zCur = zStart;
        float sCur = (coneBase ? topScale : baseScale);
        for (int repeat = 0; repeat < (coneBase || coneTop ? 1 : 2); repeat++)
        {
            float scaledRadius = radius * sCur;
            for (int index = 0; index < segments; index++)
            {
                float angle = angleStep * index + Mth.PI;
                float xSize = xSign * Mth.sin(angle) * scaledRadius;
                float zSize = -Mth.cos(angle) * scaledRadius;

                float xOffset = dirSide ? 0F : xSize;
                float yOffset = dirTop ? 0F : zSize;
                float zOffset = 0F;
                if (dirSide)
                    zOffset = xSize;
                else if (dirTop)
                    zOffset = zSize;

                float xPlace = xCur + xOffset;
                float yPlace = yCur + yOffset;
                float zPlace = zCur + zOffset;

                tempVerts[1 + index + repeat * segments] = new PositionTextureVertex(xPlace, yPlace, zPlace, 0, 0);
            }
            xCur = xEnd;
            yCur = yEnd;
            zCur = zEnd;
            sCur = topScale;
        }

        float uScale = 1.0F / textureWidth;
        float vScale = 1.0F / textureHeight;
        float uOffset = uScale / 20.0F;
        float vOffset = vScale / 20.0F;
        float uCircle = textureCircleDiameterW * uScale;
        float vCircle = textureCircleDiameterH * vScale;
        float uWidth = (uCircle * 2F - uOffset * 2F) / segments;
        float vHeight = textureH * vScale - uOffset * 2f;
        float uStart = textureOffsetX * uScale;
        float vStart = textureOffsetY * vScale;
        float uCircleCenter = 0.5F * uCircle;
        float vCircleCenter = 0.5F * vCircle;
        float uCircleCenterBase = uStart + uCircleCenter;
        float uCircleCenterTop = uStart + 1.5F * uCircle;
        float vCircleCenterTexture = vStart + vCircleCenter;
        float uCircleRadius = uCircleCenter - 2F * uOffset;
        float vCircleRadius = vCircleCenter - 2F * vOffset;
        float sideVStart = vStart + vOffset + vCircle;
        float sideVEnd = sideVStart + vHeight;
        float textureAngleOffset = dirTop ? Mth.PI : 0F;

        PositionTextureVertex[] vert;
        for (int index = 0; index < segments; index++)
        {
            int index2 = (index + 1) % segments;
            float textureAngle = angleStep * index + textureAngleOffset;
            float nextTextureAngle = angleStep * index2 + textureAngleOffset;
            float uSize = Mth.sin(textureAngle) * uCircleRadius;
            float vSize = Mth.cos(textureAngle) * vCircleRadius;
            float uSize1 = Mth.sin(nextTextureAngle) * uCircleRadius;
            float vSize1 = Mth.cos(nextTextureAngle) * vCircleRadius;
            vert = new PositionTextureVertex[3];

            vert[0] = tempVerts[0].setTexturePosition(uCircleCenterBase, vCircleCenterTexture);
            vert[1] = tempVerts[1 + index2].setTexturePosition(uCircleCenterBase + uSize1, vCircleCenterTexture + vSize1);
            vert[2] = tempVerts[1 + index].setTexturePosition(uCircleCenterBase + uSize, vCircleCenterTexture + vSize);

            poly[index] = new TexturedPolygon(vert);
            if (mirror ^ flip)
                poly[index].flipFace();

            if (!coneBase && !coneTop)
            {
                vert = new PositionTextureVertex[4];
                float sideU = uStart + uOffset + uWidth * index;
                float nextSideU = uStart + uOffset + uWidth * (index + 1);

                vert[0] = tempVerts[1 + index].setTexturePosition(sideU, sideVStart);
                vert[1] = tempVerts[1 + index2].setTexturePosition(nextSideU, sideVStart);
                vert[2] = tempVerts[1 + segments + index2].setTexturePosition(nextSideU, sideVEnd);
                vert[3] = tempVerts[1 + segments + index].setTexturePosition(sideU, sideVEnd);
                poly[index + segments] = new TexturedPolygon(vert);
                if (mirror ^ flip)
                    poly[index + segments].flipFace();
            }

            vert = new PositionTextureVertex[3];

            vert[0] = tempVerts[tempVerts.length - 1].setTexturePosition(uCircleCenterTop, vCircleCenterTexture);
            vert[1] = tempVerts[tempVerts.length - 2 - index].setTexturePosition(uCircleCenterTop + uSize1, vCircleCenterTexture + vSize1);
            vert[2] = tempVerts[tempVerts.length - (1 + segments) + ((segments - index) % segments)].setTexturePosition(uCircleCenterTop + uSize, vCircleCenterTexture + vSize);

            int endCapPolyIndex = poly.length - segments + index;
            poly[endCapPolyIndex] = new TexturedPolygon(vert);
            if (mirror ^ flip)
                poly[endCapPolyIndex].flipFace();
        }
        appendGeometry(tempVerts, poly);
    }

    /**
     * Adds a Waveform .obj file as a model. Model files use the entire texture file.
     *
     * @param file
     *            the location of the .obj file. The location is relative to the base directories,
     *            which are either resources/models or resources/mods/models.
     */
    public void addObj(String file)
    {
        addModel(file, ModelPool.OBJ);
    }

    /**
     * Adds model format support. Model files use the entire texture file.
     *
     * @param file
     *            the location of the model file. The location is relative to the base directories,
     *            which are either resources/models or resources/mods/models.
     * @param modelFormat
     *            the class of the model format interpreter
     */
    public void addModel(String file, Class<?> modelFormat)
    {
        exposeGeometry();
        ModelPoolEntry entry = ModelPool.addFile(file, modelFormat, transformGroup, textureGroup);
        if (entry == null)
            return;
        PositionTextureVertex[] verts = Arrays.copyOf(entry.vertices, entry.vertices.length);
        TexturedPolygon[] poly = Arrays.copyOf(entry.faces, entry.faces.length);
        if (flip)
        {
            for (int i = 0; i < faceCount; i++)
            {
                TexturedPolygon face = faces[i];
                face.flipFace();
            }
        }

        copyTo(verts, poly, false);
    }

    /**
     * Sets a new position for the texture offset.
     *
     * @param x
     *            the x-coordinate of the texture start
     * @param y
     *            the y-coordinate of the texture start
     */
    @Override
    public ModelRendererTurbo setTextureOffset(int x, int y)
    {
        textureOffsetX = x;
        textureOffsetY = y;
        return this;
    }

    /**
     * Sets the position of the shape, relative to the model's origins. Note that changing
     * the offsets will not change the pivot of the model.
     *
     * @param x
     *            the x-position of the shape
     * @param y
     *            the y-position of the shape
     * @param z
     *            the z-position of the shape
     */
    public void setPosition(float x, float y, float z)
    {
        rotationPointX = x;
        rotationPointY = y;
        rotationPointZ = z;
    }

    public boolean appendVertexBounds(double[] bounds)
    {
        if (vertexCount == 0)
            return false;

        boolean found = false;
        for (int i = 0; i < vertexCount; i++)
        {
            PositionTextureVertex vertex = vertices[i];
            if (vertex == null)
                continue;

            Vec3 vector = vertex.vector3D;
            bounds[0] = Math.min(bounds[0], vector.x);
            bounds[1] = Math.min(bounds[1], vector.y);
            bounds[2] = Math.min(bounds[2], vector.z);
            bounds[3] = Math.max(bounds[3], vector.x);
            bounds[4] = Math.max(bounds[4], vector.y);
            bounds[5] = Math.max(bounds[5], vector.z);
            found = true;
        }
        return found;
    }

    /**
     * Bounds of the geometry this part actually draws, accumulated into
     * {@code bounds} as min x, y, z then max x, y, z.
     *
     * <p>
     * Differs from {@link #appendVertexBounds} after a mirror.
     * {@link #addRectShape} gives each polygon its own textured copies of the
     * corner vertices, and {@link #doMirror} walks the polygons, so the vertex
     * array a shape was built from keeps its original positions on every axis
     * the mirror touched. Legacy driveable models mirror themselves in Y and Z
     * at the end of their constructor, which makes this the only reading that
     * matches the rendered result.
     * </p>
     *
     * @return false when this part draws nothing
     */
    public boolean appendFaceBounds(double[] bounds)
    {
        if (faceCount == 0)
            return false;

        boolean found = false;
        for (int i = 0; i < faceCount; i++)
        {
            TexturedPolygon face = faces[i];
            if (face == null || face.vertexPositions == null)
                continue;
            for (PositionTextureVertex vertex : face.vertexPositions)
            {
                if (vertex == null)
                    continue;
                Vec3 vector = vertex.vector3D;
                bounds[0] = Math.min(bounds[0], vector.x);
                bounds[1] = Math.min(bounds[1], vector.y);
                bounds[2] = Math.min(bounds[2], vector.z);
                bounds[3] = Math.max(bounds[3], vector.x);
                bounds[4] = Math.max(bounds[4], vector.y);
                bounds[5] = Math.max(bounds[5], vector.z);
                found = true;
            }
        }
        return found;
    }

    /**
     * Bounds of this part as it is drawn at rest, in model pixels: its faces
     * turned by its own rotation angles, in the default rotation order, and
     * placed at its rotation point. Unlike {@link #appendFaceBounds}, a sloped
     * plate built flat and rotated into place is found where it is drawn.
     *
     * @return {@code {minX, minY, minZ, maxX, maxY, maxZ}}, or {@code null} when this part draws nothing
     */
    public double[] restBounds()
    {
        double[] bounds = {Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, Double.NEGATIVE_INFINITY, Double.NEGATIVE_INFINITY};

        double cosX = Math.cos(rotateAngleX);
        double sinX = Math.sin(rotateAngleX);
        double cosY = Math.cos(rotateAngleY);
        double sinY = Math.sin(rotateAngleY);
        double cosZ = Math.cos(rotateAngleZ);
        double sinZ = Math.sin(rotateAngleZ);
        boolean found = false;

        for (int i = 0; i < faceCount; i++)
        {
            TexturedPolygon face = faces[i];
            if (face == null || face.vertexPositions == null)
                continue;
            for (PositionTextureVertex vertex : face.vertexPositions)
            {
                if (vertex == null)
                    continue;
                // The renderer turns a vertex by X, then Z, then Y.
                Vec3 v = vertex.vector3D;
                double y1 = v.y * cosX - v.z * sinX;
                double z1 = v.y * sinX + v.z * cosX;
                double x2 = v.x * cosZ - y1 * sinZ;
                double y2 = v.x * sinZ + y1 * cosZ;
                double x3 = x2 * cosY + z1 * sinY;
                double z3 = -x2 * sinY + z1 * cosY;
                double x = rotationPointX + x3;
                double y = rotationPointY + y2;
                double z = rotationPointZ + z3;
                bounds[0] = Math.min(bounds[0], x);
                bounds[1] = Math.min(bounds[1], y);
                bounds[2] = Math.min(bounds[2], z);
                bounds[3] = Math.max(bounds[3], x);
                bounds[4] = Math.max(bounds[4], y);
                bounds[5] = Math.max(bounds[5], z);
                found = true;
            }
        }
        return found ? bounds : null;
    }

    /**
     * Mirrors the model in any direction.
     *
     * @param x
     *            whether the model should be mirrored in the x-direction
     * @param y
     *            whether the model should be mirrored in the y-direction
     * @param z
     *            whether the model should be mirrored in the z-direction
     */
    public void doMirror(boolean x, boolean y, boolean z)
    {
        for (int i = 0; i < faceCount; i++)
        {
            TexturedPolygon face = faces[i];
            PositionTextureVertex[] verts = face.vertexPositions;
            for (PositionTextureVertex vert : verts)
            {
                vert.vector3D = new Vec3(vert.vector3D.x * (x ? -1 : 1), vert.vector3D.y * (y ? -1 : 1), vert.vector3D.z * (z ? -1 : 1));

            }
            if (x ^ y ^ z)
                face.flipFace();
            else
                face.invalidateCompiledVertices();
        }
        boundsDirty = true;
    }

    /**
     * Sets whether the shape is mirrored or not. This has effect on the way the textures
     * get displayed. When working with addSprite, addPixel and addObj, it will be ignored.
     *
     * @param isMirrored
     *            a boolean to define whether the shape is mirrored
     */
    public void setMirrored(boolean isMirrored)
    {
        mirror = isMirrored;
    }

    /**
     * Sets whether the shape's faces are flipped or not. When GL_CULL_FACE is enabled,
     * it won't render the back faces, effectively giving you the possibility to make
     * "hollow" shapes. When working with addSprite and addPixel, it will be ignored.
     *
     * @param isFlipped
     *            a boolean to define whether the shape is flipped
     */
    public void setFlipped(boolean isFlipped)
    {
        flip = isFlipped;
    }

    /**
     * Clears the current shape. Since all shapes are stacked into one shape, you can't
     * just replace a shape by overwriting the shape with another one. In this case you
     * would need to clear the shape first.
     */
    public void clear()
    {
        vertices = new PositionTextureVertex[0];
        faces = new TexturedPolygon[0];
        vertexCount = faceCount = 0;
        renderFacesDirty = true;
        gpuGeometry = null;
        boundsDirty = true;
        textureGroup.clear();
        currentTextureGroup = new TextureGroup();
        textureGroup.put("0", currentTextureGroup);
        renderFaces = new TexturedPolygon[0];
        renderFaceRevisions = new long[0];
        transformGroup.clear();
        transformGroup.put("0", new TransformGroupBone(new Bone(0, 0, 0, 0), 1D));
        currentGroup = transformGroup.get("0");
    }

    /**
     * Copies an array of vertices and polygons to the current shape. This mainly is
     * used to copy each shape to the main class, but you can just use it to copy
     * your own shapes, for example from other classes, into the current class.
     *
     * @param verts
     *            the array of vertices you want to copy
     * @param poly
     *            the array of polygons you want to copy
     */
    public void copyTo(PositionTextureVertex[] verts, TexturedPolygon[] poly)
    {
        copyTo(verts, poly, true);
    }

    public void copyTo(PositionTextureVertex[] verts, TexturedPolygon[] poly, boolean copyGroup)
    {
        exposeGeometry();
        appendGeometry(verts, poly, copyGroup);
    }

    /**
     * Outside code may now hold this part's vertices and polygons: scan them on each render and stop
     * treating bone-capable vertices without a bone as rigid, since outside code could bind them.
     */
    private void exposeGeometry()
    {
        if (externallyMutableGeometry)
            return;
        externallyMutableGeometry = true;
        gpuGeometry = null;
        boundsDirty = true;
    }

    /**
     * Appends geometry built for this part alone, whose arrays, vertices and polygons the caller keeps
     * no reference to. Unlike {@link #copyTo}, it does not opt the part into a scan of every vertex on
     * each render; later edits must go through the polygon and texture-group mutators.
     */
    public void adoptGeometry(PositionTextureVertex[] verts, TexturedPolygon[] poly)
    {
        appendGeometry(verts, poly, true);
    }

    private void appendGeometry(PositionTextureVertex[] verts, TexturedPolygon[] poly)
    {
        // Preserve virtual copyTo hooks in legacy subclasses. Only exact TMT parts
        // can guarantee that these internally constructed arrays have not escaped.
        if (getClass() == ModelRendererTurbo.class)
            appendGeometry(verts, poly, true);
        else
            copyTo(verts, poly);
    }

    private void appendGeometry(PositionTextureVertex[] verts, TexturedPolygon[] poly, boolean copyGroup)
    {
        int requiredVertices = vertexCount + verts.length;
        int requiredFaces = faceCount + poly.length;
        if (vertices.length < requiredVertices)
            vertices = Arrays.copyOf(vertices, Math.max(requiredVertices, vertices.length + Math.max(16, vertices.length / 2)));
        if (faces.length < requiredFaces)
            faces = Arrays.copyOf(faces, Math.max(requiredFaces, faces.length + Math.max(6, faces.length / 2)));
        System.arraycopy(verts, 0, vertices, vertexCount, verts.length);
        System.arraycopy(poly, 0, faces, faceCount, poly.length);
        vertexCount = requiredVertices;
        faceCount = requiredFaces;
        renderFacesDirty = true;
        gpuGeometry = null;
        boundsDirty = true;

        if (copyGroup)
        {
            for (PositionTextureVertex vert : verts)
            {
                if (vert instanceof PositionTransformVertex positionTransformVertex)
                    positionTransformVertex.addGroup(currentGroup);
            }
            // renderFacesDirty above makes this part re-read its groups; no other part reads them.
            for (TexturedPolygon texturedPolygon : poly)
            {
                currentTextureGroup.addOwnedPoly(texturedPolygon);
            }
        }
    }

    /**
     * Copies an array of vertices and quads to the current shape. This method
     * converts quads to polygons and then calls the main copyTo method.
     *
     * @param verts
     *            the array of vertices you want to copy
     * @param quad
     *            the array of quads you want to copy
     */
    public void copyTo(PositionTextureVertex[] verts, TexturedQuad[] quad)
    {
        TexturedPolygon[] poly = new TexturedPolygon[quad.length];
        for (int idx = 0; idx < quad.length; idx++)
        {
            poly[idx] = new TexturedPolygon((PositionTextureVertex[]) quad[idx].vertexPositions);
        }

        copyTo(verts, poly);
    }

    /**
     * Sets the current transformation group. The transformation group is used
     * to allow for vertex transformation. If a transformation group does not exist,
     * a new one will be created.
     *
     * @param groupName
     *            the name of the transformation group you want to switch to
     */
    public void setGroup(String groupName)
    {
        setGroup(groupName, new Bone(0, 0, 0, 0), 1D);
    }

    /**
     * Sets the current transformation group. The transformation group is used
     * to allow for vertex transformation. If a transformation group does not exist,
     * a new one will be created.
     *
     * @param groupName
     *            the name of the transformation group you want to switch to
     * @param bone
     *            the Bone this transformation group is attached to
     * @param weight
     *            the weight of the transformation group
     */
    public void setGroup(String groupName, Bone bone, double weight)
    {
        transformGroup.computeIfAbsent(groupName, key -> new TransformGroupBone(bone, weight));
        currentGroup = transformGroup.get(groupName);
    }

    /**
     * Gets the current transformation group.
     *
     * @return the current PositionTransformGroup.
     */
    public TransformGroup getGroup()
    {
        return currentGroup;
    }

    /**
     * Gets the transformation group with a given group name.
     *
     * @return the current PositionTransformGroup.
     */
    public TransformGroup getGroup(String groupName)
    {
        if (!transformGroup.containsKey(groupName))
            return null;
        return transformGroup.get(groupName);
    }

    /**
     * Sets the current texture group, which is used to switch the
     * textures on a per-model base. Do note that any model that is
     * rendered afterwards will use the same texture. To counter it,
     * set a default texture, either at initialization or before
     * rendering.
     *
     * @param groupName
     *            The name of the texture group. If the texture
     *            group doesn't exist, it creates a new group automatically.
     */
    public void setTextureGroup(String groupName)
    {
        if (!textureGroup.containsKey(groupName))
            renderFacesDirty = true;
        currentTextureGroup = textureGroup.computeIfAbsent(groupName, k -> new TextureGroup());
    }

    /**
     * Gets the current texture group.
     *
     * @return a TextureGroup object.
     */
    public TextureGroup getTextureGroup()
    {
        exposeGeometry();
        getRenderFaces();
        return currentTextureGroup;
    }

    /** Existing geometry groups for derived render representations; callers must not modify them. */
    public Iterable<TextureGroup> getTextureGroups()
    {
        exposeGeometry();
        getRenderFaces();
        return textureGroup.values();
    }

    /**
     * The polygons in render order, which is texture-group order, for derived render representations
     * such as track-link envelopes. Unlike the texture-group accessors, which hand out mutable lists, it
     * does not opt the part into a scan of every vertex on each render. The array is the part's own and
     * is read every frame without copying: callers must not modify or retain it.
     */
    public TexturedPolygon[] getRenderPolygons()
    {
        return getRenderFaces();
    }

    /**
     * Gets the texture group with the given name.
     *
     * @param groupName
     *            the name of the texture group to return
     * @return a TextureGroup object.
     */
    public TextureGroup getTextureGroup(String groupName)
    {
        exposeGeometry();
        getRenderFaces();
        if (!textureGroup.containsKey(groupName))
            return null;
        return textureGroup.get(groupName);
    }

    /**
     * Sets the texture of the current texture group.
     *
     * @param s
     *            the filename
     */
    public void setGroupTexture(String s)
    {
        currentTextureGroup.texture = s;
    }

    /**
     * Re-normalises the baked UV coordinates of this part against the real size of the
     * texture it is rendered with.
     * <p>
     * Model classes declare the texture size themselves and UVs are baked as
     * {@code pixel / declaredSize} while the boxes are created. When the declared size does not
     * match the actual image (a common mistake in converted packs, e.g. a model declaring
     * 1024x1024 for a 1024x64 texture), every UV on that axis is off by a constant factor and
     * the whole part samples the wrong place. As the error is a pure scale, the baked UVs can
     * be corrected afterwards by multiplying them with {@code declaredSize / actualSize},
     * instead of requiring the model class itself to be fixed.
     * <p>
     * The correction is only applied when exactly one of the two declared dimensions is wrong.
     * When neither matches the image, the declared size is not a typo but a texture the model was
     * simply never made for, and guessing what the pixel coordinates were meant to address would
     * do more harm than good, so the declared size is kept as-is.
     *
     * @param actualWidth
     *            real width of the texture in pixels
     * @param actualHeight
     *            real height of the texture in pixels
     * @return {@code true} when the UVs were rescaled
     */
    public boolean applyActualTextureSize(float actualWidth, float actualHeight)
    {
        if (actualWidth <= 0F || actualHeight <= 0F || textureWidth <= 0F || textureHeight <= 0F)
            return false;

        boolean widthMatches = textureWidth == actualWidth;
        boolean heightMatches = textureHeight == actualHeight;

        if (widthMatches && heightMatches)
            return false;

        // Neither dimension is right: this is not a single mistyped dimension, leave the model alone.
        if (!widthMatches && !heightMatches)
            return false;

        float scaleU = textureWidth / actualWidth;
        float scaleV = textureHeight / actualHeight;

        textureWidth = actualWidth;
        textureHeight = actualHeight;

        // Faces share vertex instances, so every vertex may only be scaled once.
        Set<PositionTextureVertex> scaledVertices = Collections.newSetFromMap(new IdentityHashMap<>());
        TexturedPolygon[] drawnFaces = getRenderFaces(); // Also compacts the private construction buffers.
        scaleTextureCoordinates(faces, scaleU, scaleV, scaledVertices);
        scaleTextureCoordinates(drawnFaces, scaleU, scaleV, scaledVertices);
        return true;
    }

    private static void scaleTextureCoordinates(TexturedPolygon[] polygons, float scaleU, float scaleV, Set<PositionTextureVertex> scaledVertices)
    {
        if (polygons == null)
            return;

        for (TexturedPolygon polygon : polygons)
        {
            if (polygon == null)
                continue;

            for (PositionTextureVertex vertex : polygon.vertexPositions)
            {
                if (vertex != null && scaledVertices.add(vertex))
                {
                    vertex.texturePositionX *= scaleU;
                    vertex.texturePositionY *= scaleV;
                }
            }
            polygon.invalidateCompiledVertices();
        }
    }

    /**
     * Renders the shape
     *
     * @param scale
     *            The scale of the shape. Default is 1.
     */
    @Override
    public void render(@NotNull PoseStack poseStack, @NotNull VertexConsumer vertexConsumer, int packedLight, int packedOverlay, float red, float green, float blue, float alpha, float scale)
    {
        render(poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, false);
    }

    private void render(@NotNull PoseStack poseStack, @NotNull VertexConsumer vertexConsumer, int packedLight, int packedOverlay, float red, float green, float blue, float alpha, float scale,
        boolean oldRotateOrder)
    {
        if (!isVisible())
            return;
        TexturedPolygon[] visibleFaces = getRenderFaces();
        if (visibleFaces.length == 0 && childModels.isEmpty())
            return;

        boolean hasTransform = offsetX != 0F || offsetY != 0F || offsetZ != 0F || rotationPointX != 0F || rotationPointY != 0F || rotationPointZ != 0F || rotateAngleX != 0F || rotateAngleY != 0F
            || rotateAngleZ != 0F || scale != 1F;
        // Most legacy parts are leaves. Reuse their local transform and composed
        // pose instead of allocating a Pose plus two matrices on every submission.
        // Parents retain the stack path so children inherit exactly the same pose.
        // Nonpositive scales retain vanilla's special normal-matrix handling. A leaf that once had a
        // transform keeps this path when an animation returns it to exactly zero, so its pose source,
        // and with it the cached mesh layout, does not change with the angle.
        if ((hasTransform || renderPoseCache != null) && getClass() == ModelRendererTurbo.class && childModels.isEmpty() && scale > 0F && Float.isFinite(scale))
        {
            if (renderPoseCache == null)
                renderPoseCache = new RenderPoseCache();
            renderPoseCache.update(scale, oldRotateOrder);
            PoseStack.Pose parent = poseStack.last();
            // Size culling changes draw ranges, not the identity of a cached rigid mesh.
            if (vertexConsumer instanceof RigidGeometryConsumer gpu && !glow && !glowAdditive && !glowNoDepthWrite && !forcedRecompile && !useLegacyCompiler)
            {
                if (gpuGeometry == null)
                    gpuGeometry = new RigidGeometry(visibleFaces, !externallyMutableGeometry);
                if (gpuGeometry.supported())
                {
                    // Most parts are baked: they ride on the parent pose and never need a composed one.
                    if (renderPoseCache.canBake())
                        gpu.submit(renderPoseCache.baked(gpuGeometry), parent, packedLight, packedOverlay, red, green, blue, alpha, !renderPoseCache.isBelowScreenSize(parent));
                    else
                    {
                        PoseStack.Pose pose = renderPoseCache.compose(parent);
                        gpu.submitComposed(gpuGeometry, pose, packedLight, packedOverlay, red, green, blue, alpha, !isBelowScreenSize(pose));
                    }
                    return;
                }
            }
            PoseStack.Pose pose = renderPoseCache.compose(parent);
            if (!isBelowScreenSize(pose))
                compile(pose, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha);
            return;
        }
        if (renderPoseCache != null)
            renderPoseCache.disableBake();
        if (hasTransform)
        {
            poseStack.pushPose();
            poseStack.translate(offsetX, offsetY, offsetZ);
            translateAndRotate(poseStack, scale, oldRotateOrder);
        }

        if (visibleFaces.length != 0)
        {
            boolean visible = !isBelowScreenSize(poseStack.last());
            if (vertexConsumer instanceof RigidGeometryConsumer gpu && getClass() == ModelRendererTurbo.class && !glow && !glowAdditive && !glowNoDepthWrite && !forcedRecompile && !useLegacyCompiler)
            {
                if (gpuGeometry == null)
                    gpuGeometry = new RigidGeometry(visibleFaces, !externallyMutableGeometry);
                if (gpuGeometry.supported())
                    gpu.submit(gpuGeometry, poseStack.last(), packedLight, packedOverlay, red, green, blue, alpha, visible);
                else if (visible)
                    compile(poseStack.last(), vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha);
            }
            else if (visible)
                compile(poseStack.last(), vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha);
        }

        for (ModelRenderer childModel : childModels)
        {
            childModel.render(poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale);
        }

        if (hasTransform)
            poseStack.popPose();
    }

    public void render(@NotNull PoseStack poseStack, @NotNull VertexConsumer vertexConsumer, int packedLight, int packedOverlay, float red, float green, float blue, float alpha, float scale,
        EnumRenderPass renderPass)
    {
        render(poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass, false);
    }

    /**
     * Pass-aware renderer retaining the alternate rotation convention used by a
     * subset of legacy driveable models.
     */
    public void render(@NotNull PoseStack poseStack, @NotNull VertexConsumer vertexConsumer, int packedLight, int packedOverlay, float red, float green, float blue, float alpha, float scale,
        EnumRenderPass renderPass, boolean oldRotateOrder)
    {
        if ((renderPass == EnumRenderPass.DEFAULT && !glow && !glowAdditive && !glowNoDepthWrite) || (renderPass == EnumRenderPass.GLOW_ALPHA && glow)
            || (renderPass == EnumRenderPass.GLOW_ADDITIVE && glowAdditive) || (renderPass == EnumRenderPass.GLOW_ALPHA_NO_DEPTH_WRITE && glowNoDepthWrite))
        {
            render(poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, scale, oldRotateOrder);
        }
    }

    /**
     * Translate and rotate the shape
     *
     * @param scale
     *            The scale of the shape. Default is 1.
     */
    @Override
    public void translateAndRotate(PoseStack poseStack, float scale)
    {
        translateAndRotate(poseStack, scale, false);
    }

    private Quaternionf rotationScratch()
    {
        if (rotationScratch == null)
            rotationScratch = new Quaternionf();
        return rotationScratch;
    }

    private void translateAndRotate(PoseStack poseStack, float scale, boolean oldRotateOrder)
    {
        poseStack.translate(rotationPointX * 0.0625F * scale, rotationPointY * 0.0625F * scale, rotationPointZ * 0.0625F * scale);

        if (!oldRotateOrder && rotateAngleY != 0F)
            poseStack.mulPose(rotationScratch().rotationY(rotateAngleY));
        if (rotateAngleZ != 0F)
            poseStack.mulPose(rotationScratch().rotationZ(oldRotateOrder ? -rotateAngleZ : rotateAngleZ));
        if (oldRotateOrder && rotateAngleY != 0F)
            poseStack.mulPose(rotationScratch().rotationY(-rotateAngleY));
        if (rotateAngleX != 0F)
            poseStack.mulPose(rotationScratch().rotationX(rotateAngleX));

        if (scale != 1F)
            poseStack.scale(scale, scale, scale);
    }

    @Override
    protected void compile(PoseStack.Pose pose, VertexConsumer vertexConsumer, int packedLight, int packedOverlay, float red, float green, float blue, float alpha)
    {
        TexturedPolygon[] polygons = getRenderFaces();
        if (vertexConsumer instanceof RigidGeometryConsumer gpu && getClass() == ModelRendererTurbo.class && !glow && !glowAdditive && !glowNoDepthWrite && !forcedRecompile && !useLegacyCompiler)
        {
            if (gpuGeometry == null)
                gpuGeometry = new RigidGeometry(polygons, !externallyMutableGeometry);
            if (gpuGeometry.supported())
            {
                gpu.submit(gpuGeometry, pose, packedLight, packedOverlay, red, green, blue, alpha);
                return;
            }
        }
        if (RenderDiagnostics.recording() && vertexConsumer instanceof RigidGeometryConsumer)
            RenderDiagnostics.countCpuPart(cpuPathReason(polygons));
        long currentTransformationSequence = nextTransformationSequence();
        boolean glowing = glow || glowAdditive || glowNoDepthWrite;
        // Sodium and Embeddium take the part's vertices in bulk; polygons write only through the batch.
        boolean batched = EntityVertexBatch.begin(vertexConsumer);
        try
        {
            for (TexturedPolygon poly : polygons)
            {
                poly.draw(pose, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha, glowing, currentTransformationSequence);
            }
        }
        finally
        {
            if (batched)
                EntityVertexBatch.end();
        }
    }

    private static long nextTransformationSequence()
    {
        return ++transformationSequence;
    }

    /** Why a part offered the GPU path still draws its vertices on the CPU; diagnostics only. */
    private String cpuPathReason(TexturedPolygon[] polygons)
    {
        if (getClass() != ModelRendererTurbo.class)
            return "custom part class";
        if (glow || glowAdditive || glowNoDepthWrite)
            return "glow";
        if (forcedRecompile || useLegacyCompiler)
            return "legacy compiler";
        for (TexturedPolygon polygon : polygons)
        {
            String reason = polygon.gpuIneligibility();
            if (reason != null)
                return reason;
        }
        return "other geometry";
    }

    /**
     * Flatten legacy texture groups once while retaining their established polygon
     * order. Modern RenderTypes own the actual texture binding, but unsorted alpha
     * blending can still make submission order visible.
     */
    private TexturedPolygon[] getRenderFaces()
    {
        long epoch = GeometryRevision.current();
        if (!renderFacesDirty && !externallyMutableGeometry && observedGeometryEpoch == epoch)
            return renderFaces;
        RenderDiagnostics.countFaceRevalidation(externallyMutableGeometry);

        if (renderFacesDirty)
        {
            if (vertices.length != vertexCount)
                vertices = Arrays.copyOf(vertices, vertexCount);
            if (faces.length != faceCount)
                faces = Arrays.copyOf(faces, faceCount);
        }
        int count = 0;
        boolean changed = renderFacesDirty;
        for (TextureGroup group : textureGroup.values())
        {
            for (TexturedPolygon polygon : group.poly)
            {
                if (externallyMutableGeometry)
                    polygon.observeExternalMutations();
                if (count >= renderFaces.length || renderFaces[count] != polygon)
                    changed = true;
                count++;
            }
        }
        changed |= count != renderFaces.length;
        if (changed)
        {
            renderFaces = new TexturedPolygon[count];
            renderFaceRevisions = new long[count];
            int i = 0;
            for (TextureGroup group : textureGroup.values())
                for (TexturedPolygon polygon : group.poly)
                    renderFaces[i++] = polygon;
            gpuGeometry = null;
            boundsDirty = true;
        }
        for (int i = 0; i < renderFaces.length; i++)
        {
            long revision = renderFaces[i].geometryRevision();
            if (changed || renderFaceRevisions[i] != revision)
            {
                renderFaceRevisions[i] = revision;
                gpuGeometry = null;
                boundsDirty = true;
            }
        }
        renderFacesDirty = false;
        observedGeometryEpoch = GeometryRevision.current();
        return renderFaces;
    }

    /** Enable conservative projected-size culling for the current world-model render. */
    public static void beginScreenSpaceCulling(float minimumPixelDiameter, float projectionPixels)
    {
        ScreenSpaceCullingState state = cullingState();
        state.minimumPixelDiameter = minimumPixelDiameter;
        state.projectionPixels = projectionPixels;
        state.fixedScale = false;
        double factor = 1D + 2D * projectionPixels / minimumPixelDiameter;
        state.thresholdFactorSquared = factor * factor * 1.00001D;
    }

    /**
     * Like {@link #beginScreenSpaceCulling}, but at a fixed number of pixels per block instead of
     * the view's perspective, for a view whose depths do not measure on-screen size: a shader
     * pack's shadow map, which the caller sizes by the camera's distance to the model. Parts
     * tested in this mode count as shadow-pass parts in render diagnostics.
     */
    public static void beginFixedScaleCulling(float minimumPixelDiameter, float pixelsPerBlock)
    {
        ScreenSpaceCullingState state = cullingState();
        state.minimumPixelDiameter = minimumPixelDiameter;
        state.projectionPixels = pixelsPerBlock;
        state.fixedScale = true;
        double radius = minimumPixelDiameter / (2D * pixelsPerBlock);
        state.culledRadiusSquared = radius * radius / 1.00001D;
    }

    /** Called when render caches are discarded; scratch stays reusable throughout rendering. */
    public static void clearRenderScratch()
    {
        CullingOwner owner = cullingOwner.get();
        if (owner != null && owner.thread() == Thread.currentThread())
            cullingOwner.compareAndSet(owner, null);
        SCREEN_SPACE_CULLING.remove();
        TexturedPolygon.clearRenderScratch();
    }

    public static void endScreenSpaceCulling()
    {
        ScreenSpaceCullingState state = cullingState();
        state.minimumPixelDiameter = 0F;
        state.projectionPixels = 0F;
        state.fixedScale = false;
    }

    /**
     * The calling thread's culling state. Every part asks once per render, and a ThreadLocal lookup that
     * misses its first probe costs more than the size test itself. Rendering stays on one thread, so the
     * last caller's state is kept with its owner in one immutable object, which threads can swap safely.
     */
    private static ScreenSpaceCullingState cullingState()
    {
        CullingOwner owner = cullingOwner.get();
        Thread thread = Thread.currentThread();
        if (owner != null && owner.thread() == thread)
            return owner.state();
        ScreenSpaceCullingState state = SCREEN_SPACE_CULLING.get();
        cullingOwner.set(new CullingOwner(thread, state));
        return state;
    }

    private record CullingOwner(Thread thread, ScreenSpaceCullingState state)
    {}

    private boolean isBelowScreenSize(PoseStack.Pose pose)
    {
        ScreenSpaceCullingState state = cullingState();
        if (state.minimumPixelDiameter <= 0F || state.projectionPixels <= 0F)
            return false;

        updateBounds();
        if (!hasStaticBounds || boundsRadius <= 0F)
            return false;
        return isBelowScreenSize(state, pose.pose(), boundsCenterX, boundsCenterY, boundsCenterZ, boundsRadius);
    }

    /**
     * An upper bound of the squared largest scale factor of the matrix's linear part. The Gershgorin bound
     * of A^T A stays conservative under parent nonuniform scale followed by child rotation, where the
     * longest column alone would miss shear.
     */
    private static double scaleBoundSquared(Matrix4f matrix)
    {
        float scaleX = matrix.m00() * matrix.m00() + matrix.m01() * matrix.m01() + matrix.m02() * matrix.m02();
        float scaleY = matrix.m10() * matrix.m10() + matrix.m11() * matrix.m11() + matrix.m12() * matrix.m12();
        float scaleZ = matrix.m20() * matrix.m20() + matrix.m21() * matrix.m21() + matrix.m22() * matrix.m22();
        float xy = Math.abs(matrix.m00() * matrix.m10() + matrix.m01() * matrix.m11() + matrix.m02() * matrix.m12());
        float xz = Math.abs(matrix.m00() * matrix.m20() + matrix.m01() * matrix.m21() + matrix.m02() * matrix.m22());
        float yz = Math.abs(matrix.m10() * matrix.m20() + matrix.m11() * matrix.m21() + matrix.m12() * matrix.m22());
        return Math.max(scaleX + xy + xz, Math.max(scaleY + xy + yz, scaleZ + xz + yz));
    }

    /** Size test of a bounding sphere given in the space that the matrix maps to the camera. */
    private static boolean isBelowScreenSize(ScreenSpaceCullingState state, Matrix4f matrix, float boundsCenterX, float boundsCenterY, float boundsCenterZ, float boundsRadius)
    {
        return isBelowScreenSize(state, matrix, boundsCenterX, boundsCenterY, boundsCenterZ, boundsRadius, scaleBoundSquared(matrix));
    }

    /** With the matrix's {@link #scaleBoundSquared} computed once for several spheres under it. */
    private static boolean isBelowScreenSize(ScreenSpaceCullingState state, Matrix4f matrix, float boundsCenterX, float boundsCenterY, float boundsCenterZ, float boundsRadius, double scaleSquared)
    {
        double radiusSquared = (double) boundsRadius * boundsRadius * scaleSquared;
        if (state.fixedScale)
        {
            // 2*r*pixelsPerBlock < threshold iff r < threshold/(2*pixelsPerBlock), at any depth.
            boolean culled = radiusSquared > 0 && Double.isFinite(radiusSquared) && radiusSquared < state.culledRadiusSquared;
            RenderDiagnostics.countShadowPart(culled);
            return culled;
        }

        float centerX = matrix.m00() * boundsCenterX + matrix.m10() * boundsCenterY + matrix.m20() * boundsCenterZ + matrix.m30();
        float centerY = matrix.m01() * boundsCenterX + matrix.m11() * boundsCenterY + matrix.m21() * boundsCenterZ + matrix.m31();
        float centerZ = matrix.m02() * boundsCenterX + matrix.m12() * boundsCenterY + matrix.m22() * boundsCenterZ + matrix.m32();
        double distanceSquared = (double) centerX * centerX + (double) centerY * centerY + (double) centerZ * centerZ;
        // 2*r*projection/(distance-r) < threshold iff distance > r*(1+2*projection/threshold).
        // Keep near-camera parts instead of using the old 0.01 distance floor.
        return radiusSquared > 0 && Double.isFinite(distanceSquared) && Double.isFinite(radiusSquared) && distanceSquared > radiusSquared * state.thresholdFactorSquared;
    }

    private void updateBounds()
    {
        if (!boundsDirty)
            return;
        boundsDirty = false;
        hasStaticBounds = false;
        boundsVersion++;
        if (renderFaces.length == 0)
            return;

        float minX = Float.POSITIVE_INFINITY;
        float minY = Float.POSITIVE_INFINITY;
        float minZ = Float.POSITIVE_INFINITY;
        float maxX = Float.NEGATIVE_INFINITY;
        float maxY = Float.NEGATIVE_INFINITY;
        float maxZ = Float.NEGATIVE_INFINITY;
        for (TexturedPolygon face : renderFaces)
        {
            if (!face.isRigidLodGeometry(!externallyMutableGeometry))
                return;
            for (PositionTextureVertex vertex : face.vertexPositions)
            {
                // Rigid faces of an owned part may hold bone-capable vertices without a bone: they stay put.
                if (vertex == null || vertex instanceof PositionTransformVertex && externallyMutableGeometry)
                    return;
                float x = (float) vertex.vector3D.x() * 0.0625F;
                float y = (float) vertex.vector3D.y() * 0.0625F;
                float z = (float) vertex.vector3D.z() * 0.0625F;
                minX = Math.min(minX, x);
                minY = Math.min(minY, y);
                minZ = Math.min(minZ, z);
                maxX = Math.max(maxX, x);
                maxY = Math.max(maxY, y);
                maxZ = Math.max(maxZ, z);
            }
        }

        boundsCenterX = (minX + maxX) * 0.5F;
        boundsCenterY = (minY + maxY) * 0.5F;
        boundsCenterZ = (minZ + maxZ) * 0.5F;
        float extentX = (maxX - minX) * 0.5F;
        float extentY = (maxY - minY) * 0.5F;
        float extentZ = (maxZ - minZ) * 0.5F;
        boundsRadius = Mth.sqrt(extentX * extentX + extentY * extentY + extentZ * extentZ);
        hasStaticBounds = true;
    }

    private static final class ScreenSpaceCullingState
    {
        private float minimumPixelDiameter;
        private float projectionPixels;
        private double thresholdFactorSquared;
        private boolean fixedScale;
        private double culledRadiusSquared;
    }

    /** Render-thread cache; public legacy angle/pivot mutations are checked every draw. */
    private final class RenderPoseCache
    {
        private final PoseStack local = new PoseStack();
        private final PoseStack.Pose composed = new PoseStack().last();
        private float lastOffsetX = Float.NaN;
        private float lastOffsetY;
        private float lastOffsetZ;
        private float lastPivotX;
        private float lastPivotY;
        private float lastPivotZ;
        private float lastAngleX;
        private float lastAngleY;
        private float lastAngleZ;
        private float lastScale;
        private boolean lastOldRotateOrder;
        private boolean initialized;
        private boolean dynamic;
        private int stableRenders;
        private RigidGeometry bakedSource;
        private RigidGeometry bakedGeometry;

        private void disableBake()
        {
            renderPathRevision++;
            dynamic = true;
            bakedSource = bakedGeometry = null;
        }

        private boolean canBake()
        {
            return !dynamic && stableRenders >= 2 && local.last().pose().isFinite() && local.last().normal().isFinite();
        }

        private RigidGeometry baked(RigidGeometry source)
        {
            if (bakedSource != source)
            {
                bakedSource = source;
                bakedGeometry = source.transformed(local.last());
                renderPathRevision++;
            }
            return bakedGeometry;
        }

        /** The part's bounding sphere in its parent's space, for sizing a baked part without composing. */
        private boolean parentBoundsValid;
        private int parentBoundsVersion;
        private float parentCenterX;
        private float parentCenterY;
        private float parentCenterZ;
        private float parentRadius;

        /**
         * Size test of a baked part against its parent pose. A baked part needs no composed pose, so this
         * moves its bounds into the parent's space once instead of multiplying two matrices every frame.
         * The radius is scaled by a Gershgorin bound of the local transform, exactly 1 for the rotations
         * and translations legacy parts use, so the result stays conservative.
         */
        private boolean isBelowScreenSize(PoseStack.Pose parent)
        {
            ScreenSpaceCullingState state = cullingState();
            if (state.minimumPixelDiameter <= 0F || state.projectionPixels <= 0F)
                return false;
            updateBounds();
            if (!hasStaticBounds || boundsRadius <= 0F)
                return false;
            if (!parentBoundsValid || parentBoundsVersion != boundsVersion)
            {
                Matrix4f matrix = local.last().pose();
                parentCenterX = matrix.m00() * boundsCenterX + matrix.m10() * boundsCenterY + matrix.m20() * boundsCenterZ + matrix.m30();
                parentCenterY = matrix.m01() * boundsCenterX + matrix.m11() * boundsCenterY + matrix.m21() * boundsCenterZ + matrix.m31();
                parentCenterZ = matrix.m02() * boundsCenterX + matrix.m12() * boundsCenterY + matrix.m22() * boundsCenterZ + matrix.m32();
                parentRadius = boundsRadius * (float) Math.sqrt(scaleBoundSquared(matrix));
                parentBoundsVersion = boundsVersion;
                parentBoundsValid = true;
            }
            return ModelRendererTurbo.isBelowScreenSize(state, parent.pose(), parentCenterX, parentCenterY, parentCenterZ, parentRadius);
        }

        private PoseStack.Pose compose(PoseStack.Pose parent)
        {
            composed.pose().set(parent.pose()).mul(local.last().pose());
            composed.normal().set(parent.normal()).mul(local.last().normal());
            return composed;
        }

        /** Detects changed public transforms; call once per render before choosing a path. */
        private void update(float scale, boolean oldRotateOrder)
        {
            if (lastOffsetX != offsetX || lastOffsetY != offsetY || lastOffsetZ != offsetZ || lastPivotX != rotationPointX || lastPivotY != rotationPointY || lastPivotZ != rotationPointZ
                || lastAngleX != rotateAngleX || lastAngleY != rotateAngleY || lastAngleZ != rotateAngleZ || lastScale != scale || lastOldRotateOrder != oldRotateOrder)
            {
                // Public transforms may be animated or changed by another entity
                // using this shared model. Never rebuild baked VBOs every frame.
                if (initialized)
                {
                    disableBake();
                }
                initialized = true;
                stableRenders = 0;
                renderPathRevision++;
                // Offset, then pivot, then rotation, then uniform positive scale, which leaves normals alone.
                // Animations give every part of an array the same angles, so the rotation is shared.
                shareRotation(rotateAngleX, rotateAngleY, rotateAngleZ, oldRotateOrder);
                PoseStack.Pose pose = local.last();
                // The chained path translates by the offset, then the pivot, as two float additions.
                pose.pose().set(SHARED_POSE).setTranslation(offsetX + rotationPointX * 0.0625F * scale, offsetY + rotationPointY * 0.0625F * scale, offsetZ + rotationPointZ * 0.0625F * scale);
                if (scale != 1F)
                    pose.pose().scale(scale);
                pose.normal().set(SHARED_NORMAL);
                lastOffsetX = offsetX;
                lastOffsetY = offsetY;
                lastOffsetZ = offsetZ;
                lastPivotX = rotationPointX;
                lastPivotY = rotationPointY;
                lastPivotZ = rotationPointZ;
                lastAngleX = rotateAngleX;
                lastAngleY = rotateAngleY;
                lastAngleZ = rotateAngleZ;
                lastScale = scale;
                lastOldRotateOrder = oldRotateOrder;
                parentBoundsValid = false;
            }
            else if (stableRenders < 2)
                stableRenders++;
        }
    }

    private static final Quaternionf SHARED_QUATERNION = new Quaternionf();
    private static final Matrix4f SHARED_POSE = new Matrix4f();
    private static final Matrix3f SHARED_NORMAL = new Matrix3f();
    private static float sharedAngleX = Float.NaN;
    private static float sharedAngleY = Float.NaN;
    private static float sharedAngleZ = Float.NaN;
    private static boolean sharedOldRotateOrder;

    /**
     * The rotations {@link #translateAndRotate} applies for these angles, computed once while consecutive parts
     * share them, as every part of a wheel, barrel or leg array does under one animation. The pose and normal
     * matrices repeat PoseStack's per-axis rotate calls, so results match the chained path bit for bit.
     * Render thread only; the matrices are reused by the next call.
     */
    private static void shareRotation(float x, float y, float z, boolean oldRotateOrder)
    {
        if (x != sharedAngleX || y != sharedAngleY || z != sharedAngleZ || oldRotateOrder != sharedOldRotateOrder)
        {
            // A translation, as in the chained path, so JOML takes the same rotate branch.
            SHARED_POSE.translation(1F, 1F, 1F);
            SHARED_NORMAL.identity();
            if (!oldRotateOrder && y != 0F)
                sharedRotate(SHARED_QUATERNION.rotationY(y));
            if (z != 0F)
                sharedRotate(SHARED_QUATERNION.rotationZ(oldRotateOrder ? -z : z));
            if (oldRotateOrder && y != 0F)
                sharedRotate(SHARED_QUATERNION.rotationY(-y));
            if (x != 0F)
                sharedRotate(SHARED_QUATERNION.rotationX(x));
            sharedAngleX = x;
            sharedAngleY = y;
            sharedAngleZ = z;
            sharedOldRotateOrder = oldRotateOrder;
        }
    }

    private static void sharedRotate(Quaternionf rotation)
    {
        SHARED_POSE.rotate(rotation);
        SHARED_NORMAL.rotate(rotation);
    }

    private static final Matrix4f ROTATED_SHARED = new Matrix4f();
    private static final Matrix3f ROTATED_NORMAL = new Matrix3f();
    // Geometry is also constructed for server-authoritative muzzle measurement.
    // Delay the client-only scratch pose until the rendering path actually uses it.
    private static final class RotatedRenderPose
    {
        private static final PoseStack.Pose INSTANCE = new PoseStack().last();
    }
    private static final org.joml.Vector3f ROTATED_TRANSLATION = new org.joml.Vector3f();

    /**
     * Renders parts with the given angles in place of their own, as legacy animation does by setting every part's
     * angles around its render (wheel spin and steering, barrel pitch, legs). Each part is then composed as
     * parent * translate(offset + pivot) * rotation * scale, whose 3x3 part is the same for all of them: on the
     * GPU path it and the culling scale bound are computed once, each part adds only its translation and size test,
     * and the parts' own angles are never touched. Parts the direct path does not cover render as before.
     * Render thread only.
     */
    public static void renderRotated(ModelRendererTurbo[] parts, float x, float y, float z, PoseStack poseStack, VertexConsumer consumer, int packedLight, int packedOverlay, float red, float green,
        float blue, float alpha, float scale, EnumRenderPass renderPass, boolean oldRotateOrder)
    {
        if (parts == null)
            return;
        RigidGeometryConsumer gpu = renderPass == EnumRenderPass.DEFAULT && consumer instanceof RigidGeometryConsumer sink && scale > 0F && Float.isFinite(scale) ? sink : null;
        boolean prepared = false;
        ScreenSpaceCullingState state = null;
        boolean culling = false;
        double scaleSquared = 0D;
        PoseStack.Pose parent = poseStack.last();
        for (ModelRendererTurbo part : parts)
        {
            if (part == null)
                continue;
            if (gpu != null && part.rotatesDirectly())
            {
                if (!prepared)
                {
                    // parent * rotation * scale, shared by every part of this call.
                    shareRotation(x, y, z, oldRotateOrder);
                    ROTATED_SHARED.set(SHARED_POSE).setTranslation(0F, 0F, 0F);
                    if (scale != 1F)
                        ROTATED_SHARED.scale(scale);
                    ROTATED_SHARED.mulLocal(parent.pose());
                    ROTATED_NORMAL.set(parent.normal()).mul(SHARED_NORMAL);
                    RotatedRenderPose.INSTANCE.normal().set(ROTATED_NORMAL);
                    state = cullingState();
                    culling = state.minimumPixelDiameter > 0F && state.projectionPixels > 0F;
                    if (culling)
                        scaleSquared = scaleBoundSquared(ROTATED_SHARED);
                    prepared = true;
                }
                Matrix4f pose = RotatedRenderPose.INSTANCE.pose().set(ROTATED_SHARED);
                parent.pose().transformPosition(part.offsetX + part.rotationPointX * 0.0625F * scale, part.offsetY + part.rotationPointY * 0.0625F * scale,
                    part.offsetZ + part.rotationPointZ * 0.0625F * scale, ROTATED_TRANSLATION);
                pose.setTranslation(ROTATED_TRANSLATION);
                boolean visible = true;
                if (culling)
                {
                    part.updateBounds();
                    if (part.hasStaticBounds && part.boundsRadius > 0F)
                        visible = !isBelowScreenSize(state, pose, part.boundsCenterX, part.boundsCenterY, part.boundsCenterZ, part.boundsRadius, scaleSquared);
                }
                gpu.submitComposed(part.gpuGeometry, RotatedRenderPose.INSTANCE, packedLight, packedOverlay, red, green, blue, alpha, visible);
                continue;
            }
            float oldX = part.rotateAngleX;
            float oldY = part.rotateAngleY;
            float oldZ = part.rotateAngleZ;
            part.rotateAngleX = x;
            part.rotateAngleY = y;
            part.rotateAngleZ = z;
            try
            {
                part.render(poseStack, consumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass, oldRotateOrder);
            }
            finally
            {
                part.rotateAngleX = oldX;
                part.rotateAngleY = oldY;
                part.rotateAngleZ = oldZ;
            }
            // Legacy rendering may edit the parent pose in place; recompute before the next direct part.
            prepared = false;
        }
    }

    /** Whether {@link #renderRotated} can draw this part directly: a plain visible leaf with supported GPU geometry. */
    private boolean rotatesDirectly()
    {
        if (getClass() != ModelRendererTurbo.class || !isVisible() || glow || glowAdditive || glowNoDepthWrite || forcedRecompile || useLegacyCompiler || !childModels.isEmpty())
            return false;
        TexturedPolygon[] f = getRenderFaces();
        if (f.length == 0)
            return false;
        if (gpuGeometry == null)
            gpuGeometry = new RigidGeometry(f, !externallyMutableGeometry);
        return gpuGeometry.supported();
    }

    private static final Map<ModelRendererTurbo[], PartArray> PART_ARRAYS = new WeakHashMap<>();

    /**
     * Renders an array of sibling parts under one parent pose, exactly as rendering each part would.
     * For the GPU path, static baked parts are drawn from a compact per-array cache: each frame such a
     * part costs one check of its own fields plus sequential array reads, instead of a walk through
     * the part, its faces, pose cache, matrices and geometry, which with tens of thousands of parts per
     * frame is dominated by memory access. Render thread only.
     */
    public static void renderArray(ModelRendererTurbo[] parts, PoseStack poseStack, VertexConsumer consumer, int packedLight, int packedOverlay, float red, float green, float blue, float alpha,
        float scale, EnumRenderPass renderPass, boolean oldRotateOrder)
    {
        if (parts == null)
            return;
        if (renderPass == EnumRenderPass.DEFAULT && consumer instanceof RigidGeometryConsumer gpu && parts.length > 1)
        {
            PartArray cache = PART_ARRAYS.get(parts);
            if (cache == null)
            {
                cache = new PartArray();
                PART_ARRAYS.put(parts, cache);
            }
            if (cache.render(parts, poseStack, gpu, packedLight, packedOverlay, red, green, blue, alpha, scale, oldRotateOrder))
                return;
        }
        for (ModelRendererTurbo part : parts)
        {
            if (part != null)
                part.render(poseStack, consumer, packedLight, packedOverlay, red, green, blue, alpha, scale, renderPass, oldRotateOrder);
        }
    }

    /** Whether this part takes the baked GPU path on its next default-pass render, unchanged since its last. */
    private boolean bakedAndSettled(float scale, boolean oldRotateOrder)
    {
        RenderPoseCache cache = renderPoseCache;
        return getClass() == ModelRendererTurbo.class && isVisible() && !glow && !glowAdditive && !glowNoDepthWrite && !forcedRecompile && !useLegacyCompiler && childModels.isEmpty() && scale > 0F
            && Float.isFinite(scale) && !renderFacesDirty && !externallyMutableGeometry && observedGeometryEpoch == GeometryRevision.current() && renderFaces.length != 0 && gpuGeometry != null
            && gpuGeometry.supported() && cache != null && cache.canBake() && cache.bakedSource == gpuGeometry && cache.bakedGeometry != null && cache.lastScale == scale
            && cache.lastOldRotateOrder == oldRotateOrder && cache.lastOffsetX == offsetX && cache.lastOffsetY == offsetY && cache.lastOffsetZ == offsetZ && cache.lastPivotX == rotationPointX
            && cache.lastPivotY == rotationPointY && cache.lastPivotZ == rotationPointZ && cache.lastAngleX == rotateAngleX && cache.lastAngleY == rotateAngleY && cache.lastAngleZ == rotateAngleZ;
    }

    /**
     * Whether this part has no transform and so draws its own geometry under its parent's pose: the common
     * case of boxes placed directly in model coordinates. Such a part never gets a pose cache.
     */
    private boolean untransformedLeaf(float scale)
    {
        return renderPoseCache == null && getClass() == ModelRendererTurbo.class && isVisible() && !glow && !glowAdditive && !glowNoDepthWrite && !forcedRecompile && !useLegacyCompiler
            && childModels.isEmpty() && scale == 1F && offsetX == 0F && offsetY == 0F && offsetZ == 0F && rotationPointX == 0F && rotationPointY == 0F && rotationPointZ == 0F && rotateAngleX == 0F
            && rotateAngleY == 0F && rotateAngleZ == 0F && !renderFacesDirty && !externallyMutableGeometry && observedGeometryEpoch == GeometryRevision.current() && renderFaces.length != 0
            && gpuGeometry != null && gpuGeometry.supported();
    }

    /** Why a part cannot be served from a {@link PartArray}; render diagnostics only. */
    private String uncachedReason(float scale, boolean oldRotateOrder)
    {
        RenderPoseCache cache = renderPoseCache;
        if (getClass() != ModelRendererTurbo.class)
            return "custom part class";
        if (!isVisible())
            return "hidden";
        if (glow || glowAdditive || glowNoDepthWrite)
            return "glow";
        if (forcedRecompile || useLegacyCompiler)
            return "legacy compiler";
        if (!childModels.isEmpty())
            return "has children";
        if (renderFacesDirty || externallyMutableGeometry || observedGeometryEpoch != GeometryRevision.current())
            return "geometry not settled";
        if (renderFaces.length == 0 || gpuGeometry == null || !gpuGeometry.supported())
            return "no GPU geometry";
        if (cache == null)
            return "untransformed but not cacheable";
        if (cache.dynamic)
            return "animated";
        if (!cache.canBake() || cache.bakedSource != gpuGeometry || cache.bakedGeometry == null)
            return "not yet baked";
        if (cache.lastScale != scale || cache.lastOldRotateOrder != oldRotateOrder)
            return "rendered at another scale";
        return "transform changed";
    }

    /** Why a part no longer matches its {@link PartArray} snapshot; render diagnostics only. */
    private String snapshotMismatch(int revision, RigidGeometry source)
    {
        if (renderPathRevision != revision)
            return renderPoseCache != null && renderPoseCache.dynamic ? "became animated" : "render state changed";
        if (gpuGeometry != source)
            return "geometry replaced";
        if (!showModel || isHidden)
            return "hidden";
        if (glow || glowAdditive || glowNoDepthWrite)
            return "glow";
        if (renderFacesDirty || externallyMutableGeometry)
            return "geometry edited";
        if (!childModels.isEmpty())
            return "children added";
        return "transform changed";
    }

    /** Fields a part reads on each render, compared against a {@link PartArray} snapshot. */
    private boolean matchesSnapshot(float[] transforms, int offset, int revision, RigidGeometry source, int children)
    {
        return renderPathRevision == revision && gpuGeometry == source && offsetX == transforms[offset] && offsetY == transforms[offset + 1] && offsetZ == transforms[offset + 2]
            && rotationPointX == transforms[offset + 3] && rotationPointY == transforms[offset + 4] && rotationPointZ == transforms[offset + 5] && rotateAngleX == transforms[offset + 6]
            && rotateAngleY == transforms[offset + 7] && rotateAngleZ == transforms[offset + 8] && showModel && !isHidden && !glow && !glowAdditive && !glowNoDepthWrite && !forcedRecompile
            && !useLegacyCompiler && !renderFacesDirty && !externallyMutableGeometry
            // The part had no children when cached; a counter in the part itself saves reading the list.
            && childEdits == children;
    }

    /**
     * Per-array cache of static baked parts, laid out in parallel arrays. A part whose snapshot no longer
     * matches is rendered normally and from then on always is, so the output equals the per-part path.
     * Built after a few normal renders, once parts have baked; rebuilt when geometry changes anywhere,
     * the array's contents change, or now and then while some parts still take the normal path.
     */
    private static final class PartArray
    {
        /** Calls before building: three normal renders, since a part bakes on its third unchanged render. */
        private static final int WARM_UP = 4;
        /** Frames after which an array with normal-path parts retries them, in case they have since baked. */
        private static final int RETRY_FRAMES = 600;

        private ModelRendererTurbo[] parts = new ModelRendererTurbo[0];
        private boolean built;
        private int calls;
        private long builtFrame;
        /** Why each normal-path part is not cached, for render diagnostics. */
        private String[] reasons;
        private long epoch;
        private float scale;
        private boolean oldRotateOrder;
        private int slowParts;
        private boolean[] fast;
        private float[] transforms;
        private float[] bounds;
        private int[] revisions;
        private int[] childEditCounts;
        private RigidGeometry[] sources;
        private RigidGeometry[] geometries;
        private int[] hashes;
        private int[] vertexCounts;

        /** Returns false when the caller must render each part normally instead. */
        boolean render(ModelRendererTurbo[] current, PoseStack poseStack, RigidGeometryConsumer gpu, int light, int overlay, float red, float green, float blue, float alpha, float scale,
            boolean oldRotateOrder)
        {
            long now = GeometryRevision.current();
            if (built && (epoch != now || this.scale != scale || this.oldRotateOrder != oldRotateOrder || current.length != parts.length
                || slowParts > 0 && GpuModelCache.frame() - builtFrame >= RETRY_FRAMES))
            {
                built = false;
                calls = 0;
            }
            if (!built)
            {
                if (++calls < WARM_UP)
                    return false;
                build(current, scale, oldRotateOrder, now);
            }
            calls++;

            PoseStack.Pose parent = poseStack.last();
            ScreenSpaceCullingState state = cullingState();
            boolean culling = state.minimumPixelDiameter > 0F && state.projectionPixels > 0F;
            double parentScale = Double.NaN;
            boolean shared = false;
            int cached = 0;
            for (int i = 0; i < current.length; i++)
            {
                ModelRendererTurbo part = current[i];
                if (part != parts[i] || !fast[i] || !part.matchesSnapshot(transforms, i * 9, revisions[i], sources[i], childEditCounts[i]))
                {
                    if (part != parts[i])
                    {
                        built = false; // The array was edited: rebuild after the warm-up.
                        calls = 0;
                    }
                    else if (fast[i])
                    {
                        reasons[i] = part.snapshotMismatch(revisions[i], sources[i]);
                        fast[i] = false;
                        slowParts++;
                    }
                    if (part != null && RenderDiagnostics.recording())
                        RenderDiagnostics.countUncachedArrayPart(part == parts[i] ? reasons[i] : "array edited");
                    if (part != null)
                        part.render(poseStack, gpu, light, overlay, red, green, blue, alpha, scale, EnumRenderPass.DEFAULT, oldRotateOrder);
                    // Normal rendering may submit other poses, or legacy code may edit the parent in place.
                    shared = false;
                    parentScale = Double.NaN;
                    continue;
                }
                boolean visible = true;
                int b = i * 4;
                if (culling && bounds[b + 3] > 0F)
                {
                    if (Double.isNaN(parentScale))
                        parentScale = scaleBoundSquared(parent.pose());
                    visible = !isBelowScreenSize(state, parent.pose(), bounds[b], bounds[b + 1], bounds[b + 2], bounds[b + 3], parentScale);
                }
                // Consecutive baked siblings ride the same unchanged parent pose, so they share its palette entry.
                cached++;
                if (!shared || !gpu.submitToLastPalette(geometries[i], hashes[i], vertexCounts[i], parent, visible))
                {
                    gpu.submitCached(geometries[i], hashes[i], vertexCounts[i], parent, light, overlay, red, green, blue, alpha, visible);
                    shared = true;
                }
            }
            RenderDiagnostics.countCachedArrayParts(cached);
            return true;
        }

        private void build(ModelRendererTurbo[] current, float scale, boolean oldRotateOrder, long now)
        {
            int n = current.length;
            parts = current.clone();
            fast = new boolean[n];
            transforms = new float[n * 9];
            bounds = new float[n * 4];
            revisions = new int[n];
            childEditCounts = new int[n];
            sources = new RigidGeometry[n];
            geometries = new RigidGeometry[n];
            hashes = new int[n];
            vertexCounts = new int[n];
            reasons = new String[n];
            slowParts = 0;
            for (int i = 0; i < n; i++)
            {
                ModelRendererTurbo part = current[i];
                if (part == null)
                    continue; // Nothing to draw, and nothing to retry.
                boolean untransformed = part.untransformedLeaf(scale);
                if (!untransformed && !part.bakedAndSettled(scale, oldRotateOrder))
                {
                    slowParts++;
                    reasons[i] = part.uncachedReason(scale, oldRotateOrder);
                    continue;
                }
                RenderPoseCache cache = part.renderPoseCache;
                fast[i] = true;
                int t = i * 9;
                transforms[t] = part.offsetX;
                transforms[t + 1] = part.offsetY;
                transforms[t + 2] = part.offsetZ;
                transforms[t + 3] = part.rotationPointX;
                transforms[t + 4] = part.rotationPointY;
                transforms[t + 5] = part.rotationPointZ;
                transforms[t + 6] = part.rotateAngleX;
                transforms[t + 7] = part.rotateAngleY;
                transforms[t + 8] = part.rotateAngleZ;
                revisions[i] = part.renderPathRevision;
                childEditCounts[i] = part.childEdits;
                sources[i] = part.gpuGeometry;
                // An untransformed part draws its own geometry under the parent; a baked one its baked copy.
                geometries[i] = untransformed ? part.gpuGeometry : cache.bakedGeometry;
                hashes[i] = System.identityHashCode(geometries[i]);
                vertexCounts[i] = geometries[i].vertexCount();
                // The same parent-space sphere the per-part path tests; radius 0 means never culled.
                part.updateBounds();
                if (part.hasStaticBounds && part.boundsRadius > 0F && untransformed)
                {
                    int b = i * 4;
                    bounds[b] = part.boundsCenterX;
                    bounds[b + 1] = part.boundsCenterY;
                    bounds[b + 2] = part.boundsCenterZ;
                    bounds[b + 3] = part.boundsRadius;
                }
                else if (part.hasStaticBounds && part.boundsRadius > 0F)
                {
                    Matrix4f local = cache.local.last().pose();
                    int b = i * 4;
                    bounds[b] = local.m00() * part.boundsCenterX + local.m10() * part.boundsCenterY + local.m20() * part.boundsCenterZ + local.m30();
                    bounds[b + 1] = local.m01() * part.boundsCenterX + local.m11() * part.boundsCenterY + local.m21() * part.boundsCenterZ + local.m31();
                    bounds[b + 2] = local.m02() * part.boundsCenterX + local.m12() * part.boundsCenterY + local.m22() * part.boundsCenterZ + local.m32();
                    bounds[b + 3] = part.boundsRadius * (float) Math.sqrt(scaleBoundSquared(local));
                }
            }
            this.scale = scale;
            this.oldRotateOrder = oldRotateOrder;
            epoch = now;
            calls = 0;
            builtFrame = GpuModelCache.frame();
            built = true;
        }
    }
}
