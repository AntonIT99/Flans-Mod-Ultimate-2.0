package com.flansmodultimate.platform.render;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import org.junit.jupiter.api.Test;
import org.lwjgl.system.MemoryStack;

import static org.junit.jupiter.api.Assertions.*;

/** Binds the two shapes Sodium's bulk vertex writer has had on this Minecraft version. */
class VertexWriterPlatformTest
{
    @Test
    void bindsPlainMethodNames() throws Throwable
    {
        assertBinds(PlainWriter.class, new PlainRecorder());
    }

    @Test
    void bindsThePrefixedMethodNamesOfNewerSodiumVersions() throws Throwable
    {
        assertBinds(PrefixedWriter.class, new PrefixedRecorder());
    }

    private static void assertBinds(Class<?> writer, Recorder recorder) throws Throwable
    {
        VertexWriterPlatform.Binding binding = VertexWriterPlatform.bind(writer.getName(), DefaultVertexFormat.class.getName(), "NEW_ENTITY", "Sodium");
        assertSame(writer, binding.type());
        assertTrue((boolean) binding.canUse().invokeExact((Object) recorder));
        binding.push().invokeExact((Object) recorder, (MemoryStack) null, 42L, 8);
        assertEquals(42L, recorder.pointer);
        assertEquals(8, recorder.count);
        assertSame(DefaultVertexFormat.NEW_ENTITY, recorder.format);
    }

    public interface PlainWriter
    {
        void push(MemoryStack stack, long pointer, int count, VertexFormat format);

        default boolean canUseIntrinsics()
        {
            return true;
        }
    }

    @SuppressWarnings("java:S100") // The names Sodium uses.
    public interface PrefixedWriter
    {
        void sodium$push(MemoryStack stack, long pointer, int count, VertexFormat format);

        default boolean sodium$canUseIntrinsics()
        {
            return true;
        }

        default boolean sodium$canUseIntrinsics(VertexFormat format)
        {
            return false;
        }
    }

    private static class Recorder
    {
        private long pointer;
        private int count;
        private VertexFormat format;

        void record(long pointer, int count, VertexFormat format)
        {
            this.pointer = pointer;
            this.count = count;
            this.format = format;
        }
    }

    private static final class PlainRecorder extends Recorder implements PlainWriter
    {
        @Override
        public void push(MemoryStack stack, long pointer, int count, VertexFormat format)
        {
            record(pointer, count, format);
        }
    }

    private static final class PrefixedRecorder extends Recorder implements PrefixedWriter
    {
        @Override
        public void sodium$push(MemoryStack stack, long pointer, int count, VertexFormat format)
        {
            record(pointer, count, format);
        }
    }
}
