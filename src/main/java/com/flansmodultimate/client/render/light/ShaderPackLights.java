package com.flansmodultimate.client.render.light;

import com.flansmodultimate.util.FlansLog;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL31C;

import java.nio.FloatBuffer;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/** Hands the coloured lights to the programs of a shader pack that {@link ShaderPackPatches} knows. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ShaderPackLights
{
    private static final int HEADER_FLOATS = 24;
    /** Where the header says whether this mod's glow is being drawn */
    private static final int GLOW_FLOAT = 21;
    /** After so many frames the pattern of thinned glow starts again */
    private static final int GLOW_FRAMES = 64;
    private static final int LIGHT_FLOATS = ShaderPackPatches.VECTORS_PER_LIGHT * 4;
    private static final FloatBuffer data = BufferUtils.createFloatBuffer(HEADER_FLOATS + ShaderPackPatches.MAX_LIGHTS * LIGHT_FLOATS);
    /** The shader mod reads the programs of a pack on several threads. */
    private static final AtomicBoolean supported = new AtomicBoolean();
    private static final AtomicBoolean patched = new AtomicBoolean();
    private static final AtomicBoolean asksForGlow = new AtomicBoolean();
    private static final AtomicReference<Float> pictureScale = new AtomicReference<>(1F);
    private static int buffer;
    private static int frame;

    /** The shader mod is about to load a pack, or to do without one. */
    public static void startPack()
    {
        patched.set(false);
        asksForGlow.set(false);
        pictureScale.set(1F);
        supported.set(canBindBlocks());
    }

    /** Whether programs may name the place of their light list, which macOS does not offer. */
    private static boolean canBindBlocks()
    {
        try
        {
            return GL.getCapabilities().GL_ARB_shading_language_420pack;
        }
        catch (IllegalStateException exception)
        {
            return false;
        }
    }

    /** The text of a pack's program as the shader mod should use it. */
    public static String patch(String program, String source)
    {
        if (!supported.get())
            return source;
        ShaderPackPatches.pictureScale(source).ifPresent(scale -> pictureScale.set((float)scale));
        String result = ShaderPackPatches.apply(program, source);
        if (!result.equals(source) && !patched.getAndSet(true))
            FlansLog.log.info("The shader pack shows coloured lights");
        if (result.contains(ShaderPackPatches.GLOW))
            asksForGlow.set(true);
        return result;
    }

    /** Tells the programs of the pack that what they draw next is glow that is meant to be added. */
    public static void startHalo()
    {
        setGlow(ShaderPackPatches.HALO);
    }

    /** Tells the programs of the pack that what they draw next is a solid surface that shines. */
    public static void startLitSurface()
    {
        setGlow(ShaderPackPatches.LIT_SURFACE);
    }

    /** Ends what {@link #startHalo()} or {@link #startLitSurface()} began. */
    public static void endGlow()
    {
        setGlow(0F);
    }

    private static void setGlow(float glow)
    {
        if (buffer == 0 || !asksForGlow.get())
            return;
        int previous = GL15C.glGetInteger(GL31C.GL_UNIFORM_BUFFER_BINDING);
        GL15C.glBindBuffer(GL31C.GL_UNIFORM_BUFFER, buffer);
        GL15C.glBufferSubData(GL31C.GL_UNIFORM_BUFFER, GLOW_FLOAT * (long) Float.BYTES, new float[]{glow});
        GL15C.glBindBuffer(GL31C.GL_UNIFORM_BUFFER, previous);
    }

    /** Whether the loaded pack takes up the lights. */
    static boolean isPatched()
    {
        return patched.get();
    }

    /** Sets the lights of the frame, before the pack draws the level. */
    static void upload(List<ColouredLight> lights, Matrix4f view, Matrix4f projection, int width, int height)
    {
        int count = Math.min(lights.size(), ShaderPackPatches.MAX_LIGHTS);
        write(data, lights.subList(0, count), view, projection, width, height, frame, pictureScale.get());
        frame = (frame + 1) % GLOW_FRAMES;
        int previous = GL15C.glGetInteger(GL31C.GL_UNIFORM_BUFFER_BINDING);
        if (buffer == 0)
        {
            buffer = GL15C.glGenBuffers();
            GL15C.glBindBuffer(GL31C.GL_UNIFORM_BUFFER, buffer);
            GL15C.glBufferData(GL31C.GL_UNIFORM_BUFFER, data.capacity() * (long) Float.BYTES, GL15C.GL_DYNAMIC_DRAW);
        }
        GL15C.glBindBuffer(GL31C.GL_UNIFORM_BUFFER, buffer);
        GL15C.glBufferSubData(GL31C.GL_UNIFORM_BUFFER, 0, data);
        GL30C.glBindBufferBase(GL31C.GL_UNIFORM_BUFFER, ShaderPackPatches.BINDING, buffer);
        GL15C.glBindBuffer(GL31C.GL_UNIFORM_BUFFER, previous);
    }

    /** Lays the lights out as the block of {@link ShaderPackPatches} expects them, ready to be read. */
    static void write(FloatBuffer out, List<ColouredLight> lights, Matrix4f view, Matrix4f projection, int width, int height, int frame, float pictureScale)
    {
        out.clear();
        new Matrix4f(projection).mul(view).invert().get(0, out);
        out.position(16);
        out.put(1F / width).put(1F / height).put(projection.m22()).put(projection.m32());
        out.put(lights.size()).put(0F).put(frame).put(pictureScale);
        for (ColouredLight light : lights)
        {
            put(out, light.from()).put(light.radius());
            put(out, light.to()).put(light.tint());
            out.put(light.red() * light.strength()).put(light.green() * light.strength()).put(light.blue() * light.strength()).put(light.innerCos());
            put(out, light.direction()).put(light.outerCos());
        }
        out.flip();
    }

    private static FloatBuffer put(FloatBuffer out, Vector3f vector)
    {
        return out.put(vector.x).put(vector.y).put(vector.z);
    }
}
